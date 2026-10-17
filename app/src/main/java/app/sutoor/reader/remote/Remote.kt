package app.sutoor.reader.remote

import android.content.Context
import android.os.Build
import android.util.Base64
import app.sutoor.reader.BuildConfig
import app.sutoor.reader.ai.AiReports
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

/**
 * Reader ↔ Sutoor backend client (Track F). Offline-first and fail-open:
 *  - no backend URL configured (the default until the integrator deploys) → nothing is ever sent, everything is ON;
 *  - offline / error / timeout → the last cached config is used, or the defaults (everything ON);
 *  - reading never depends on this class.
 * Only anonymous data leaves the phone: a random, resettable install id (hashed on the server), versionCode, tier,
 * language and country. Never titles, file names or book content. Metrics and crash counters are opt-in.
 */
object Remote {
    /** Set by the integrator after deploying backend/ (e.g. https://sutoor-control.<sub>.workers.dev). Empty = disabled. */
    const val DEFAULT_BASE_URL = "https://sutoor-control.sutoor.workers.dev"
    /**
     * Owner device public key (base64 raw Ed25519) that signs the pack catalog (#194). Empty = trust the key the server
     * returns (still TLS + per-file sha256). The integrator pins it after pairing the admin app.
     */
    const val PINNED_PACK_KEY = ""
    private const val PREFS = "sutoor_remote"

    private val _state = MutableStateFlow(RemoteState())
    val state: StateFlow<RemoteState> = _state
    /** In-app feedback sheet request (#195), shown by [RemoteOverlay]. */
    val feedbackOpen = MutableStateFlow(false)
    /** Tier sent to the server; the integrator wires Track D's entitlement (Plus.of(ctx).isPlus). */
    @Volatile var tierProvider: () -> String = { "free" }
    /** Plus account session token once sign-in exists (needed for #193 redeem and #199 server deletion). */
    @Volatile var sessionProvider: () -> String? = { null }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var loaded = false
    @Volatile private var inFlight = false

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun baseUrl(ctx: Context): String = (prefs(ctx).getString("base", null) ?: DEFAULT_BASE_URL).trim().trimEnd('/').takeIf { it.startsWith("https://") } ?: ""
    fun configured(ctx: Context) = baseUrl(ctx).isNotEmpty()
    /** Debug/integrator override of the backend URL (empty string restores the default). */
    fun setBaseUrl(ctx: Context, url: String) { prefs(ctx).edit().putString("base", url.trim()).apply() }
    /** The AI gateway (#192) is served by the same backend; Track D's proxy setting can default to this. */
    fun aiProxyUrl(ctx: Context): String = baseUrl(ctx)

    /** Random, resettable anonymous id. */
    fun installId(ctx: Context): String {
        val p = prefs(ctx)
        return p.getString("install", null) ?: UUID.randomUUID().toString().also { p.edit().putString("install", it).apply() }
    }
    fun resetInstallId(ctx: Context) { prefs(ctx).edit().remove("install").apply() }

    var Context.metricsOptIn: Boolean
        get() = prefs(this).getBoolean("metrics", false)
        set(v) { prefs(this).edit().putBoolean("metrics", v).apply(); if (!v) prefs(this).edit().remove("counts").apply() }

    fun metricsEnabled(ctx: Context) = ctx.metricsOptIn
    fun setMetrics(ctx: Context, on: Boolean) { ctx.metricsOptIn = on }

    /** Loads the cached config once (cheap, synchronous). */
    fun load(ctx: Context): RemoteState {
        if (!loaded) { loaded = true; RemoteParser.decode(prefs(ctx).getString("cache", null))?.let { _state.value = it } }
        return _state.value
    }

    /** Kill switch check for any feature (fail-open). Also off while maintenance or a "block" version rule is active. */
    fun enabled(ctx: Context, flag: String): Boolean {
        val s = load(ctx)
        if (s.update?.blocksOnline == true && flag != Flags.BROADCASTS) return false
        return s.enabled(flag)
    }

