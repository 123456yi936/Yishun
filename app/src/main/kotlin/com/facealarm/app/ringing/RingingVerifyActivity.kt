package com.facealarm.app.ringing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.facealarm.app.FaceAlarmApp
import com.facealarm.app.ui.ringing.RingingVerifyScreen
import com.facealarm.app.ui.theme.FaceAlarmTheme
import com.facealarm.domain.model.AlarmId

class RingingVerifyActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        setContent {
            FaceAlarmTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val container = (application as FaceAlarmApp).container
                    val alarmId = AlarmId(intent.getLongExtra("alarm_id", -1L))
                    RingingVerifyScreen(
                        container = container,
                        alarmId = alarmId,
                        onFinished = { finish() },
                    )
                }
            }
        }
    }
}