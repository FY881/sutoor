package app.sutoor.admin.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.sutoor.admin.net.Canonical
import app.sutoor.admin.ui.glass.E3
import app.sutoor.admin.ui.glass.Glass
import app.sutoor.admin.ui.glass.GlassChip
import app.sutoor.admin.ui.glass.GlassDialog
import app.sutoor.admin.ui.glass.GlassSegmented
import app.sutoor.admin.ui.glass.GlassSheet
import app.sutoor.admin.ui.glass.GlassTextAction
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private data class AgentInfo(val id: String, val emoji: E3, val ar: String, val en: String, val descAr: String, val descEn: String, val scopes: List<String>)

private val AGENTS = listOf(
    AgentInfo("health", E3.Eye, "وكيل الصحة", "Health agent", "يقرأ لوحة الصحة، يشرح الارتفاعات ويقترح إيقاف ميزة أو رسالة اعتذار.", "Reads the health board, explains spikes, proposes a kill switch or a notice.", listOf("read:dashboard", "read:flags", "draft:flag", "draft:broadcast")),
    AgentInfo("release", E3.Rocket, "وكيل الإصدارات", "Release agent", "يصيغ قواعد الإصدارات وسجل التغييرات.", "Drafts version rules and changelogs.", listOf("read:dashboard", "read:versions", "draft:version-rule")),
    AgentInfo("support", E3.SpeechBalloon, "وكيل الدعم", "Support agent", "يصيغ ردودًا على المستخدمين؛ أنت ترسلها بنفسك.", "Drafts replies to users; you send them yourself.", listOf("read:users", "read:feedback", "read:crashes", "draft:support-reply")),
    AgentInfo("growth", E3.ChartIncreasing, "وكيل النمو", "Growth agent", "يقترح رسائل وأكواد ترويج بدون إزعاج.", "Proposes gentle messages and promo codes.", listOf("read:dashboard", "read:broadcasts", "draft:broadcast", "draft:promo")),
    // #185: translates broadcasts / changelogs to the 17 UI languages as a DRAFT; run it from Tools ▸ Localisation agent.
    AgentInfo("l10n", E3.Globe, "وكيل التعريب", "Localisation agent", "يترجم الرسائل وسجل التغييرات إلى 17 لغة كمسودة تراجعها أنت.", "Translates messages and changelogs to 17 languages as a draft you review.", listOf("read:broadcasts", "draft:translation")),
)

/**
 * Admin AI agents. Each acts only through an owner-signed grant (scopes + expiry, revocable). Agents can only create
 * DRAFTS; nothing reaches users until the owner approves with a reason + biometrics.
 */
