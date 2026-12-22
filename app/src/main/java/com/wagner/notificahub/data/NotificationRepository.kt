package com.wagner.notificahub.data

import kotlinx.coroutines.flow.Flow

/** Só a parte de notificações do FinanceRepository original. */
class NotificationRepository(private val dao: CapturedNotificationDao) {
    val all: Flow<List<CapturedNotification>> = dao.getAll()
    val pending: Flow<List<CapturedNotification>> = dao.getPending()
    val processed: Flow<List<CapturedNotification>> = dao.getProcessed()

    suspend fun insert(notification: CapturedNotification): Long = dao.insert(notification)
    suspend fun markAsProcessed(id: Long) = dao.markAsProcessed(id)
    suspend fun markAsPending(id: Long) = dao.markAsPending(id)
    suspend fun delete(id: Long) = dao.deleteById(id)
    suspend fun clearAll() = dao.clearAll()
}
