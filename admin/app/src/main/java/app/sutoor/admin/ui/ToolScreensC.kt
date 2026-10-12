package app.sutoor.admin.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.sutoor.admin.AdminState
import app.sutoor.admin.alerts.AlertsWorker
import app.sutoor.admin.net.Canonical
import app.sutoor.admin.security.DeviceKey
import app.sutoor.admin.tools.ToolLogic
import app.sutoor.admin.ui.glass.E3
import app.sutoor.admin.ui.glass.Glass
import app.sutoor.admin.ui.glass.GlassToggle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------ #186 local alerts on the owner's phone
@Composable
fun AlertsTool() {
    val s = LocalState.current
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(AlertsWorker.isEnabled(ctx)) }
    val load = rememberLoad { s.backend.call("GET", "/admin/alerts?since=0") }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { AlertsWorker.enable(ctx, true); on = true }
    }
    ScreenList {
        item {
            Panel(t("فحص كل 15 دقيقة", "Check every 15 minutes"), E3.AlarmClock, trailing = {
                GlassToggle(on, { v ->
                    if (v && Build.VERSION.SDK_INT >= 33) perm.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { AlertsWorker.enable(ctx, v); on = v }
                })
            }) {
                Note(t("WorkManager يسأل الخادم بطلب موقّع بمفتاح هذا الجهاز ويعرض إشعارًا محليًا عند تنبيه جديد. بلا FCM ولا خدمات Google. الإشعار لا يكشف التفاصيل على شاشة القفل.", "WorkManager asks the backend with a request signed by this device's key and shows a local notification for new alerts. No FCM, no Google services. The notification hides details on the lock screen."))
                Note(t("آخر فحص: ", "Last check: ") + fmtTime(AlertsWorker.lastRun(ctx)))
                if (s.isDemo) Note(t("في الوضع التجريبي لا تُرسل إشعارات.", "No notifications are sent in demo mode."), Glass.colors.accent2)
            }
        }
        item {
            LoadView(load) { j ->
                Panel(t("التنبيهات الأخيرة", "Recent alerts"), E3.Bell) {
                    val list = j.optJSONArray("alerts").objects()
                    if (list.isEmpty()) Note(t("لا تنبيهات.", "No alerts."))
                    list.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(a.optString("key") + " · " + a.optString("today"), style = Glass.type.subhead)
                                Text(fmtTime(a.optLong("ts")) + " · " + t("متوسط 7 أيام ", "7-day avg ") + f1(a.optDouble("avg7")), style = Glass.type.caption, color = Glass.colors.textSecondary)
                            }
                            Pill(if (a.optString("kind") == "quota") t("الحصة", "quota") else t("ارتفاع أخطاء", "error spike"), statusColor("block"))
                        }
                    }
                    KeyValue(t("مسودات بانتظارك", "Drafts waiting"), j.optInt("pendingDrafts").toString())
                    KeyValue(t("ملاحظات جديدة", "New feedback"), j.optInt("newFeedback").toString())
                }
            }
        }
    }
}

// ------------------------------------------------------------------ #181 signed exports
@Composable
fun ExportTool() {
    val s = LocalState.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val saved = t("حُفظ الملف الموقّع", "Signed file saved")
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val p = pending ?: return@rememberLauncherForActivityResult
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(p.second) } }.onSuccess { status = saved }.onFailure { status = errText(it) }
        pending = null
    }
    fun export(kind: String) {
        scope.launch {
            status = "…"
            runCatching { buildExport(s, kind) }.onSuccess { (name, bytes) -> pending = name to bytes; saver.launch(name) }.onFailure { status = errText(it) }
        }
    }
    ScreenList {
        item {
            Panel(t("نسخة تكشف العبث", "Tamper-evident copy"), E3.PageFacingUp) {
                Note(t("كل ملف يحمل sha256 لمحتواه وتوقيع Ed25519 بمفتاح هذا الجهاز (SUTOOR-EXPORT-v1). أي تعديل بعد التصدير يكسر التوقيع.", "Every file carries the sha256 of its content and an Ed25519 signature with this device's key (SUTOOR-EXPORT-v1). Any later edit breaks the signature."))
                KeyValue(t("بصمة المفتاح", "Key fingerprint"), s.key.fingerprint)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(t("سجل التدقيق كاملًا · JSON", "Full audit log · JSON"), prominent = true) { export("audit-json") }
                SmallButton(t("سجل التدقيق كاملًا · CSV", "Full audit log · CSV")) { export("audit-csv") }
                SmallButton(t("تقرير لوحة الصحة · JSON", "Health board report · JSON")) { export("dashboard-json") }
                SmallButton(t("تحليل الأعطال 30 يومًا · CSV", "30-day crash analysis · CSV")) { export("crashes-csv") }
                status?.let { Note(it, Glass.colors.accent2) }
            }
        }
    }
}

private fun stamp() = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())

