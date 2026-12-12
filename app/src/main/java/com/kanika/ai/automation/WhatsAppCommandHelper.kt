package com.kanika.ai.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.net.URLEncoder

data class PendingWhatsAppMessage(
    val contactQuery: String,
    val resolvedName: String,
    val phoneNumber: String,
    val message: String
)

object WhatsAppCommandHelper {

    fun prepareMessage(
        context: Context,
        contactQuery: String,
        message: String
    ): PendingWhatsAppMessage {
        val digitsOnly = contactQuery.filter { it.isDigit() }
        if (digitsOnly.length >= 10) {
            val normalized = if (digitsOnly.length == 10) "91$digitsOnly" else digitsOnly
            return PendingWhatsAppMessage(
                contactQuery = contactQuery,
                resolvedName = contactQuery,
                phoneNumber = normalized,
                message = message
            )
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission && contactQuery.isNotBlank()) {
            val found = findContactPhone(context, contactQuery.trim())
            if (found != null) {
                return PendingWhatsAppMessage(
                    contactQuery = contactQuery,
                    resolvedName = found.first,
                    phoneNumber = found.second,
                    message = message
                )
            }
        }

        return PendingWhatsAppMessage(
            contactQuery = contactQuery,
            resolvedName = contactQuery.ifBlank { "Select Contact in WhatsApp" },
            phoneNumber = "",
            message = message
        )
    }

    fun openWhatsAppAfterConfirmation(context: Context, pending: PendingWhatsAppMessage): String {
        val encodedText = URLEncoder.encode(pending.message, "UTF-8")
        return if (pending.phoneNumber.isNotBlank()) {
            val uri = Uri.parse("https://wa.me/${pending.phoneNumber}?text=$encodedText")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching {
                context.startActivity(intent)
                "Opened WhatsApp for ${pending.resolvedName}. Tap Send in WhatsApp to deliver."
            }.getOrElse { err ->
                "Could not open WhatsApp: ${err.message}"
            }
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, pending.message)
                setPackage("com.whatsapp")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching {
                context.startActivity(intent)
                "Opened WhatsApp share sheet with your message."
            }.getOrElse {
                "WhatsApp not installed or no contact matched '${pending.contactQuery}'."
            }
        }
    }

    private fun findContactPhone(context: Context, query: String): Pair<String, String>? {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$query%")
        return runCatching {
            context.contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0).orEmpty()
                    val rawNum = cursor.getString(1).orEmpty().filter { it.isDigit() }
                    if (rawNum.length >= 10) {
                        val normalized = if (rawNum.length == 10) "91$rawNum" else rawNum
                        name to normalized
                    } else null
                } else null
            }
        }.getOrNull()
    }
}
