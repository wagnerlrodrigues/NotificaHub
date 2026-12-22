package com.wagner.notificahub

import android.app.Application
import com.wagner.notificahub.data.AppDatabase
import com.wagner.notificahub.data.NotificationRepository
import com.wagner.notificahub.service.BankingNotificationListenerService
import com.wagner.notificahub.sync.SupabaseConfig

class NotificaHubApplication : Application() {
    val database by lazy { AppDatabase.get(this) }
    val syncConfig by lazy { SupabaseConfig(this) }
    val repository by lazy {
        NotificationRepository(database.capturedNotificationDao(), syncConfig)
    }

    override fun onCreate() {
        super.onCreate()
        // Se o acesso já foi concedido, garante o listener conectado.
        BankingNotificationListenerService.ensureListenerConnected(this)
    }
}