    /** Variant of an A/B experiment for this install, or null (#183). */
    fun variant(ctx: Context, experiment: String): String? = load(ctx).experiments[experiment]

    /** Hook from MainActivity.onResume: refreshes when the cache is older than the server's TTL. */
    fun refreshIfStale(ctx: Context) {
        val app = ctx.applicationContext
        val s = load(app)
        if (!configured(app) || inFlight) return
        if (System.currentTimeMillis() - s.fetchedAt < s.ttlSec * 1000L) return
        inFlight = true
        scope.launch { try { refresh(app) } finally { inFlight = false } }
    }

    suspend fun refresh(ctx: Context): RemoteState = withContext(Dispatchers.IO) {
        val base = baseUrl(ctx)
        if (base.isEmpty()) return@withContext _state.value
        runCatching {
            val q = "vc=${BuildConfig.VERSION_CODE}&tier=${enc(tierProvider())}&lang=${enc(Locale.getDefault().toLanguageTag())}&country=${enc(Locale.getDefault().country)}&install=${enc(installId(ctx))}"
            val (code, body) = RemoteNet.request("$base/v1/config?$q", "backend-config")
            if (code == 200) RemoteParser.parse(body, System.currentTimeMillis())?.let { st ->
                _state.value = st
                prefs(ctx).edit().putString("cache", RemoteParser.encode(body, st.fetchedAt)).apply()
            }
            flushMetrics(ctx)
        }
        _state.value
    }

    // ------------------------------------------------------------------ broadcasts (#163/#164 on the reader side)
    fun visibleBroadcasts(ctx: Context, s: RemoteState = _state.value): List<Broadcast> {
        val gone = prefs(ctx).getStringSet("dismissed", emptySet()) ?: emptySet()
        val now = System.currentTimeMillis()
        return if (!s.enabled(Flags.BROADCASTS)) emptyList() else s.broadcasts.filter { it.id !in gone && (it.endAt == null || it.endAt > now) }
    }

    fun broadcastEvent(ctx: Context, b: Broadcast, kind: String) {
        if (kind == "dismissed" || kind == "clicked") {
            val p = prefs(ctx); p.edit().putStringSet("dismissed", (p.getStringSet("dismissed", emptySet()) ?: emptySet()) + b.id).apply()
        }
        post(ctx, "/v1/broadcasts/${b.id}/$kind", JSONObject().put("install", installId(ctx)))
    }

    /** "warn" rules are shown once per rule per day; force/block are shown on every start. */
    fun shouldShowUpdate(ctx: Context, u: UpdateRule?): Boolean {
        if (u == null) return false
        if (u.nonDismissable) return true
        val key = "upd:" + u.ruleId
        return prefs(ctx).getLong(key, 0) < System.currentTimeMillis() - 24 * 3600_000L
    }
    fun updateSeen(ctx: Context, u: UpdateRule) { prefs(ctx).edit().putLong("upd:" + u.ruleId, System.currentTimeMillis()).apply() }

    // ------------------------------------------------------------------ anonymous health metrics (#188, opt-in)
    private val metricKey = Regex("^(open|fail|ai|sync_err|ocr|tts|export|crash|exp)_[a-z0-9_]{1,48}$")

    /** Counts an event locally (e.g. "open_epub", "fail_mobi"). Sent in batches only when the user opted in. */
    fun count(ctx: Context, key: String, n: Int = 1) {
        if (!ctx.metricsOptIn || !metricKey.matches(key)) return
        val p = prefs(ctx)
        val j = runCatching { JSONObject(p.getString("counts", "{}")!!) }.getOrDefault(JSONObject())
        j.put(key, j.optInt(key) + n)
        p.edit().putString("counts", j.toString()).apply()
    }

