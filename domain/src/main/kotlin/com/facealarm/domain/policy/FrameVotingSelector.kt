package com.facealarm.domain.policy

/**
 * 多帧投票：按余弦降序取 top-K 平均得到合并余弦，并对全部候选帧做“达到阈值”的比例投票，
 * 两者同时满足才判定通过，以降低单帧噪声造成的误拒/误通过。
 */
data class VoteResult(
    val mergedPercent: Double?,
    val passed: Boolean,
    val voteRatio: Double,
)

object FrameVotingSelector {

    const val DEFAULT_TOP_K: Int = 5
    const val DEFAULT_MIN_VOTE_RATIO: Double = 0.6

    fun select(
        cosines: List<Double>,
        thresholdPercent: Int,
        topK: Int = DEFAULT_TOP_K,
        minVoteRatio: Double = DEFAULT_MIN_VOTE_RATIO,
    ): VoteResult {
        if (cosines.isEmpty()) return VoteResult(null, false, 0.0)
        val effectiveTopK = topK.coerceAtLeast(1).coerceAtMost(cosines.size)
        val top = cosines.sortedDescending().take(effectiveTopK)
        val mergedPercent = SimilarityScorer.scorePercent(top.average())
        val votes = cosines.count { SimilarityScorer.scorePercent(it) >= thresholdPercent }
        val ratio = votes.toDouble() / cosines.size
        val passed = VerificationThresholdPolicy.isPass(mergedPercent, thresholdPercent) && ratio >= minVoteRatio
        return VoteResult(mergedPercent, passed, ratio)
    }
}