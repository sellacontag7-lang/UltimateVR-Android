package com.ultimatevr.android.core.system

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VrNotificationItem(val title: String, val text: String, val packageName: String)

class VrNotificationListener : NotificationListenerService() {
    companion object {
        private val _latestNotification = MutableStateFlow<VrNotificationItem?>(null)
        val latestNotification = _latestNotification.asStateFlow()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras ?: return
        val title = extras.getString("android.title") ?: return
        val text = extras.getCharSequence("android.text")?.toString() ?: ""
        _latestNotification.value = VrNotificationItem(title, text, sbn.packageName)
    }
}
