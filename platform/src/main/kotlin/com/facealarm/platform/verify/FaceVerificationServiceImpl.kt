package com.facealarm.platform.verify

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.FrameVotingSelector
import com.facealarm.domain.policy.LivenessChallenge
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

        // 主采集窗口 5 秒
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
        var liveness = LivenessPolicy.evaluate(challenge, samples)

        // 主窗口内活体未通过时，宽限至 6 秒上限再评估一次（5s 结束不直接误判超时）
        if (liveness is LivenessResult.Failed && liveness.reason == FailureReason.LivenessFailed) {
            val graceWindow = VerificationPolicy.LIVENESS_TIMEOUT_MS - VerificationPolicy.CAPTURE_WINDOW_MS
            if (graceWindow > 0) {
                delay(graceWindow)
                frames = frames + camera.snapshotAndClear()
                usable = frames.filter { it.quality == QualityVerdict.Ok && it.embedding != null }
                samples = usable.mapNotNull { it.liveness }
                liveness = LivenessPolicy.evaluate(challenge, samples)
            }
        }

        // 比对计时：仅统计比对阶段，不含采集与活体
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
}