package com.wagner.notificahub.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Banco mínimo: só a tabela de notificações capturadas.
 * No Financas_app o AppDatabase tinha 8 entidades; aqui fica só a do sistema de notificação.
 */
@Database(entities = [CapturedNotification::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun capturedNotificationDao(): CapturedNotificationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notificahub_database"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
