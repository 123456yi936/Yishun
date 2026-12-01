package com.facealarm.domain

import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.EventJournal
import com.facealarm.domain.repository.ThresholdConfigRepository
import com.facealarm.domain.usecase.ThresholdUseCases
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private class FakeThresholdRepository(var value: Int = 80) : ThresholdConfigRepository {
    val updates = mutableListOf<Int>()
    override fun observe(): Flow<Int> = flowOf(value)
    override suspend fun current(): Int = value
    override suspend fun update(value2: Int): DomainResult<Int> {
        updates += value2
        value = value2
        return DomainResult.Ok(value2)
    }
}

private class FakeJournal : EventJournal {
    val events = mutableListOf<AlarmEvent>()
    override suspend fun append(event: AlarmEvent) {
        events += event
    }
}

private class FakeClock : Clock {
    override fun nowEpochMs(): Long = 1_000L
    override fun elapsedRealtimeMs(): Long = 0L
}

class ThresholdUseCasesTest {

    @Test
    fun unconfirmedChangeRejected() = runBlocking {
        val repo = FakeThresholdRepository()
        val useCases = ThresholdUseCases(repo, FakeJournal(), FakeClock())
        val result = useCases.change(70, confirmed = false)
        assertIs<DomainResult.Err>(result)
        assertEquals(DomainError.ThresholdChangeUnconfirmed, (result as DomainResult.Err).error)
        assertTrue(repo.updates.isEmpty())
    }

    @Test
    fun outOfRangeRejected() = runBlocking {
        val repo = FakeThresholdRepository()
        val useCases = ThresholdUseCases(repo, FakeJournal(), FakeClock())
        assertIs<DomainResult.Err>(useCases.change(59, confirmed = true))
        assertIs<DomainResult.Err>(useCases.change(96, confirmed = true))
        assertTrue(repo.updates.isEmpty())
    }

    @Test
    fun validChangePersistsAndJournals() = runBlocking {
        val repo = FakeThresholdRepository(80)
        val journal = FakeJournal()
        val useCases = ThresholdUseCases(repo, journal, FakeClock())
        val result = useCases.change(70, confirmed = true)
        assertIs<DomainResult.Ok<*>>(result)
        assertEquals(70, repo.value)
        assertEquals(listOf(70), repo.updates)
        assertEquals(1, journal.events.size)
        assertEquals(AlarmEventType.THRESHOLD_CHANGED, journal.events[0].type)
        assertEquals("80->70", journal.events[0].detail)
    }

    @Test
    fun readCurrentReturnsConfiguredValue() = runBlocking {
        val repo = FakeThresholdRepository(88)
        val useCases = ThresholdUseCases(repo, FakeJournal(), FakeClock())
        assertEquals(88, useCases.readCurrent())
    }
}