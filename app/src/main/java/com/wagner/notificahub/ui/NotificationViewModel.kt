package com.wagner.notificahub.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wagner.notificahub.NotificaHubApplication
import com.wagner.notificahub.data.CapturedNotification
import com.wagner.notificahub.service.BankingNotificationListenerService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NotificationViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as NotificaHubApplication).repository

    val pending: StateFlow<List<CapturedNotification>> = repository.pending
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val processed: StateFlow<List<CapturedNotification>> = repository.processed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun markAsProcessed(id: Long) = viewModelScope.launch { repository.markAsProcessed(id) }
    fun markAsPending(id: Long) = viewModelScope.launch { repository.markAsPending(id) }
    fun delete(id: Long) = viewModelScope.launch { repository.delete(id) }
    fun clearAll() = viewModelScope.launch { repository.clearAll() }

    /** Gera uma captura de teste, igual ao "simular" do Financas_app. */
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
}
