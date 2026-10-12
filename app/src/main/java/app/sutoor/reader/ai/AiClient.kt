package app.sutoor.reader.ai

import app.sutoor.reader.plus.PlusFeature
import app.sutoor.reader.plus.TrackDModes
import app.sutoor.reader.remote.Remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import PlusFeature
import app.sutoor.reader.stats.TrackD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Provider-agnostic AI client (#99–#107). The APK never contains a key:
 *  - "proxy": Sutoor AI gateway (backend #192) — key on the server, per-install daily quota there too.
 *    Contract: POST {proxyUrl}/v1/ai  {"install":id,"task":…,"system":…,"prompt":…} → {"text":…} (429 = quota).
 *    Until the backend is deployed the URL is empty and the app says so honestly.
 *  - "key": the user's own key for any OpenAI-compatible endpoint (OpenRouter free models, Google Gemini, Groq, custom),
 *    stored encrypted with an Android Keystore AES-GCM key.
 *  - "offline": on-device only (TextRank summaries, cloze cards, mentions, hand-off to translator apps).
 */
sealed class AiResult {
    data class Ok(val text: String, val pages: List<Int> = emptyList(), val offline: Boolean = false) : AiResult()
    data class Refused(val reason: Reason) : AiResult()
    data class Failed(val message: String) : AiResult()
    enum class Reason { DISABLED, QURAN, NO_PROVIDER, PROXY_NOT_DEPLOYED, QUOTA, PLUS_ONLY, OFFLINE }
}

data class AiPreset(val id: String, val label: String, val baseUrl: String, val model: String, val keyUrl: String)

object AiPresets {
    val all = listOf(
        AiPreset("openrouter", "OpenRouter (free models)", "https://openrouter.ai/api/v1", "meta-llama/llama-3.3-70b-instruct:free", "https://openrouter.ai/keys"),
        AiPreset("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "https://aistudio.google.com/apikey"),
        AiPreset("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "https://console.groq.com/keys"),
        AiPreset("custom", "Custom (OpenAI-compatible)", "", "", ""),
    )
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

class AiClient(private val context: Context) {
    private val prefs = TrackD.prefs(context)
    private val plus = TrackD.plus(context)

    val enabled get() = prefs.aiEnabled
    val ownKey get() = prefs.aiProvider == "key" && KeyVault.has(context)
    fun limit(): Int? = AiQuota.limit(plus.has(PlusFeature.AI_PLUS_QUOTA), ownKey)
    fun state() = AiQuota.State(prefs.quotaDay, prefs.quotaUsed)
    fun remaining(): Int? = AiQuota.remaining(state(), TrackD.today(), limit())
    fun usedToday(): Int = AiQuota.normalize(state(), TrackD.today()).used

    /** Whether a networked provider is configured at all. */
    fun configured(): Boolean = when (prefs.aiProvider) {
        "key" -> KeyVault.has(context) && endpoint().isNotBlank() && model().isNotBlank()
        "proxy" -> proxyUrl().isNotBlank()
        else -> false
    }

    /** [integrator] own proxy URL, else the Sutoor backend from Track F once it is deployed (empty until then). */
    fun proxyUrl(): String = prefs.aiProxyUrl.ifBlank { Remote.aiProxyUrl(context) }
    fun endpoint(): String = prefs.aiBaseUrl.ifBlank { AiPresets.byId(prefs.aiPreset).baseUrl }
    fun model(): String = prefs.aiModel.ifBlank { AiPresets.byId(prefs.aiPreset).model }

    /** Pre-flight: everything that can refuse before any byte leaves the phone. */
    fun gate(task: AiTask, text: String, feature: PlusFeature? = null): AiResult.Refused? {
        if (!prefs.aiEnabled || !TrackDModes.aiAllowed()) return AiResult.Refused(AiResult.Reason.DISABLED)
        if (QuranGuard.check(text) == QuranGuard.Verdict.QURAN && task in setOf(AiTask.EXPLAIN, AiTask.SIMPLIFY, AiTask.SUMMARY, AiTask.PREVIOUSLY, AiTask.QUIZ)) return AiResult.Refused(AiResult.Reason.QURAN)
        if (feature != null && !plus.has(feature)) return AiResult.Refused(AiResult.Reason.PLUS_ONLY)
        return null
    }

    /** Sends one request; checks provider, quota and network, consumes one quota unit on success. */
    suspend fun complete(task: AiTask, system: String, prompt: String, maxTokens: Int = 600): AiResult {
        if (!prefs.aiEnabled || !TrackDModes.aiAllowed()) return AiResult.Refused(AiResult.Reason.DISABLED) // [integrator] modes + kill switch
        when (prefs.aiProvider) {
            "offline" -> return AiResult.Refused(AiResult.Reason.OFFLINE)
            "proxy" -> if (proxyUrl().isBlank()) return AiResult.Refused(AiResult.Reason.PROXY_NOT_DEPLOYED)
            "key" -> if (!configured()) return AiResult.Refused(AiResult.Reason.NO_PROVIDER)
        }
        val target = if (prefs.aiProvider == "key") endpoint() else proxyUrl()
        if (!app.sutoor.reader.plus.TrackDNet.allowed("ai", target)) return AiResult.Refused(AiResult.Reason.OFFLINE)
        val today = TrackD.today()
        if (!AiQuota.canUse(state(), today, limit())) return AiResult.Refused(AiResult.Reason.QUOTA)
        val r = withContext(Dispatchers.IO) {
            runCatching {
                if (prefs.aiProvider == "key") openAi(system, prompt, maxTokens) else proxy(task, system, prompt)
            }.getOrElse { AiResult.Failed(it.message ?: it.javaClass.simpleName) }
        }
        if (r is AiResult.Ok) AiQuota.consume(state(), today).let { prefs.quotaDay = it.day; prefs.quotaUsed = it.used }
        return r
    }

    private fun openAi(system: String, prompt: String, maxTokens: Int): AiResult {
        val key = KeyVault.get(context) ?: return AiResult.Refused(AiResult.Reason.NO_PROVIDER)
        val body = JSONObject()
            .put("model", model())
            .put("temperature", 0.3)
            .put("max_tokens", maxTokens)
            .put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", system)).put(JSONObject().put("role", "user").put("content", prompt)))
        val (code, text) = post(endpoint().trimEnd('/') + "/chat/completions", body.toString(), mapOf("Authorization" to "Bearer $key", "X-Title" to "Sutoor"))
        if (code == 429) return AiResult.Failed("429")
        if (code !in 200..299) return AiResult.Failed("HTTP $code ${text.take(160)}")
        val content = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
        return if (content.isBlank()) AiResult.Failed("empty") else AiResult.Ok(content.trim())
    }

    private fun proxy(task: AiTask, system: String, prompt: String): AiResult {
        val body = JSONObject().put("install", prefs.installId).put("task", task.name.lowercase()).put("system", system).put("prompt", prompt)
        val (code, text) = post(proxyUrl().trimEnd('/') + "/v1/ai", body.toString(), emptyMap())
        if (code == 429) return AiResult.Refused(AiResult.Reason.QUOTA)
        if (code !in 200..299) return AiResult.Failed("HTTP $code")
        val t = JSONObject(text).optString("text")
        return if (t.isBlank()) AiResult.Failed("empty") else AiResult.Ok(t.trim())
    }

    private fun post(url: String, json: String, headers: Map<String, String>): Pair<Int, String> {
        val c = app.sutoor.reader.plus.TrackDNet.open("ai", url)
        try {
            c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = 60_000; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            runCatching { app.sutoor.reader.plus.TrackDNet.log("ai", c.url.host, (json.length + text.length).toLong()) }
            return code to text
        } finally { c.disconnect() }
    }
}

/** The user's own API key, encrypted with a non-exportable Android Keystore AES-GCM key. Never logged, never backed up. */
object KeyVault {
    private const val ALIAS = "sutoor_ai_user_key"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("sutoor_d_vault", Context.MODE_PRIVATE)

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    fun has(c: Context) = sp(c).contains("k")

    fun put(c: Context, key: String): Boolean = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val ct = cipher.doFinal(key.trim().toByteArray(Charsets.UTF_8))
        sp(c).edit().putString("k", Base64.encodeToString(cipher.iv + ct, Base64.NO_WRAP)).apply()
        true
    }.getOrDefault(false)

    fun get(c: Context): String? = runCatching {
        val all = Base64.decode(sp(c).getString("k", null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, all.copyOfRange(0, 12))) }
        String(cipher.doFinal(all.copyOfRange(12, all.size)), Charsets.UTF_8)
    }.getOrNull()

    fun clear(c: Context) { sp(c).edit().remove("k").apply() }

    /** "sk-…abcd" style preview for the settings screen. */
    fun preview(c: Context): String? = get(c)?.let { k -> if (k.length <= 8) "••••" else k.take(3) + "…" + k.takeLast(4) }
}
