package com.wagner.notificahub.sync

import android.content.Context
import java.util.UUID

/**
 * Configuração da comunicação com o SD.Value (mesmo Supabase do app Capture).
 * URL e chave anônima ficam só neste aparelho, digitadas pelo usuário —
 * nada embutido no código.
 */
class SupabaseConfig(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("sdvalue_sync", Context.MODE_PRIVATE)

    var supabaseUrl: String
        get() = prefs.getString(KEY_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_URL, value.trim()).apply()

    var supabaseAnonKey: String
        get() = prefs.getString(KEY_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_KEY, value.trim()).apply()

    /** Enviar automaticamente cada captura nova para o SD.Value. */
    var autoSend: Boolean
        get() = prefs.getBoolean(KEY_AUTO, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO, value).apply()

    val isConfigured: Boolean
        get() = supabaseUrl.isNotBlank() && supabaseAnonKey.isNotBlank()

    /** ID estável por instalação, enviado como device_id. */
    val deviceId: String
        get() {
            var id = prefs.getString(KEY_DEVICE, null)
            if (id.isNullOrBlank()) {
                id = "notificahub-" + UUID.randomUUID().toString()
                prefs.edit().putString(KEY_DEVICE, id).apply()
            }
            return id
        }

    companion object {
        private const val KEY_URL = "supabase_url"
        private const val KEY_KEY = "supabase_anon_key"
        private const val KEY_AUTO = "auto_send"
        private const val KEY_DEVICE = "device_id"
    }
}
