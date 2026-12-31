package com.studyflow.rewards

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent

/**
 * Detects selected apps that remain visible in interactive windows, including
 * PiP/floating windows. It reads package names only; it does not inspect text.
 */
class SelectedAppsAccessibilityService : AccessibilityService() {

    private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshVisibleSelectedApp()
            if (Prefs.monitoring(this@SelectedAppsAccessibilityService)) {
                refreshHandler.postDelayed(this, 650L)
            } else {
                refreshHandler.postDelayed(this, 1800L)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        refreshHandler.removeCallbacks(refreshRunnable)
        refreshHandler.post(refreshRunnable)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        refreshVisibleSelectedApp()
    }

    private fun refreshVisibleSelectedApp() {
        if (!Prefs.monitoring(this)) {
            Prefs.setVisibleSelectedPackage(this, null)
            return
        }

        val selected = Prefs.selectedPackages(this) + MorningRewardStore.trackedPackages(this)
        if (selected.isEmpty()) {
            Prefs.setVisibleSelectedPackage(this, null)
            return
        }

        val visiblePackage = runCatching {
            windows.asSequence()
                .mapNotNull { window ->
                    runCatching { window.root?.packageName?.toString() }.getOrNull()
                }
                .firstOrNull { name ->
                    !name.isNullOrBlank() && name != packageName && selected.contains(name)
                }
        }.getOrNull()

        Prefs.setVisibleSelectedPackage(this, visiblePackage)
    }

    override fun onInterrupt() {
        Prefs.setVisibleSelectedPackage(this, null)
    }

    override fun onDestroy() {
        refreshHandler.removeCallbacks(refreshRunnable)
        Prefs.setVisibleSelectedPackage(this, null)
        super.onDestroy()
    }
}