/** Fetches everything, builds the payload, and signs it. Returns (file name, bytes). */
suspend fun buildExport(s: AdminState, kind: String): Pair<String, ByteArray> {
    val (name, payload) = when (kind) {
        "audit-json", "audit-csv" -> {
            val all = ArrayList<JSONObject>()
            var before = Long.MAX_VALUE / 2
            while (true) {
                val page = s.backend.call("GET", "/admin/audit?before=$before").optJSONArray("entries").objects()
                if (page.isEmpty()) break
                all += page
                before = page.minOf { it.optLong("seq") }
                if (page.size < 100 || all.size > 50_000) break
            }
            if (kind == "audit-csv") "sutoor-audit-${stamp()}.csv" to ToolLogic.auditCsv(all)
            else "sutoor-audit-${stamp()}.json" to Canonical.of(JSONArray(all.sortedBy { it.optInt("seq") }))
        }
        "crashes-csv" -> {
            val rows = s.backend.call("GET", "/admin/crashes?days=30").optJSONArray("rows").objects()
            "sutoor-crashes-${stamp()}.csv" to ("format,vc,sdk,model,kind,n\n" + rows.joinToString("") { r -> listOf(r.optString("format"), r.optString("vc"), r.optString("sdk"), r.optString("model"), r.optString("kind"), r.optString("n")).joinToString(",") { ToolLogic.csvCell(it) } + "\n" })
        }
        else -> "sutoor-health-${stamp()}.json" to Canonical.of(s.backend.call("GET", "/admin/dashboard"))
    }
    return withContext(Dispatchers.Default) {
        val sha = DeviceKey.sha256Hex(payload)
        val sig = s.key.sign(ToolLogic.exportSigningMessage(sha))
        val bytes = if (name.endsWith(".csv")) {
            // CSV: the signature trailer covers every byte above it.
            (payload + "# SUTOOR-EXPORT-v1 sha256=$sha device=${s.key.deviceId} publicKey=${s.key.publicKeyB64} sig=$sig\n").toByteArray(Charsets.UTF_8)
        } else {
            JSONObject().put("kind", "sutoor-export").put("createdAt", System.currentTimeMillis()).put("deviceId", s.key.deviceId).put("publicKey", s.key.publicKeyB64)
                .put("sha256", sha).put("sig", sig).put("payload", payload).toString(2).toByteArray(Charsets.UTF_8)
        }
        name to bytes
    }
}

// ------------------------------------------------------------------ #200 signed server snapshot
@Composable
fun BackupTool() {
    val s = LocalState.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val okMsg = t("حُفظت النسخة الموقّعة على الهاتف", "Signed backup saved on this phone")
    val mismatch = t("تحذير: بصمة الخادم لا تطابق المحسوبة محليًا", "Warning: server hash differs from the locally computed one")
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val b = pending ?: return@rememberLauncherForActivityResult
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(b) } }.onSuccess { status = okMsg }.onFailure { status = errText(it) }
        pending = null
    }
    ScreenList {
        item {
            Panel(t("لقطة كاملة للخادم", "Full server snapshot"), E3.Folder) {
                Note(t("تصدير JSON لكل الإعدادات والقواعد والرسائل والحسابات والعضويات والسجل المتسلسل والعدادات، يُحفظ على هذا الهاتف فقط (بلا R2 ولا بطاقة دفع). رموز الجلسات وبصمات رموز الوكلاء لا تُصدَّر.", "A JSON export of every setting, rule, message, account, membership, the hash-chained audit log and the counters, saved only on this phone (no R2, no payment card). Session tokens and agent token hashes are never exported."))
                Note(t("الاستعادة تتم يدويًا عبر المُدمج عند الحاجة.", "Restore is a manual, integrator-assisted step if ever needed."))
            }
        }
        item {
            SmallButton(t("أنشئ لقطة موقّعة واحفظها", "Create a signed snapshot and save it"), prominent = true) {
                scope.launch {
                    status = "…"
                    runCatching {
                        val r = s.backend.call("GET", "/admin/backup")
                        val snap = r.getJSONObject("snapshot")
                        val local = withContext(Dispatchers.Default) { DeviceKey.sha256Hex(Canonical.of(snap)) }
                        val sha = r.optString("sha256")
                        val sig = s.key.sign("SUTOOR-BACKUP-v1\n$sha")
                        val file = JSONObject().put("kind", "sutoor-backup-signed").put("sha256", sha).put("localSha256", local).put("hashOk", local == sha)
                            .put("deviceId", s.key.deviceId).put("publicKey", s.key.publicKeyB64).put("sig", sig).put("snapshot", snap)
                        Triple(file.toString().toByteArray(Charsets.UTF_8), local == sha, snap)
                    }.onSuccess { (bytes, ok, snap) ->
                        status = (if (ok) "✓ sha256" else mismatch) + " · " + snap.optJSONArray("docs")?.length() + " docs · " + snap.optJSONArray("audit")?.length() + " audit"
                        pending = bytes
                        saver.launch("sutoor-backup-${stamp()}.json")
                    }.onFailure { status = errText(it) }
                }
            }
        }
        item { status?.let { Note(it, Glass.colors.accent2) } }
    }
}
