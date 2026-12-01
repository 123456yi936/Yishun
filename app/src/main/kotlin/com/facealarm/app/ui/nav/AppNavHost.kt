package com.facealarm.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.about.AboutScreen
import com.facealarm.app.ui.capture.TemplateCaptureScreen
import com.facealarm.app.ui.editor.AlarmEditorScreen
import com.facealarm.app.ui.list.AlarmListScreen
import com.facealarm.app.ui.onboarding.OnboardingFlow
import com.facealarm.app.ui.records.RecordHistoryScreen
import com.facealarm.app.ui.settings.SettingsScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val ALARMS = "alarms"
    const val EDITOR = "editor?alarmId={alarmId}"
    const val CAPTURE = "capture"
    const val RECORDS = "records"
    const val ABOUT = "about"
    const val SETTINGS = "settings"

    fun editor(alarmId: Long? = null): String =
        if (alarmId == null) "editor?alarmId=-1" else "editor?alarmId=$alarmId"
}

@Composable
fun AppNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val onboardingDone = container.prefs.getBoolean("onboarding_done", false)

    NavHost(
        navController = navController,
        startDestination = if (onboardingDone) Routes.ALARMS else Routes.ONBOARDING,
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingFlow(
                container = container,
                onFinished = {
                    container.prefs.edit().putBoolean("onboarding_done", true).apply()
                    navController.navigate(Routes.ALARMS) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.ALARMS) {
            AlarmListScreen(
                container = container,
                onCreate = { navController.navigate(Routes.editor()) },
                onEdit = { id -> navController.navigate(Routes.editor(id)) },
                onCapture = { navController.navigate(Routes.CAPTURE) },
                onRecords = { navController.navigate(Routes.RECORDS) },
                onAbout = { navController.navigate(Routes.ABOUT) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.EDITOR) { entry ->
            val raw = entry.arguments?.getString("alarmId")?.toLongOrNull() ?: -1L
            AlarmEditorScreen(
                container = container,
                alarmId = raw.takeIf { it > 0L },
                onDone = { navController.popBackStack() },
                onNeedTemplate = { navController.navigate(Routes.CAPTURE) },
            )
        }

        composable(Routes.CAPTURE) {
            TemplateCaptureScreen(
                container = container,
                onDone = { navController.popBackStack() },
            )
        }

        composable(Routes.RECORDS) {
            RecordHistoryScreen(container = container, onBack = { navController.popBackStack() })
        }

        composable(Routes.ABOUT) {
            AboutScreen(container = container, onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(container = container, onBack = { navController.popBackStack() })
        }
    }
}