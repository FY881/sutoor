package app.sutoor.reader.ai

import android.content.Context
import android.os.Build
import app.sutoor.reader.BuildConfig
import app.sutoor.reader.remote.Remote
import app.sutoor.reader.remote.RemoteNet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Why the reader flags an AI answer (Play "AI-generated content" policy: in-app reporting of offensive output). */
enum class AiReportReason(val wire: String) {
    OFFENSIVE("offensive"), WRONG("wrong"), OTHER("other");

    companion object {
        fun of(s: String?): AiReportReason = entries.firstOrNull { it.wire == s } ?: OTHER
    }
}

/** One report, as kept on the device (newest first, capped) and as sent to the backend feedback inbox. */
data class AiReport(
    val ts: Long,
    val task: String,
    val reason: AiReportReason,
    val note: String,
    val answer: String,
    val sent: Boolean = false,
)

/**
 * In-app "report this AI answer" (owner decision, 1.0.0-rc3). Fail-open and privacy-first:
 *  - the report is ALWAYS stored locally first (prefs `sutoor_ai_reports`, last [MAX_LOCAL]);
 *  - then sent to the existing backend feedback endpoint `POST /v1/feedback` with `category = "ai_report"`
 *    through [RemoteNet] (so full offline mode #132 and the network log apply);
 *  - only the reported answer text, the reason, the task name and the optional note leave the phone —
 *    never the book, its title, the selection or the prompt;
 *  - unsent reports are retried the next time the reader reports something.
 */
object AiReports {
    const val MAX_LOCAL = 100
    const val MAX_NOTE = 500
    const val MAX_ANSWER = 1000
    private const val PREFS = "sutoor_ai_reports"

    /** Pure: trims and caps the user/model text exactly as the backend does. */
    fun clean(s: String, max: Int): String = s.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "").trim().take(max)

    /** Pure: task enum → wire name the backend accepts (`[a-z_]{1,16}`). */
    fun taskWire(t: AiTask?): String = (t?.name ?: "unknown").lowercase(Locale.ROOT).filter { it in 'a'..'z' || it == '_' }.take(16)

    /** Pure: the request body fields (kept as a map so it is unit-testable without org.json). */
    fun body(install: String, vc: Int, sdk: Int, model: String, lang: String, r: AiReport): Map<String, Any> = linkedMapOf(
        "install" to install, "vc" to vc, "sdk" to sdk, "model" to model.take(40), "lang" to lang.take(8),
        "category" to "ai_report", "reason" to r.reason.wire, "task" to r.task,
        "message" to clean(r.note, MAX_NOTE), "answer" to clean(r.answer, MAX_ANSWER),
    )

    /** Pure: newest first, capped. */
    fun prepend(list: List<AiReport>, r: AiReport): List<AiReport> = (listOf(r) + list).take(MAX_LOCAL)

    fun local(ctx: Context): List<AiReport> {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                AiReport(o.optLong("ts"), o.optString("task"), AiReportReason.of(o.optString("reason")), o.optString("note"), o.optString("answer"), o.optBoolean("sent"))
            }
        }.getOrDefault(emptyList())
    }

    private fun save(ctx: Context, list: List<AiReport>) {
        val a = JSONArray()
        list.forEach { r -> a.put(JSONObject().put("ts", r.ts).put("task", r.task).put("reason", r.reason.wire).put("note", r.note).put("answer", r.answer).put("sent", r.sent)) }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", a.toString()).apply()
    }

    /** Deletes the local copies (privacy screen / "forget me"). */
    fun clear(ctx: Context) { ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }

    /**
     * Stores the report, then tries to send it (and any earlier unsent ones). Returns true when THIS report reached the
     * server; false means it is kept on the device (offline, backend off, rate limit…). Never throws.
     */
    suspend fun submit(ctx: Context, task: AiTask?, reason: AiReportReason, note: String, answer: String): Boolean = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val r = AiReport(System.currentTimeMillis(), taskWire(task), reason, clean(note, MAX_NOTE), clean(answer, MAX_ANSWER))
        val list = runCatching { prepend(local(app), r) }.getOrDefault(listOf(r))
        runCatching { save(app, list) }
        if (!runCatching { Remote.configured(app) }.getOrDefault(false)) return@withContext false
        val out = list.map { x ->
            if (x.sent) x else x.copy(sent = runCatching { send(app, x) }.getOrDefault(false))
        }
        runCatching { save(app, out) }
        out.firstOrNull()?.sent == true
    }

    private fun send(ctx: Context, r: AiReport): Boolean {
        val b = JSONObject()
        body(Remote.installId(ctx), BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT, Build.MODEL ?: "", Locale.getDefault().language, r).forEach { (k, v) -> b.put(k, v) }
        return RemoteNet.request(Remote.baseUrl(ctx) + "/v1/feedback", "backend-feedback", "POST", b.toString()).first in 200..299
    }
}
