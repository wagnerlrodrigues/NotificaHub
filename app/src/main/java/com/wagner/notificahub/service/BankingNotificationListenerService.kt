package com.wagner.notificahub.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wagner.notificahub.NotificaHubApplication
import com.wagner.notificahub.MainActivity
import com.wagner.notificahub.R
import com.wagner.notificahub.data.CapturedNotification
import com.wagner.notificahub.notification.BankNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale

class BankingNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Hint to Android to keep and recreate this service if terminated
        return START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isServiceConnected = true
        Log.i(TAG, "NotificationListener connected and active on Android OS.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isServiceConnected = false
        Log.w(TAG, "NotificationListener disconnected by Android OS! Requesting immediate rebind...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, BankingNotificationListenerService::class.java))
                Log.i(TAG, "requestRebind triggered from onListenerDisconnected.")
            } catch (e: Throwable) {
                Log.e(TAG, "Error triggering requestRebind in onListenerDisconnected", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceConnected = false
        try {
            serviceScope.cancel()
        } catch (e: Throwable) {
            Log.e(TAG, "Error cancelling serviceScope", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        try {
            val pkg = sbn.packageName ?: return
            // Ignore own notifications to prevent infinite feedback loops
            if (pkg == packageName || pkg.contains("com.aistudio.financas")) {
                return
            }

            val notification = sbn.notification ?: return
            val extras = notification.extras ?: return

            // Safely extract text fields using CharSequence to avoid ClassCastException on SpannableString (e.g. styled text in Nubank/Itaú/C6)
            val title = safeCharSequence(extras, Notification.EXTRA_TITLE, "android.title")
            val text = safeCharSequence(extras, Notification.EXTRA_TEXT, "android.text")
            val bigText = safeCharSequence(extras, Notification.EXTRA_BIG_TEXT, "android.bigText")
            val subText = safeCharSequence(extras, Notification.EXTRA_SUB_TEXT, "android.subText")
            val infoText = safeCharSequence(extras, Notification.EXTRA_INFO_TEXT, "android.infoText")
            val summaryText = safeCharSequence(extras, Notification.EXTRA_SUMMARY_TEXT, "android.summaryText")

            val textLines = try {
                extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.filterNotNull()
                    ?.joinToString(" ") { it.toString() } ?: ""
            } catch (e: Throwable) {
                ""
            }

            val ticker = notification.tickerText?.toString() ?: ""

            val fullBody = listOf(text, bigText, textLines, subText, infoText, summaryText, ticker)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" ")

            if (title.isBlank() && fullBody.isBlank()) {
                return
            }

            val isFinApp = BankNotificationParser.isFinancialApp(pkg, title, fullBody)
            if (!isFinApp) {
                return
            }

            val parsed = BankNotificationParser.parse(pkg, title, fullBody)
            val bankName = parsed?.bankName ?: BankNotificationParser.guessBankNameFromPackage(pkg)

            // If parsed amount is 0 and no financial context is found, skip non-transaction promo notifications
            if (parsed == null && !looksLikeTransaction(title, fullBody)) {
                Log.d(TAG, "Ignoring non-transaction bank notification: $title - $fullBody")
                return
            }

            // Debounce duplicate notifications from same bank posted in rapid succession
            val amountForHash = parsed?.amount ?: 0.0
            val debounceKey = "$pkg|$amountForHash|${title.take(25)}|${fullBody.take(35)}"
            val now = System.currentTimeMillis()
            synchronized(recentlyCapturedHashes) {
                val iterator = recentlyCapturedHashes.entries.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    if (now - entry.value > DEBOUNCE_WINDOW_MS) {
                        iterator.remove()
                    }
                }
                if (recentlyCapturedHashes.containsKey(debounceKey)) {
                    Log.d(TAG, "Duplicate notification update ignored: $debounceKey")
                    return
                }
                recentlyCapturedHashes[debounceKey] = now
            }

            Log.d(TAG, "Captured financial notification: bank=$bankName, amount=$amountForHash from $pkg")

            serviceScope.launch {
                try {
                    val app = applicationContext as? NotificaHubApplication ?: return@launch
                    val captured = if (parsed != null) {
                        CapturedNotification(
                            packageName = pkg,
                            bankName = parsed.bankName,
                            rawTitle = title,
                            rawText = fullBody,
                            parsedAmount = parsed.amount,
                            parsedMerchant = parsed.merchant,
                            parsedCategory = parsed.category,
                            parsedPaymentMethod = parsed.paymentMethod,
                            cardLastDigits = parsed.cardLastDigits,
                            timestamp = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
                            isProcessed = false,
                            isExpense = parsed.isExpense,
                            aiParsed = false,
                            aiSummary = null,
                            transactionType = parsed.transactionType,
                            accountType = parsed.accountType,
                            confidence = parsed.confidence,
                            installments = parsed.installments
                        )
                    } else {
                        CapturedNotification(
                            packageName = pkg,
                            bankName = bankName,
                            rawTitle = title,
                            rawText = fullBody,
                            parsedAmount = 0.0,
                            parsedMerchant = bankName,
                            parsedCategory = "Outros Gastos",
                            parsedPaymentMethod = "Débito/Dinheiro",
                            cardLastDigits = null,
                            timestamp = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
                            isProcessed = false,
                            isExpense = true,
                            aiParsed = false,
                            aiSummary = "Notificação bancária capturada para análise"
                        )
                    }

                    app.repository.insert(captured)

                    // Show instant review heads-up notification
                    if (parsed != null && parsed.amount > 0) {
                        showDetectedPurchaseAlert(applicationContext, parsed.bankName, parsed.merchant, parsed.amount)
                    } else if (parsed != null && parsed.merchant.isNotBlank() && !parsed.merchant.startsWith("Transação em")) {
                        showDetectedPurchaseAlert(applicationContext, parsed.bankName, parsed.merchant, 0.0)
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Error saving captured notification", e)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unhandled error in onNotificationPosted", t)
        }
    }

    private fun safeCharSequence(bundle: Bundle, primaryKey: String, fallbackKey: String): String {
        return try {
            bundle.getCharSequence(primaryKey)?.toString()
                ?: bundle.getCharSequence(fallbackKey)?.toString()
                ?: ""
        } catch (e: Throwable) {
            ""
        }
    }

    private fun looksLikeTransaction(title: String, body: String): Boolean {
        val combined = "$title $body".lowercase(Locale("pt", "BR"))
        val keywords = listOf(
            "r$", "compra", "aprovad", "pix", "transfer", "pagament",
            "débito", "debito", "crédito", "credito", "fatura", "gasto", "cartão", "cartao"
        )
        return keywords.any { combined.contains(it) }
    }

    companion object {
        private const val TAG = "BankNotification"
        private const val DETECTED_CHANNEL_ID = "channel_bank_detected_purchases"
        private const val DEBOUNCE_WINDOW_MS = 15_000L // 15 seconds

        @Volatile
        var isServiceConnected: Boolean = false
            private set

        private val recentlyCapturedHashes = Collections.synchronizedMap(
            object : LinkedHashMap<String, Long>(50, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
                    return size > 100
                }
            }
        )

        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledListeners = NotificationManagerCompat.getEnabledListenerPackages(context)
            return enabledListeners.contains(context.packageName)
        }

        fun openNotificationAccessSettings(context: Context) {
            try {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }

        /**
         * Reconnects and resets the listener service binding.
         * Combines Android requestRebind with a component toggle to clear frozen system binder states.
         */
        fun ensureListenerConnected(context: Context) {
            if (!isNotificationAccessGranted(context)) {
                Log.d(TAG, "Notification access not granted, skipping rebind.")
                return
            }

            val componentName = ComponentName(context, BankingNotificationListenerService::class.java)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    requestRebind(componentName)
                    Log.d(TAG, "Called requestRebind on BankingNotificationListenerService.")
                } catch (e: Throwable) {
                    Log.d(TAG, "requestRebind notice: ${e.message}")
                }
            }

            // Nudge Android NotificationManagerService by toggling component state if listener connection stalled
            try {
                val pm = context.packageManager
                pm.setComponentEnabledSetting(
                    componentName,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
                pm.setComponentEnabledSetting(
                    componentName,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                Log.i(TAG, "Notification listener component toggled successfully to ensure system binding.")
            } catch (e: Throwable) {
                Log.e(TAG, "Failed toggling component setting for notification listener", e)
            }
        }

        fun showDetectedPurchaseAlert(context: Context, bank: String, merchant: String, amount: Double) {
            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        DETECTED_CHANNEL_ID,
                        "Compras Bancárias Detectadas",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Alertas instantâneos quando o leitor intercepta uma notificação de compra"
                        enableVibration(true)
                    }
                    notificationManager.createNotificationChannel(channel)
                }

                val currencyFormatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
                val formattedAmount = if (amount > 0) currencyFormatter.format(amount) else "Transação"

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("OPEN_BANK_INBOX", true)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    (System.currentTimeMillis() % 10000).toInt(),
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, DETECTED_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_notification)
                    .setContentTitle("💳 Compra detectada no $bank")
                    .setContentText(if (amount > 0) "$formattedAmount em $merchant. Toque para revisar no app." else "$merchant. Toque para revisar no app.")
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .bigText("Detectamos uma notificação via $bank ($merchant). A transação foi capturada automaticamente e está disponível no NotificaHub para revisão.")
                    )
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()

                notificationManager.notify((System.currentTimeMillis() % 50000).toInt() + 100, notification)
            } catch (e: Throwable) {
                Log.e(TAG, "Error showing detected purchase alert", e)
            }
        }

        fun simulateBankNotification(
            context: Context,
            bankName: String,
            merchant: String,
            amount: Double,
            paymentMethod: String,
            cardDigits: String? = "1234",
            category: String = "Alimentação",
            isExpense: Boolean = true,
            rawTitle: String = "",
            rawText: String = ""
        ) {
            val app = context.applicationContext as? NotificaHubApplication ?: return
            val scope = CoroutineScope(Dispatchers.IO)
            scope.launch {
                try {
                    val effectiveTitle = rawTitle.ifBlank { if (isExpense) "Compra Aprovada" else "PIX Recebido" }
                    val effectiveText = rawText.ifBlank {
                        if (isExpense) {
                            "Compra de R$ ${String.format(Locale("pt", "BR"), "%.2f", amount)} aprovada no estabelecimento $merchant no cartão com final $cardDigits."
                        } else {
                            "Você recebeu uma transferência PIX de R$ ${String.format(Locale("pt", "BR"), "%.2f", amount)} de $merchant."
                        }
                    }
                    val captured = CapturedNotification(
                        packageName = "simulated.$bankName",
                        bankName = bankName,
                        rawTitle = effectiveTitle,
                        rawText = effectiveText,
                        parsedAmount = amount,
                        parsedMerchant = merchant,
                        parsedCategory = category,
                        parsedPaymentMethod = paymentMethod,
                        cardLastDigits = cardDigits,
                        timestamp = System.currentTimeMillis(),
                        isProcessed = false,
                        isExpense = isExpense,
                        aiParsed = false,
                        aiSummary = null
                    )
                    app.repository.insert(captured, sendToSdValue = false)
                    showDetectedPurchaseAlert(context, bankName, merchant, amount)
                } catch (e: Throwable) {
                    Log.e(TAG, "Error simulating bank notification", e)
                }
            }
        }
    }
}
