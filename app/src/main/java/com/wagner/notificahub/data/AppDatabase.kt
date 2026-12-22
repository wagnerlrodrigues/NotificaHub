package com.wagner.notificahub.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Banco mínimo: só a tabela de notificações capturadas.
 * No Financas_app o AppDatabase tinha 8 entidades; aqui fica só a do sistema de notificação.
 * v2: colunas de envio ao SD.Value (sentToSdValue/syncError).
 */
@Database(entities = [CapturedNotification::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun capturedNotificationDao(): CapturedNotificationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE captured_notifications " +
                        "ADD COLUMN sentToSdValue INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL("ALTER TABLE captured_notifications ADD COLUMN syncError TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE captured_notifications ADD COLUMN transactionType TEXT NOT NULL DEFAULT 'Transação'")
                db.execSQL("ALTER TABLE captured_notifications ADD COLUMN accountType TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE captured_notifications ADD COLUMN confidence REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE captured_notifications ADD COLUMN installments TEXT")
            }
        }

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "notificahub_database"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }
    }
}