@Composable
fun AgentsScreen() {
    val s = LocalState.current
    val grantsL = rememberLoad { s.backend.call("GET", "/admin/grants") }
    val draftsL = rememberLoad { s.backend.call("GET", "/admin/drafts") }
    var granting by remember { mutableStateOf<AgentInfo?>(null) }
    var token by remember { mutableStateOf<String?>(null) }
    var openDraft by remember { mutableStateOf<JSONObject?>(null) }
    val tRun = t("تشغيل الوكيل", "Run agent")
    val runSum = t("سيُنشئ الوكيل مسودات فقط، ولن يتغير شيء قبل موافقتك.", "The agent only creates drafts; nothing changes until you approve.")
    val tRevoke = t("سحب صلاحية الوكيل", "Revoke agent grant")
    ScreenList {
        item { SectionTitle(t("بانتظار موافقتك", "Awaiting your approval"), E3.InboxTray) }
        item {
            LoadView(draftsL) { j ->
                val drafts = j.optJSONArray("drafts").objects()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (drafts.none { it.optString("status") == "pending" }) Text(t("لا توجد مسودات معلّقة.", "No pending drafts."), style = Glass.type.callout, color = Glass.colors.textSecondary)
                    drafts.sortedBy { if (it.optString("status") == "pending") 0 else 1 }.take(30).forEach { d ->
                        app.sutoor.admin.ui.glass.GlassListRow(
                            title = d.optString("kind") + " · " + d.optString("agent").removePrefix("agent:"),
                            subtitle = d.optString("rationale").take(110),
                            emoji = when (d.optString("kind")) { "broadcast" -> E3.Bell; "version-rule" -> E3.Rocket; "flag" -> E3.HighVoltage; "promo" -> E3.Gift; "translation" -> E3.Globe; else -> E3.SpeechBalloon },
                            onClick = { openDraft = d },
                            trailing = { Pill(d.optString("status"), statusColor(d.optString("status"))) },
                        )
                    }
                }
            }
        }
        item { SectionTitle(t("الوكلاء والصلاحيات", "Agents & grants"), E3.CrystalBall) }
        item {
            LoadView(grantsL) { j ->
                val grants = j.optJSONArray("grants").objects()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AGENTS.forEach { a ->
                        val active = grants.filter { it.optString("agent") == a.id && !it.optBoolean("revoked") && it.optLong("exp") > System.currentTimeMillis() }
                        Panel(if (LocalAr.current) a.ar else a.en, a.emoji, trailing = { Pill(if (active.isEmpty()) t("بلا صلاحية", "no grant") else t("نشط", "active"), statusColor(if (active.isEmpty()) "draft" else "active")) }) {
                            Text(if (LocalAr.current) a.descAr else a.descEn, style = Glass.type.footnote, color = Glass.colors.textSecondary)
                            active.forEach { g ->
                                Text("• " + g.optJSONArray("scopes").strings().joinToString(", ") + " · " + t("ينتهي ", "expires ") + fmtTime(g.optLong("exp")), style = Glass.type.caption, color = Glass.colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                SmallButton(t("منح صلاحية", "Grant"), prominent = active.isEmpty()) { granting = a }
                                if (active.isNotEmpty() && a.id != "l10n") {
                                    SmallButton(t("تشغيل", "Run")) {
                                        s.change(tRun, runSum, needsReason = false) { _, at ->
                                            val r = s.backend.call("POST", "/admin/agents/${a.id}/run", JSONObject(), "run", at)
                                            "${r.optJSONArray("drafts")?.length() ?: 0} draft(s)"
                                        }
                                    }
                                    SmallButton(t("سحب", "Revoke")) {
                                        s.change(tRevoke, a.id) { r, at -> active.forEach { g -> s.backend.call("DELETE", "/admin/grants/${g.optString("id")}", null, r, at) }; null }
                                    }
                                }
                            }
                        }
                    }
                    Text(t("الوكلاء لا يملكون أي صلاحية كتابة: كل ما يفعلونه مسودة. المفتاح السري للذكاء الاصطناعي يبقى على الخادم فقط.", "Agents have no write power: everything they do is a draft. The AI key lives on the server only."), style = Glass.type.caption, color = Glass.colors.textTertiary)
                }
            }
        }
    }
    granting?.let { a -> GrantSheet(a, onClose = { granting = null }, onToken = { token = it }) }
    token?.let { tk -> TokenDialog(tk) { token = null } }
    openDraft?.let { d -> DraftSheet(d) { openDraft = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrantSheet(a: AgentInfo, onClose: () -> Unit, onToken: (String) -> Unit) {
    val s = LocalState.current
    var scopes by remember { mutableStateOf(a.scopes.toSet()) }
    val durations = listOf(1, 7, 30)
    var dur by remember { mutableIntStateOf(1) }
    val tGrant = t("منح صلاحية موقّعة", "Issue signed grant")
    GlassSheet(onDismiss = onClose, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text((if (LocalAr.current) a.ar else a.en), style = Glass.type.title2)
            Text(t("الصلاحيات (أقل ما يلزم)", "Scopes (least privilege)"), style = Glass.type.caption, color = Glass.colors.textSecondary, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                a.scopes.forEach { sc -> GlassChip(sc in scopes, { scopes = if (sc in scopes) scopes - sc else scopes + sc }, sc) }
            }
            Text(t("مدة الصلاحية", "Expires after"), style = Glass.type.caption, color = Glass.colors.textSecondary, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            GlassSegmented(listOf(t("يوم", "1 day"), t("أسبوع", "7 days"), t("30 يومًا", "30 days")), dur, { dur = it })
            Text(t("تُوقَّع الصلاحية بمفتاح جهازك (Ed25519) ويتحقق منها الخادم عند كل استخدام.", "The grant is signed with your device key (Ed25519) and re-verified by the server on every use."), style = Glass.type.caption, color = Glass.colors.textTertiary, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(t("وقّع وامنح", "Sign & grant"), prominent = true, enabled = scopes.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    val id = "grant_${a.id}_" + UUID.randomUUID().toString().replace("-", "").take(10)
                    val exp = now + durations[dur] * 86_400_000L
                    val sorted = scopes.sorted()
                    val payload = JSONObject().put("id", id).put("agent", a.id).put("scopes", JSONArray(sorted)).put("exp", exp).put("issuedAt", now).put("deviceId", s.key.deviceId)
                    val sig = s.key.sign("SUTOOR-GRANT-v1\n" + Canonical.of(payload))
                    val grant = JSONObject().put("id", id).put("agent", a.id).put("scopes", JSONArray(sorted)).put("exp", exp).put("issuedAt", now)
                    s.change(tGrant, a.id + " · " + sorted.joinToString(", ")) { r, at ->
                        val res = s.backend.call("POST", "/admin/grants", JSONObject().put("grant", grant).put("ownerSig", sig), r, at)
                        onClose(); onToken(res.optString("token")); null
                    }
                }
                SmallButton(t("إغلاق", "Close")) { onClose() }
            }
        }
    }
}

@Composable
private fun TokenDialog(token: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    GlassDialog(onDismiss = onClose, title = t("رمز الوكيل (يظهر مرة واحدة)", "Agent token (shown once)"), emoji = E3.Key,
        confirm = { GlassTextAction(t("نسخ وإغلاق", "Copy & close"), {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("token", token)); onClose()
        }) }) {
        Text(token, style = Glass.type.footnote)
    }
}

@Composable
private fun DraftSheet(d: JSONObject, onClose: () -> Unit) {
    val s = LocalState.current
    val ctx = LocalContext.current
    val id = d.optString("id")
    val tApprove = t("الموافقة على مسودة الوكيل", "Approve agent draft")
    val tReject = t("رفض المسودة", "Reject draft")
    val approveSum = t("سيُطبَّق التغيير ويُسجَّل باسمك مع الإشارة للوكيل.", "The change is applied and audited under your name, crediting the agent.")
    GlassSheet(onDismiss = onClose, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text(d.optString("kind") + " · " + d.optString("agent"), style = Glass.type.title2)
            KeyValue(t("الحالة", "Status"), d.optString("status"))
            KeyValue(t("أُنشئت", "Created"), fmtTime(d.optLong("createdAt")))
            Text(d.optString("rationale"), style = Glass.type.callout, modifier = Modifier.padding(vertical = 8.dp))
            d.optString("aiNote").takeIf { it.isNotBlank() }?.let { Text("AI: $it", style = Glass.type.footnote, color = Glass.colors.textSecondary) }
            Panel(t("المحتوى المقترح", "Proposed payload"), E3.Memo) { Text(d.optJSONObject("payload")?.toString(2) ?: "{}", style = Glass.type.caption) }
            if (d.optString("status") == "pending") Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(t("موافقة", "Approve"), prominent = true) {
                    s.change(tApprove, approveSum) { r, at -> s.backend.call("POST", "/admin/drafts/$id/approve", JSONObject(), r, at); onClose(); null }
                }
                SmallButton(t("رفض", "Reject")) { s.change(tReject, id) { r, at -> s.backend.call("POST", "/admin/drafts/$id/reject", JSONObject(), r, at); onClose(); null } }
            }
            if (d.optString("kind") == "support-reply" && d.optString("status") == "approved") {
                val p = d.optJSONObject("payload") ?: JSONObject()
                SmallButton(t("مشاركة الرد", "Share reply"), prominent = true) {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, p.optString("replyAr") + "\n\n" + p.optString("replyEn")), null))
                }
            }
        }
    }
}
