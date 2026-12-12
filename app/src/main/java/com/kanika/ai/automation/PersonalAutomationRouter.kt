package com.kanika.ai.automation

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

sealed class DeviceCommand {
    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "KANIKA Alarm") : DeviceCommand()
    data class SetTimer(val seconds: Int, val label: String = "KANIKA Timer") : DeviceCommand()
    data class OpenDeviceSettings(val settingsAction: String, val label: String) : DeviceCommand()
}

object PersonalAutomationRouter {

    fun execute(context: Context, command: DeviceCommand): String {
        return when (command) {
            is DeviceCommand.SetAlarm -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, command.hour.coerceIn(0, 23))
                    putExtra(AlarmClock.EXTRA_MINUTES, command.minute.coerceIn(0, 59))
                    putExtra(AlarmClock.EXTRA_MESSAGE, command.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchSafely(context, intent, "Alarm screen opened for %02d:%02d".format(command.hour, command.minute))
            }
            is DeviceCommand.SetTimer -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, command.seconds.coerceAtLeast(1))
                    putExtra(AlarmClock.EXTRA_MESSAGE, command.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchSafely(context, intent, "Timer opened for ${command.seconds} seconds")
            }
            is DeviceCommand.OpenDeviceSettings -> {
                val intent = Intent(command.settingsAction).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                launchSafely(context, intent, "Opened ${command.label}")
            }
        }
    }

    private fun launchSafely(context: Context, intent: Intent, successMessage: String): String {
        return runCatching {
            context.startActivity(intent)
            successMessage
        }.getOrElse { err ->
            "Unable to open system action: ${err.message ?: "No compatible app found"}"
        }
    }
}
