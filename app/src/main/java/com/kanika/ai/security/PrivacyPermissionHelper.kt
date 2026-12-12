package com.kanika.ai.security

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatusItem(
    val name: String,
    val granted: Boolean,
    val description: String
)

object PrivacyPermissionHelper {

    fun getPermissionChecklist(context: Context, biometricLockEnabled: Boolean): List<PermissionStatusItem> {
        val micGranted = isGranted(context, Manifest.permission.RECORD_AUDIO)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val filesGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val cameraGranted = isGranted(context, Manifest.permission.CAMERA)
        val contactsGranted = isGranted(context, Manifest.permission.READ_CONTACTS)

        return listOf(
            PermissionStatusItem("Microphone", micGranted, "Voice commands & Wake Word"),
            PermissionStatusItem("Notifications", notifGranted, "Smart Price & RSI Alerts"),
            PermissionStatusItem("Files / Images", filesGranted, "Phone Intelligence & Chart Vision"),
            PermissionStatusItem("Camera", cameraGranted, "Optional document/chart capture"),
            PermissionStatusItem("Contacts", contactsGranted, "Optional future Call/WhatsApp actions"),
            PermissionStatusItem("Biometric App Lock", biometricLockEnabled, "Fingerprint / Face unlock guard")
        )
    }

    fun openAppPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
