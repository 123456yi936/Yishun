package com.facealarm.domain.policy

import com.facealarm.domain.model.SessionState

class InvalidTransitionException(from: SessionState, to: SessionState) :
    IllegalStateException("非法状态跃迁：$from -> $to")

class ForceCloseNotAllowedException :
    IllegalStateException("响铃未满 5 分钟，不允许放弃本次唤醒")

class RingingSessionMachine(initial: SessionState = SessionState.TRIGGERED) {

    private var current: SessionState = initial

    fun state(): SessionState = current

    fun beginRinging() = transition(SessionState.RINGING_LOCKED)

    fun unlockForceClose() = transition(SessionState.RINGING_UNLOCKED, from = SessionState.RINGING_LOCKED)

    fun markVerified() {
        assertTransition(current, SessionState.VERIFIED)
        current = SessionState.VERIFIED
    }

    fun markCancelled() {
        assertTransition(current, SessionState.CANCELLED)
        current = SessionState.CANCELLED
    }

    fun requestForceClose(confirmed: Boolean, elapsedMs: Long) {
        if (!confirmed) throw ForceCloseNotAllowedException()
        if (elapsedMs < VerificationPolicy.FORCE_CLOSE_AFTER_MS) throw ForceCloseNotAllowedException()
        assertTransition(current, SessionState.FORCE_CLOSED)
        current = SessionState.FORCE_CLOSED
    }

    fun canVerify(
        livenessPassed: Boolean,
        qualityPassed: Boolean,
        similarityPercent: Double,
        sessionTemplateVersion: Int,
        currentTemplateVersion: Int,
    ): Boolean =
        livenessPassed &&
            qualityPassed &&
            similarityPercent >= VerificationPolicy.STOP_SIMILARITY_THRESHOLD_PERCENT &&
            sessionTemplateVersion == currentTemplateVersion

    fun assertTransition(from: SessionState, to: SessionState) {
        val allowed = when (from) {
            SessionState.TRIGGERED -> setOf(SessionState.RINGING_LOCKED, SessionState.CANCELLED)
            SessionState.RINGING_LOCKED -> setOf(
                SessionState.RINGING_UNLOCKED,
                SessionState.VERIFIED,
                SessionState.FORCE_CLOSED,
                SessionState.CANCELLED,
            )
            SessionState.RINGING_UNLOCKED -> setOf(SessionState.VERIFIED, SessionState.FORCE_CLOSED)
            SessionState.VERIFIED, SessionState.FORCE_CLOSED, SessionState.CANCELLED -> emptySet()
        }
        if (to !in allowed) throw InvalidTransitionException(from, to)
    }

    private fun transition(to: SessionState, from: SessionState = current) {
        assertTransition(from, to)
        current = to
    }

    fun isTerminal(): Boolean = current in setOf(
        SessionState.VERIFIED,
        SessionState.FORCE_CLOSED,
        SessionState.CANCELLED,
    )
}