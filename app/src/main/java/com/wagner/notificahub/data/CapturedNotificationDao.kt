package com.wagner.notificahub.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Extraído de Financas_app (data/db/CapturedNotificationDao.kt). */
@Dao
interface CapturedNotificationDao {
    @Query("SELECT * FROM captured_notifications ORDER BY timestamp DESC")
    fun getAll(): Flow<List<CapturedNotification>>

    @Query("SELECT * FROM captured_notifications WHERE isProcessed = 0 ORDER BY timestamp DESC")
    fun getPending(): Flow<List<CapturedNotification>>

    @Query("SELECT * FROM captured_notifications WHERE isProcessed = 1 ORDER BY timestamp DESC")
    fun getProcessed(): Flow<List<CapturedNotification>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: CapturedNotification): Long

    @Update
    suspend fun update(notification: CapturedNotification)

    @Delete
    suspend fun delete(notification: CapturedNotification)

    @Query("DELETE FROM captured_notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE captured_notifications SET isProcessed = 1 WHERE id = :id")
    suspend fun markAsProcessed(id: Long)

    @Query("UPDATE captured_notifications SET isProcessed = 0 WHERE id = :id")
    suspend fun markAsPending(id: Long)

    @Query("SELECT * FROM captured_notifications WHERE sentToSdValue = 0 ORDER BY timestamp ASC")
    suspend fun getUnsent(): List<CapturedNotification>

    @Query("UPDATE captured_notifications SET sentToSdValue = 1, syncError = NULL WHERE id = :id")
    suspend fun markSent(id: Long)

    @Query("UPDATE captured_notifications SET syncError = :error WHERE id = :id")
    suspend fun markSyncError(id: Long, error: String)

    @Query("DELETE FROM captured_notifications")
    suspend fun clearAll()
}
