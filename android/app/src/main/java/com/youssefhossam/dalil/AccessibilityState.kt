package com.youssefhossam.dalil

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo

/**
 * Whether Dalil's accessibility service is switched on.
 *
 * Being connected is the fast answer, but it is not the whole answer: the system can take a moment to
 * bind a service the user just enabled, and a process that was already running may not see it at all.
 * The enabled-services setting is the source of truth, so the setup screen stops asking for a service
 * that is already on.
 */
object AccessibilityState {

    /** The service this app wants enabled, for example com.youssefhossam.dalil/.AgentService. */
    fun component(context: Context): ComponentName = ComponentName(context, AgentService::class.java)

    fun isEnabled(context: Context): Boolean {
        if (AgentService.instance != null) return true
        val want = component(context)
        if (matches(readEnabled(context), want.flattenToString())) return true
        if (matches(readEnabled(context), want.flattenToShortString())) return true
        return listedByManager(context, want)
    }

    private fun readEnabled(context: Context): String? =
        runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull()

    private fun listedByManager(context: Context, want: ComponentName): Boolean = runCatching {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { info ->
            val service = info.resolveInfo?.serviceInfo ?: return@any false
            service.packageName == want.packageName && service.name == want.className
        }
    }.getOrDefault(false)

    /**
     * True when [enabledList] (the raw setting, colon separated) holds [flat], which may be written as
     * "pkg/pkg.Service", "pkg/.Service" or "pkg/pkg.Service" with different letter case.
     */
    fun matches(enabledList: String?, flat: String): Boolean {
        if (enabledList.isNullOrBlank() || flat.isBlank()) return false
        val want = normalise(flat) ?: return false
        return enabledList.split(':').any { entry -> normalise(entry.trim()) == want }
    }

    /** "com.pkg/.Service" becomes "com.pkg/com.pkg.Service", and case is folded. */
    private fun normalise(flat: String): String? {
        val slash = flat.indexOf('/')
        if (slash <= 0 || slash == flat.length - 1) return null
        val pkg = flat.substring(0, slash)
        var cls = flat.substring(slash + 1)
        if (cls.startsWith(".")) cls = pkg + cls
        return (pkg + "/" + cls).lowercase()
    }
}
