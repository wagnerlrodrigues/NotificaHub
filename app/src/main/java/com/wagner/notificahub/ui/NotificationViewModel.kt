package com.wagner.notificahub.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wagner.notificahub.NotificaHubApplication
import com.wagner.notificahub.data.CapturedNotification
import com.wagner.notificahub.service.BankingNotificationListenerService
import com.wagner.notificahub.sync.SdValueSyncClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotificationViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NotificaHubApplication
    private val repository = app.repository
    val syncConfig = app.syncConfig

    val pending: StateFlow<List<CapturedNotification>> = repository.pending
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val processed: StateFlow<List<CapturedNotification>> = repository.processed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    init {
        // Ao abrir, tenta enviar o que ficou pendente (sem rede, app fechado etc.).
        if (syncConfig.autoSend && syncConfig.isConfigured) sendUnsent()
    }

    fun markAsProcessed(id: Long) = viewModelScope.launch { repository.markAsProcessed(id) }
    fun markAsPending(id: Long) = viewModelScope.launch { repository.markAsPending(id) }
    fun delete(id: Long) = viewModelScope.launch { repository.delete(id) }
    fun clearAll() = viewModelScope.launch { repository.clearAll() }

    /** Gera uma captura de teste local (não vai para o SD.Value). */
    fun simulate() {
        BankingNotificationListenerService.simulateBankNotification(
            context = getApplication(),
            bankName = "Nubank",
            merchant = "iFood",
            amount = 45.90,
            paymentMethod = "Cartão de Crédito",
            cardDigits = "1234",
            category = "Alimentação",
            isExpense = true
        )
    }

    fun saveSyncConfig(url: String, anonKey: String, autoSend: Boolean) {
        syncConfig.supabaseUrl = url
        syncConfig.supabaseAnonKey = anonKey
        syncConfig.autoSend = autoSend
        _syncMessage.value = if (syncConfig.isConfigured)
            "Configuração salva. Testando conexão…" else "Configuração salva (sem Supabase)."
        if (syncConfig.isConfigured) testConnection(sendPendingAfter = autoSend)
    }

    fun testConnection(sendPendingAfter: Boolean = false) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SdValueSyncClient.testConnection(syncConfig)
            }
            _syncMessage.value = result.message
            if (result.ok && sendPendingAfter) sendUnsent()
        }
    }

    fun sendUnsent() {
        viewModelScope.launch {
            val (sent, failed) = repository.sendUnsent()
            if (sent > 0 || failed > 0) {
                _syncMessage.value = when {
                    failed == 0 -> "$sent captura(s) enviada(s) ao SD.Value ✓"
                    sent == 0 -> "Falha ao enviar $failed captura(s). Veja o erro em cada item."
                    else -> "$sent enviada(s), $failed com falha."
                }
            }
        }
    }

    fun sendOne(item: CapturedNotification) {
        viewModelScope.launch {
            val result = repository.sendOne(item)
            _syncMessage.value = if (result.ok)
                "Enviada ao SD.Value (Para Confirmar) ✓" else result.message
        }
    }
}
