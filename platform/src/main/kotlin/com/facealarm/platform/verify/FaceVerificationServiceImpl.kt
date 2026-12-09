package com.facealarm.platform.verify

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.CalibrationProfile
import com.facealarm.domain.policy.FrameVotingSelector
import com.facealarm.domain.policy.LivenessAction
import com.facealarm.domain.policy.LivenessPolicy
import com.facealarm.domain.policy.LivenessResult
import com.facealarm.domain.policy.QualityVerdict
import com.facealarm.domain.policy.SimilarityScorer
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.FaceTemplateRepository
import com.facealarm.domain.repository.FaceVerificationGateway
import com.facealarm.domain.repository.ThresholdConfigRepository
import com.facealarm.domain.repository.VerificationOutcome
import com.facealarm.platform.camera.CameraController
import kotlinx.coroutines.delay

class FaceVerificationServiceImpl(
    private val camera: CameraController,
    private val templates: FaceTemplateRepository,
    private val clock: Clock,
    private val thresholds: ThresholdConfigRepository,
    private val profile: CalibrationProfile = CalibrationProfile.default(),
) : FaceVerificationGateway {

    @Volatile
    var currentActionHint: String = ""
        private set

    @Volatile
    var lastTemplateLabel: String = ""
        private set

    override suspend fun verify(sessionTemplateVersion: Int): VerificationOutcome {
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
        if (template.template.featureSchemaVersion != CURRENT_FEATURE_SCHEMA_VERSION) {
            return failed(FailureReason.TemplateChanged, threshold)
        }
        if (template.embedding.size != camera.embeddingDim) {
            return failed(FailureReason.TemplateChanged, threshold)
        }

        // CV-08：随机抽 2 个动作，按序完成（拦截预录视频）
        val actions = drawActions()
        currentActionHint = actions.joinToString(" → ") { it.label() }

        camera.clear()
        camera.warmUp()

        delay(VerificationPolicy.CAPTURE_WINDOW_MS)
        var frames = camera.snapshotAndClear()
        if (frames.isEmpty()) return failed(FailureReason.CameraUnavailable, threshold)

        var usable = frames.filter { it.quality == QualityVerdict.Ok && it.embedding != null }
        if (usable.isEmpty()) {
            val reason = (frames.lastOrNull()?.quality as? QualityVerdict.Rejected)?.reason
                ?: FailureReason.FaceNotDetected
            return failed(reason, threshold)
        }

        var samples = usable.mapNotNull { it.liveness }
        var liveness = LivenessPolicy.evaluateSequence(actions, samples)

        // 主窗口未过：宽限至 6 秒上限再评估一次（不改变动作要求）
        if (liveness is LivenessResult.Failed &&
            (liveness.reason == FailureReason.ActionNotCompleted || liveness.reason == FailureReason.LivenessFailed)
        ) {
            val graceWindow = VerificationPolicy.LIVENESS_TIMEOUT_MS - VerificationPolicy.CAPTURE_WINDOW_MS
            if (graceWindow > 0) {
                delay(graceWindow)
                frames = frames + camera.snapshotAndClear()
                usable = frames.filter { it.quality == QualityVerdict.Ok && it.embedding != null }
                samples = usable.mapNotNull { it.liveness }
                liveness = LivenessPolicy.evaluateSequence(actions, samples)
            }
        }

        val startCompare = clock.elapsedRealtimeMs()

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

        val vote = FrameVotingSelector.select(cosines, threshold, profile = profile)
        val latency = clock.elapsedRealtimeMs() - startCompare
        return VerificationOutcome(
            passed = vote.passed,
            similarityPercent = vote.mergedPercent,
            failureReason = if (vote.passed) null else FailureReason.SimilarityBelowThreshold,
            latencyMs = latency,
            thresholdPercent = threshold,
        )
    }

    private fun drawActions(): List<LivenessAction> {
        val pool = LivenessAction.entries
        val first = pool.random()
        val second = pool.filter { it != first }.random()
        return listOf(first, second)
    }

    private fun failed(reason: FailureReason, threshold: Int): VerificationOutcome = VerificationOutcome(
        passed = false,
        similarityPercent = null,
        failureReason = reason,
        latencyMs = 0L,
        thresholdPercent = threshold,
    )

    companion object {
        const val CURRENT_FEATURE_SCHEMA_VERSION = 2
    }
}