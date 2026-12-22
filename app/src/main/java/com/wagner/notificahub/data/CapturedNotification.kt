package com.wagner.notificahub.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Notificação bancária capturada pelo listener.
 * Extraído de Financas_app (data/model/CapturedNotification.kt), sem mudanças de campos.
 */
@Entity(tableName = "captured_notifications")
data class CapturedNotification(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val bankName: String,
    val rawTitle: String,
    val rawText: String,
    val parsedAmount: Double,
    val parsedMerchant: String,
    val parsedCategory: String,
    val parsedPaymentMethod: String,
    val cardLastDigits: String? = null,
    val isExpense: Boolean = true,
    val aiParsed: Boolean = false,
    val aiSummary: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isProcessed: Boolean = false,
    /** Já enviada ao SD.Value (Supabase sd_value_pending_inbox). */
    val sentToSdValue: Boolean = false,
    /** Último erro de envio, para mostrar na tela e tentar de novo. */
    val syncError: String? = null,
    /** Pix enviado, Compra no crédito, Boleto pago, Salário... */
    val transactionType: String = "Transação",
    /** Conta corrente, Poupança, Cartão de crédito, Carteira digital... */
    val accountType: String = "",
    /** 0..1: quanto da notificação foi identificado. */
    val confidence: Float = 0f,
    /** Ex.: "3x de R$ 50,00". */
    val installments: String? = null
)
