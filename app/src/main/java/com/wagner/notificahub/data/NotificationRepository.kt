package com.wagner.notificahub.data

import com.wagner.notificahub.sync.SdValueSyncClient
import com.wagner.notificahub.sync.SupabaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Só a parte de notificações do FinanceRepository original,
 * mais o envio ao SD.Value via Supabase (sd_value_pending_inbox).
 */
class NotificationRepository(
    private val dao: CapturedNotificationDao,
    private val syncConfig: SupabaseConfig
) {
    val all: Flow<List<CapturedNotification>> = dao.getAll()
    val pending: Flow<List<CapturedNotification>> = dao.getPending()
    val processed: Flow<List<CapturedNotification>> = dao.getProcessed()

    /**
     * Grava a captura e, se [sendToSdValue] e o envio automático estiver
     * ligado/configurado, manda a sugestão pendente para o SD.Value.
     * Simulações usam sendToSdValue=false para não poluir o Para Confirmar.
     */
    suspend fun insert(
        notification: CapturedNotification,
        sendToSdValue: Boolean = true
    ): Long {
        val id = dao.insert(notification)
        if (sendToSdValue && syncConfig.autoSend && syncConfig.isConfigured) {
            sendOne(notification.copy(id = id))
        }
        return id
    }

    /** Envia uma captura ao SD.Value e grava o resultado nela. */
    suspend fun sendOne(item: CapturedNotification): SdValueSyncClient.Result {
        val result = withContext(Dispatchers.IO) {
            SdValueSyncClient.postSuggestion(syncConfig, item)
        }
        if (result.ok) dao.markSent(item.id)
        else dao.markSyncError(item.id, result.message)
        return result
    }

    /** Tenta enviar tudo que ainda não foi. Retorna (enviadas, falhas). */
    suspend fun sendUnsent(): Pair<Int, Int> {
        if (!syncConfig.isConfigured) return 0 to 0
        var sent = 0
        var failed = 0
        for (item in dao.getUnsent()) {
            if (sendOne(item).ok) sent++ else failed++
        }
        return sent to failed
    }

    suspend fun markAsProcessed(id: Long) = dao.markAsProcessed(id)
    suspend fun markAsPending(id: Long) = dao.markAsPending(id)
    suspend fun delete(id: Long) = dao.deleteById(id)
    suspend fun clearAll() = dao.clearAll()
}
