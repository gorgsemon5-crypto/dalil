package com.youssefhossam.dalil

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * «بدون إنترنت» as a state, not as an error.
 *
 * Dalil does two different jobs. The device commands (torch, calls, apps, alarms, the screen) run on the
 * phone and never needed a network. The model that understands a sentence needs one. When the network is
 * gone the honest answer is which of the two still works, said before the user speaks, not a session that
 * fails afterwards.
 */
object Offline {

    /** Whether the active provider has to reach the internet at all. The bridge runs on this phone. */
    fun providerNeedsNetwork(provider: String): Boolean = provider != "claude"

    /** True when there is no usable network right now. An unreadable answer counts as online. */
    fun now(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return true) ?: return true
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}
