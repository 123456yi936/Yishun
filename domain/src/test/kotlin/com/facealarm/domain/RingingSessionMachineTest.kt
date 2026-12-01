package com.facealarm.domain

import com.facealarm.domain.model.SessionState
import com.facealarm.domain.policy.ForceCloseNotAllowedException
import com.facealarm.domain.policy.InvalidTransitionException
import com.facealarm.domain.policy.RingingSessionMachine
import com.facealarm.domain.policy.VerificationPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RingingSessionMachineTest {

    private fun ringing(): RingingSessionMachine =
        RingingSessionMachine().apply { beginRinging() }

    @Test
    fun forceCloseBlockedBeforeFiveMinutes() {
        val machine = ringing()
        assertFailsWith<ForceCloseNotAllowedException> {
            machine.requestForceClose(confirmed = true, elapsedMs = VerificationPolicy.FORCE_CLOSE_AFTER_MS - 1)
        }
        assertEquals(SessionState.RINGING_LOCKED, machine.state())
    }

    @Test
    fun forceCloseBlockedWithoutConfirmation() {
        val machine = ringing()
        assertFailsWith<ForceCloseNotAllowedException> {
            machine.requestForceClose(confirmed = false, elapsedMs = VerificationPolicy.FORCE_CLOSE_AFTER_MS)
        }
    }

    @Test
    fun forceCloseAllowedAtFiveMinutesWithConfirmation() {
        val machine = ringing()
        machine.requestForceClose(confirmed = true, elapsedMs = VerificationPolicy.FORCE_CLOSE_AFTER_MS)
        assertEquals(SessionState.FORCE_CLOSED, machine.state())
        assertTrue(machine.isTerminal())
    }

    @Test
    fun verifyRequiresThresholdVersionAndQuality() {
        val machine = ringing()
        assertTrue(machine.canVerify(true, true, 80.0, 80, 3, 3))
        assertFalse(machine.canVerify(true, true, 79.9, 80, 3, 3))
        assertFalse(machine.canVerify(false, true, 99.0, 80, 3, 3))
        assertFalse(machine.canVerify(true, false, 99.0, 80, 3, 3))
        assertFalse(machine.canVerify(true, true, 99.0, 80, 2, 3))
    }

    @Test
    fun verifyUsesConfiguredThreshold() {
        val machine = ringing()
        assertTrue(machine.canVerify(true, true, 70.0, 70, 3, 3))
        assertFalse(machine.canVerify(true, true, 70.0, 71, 3, 3))
    }

    @Test
    fun verifiedSessionIsTerminal() {
        val machine = ringing()
        machine.markVerified()
        assertEquals(SessionState.VERIFIED, machine.state())
        assertTrue(machine.isTerminal())
    }

    @Test
    fun cannotVerifyAfterForceClose() {
        val machine = ringing()
        machine.requestForceClose(true, VerificationPolicy.FORCE_CLOSE_AFTER_MS)
        assertFailsWith<InvalidTransitionException> { machine.markVerified() }
    }

    @Test
    fun cannotUnlockForceCloseWithoutRinging() {
        val machine = RingingSessionMachine()
        assertFailsWith<InvalidTransitionException> { machine.unlockForceClose() }
    }

    @Test
    fun sessionCanBeCancelledBeforeRinging() {
        val machine = RingingSessionMachine()
        machine.markCancelled()
        assertEquals(SessionState.CANCELLED, machine.state())
    }
}