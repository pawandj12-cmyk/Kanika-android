package com.kanika.ai.automation

import android.content.Context
import android.content.Intent
import android.net.Uri

data class InstalledAppMatch(
    val appName: String,
    val packageName: String
)

object AppControlEngine {

    private val hindiAliases = mapOf(
        "यूट्यूब" to "youtube",
        "व्हाट्सएप" to "whatsapp",
        "वॉट्सऐप" to "whatsapp",
        "क्रोम" to "chrome",
        "गूगल" to "google",
        "कैमरा" to "camera",
        "गैलरी" to "gallery",
        "काइट" to "kite",
        "अपस्टॉक्स" to "upstox",
        "ग्रो" to "groww",
        "टेलीग्राम" to "telegram",
        "इंस्टाग्राम" to "instagram",
        "मैप्स" to "maps",
        "कैलकुलेटर" to "calculator"
    )

    fun normalizeQuery(raw: String): String {
        var q = raw.trim().lowercase()
        for ((hi, en) in hindiAliases) {
            if (q.contains(hi)) {
                q = q.replace(hi, en)
            }
        }
        return q
    }

    fun getInstalledLauncherApps(context: Context): List<InstalledAppMatch> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString().orEmpty()
            if (label.isBlank()) null else InstalledAppMatch(label, pkg)
        }.distinctBy { it.packageName }.sortedBy { it.appName.lowercase() }
    }

    fun findInstalledApp(context: Context, rawQuery: String): InstalledAppMatch? {
        val q = normalizeQuery(rawQuery)
        if (q.isBlank()) return null
        val apps = getInstalledLauncherApps(context)
        return apps.firstOrNull { it.appName.lowercase() == q }
            ?: apps.firstOrNull { it.appName.lowercase().contains(q) }
            ?: apps.firstOrNull { q.contains(it.appName.lowercase()) }
    }

    fun launchApp(context: Context, appQuery: String): String {
        val match = findInstalledApp(context, appQuery)
            ?: return "Installed app '$appQuery' not found on device."
        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?: return "Cannot launch ${match.appName}."
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            "Launched ${match.appName}"
        }.getOrElse { err ->
            "Failed to launch ${match.appName}: ${err.message}"
        }
    }

    fun openPlayStoreSearch(context: Context, query: String): String {
        val clean = normalizeQuery(query)
        val uri = Uri.parse("market://search?q=${Uri.encode(clean)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Opened Google Play Store for '$clean'"
        }.getOrElse {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/search?q=${Uri.encode(clean)}&c=apps")
            ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            runCatching {
                context.startActivity(webIntent)
                "Opened Play Store web search for '$clean'"
            }.getOrElse { "Unable to open Play Store." }
        }
    }

    fun requestUninstallApp(context: Context, appQuery: String): String {
        val match = findInstalledApp(context, appQuery)
            ?: return "App '$appQuery' not found to uninstall."
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${match.packageName}")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return runCatching {
            context.startActivity(intent)
            "Opened Android uninstall confirmation for ${match.appName}"
        }.getOrElse { "Unable to open uninstall dialog: ${it.message}" }
    }
}