    private fun flushMetrics(ctx: Context) {
        if (!ctx.metricsOptIn || !_state.value.enabled(Flags.METRICS)) return
        val p = prefs(ctx)
        val counts = p.getString("counts", null) ?: return
        val j = runCatching { JSONObject(counts) }.getOrNull() ?: return
        if (j.length() == 0) return
        val (code, _) = RemoteNet.request(baseUrl(ctx) + "/v1/metrics", "backend-metrics", "POST", JSONObject().put("install", installId(ctx)).put("vc", BuildConfig.VERSION_CODE).put("counts", j).toString())
        if (code in 200..299) p.edit().remove("counts").apply()
    }

    /** #180: an open failure / crash counter with format × version × Android × model. Opt-in, no content. */
    fun reportCrash(ctx: Context, format: String, kind: String = "open_fail") {
        if (!ctx.metricsOptIn || !configured(ctx)) return
        post(ctx, "/v1/crash", JSONObject().put("install", installId(ctx)).put("vc", BuildConfig.VERSION_CODE).put("sdk", Build.VERSION.SDK_INT)
            .put("model", (Build.MODEL ?: "").take(40)).put("format", format.lowercase().take(10)).put("kind", kind))
    }

    // ------------------------------------------------------------------ feedback (#195)
    /** MainActivity.feedback() hook: opens the in-app sheet when the backend is available; false → fall back to e-mail. */
    fun openFeedback(ctx: Context): Boolean {
        if (!configured(ctx) || _state.value.maintenance != null) return false
        feedbackOpen.value = true
        return true
    }

