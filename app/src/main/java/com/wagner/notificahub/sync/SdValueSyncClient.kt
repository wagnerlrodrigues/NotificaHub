package com.wagner.notificahub.sync

import com.wagner.notificahub.data.CapturedNotification
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Comunicação com o SD.Value: envia cada captura como sugestão PENDENTE
 * para a tabela sd_value_pending_inbox do Supabase — o mesmo canal do
 * SD.Value Capture. O SD.Value web importa para a caixa "Para Confirmar";
 * nada entra direto nas contas.
 *
 * POST {url}/rest/v1/sd_value_pending_inbox
 *   Headers: apikey, Authorization: Bearer {anonKey}
 *   Body: device_id, source_app, title, body, raw_text, amount, kind,
 *         description, occurred_at, status='pending'
 */
object SdValueSyncClient {

    data class Result(val ok: Boolean, val httpCode: Int, val message: String)

    fun buildPayload(deviceId: String, item: CapturedNotification): JSONObject {
        val description = buildString {
            append(item.parsedMerchant.ifBlank { item.bankName })
            if (item.bankName.isNotBlank() &&
                !item.parsedMerchant.contains(item.bankName, ignoreCase = true)
            ) append(" (").append(item.bankName).append(")")
        }
        val rawText = listOf(
            item.rawTitle, item.rawText,
            "Tipo: ${item.transactionType}",
            if (item.accountType.isNotBlank()) "Conta: ${item.accountType}" else "",
            "Categoria: ${item.parsedCategory}",
            "Método: ${item.parsedPaymentMethod}" +
                (item.cardLastDigits?.let { " final $it" } ?: ""),
            item.installments?.let { "Parcelas: $it" } ?: "",
            "Banco: ${item.bankName}"
        ).filter { it.isNotBlank() }.joinToString("\n")
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(item.timestamp))
        return JSONObject().apply {
            put("device_id", deviceId)
            put("source_app", item.packageName)
            put("title", item.rawTitle.ifBlank { JSONObject.NULL })
            put("body", item.rawText.ifBlank { JSONObject.NULL })
            put("raw_text", rawText)
            if (item.parsedAmount > 0) put("amount", item.parsedAmount)
            else put("amount", JSONObject.NULL)
            put("kind", if (item.isExpense) "expense" else "income")
            put("description", description)
            put("occurred_at", iso)
            put("status", "pending")
        }
    }

    fun postSuggestion(config: SupabaseConfig, item: CapturedNotification): Result {
        if (!config.isConfigured) return Result(false, -1, "Supabase não configurado")
        return request(
            config, "POST", "/rest/v1/sd_value_pending_inbox",
            buildPayload(config.deviceId, item).toString()
        )
    }

    /** Testa URL + chave + tabela pedindo 1 linha. 200 = tudo OK. */
    fun testConnection(config: SupabaseConfig): Result {
        if (!config.isConfigured) return Result(false, -1, "Preencha URL e chave")
        val result = request(
            config, "GET", "/rest/v1/sd_value_pending_inbox?select=id&limit=1", null
        )
        return when {
            result.ok -> Result(true, result.httpCode, "Conexão OK com o SD.Value ✓")
            result.httpCode == 404 -> Result(
                false, 404,
                "Tabela sd_value_pending_inbox não encontrada. " +
                    "Rode o SQL da aba Cloud do SD.Value no Supabase."
            )
            result.httpCode == 401 || result.httpCode == 403 -> Result(
                false, result.httpCode, "Chave recusada (HTTP ${result.httpCode}). Confira a anon key."
            )
            else -> result
        }
    }

    private fun request(
        config: SupabaseConfig,
        method: String,
        path: String,
        body: String?
    ): Result {
        val endpoint = config.supabaseUrl.trimEnd('/') + path
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                setRequestProperty("apikey", config.supabaseAnonKey)
                setRequestProperty("Authorization", "Bearer ${config.supabaseAnonKey}")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Prefer", "return=minimal")
                connectTimeout = 15_000
                readTimeout = 15_000
                if (body != null) doOutput = true
            }
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val response = try {
                (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText() ?: ""
            } catch (_: Exception) { "" }
            if (code in 200..299) Result(true, code, "Enviado (HTTP $code)")
            else Result(false, code, "HTTP $code: ${response.take(200)}")
        } catch (e: Exception) {
            Result(false, -1, "Falha de rede: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }
}
