package com.facealarm.platform.verify

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.LivenessChallenge
import com.facealarm.domain.policy.LivenessPolicy
import com.facealarm.domain.policy.LivenessResult
import com.facealarm.domain.policy.QualityVerdict
import com.facealarm.domain.policy.SimilarityScorer
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.FaceTemplateRepository
import com.facealarm.domain.repository.FaceVerificationGateway
import com.facealarm.domain.repository.VerificationOutcome
import com.facealarm.platform.camera.CameraController
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.math.sqrt

class FaceVerificationServiceImpl(
    private val camera: CameraController,
    private val templates: FaceTemplateRepository,
    private val clock: Clock,
) : FaceVerificationGateway {

    @Volatile
    var lastChallenge: LivenessChallenge = LivenessChallenge.TurnHead
        private set

    @Volatile
    var lastTemplateLabel: String = ""
        private set

    override suspend fun verify(sessionTemplateVersion: Int): VerificationOutcome {
        lastTemplateLabel = camera.embedderName
        val template = when (val state = templates.current()) {
            is TemplateState.Available -> state
            TemplateState.Missing -> return failed(FailureReason.TemplateChanged)
            is TemplateState.Unreadable -> return failed(FailureReason.ModelUnavailable)
        }
        if (template.template.version != sessionTemplateVersion) {
            return failed(FailureReason.TemplateChanged)
        }
        if (template.embedding.size != camera.embeddingDim) {
            return failed(FailureReason.TemplateChanged)
        }

        val challenge = LivenessChallenge.TurnHead
        lastChallenge = challenge

        camera.clear()
        camera.warmUp()
        delay(LIVENESS_CAPTURE_MS)
        val frames = camera.snapshotAndClear()
        if (frames.isEmpty()) return failed(FailureReason.CameraUnavailable)

        val startCompare = clock.elapsedRealtimeMs()

        val usable = frames.filter { it.quality == QualityVerdict.Ok && it.embedding != null }
        if (usable.isEmpty()) {
            val reason = (frames.lastOrNull()?.quality as? QualityVerdict.Rejected)?.reason
                ?: FailureReason.FaceNotDetected
            return failed(reason)
        }

        val samples = usable.mapNotNull { it.liveness }
        val liveness = LivenessPolicy.evaluate(challenge, samples)
        if (liveness is LivenessResult.Failed) {
            return VerificationOutcome(
                passed = false,
                similarityPercent = null,
                failureReason = liveness.reason,
                latencyMs = clock.elapsedRealtimeMs() - startCompare,
            )
        }

        val compared = runCatching {
            withTimeout(VerificationPolicy.VERIFY_LATENCY_BUDGET_MS) {
                val merged = averageEmbedding(usable.mapNotNull { it.embedding })
                val cosine = SimilarityScorer.cosine(template.embedding, merged)
                SimilarityScorer.scorePercent(cosine) to SimilarityScorer.isPass(cosine)
            }
        }.getOrNull() ?: return failed(FailureReason.ModelUnavailable)

        val latency = clock.elapsedRealtimeMs() - startCompare
        return VerificationOutcome(
            passed = compared.second,
            similarityPercent = compared.first,
            failureReason = if (compared.second) null else FailureReason.SimilarityBelowThreshold,
            latencyMs = latency,
        )
    }

    private fun failed(reason: FailureReason): VerificationOutcome = VerificationOutcome(
        passed = false,
        similarityPercent = null,
        failureReason = reason,
        latencyMs = 0L,
    )

    private fun averageEmbedding(vectors: List<FloatArray>): FloatArray {
        val dim = vectors.first().size
        val sum = DoubleArray(dim)
        vectors.forEach { vector ->
            for (i in 0 until dim) sum[i] += vector[i].toDouble()
        }
        val avg = FloatArray(dim) { i -> (sum[i] / vectors.size).toFloat() }
        var norm = 0.0
        avg.forEach { norm += it.toDouble() * it }
        norm = sqrt(norm).coerceAtLeast(1e-8)
        return FloatArray(dim) { i -> (avg[i] / norm).toFloat() }
    }

    private companion object {
        const val LIVENESS_CAPTURE_MS = 2_600L
    }
}