    suspend fun sendFeedback(ctx: Context, category: String, message: String, format: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().put("install", installId(ctx)).put("vc", BuildConfig.VERSION_CODE).put("sdk", Build.VERSION.SDK_INT).put("model", (Build.MODEL ?: "").take(40))
                .put("format", format ?: "").put("lang", Locale.getDefault().language).put("category", category).put("message", message.take(1000))
            RemoteNet.request(baseUrl(ctx) + "/v1/feedback", "backend-feedback", "POST", body.toString()).first in 200..299
        }.getOrDefault(false)
    }

    // ------------------------------------------------------------------ what's new (#197)
    suspend fun whatsNew(ctx: Context): List<WhatsNew> = withContext(Dispatchers.IO) {
        if (!configured(ctx)) return@withContext emptyList()
        val since = prefs(ctx).getInt("wn_since", 0)
        runCatching {
            val (code, body) = RemoteNet.request(baseUrl(ctx) + "/v1/whatsnew?vc=${BuildConfig.VERSION_CODE}&since=$since&lang=${enc(Locale.getDefault().toLanguageTag())}", "backend-whatsnew")
            if (code == 200) RemoteParser.whatsNew(body) else emptyList()
        }.getOrDefault(emptyList())
    }
    /** True when this launch follows an app update (a fresh install just records its version and shows nothing). */
    fun isUpdateLaunch(ctx: Context): Boolean {
        val p = prefs(ctx)
        val since = p.getInt("wn_since", 0)
        if (since == 0) { p.edit().putInt("wn_since", BuildConfig.VERSION_CODE).apply(); return false }
        return since < BuildConfig.VERSION_CODE
    }
    fun whatsNewSeen(ctx: Context) { prefs(ctx).edit().putInt("wn_since", BuildConfig.VERSION_CODE).apply() }

    // ------------------------------------------------------------------ pack catalog (#194) for fonts / dictionaries / OCR
    suspend fun packCatalog(ctx: Context): PackCatalog? = withContext(Dispatchers.IO) {
        if (!configured(ctx)) return@withContext null
        runCatching {
            val (code, body) = RemoteNet.request(baseUrl(ctx) + "/v1/packs", "backend-packs")
            if (code != 200) return@runCatching null
            val j = JSONObject(body)
            val mf = j.optJSONObject("manifest") ?: return@runCatching null
            val key = PINNED_PACK_KEY.ifEmpty { j.optString("publicKey") }
            if (PINNED_PACK_KEY.isNotEmpty() && j.optString("publicKey") != PINNED_PACK_KEY) return@runCatching null
            val sig = j.optString("sig")
            val ok = if (key.isEmpty() || sig.isEmpty()) false else RemoteNet.verifyEd25519(
                Base64.decode(key, Base64.DEFAULT), ("SUTOOR-PACKS-v1\n" + RemoteParser.canonical(mf)).toByteArray(Charsets.UTF_8), Base64.decode(sig, Base64.DEFAULT))
            if (ok == false) return@runCatching null // a wrong signature is never accepted; null = platform can't verify
            PackCatalog(mf.optInt("version"), RemoteParser.packs(mf).filter { it.minVc <= BuildConfig.VERSION_CODE }, ok)
        }.getOrNull()
    }

    /** Downloads a pack and keeps it only when its sha256 matches the signed manifest. */
    suspend fun downloadPack(ctx: Context, p: Pack, dest: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val c = RemoteNet.open(p.url, "pack-" + p.kind, "GET")
            try {
                if (c.responseCode != 200) return@runCatching false
                val tmp = File(dest.parentFile, dest.name + ".part")
                val md = java.security.MessageDigest.getInstance("SHA-256")
                var total = 0L
                c.inputStream.use { inp -> tmp.outputStream().use { out -> val buf = ByteArray(64 * 1024); while (true) { val n = inp.read(buf); if (n < 0) break; total += n; if (total > p.size + 1024) error("size"); md.update(buf, 0, n); out.write(buf, 0, n) } } }
                val ok = md.digest().joinToString("") { "%02x".format(it) } == p.sha256
                if (ok) tmp.renameTo(dest) else tmp.delete()
                ok
            } finally { c.disconnect() }
        }.getOrDefault(false)
    }

    // ------------------------------------------------------------------ delete my data (#133 / #199)
    /**
     * Server side of "delete all my data": forgets this install's anonymous counters and, for a signed-in Plus
     * account, deletes the account and its sync/membership data (signed session). Call BEFORE clearing local data
     * (Track A's PrivacyScreens). Returns true when there was nothing to delete or the server confirmed.
     * rc3: also deletes the local copies of "report this AI answer" ([AiReports]) first, always — offline, with no
     * backend, or when the server call fails — so they never outlive "delete all my data".
     */
    suspend fun forgetMe(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching { AiReports.clear(ctx) }
        if (!configured(ctx)) return@withContext true
        runCatching {
            val install = installId(ctx)
            val token = sessionProvider()
            val ok1 = RemoteNet.request(baseUrl(ctx) + "/v1/install/forget", "backend-delete", "POST", JSONObject().put("install", install).toString()).first in 200..299
            val ok2 = token == null || RemoteNet.request(baseUrl(ctx) + "/v1/account/delete", "backend-delete", "POST", JSONObject().put("confirm", "DELETE").put("install", install).toString(), mapOf("Authorization" to "Bearer $token")).first in 200..299
            ok1 && ok2
        }.getOrDefault(false)
    }

    /** #193 promo code redemption for a signed-in account. Returns the server error code, or null on success. */
    suspend fun redeem(ctx: Context, code: String): String? = withContext(Dispatchers.IO) {
        val token = sessionProvider() ?: return@withContext "no_session"
        runCatching {
            val (status, body) = RemoteNet.request(baseUrl(ctx) + "/v1/redeem", "backend-redeem", "POST", JSONObject().put("code", code.trim()).toString(), mapOf("Authorization" to "Bearer $token"))
            if (status == 200) null else runCatching { JSONObject(body).optString("error", "error") }.getOrDefault("error")
        }.getOrDefault("offline")
    }

    private fun post(ctx: Context, path: String, body: JSONObject) {
        if (!configured(ctx)) return
        val app = ctx.applicationContext
        scope.launch { runCatching { RemoteNet.request(baseUrl(app) + path, "backend-event", "POST", body.toString()) } }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Tests / screenshots only. */
    fun overrideState(s: RemoteState) { loaded = true; _state.value = s }
}
