package com.facealarm.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.domain.policy.VerificationThresholdPolicy
import com.facealarm.domain.repository.ThresholdConfigRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.thresholdDataStore by preferencesDataStore(name = "threshold_config")

class ThresholdConfigRepositoryImpl(
    private val context: Context,
) : ThresholdConfigRepository {

    private val key = intPreferencesKey("stop_threshold_percent")

    override fun observe(): Flow<Int> = context.thresholdDataStore.data.map { preferences ->
        val raw = preferences[key] ?: VerificationPolicy.DEFAULT_STOP_THRESHOLD_PERCENT
        raw.coerceIn(
            VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT,
            VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT,
        )
    }

    override suspend fun current(): Int = observe().first()

    override suspend fun update(value: Int): DomainResult<Int> {
        if (!VerificationThresholdPolicy.isInRange(value)) {
            return DomainResult.Err(DomainError.InvalidThreshold)
        }
        context.thresholdDataStore.edit { preferences -> preferences[key] = value }
        return DomainResult.Ok(value)
    }
}