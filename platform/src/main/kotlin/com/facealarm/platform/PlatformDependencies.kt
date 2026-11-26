package com.facealarm.platform

import com.facealarm.domain.repository.AlarmRepository
import com.facealarm.domain.repository.AlarmScheduler
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.EventJournal
import com.facealarm.domain.repository.FaceTemplateRepository
import com.facealarm.domain.repository.RingingSessionRepository
import com.facealarm.domain.repository.VerificationRecordRepository
import com.facealarm.domain.usecase.SessionFinalizer
import java.time.ZoneId

/**
 * 手工依赖装配：平台层组件（服务/广播）通过它拿到仓储与算法，避免对 app 模块产生反向依赖。
 */
data class PlatformDependencies(
    val alarms: AlarmRepository,
    val templates: FaceTemplateRepository,
    val sessions: RingingSessionRepository,
    val records: VerificationRecordRepository,
    val journal: EventJournal,
    val scheduler: AlarmScheduler,
    val clock: Clock,
    val finalizer: SessionFinalizer,
    val zoneProvider: () -> ZoneId,
    val verifyActivityClass: Class<*>,
)

object PlatformGraph {
    @Volatile
    private var dependencies: PlatformDependencies? = null

    fun install(deps: PlatformDependencies) {
        dependencies = deps
    }

    fun require(): PlatformDependencies = dependencies
        ?: error("PlatformDependencies 尚未安装，请检查 Application 初始化顺序")
}