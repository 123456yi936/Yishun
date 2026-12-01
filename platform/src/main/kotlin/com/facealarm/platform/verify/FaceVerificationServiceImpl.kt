package com.facealarm.platform.verify

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.FrameVotingSelector
import com.facealarm.domain.policy.LivenessChallenge
import com.facealarm.domain.policy.LivenessPolicy
import com.facealarm.domain.policy.LivenessResult
import com.facealarm.domain.policy.QualityVerdict
import com.facealarm.domain.policy.SimilarityScorer
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.FaceTemplateRepository
import com.facealarm.domain.repository.FaceVerificationGateway
import com.facealarm.domain.repository.ThresholdConfigRepository
import com.facealarm.domain.repository.VerificationOutcome
import com.facealarm.platform.camera.CameraController
import kotlinx.coroutines.delay
import kotlin.random.Random

class FaceVerificationServiceImpl(
    private val camera: CameraController,
    private val templates: FaceTemplateRepository,
    private val clock: Clock,
    private val thresholds: ThresholdConfigRepository,
) : FaceVerificationGateway {

    @Volatile
    var lastChallenge: LivenessChallenge = LivenessChallenge.TurnHead
        private set

    @Volatile
    var lastTemplateLabel: String = ""
        private set

    override suspend fun verify(sessionTemplateVersion: Int): VerificationOutcome {
        // 阈值由服务内部读取，调用方无法传入，避免绕过
        val threshold = thresholds.current()
        lastTemplateLabel = camera.embedderName
        val template = when (val state = templates.current()) {
            is TemplateState.Available -> state
            TemplateState.Missing -> return failed(FailureReason.TemplateChanged, threshold)
            is TemplateState.Unreadable -> return failed(FailureReason.ModelUnavailable, threshold)
        }
        if (template.template.version != sessionTemplateVersion) {
            return failed(FailureReason.TemplateChanged, threshold)
        }
        if (template.embedding.size != camera.embeddingDim) {
            return failed(FailureReason.TemplateChanged, threshold)
        }

        val challenge = if (Random.nextBoolean()) LivenessChallenge.Blink else LivenessChallenge.TurnHead
        lastChallenge = challenge

        camera.clear()
        camera.warmUp()
        delay(CAPTURE_WINDOW_MS)
        val frames = camera.snapshotAndClear()
        if (frames.isEmpty()) return failed(FailureReason.CameraUnavailable, threshold)

        val startCompare = clock.elapsedRealtimeMs()

        val usable = frames.filter { it.quality == QualityVerdict.Ok && it.embedding != null }
        if (usable.isEmpty()) {
            val reason = (frames.lastOrNull()?.quality as? QualityVerdict.Rejected)?.reason
                ?: FailureReason.FaceNotDetected
            return failed(reason, threshold)
        }

        val samples = usable.mapNotNull { it.liveness }
        val liveness = LivenessPolicy.evaluate(challenge, samples)
        if (liveness is LivenessResult.Failed) {
            return VerificationOutcome(
                passed = false,
                similarityPercent = null,
                failureReason = liveness.reason,
                latencyMs = clock.elapsedRealtimeMs() - startCompare,
                thresholdPercent = threshold,
            )
        }

        val cosines = usable.mapNotNull { frame ->
            frame.embedding?.let { embedding ->
                runCatching { SimilarityScorer.cosine(template.embedding, embedding) }.getOrNull()
            }
        }
        if (cosines.isEmpty()) return failed(FailureReason.ModelUnavailable, threshold)

        val vote = FrameVotingSelector.select(cosines, threshold)
        val latency = clock.elapsedRealtimeMs() - startCompare
        return VerificationOutcome(
            passed = vote.passed,
            similarityPercent = vote.mergedPercent,
            failureReason = if (vote.passed) null else FailureReason.SimilarityBelowThreshold,
            latencyMs = latency,
            thresholdPercent = threshold,
        )
    }

    private fun failed(reason: FailureReason, threshold: Int): VerificationOutcome = VerificationOutcome(
        passed = false,
        similarityPercent = null,
        failureReason = reason,
        latencyMs = 0L,
        thresholdPercent = threshold,
    )

    private companion object {
        const val CAPTURE_WINDOW_MS = 2_400L
    }
}