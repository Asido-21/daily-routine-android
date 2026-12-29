package com.asido21.dailyroutine

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** User supplies their own key on their phone. No key in the source, APK, backups, logs, or URL. */
object GeminiNutrition {
    private const val ALIAS = "routine_meal_gemini_v1"
    private fun prefs(c: Context) = c.getSharedPreferences("nutrition_private", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", false) && hasKey(c)
    fun hasKey(c: Context) = prefs(c).contains("encrypted")
    fun model(c: Context) = prefs(c).getString("model", NutritionRules.DEFAULT_MODEL) ?: NutritionRules.DEFAULT_MODEL
    fun setEnabled(c: Context, value: Boolean) { prefs(c).edit().putBoolean("enabled", value && hasKey(c)).apply() }
    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        require(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    suspend fun configure(c: Context, raw: String, model: String) = withContext(Dispatchers.IO) {
        require(NutritionRules.validModel(model))
        val p = prefs(c).edit().putString("model", model)
        if (raw.isNotBlank()) {
            val secret = raw.trim()
            require(secret.length in 16..512 && secret.none { it.isWhitespace() })
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(true)) }
            val encoded = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
            p.putString("encrypted", Base64.encodeToString(encoded, Base64.NO_WRAP))
                .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
        }
        check(p.commit())
    }
    suspend fun forget(c: Context) = withContext(Dispatchers.IO) {
        prefs(c).edit().remove("encrypted").remove("iv").putBoolean("enabled", false).commit()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(ALIAS) } }
    }
    private fun secret(c: Context): String {
        val p = prefs(c)
        val bytes = Base64.decode(p.getString("encrypted", "") ?: "", Base64.NO_WRAP)
        val iv = Base64.decode(p.getString("iv", "") ?: "", Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, iv)) }
        return cipher.doFinal(bytes).toString(Charsets.UTF_8)
    }
    suspend fun estimate(c: Context, description: String): NutritionEstimate = withContext(Dispatchers.IO) {
        check(enabled(c)) { "Enable Gemini in Settings first." }
        val selected = model(c)
        require(NutritionRules.validModel(selected))
        val apiKey = try { secret(c) } catch (_: Exception) { error("Saved key unavailable. Re-enter it in Settings.") }
        val connection = URL("https://generativelanguage.googleapis.com/v1beta/models/$selected:generateContent").openConnection() as HttpsURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 35_000
        connection.instanceFollowRedirects = false
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("x-goog-api-key", apiKey)
        val bytes = NutritionRules.request(description).toString().toByteArray(Charsets.UTF_8)
        connection.setFixedLengthStreamingMode(bytes.size)
        try {
            connection.outputStream.use { it.write(bytes) }
            when (connection.responseCode) {
                200 -> {
                    val output = java.io.ByteArrayOutputStream()
                    connection.inputStream.use { stream ->
                        val buffer = ByteArray(4096)
                        while (true) {
                            val n = stream.read(buffer)
                            if (n < 0) break
                            require(output.size() + n <= 64_000) { "Estimate too large" }
                            output.write(buffer, 0, n)
                        }
                    }
                    try { NutritionRules.parseResponse(output.toString("UTF-8")) }
                    catch (_: Exception) { error("Gemini returned an incomplete estimate. Enter values manually or try again.") }
                }
                400 -> error("Gemini rejected the request. Check the model in Settings.")
                401, 403 -> error("Gemini key or access was rejected. Check Settings.")
                404 -> error("Model not available for this key. Choose a supported text model in Settings.")
                429 -> error("Gemini quota or rate limit reached. Try later or log manually.")
                else -> error("Gemini is temporarily unavailable. Log manually or try later.")
            }
        } finally { connection.disconnect() }
    }
}
