package com.gr8meow.studyfocus

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent

class BlockService : AccessibilityService() {
    // Add the package names of your own notes or PDF apps here
    private val always = setOf(
        "com.android.systemui", "android",
        "com.android.incallui", "com.samsung.android.incallui",
        "com.google.android.deskclock", "com.sec.android.app.clockpackage",
        "us.zoom.videomeetings",
        "com.google.android.keep", "com.samsung.android.app.notes",
        "com.google.android.apps.docs", "com.adobe.reader"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val app = event.packageName?.toString() ?: return
        val store = Store(this)
        if (!store.running) { store.settle(); return }
        if (app == packageName || app in always) return
        if (store.classMode && app == "com.google.android.youtube") return

        val home = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        val dialer = getSystemService(TelecomManager::class.java).defaultDialerPackage
        if (app == home || app == keyboard || app == dialer) return

        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun onInterrupt() {}
}
