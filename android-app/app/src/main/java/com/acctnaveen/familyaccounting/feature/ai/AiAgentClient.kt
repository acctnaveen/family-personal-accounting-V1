package com.acctnaveen.familyaccounting.feature.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stores the gateway URL and per-install access credential encrypted with an
 * Android Keystore AES-GCM key. The credential is never compiled into the APK.
 *
 * The server must issue a unique credential per installation before production
 * use; the current Worker shared-token contract is only a private pilot bridge.
 */
class AiAgentSecureStore(context: Context) {
    private val preferences = context.getSharedPreferences("ai_agent_secure", Context.MODE_PRIVATE)
    private val alias = "family_accounting_ai_agent_v1"

    fun saveConfiguration(endpoint: String, token: String) {
        require(endpoint.startsWith("https://")) { "Use a secure HTTPS endpoint." }
        require(token.length >= 24) { "The access credential is too short." }
        putEncrypted("endpoint", endpoint.trim().trimEnd('/'))
        putEncrypted("token", token.trim())
    }

    fun endpoint(): String? = getEncrypted("endpoint")
    fun token(): String? = getEncrypted("token")
    fun isConfigured(): Boolean = !endpoint().isNullOrBlank() && !token().isNullOrBlank()
    fun saveConversationState(value: String) = putEncrypted("conversation", value)
    fun loadConversationState(): String = getEncrypted("conversation").orEmpty()

    fun clear() {
        preferences.edit().clear().apply()
    }

    private fun putEncrypted(name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        preferences.edit()
            .putString("${name}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("${name}_value", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    private fun getEncrypted(name: String): String? {
        val iv = preferences.getString("${name}_iv", null) ?: return null
        val value = preferences.getString("${name}_value", null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(value, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}

data class AiAgentMessage(val role: String, val content: String)

class AiAgentClient(private val secureStore: AiAgentSecureStore) {
    suspend fun enroll(gatewayUrl: String, ownerEnrollmentSecret: String) = withContext(Dispatchers.IO) {
        val baseUrl = gatewayUrl.trim().trimEnd('/')
        require(baseUrl.startsWith("https://")) { "Use a secure HTTPS gateway URL." }
        require(ownerEnrollmentSecret.length >= 24) { "The one-time enrollment secret is too short." }
        val connection = (URL("$baseUrl/v1/enroll").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $ownerEnrollmentSecret")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(response) }.getOrNull()
            if (status !in 200..299) {
                error(json?.optString("error").orEmpty().ifBlank { "Device enrollment failed ($status)." })
            }
            val deviceToken = json?.optString("deviceToken")?.takeIf { it.length >= 32 }
                ?: error("Enrollment response did not include a valid device credential.")
            secureStore.saveConfiguration(baseUrl, deviceToken)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun ask(
        message: String,
        recentMessages: List<AiAgentMessage>,
        conversationSummary: String,
        appVersion: String,
        databaseVersion: Int
    ): String = withContext(Dispatchers.IO) {
        val endpoint = secureStore.endpoint() ?: error("AI service is not configured.")
        val token = secureStore.token() ?: error("AI access credential is missing.")
        val payload = JSONObject().apply {
            put("message", message)
            put("conversationSummary", conversationSummary.take(8_000))
            put("recentMessages", JSONArray().apply {
                recentMessages.takeLast(12).forEach { item ->
                    put(JSONObject().put("role", item.role).put("content", item.content.take(4_000)))
                }
            })
            put("appContext", JSONObject()
                .put("appVersion", appVersion)
                .put("databaseVersion", databaseVersion)
                .put("activeFeature", "ai_assistant")
                .put("locale", java.util.Locale.getDefault().toLanguageTag()))
        }
        val connection = (URL("$endpoint/v1/assistant").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(response) }.getOrNull()
            if (status !in 200..299) {
                val reason = json?.optString("error").orEmpty().ifBlank { "AI service request failed ($status)." }
                error(reason)
            }
            json?.optString("reply")?.takeIf { it.isNotBlank() }
                ?: error("AI service returned an empty response.")
        } finally {
            connection.disconnect()
        }
    }
}
