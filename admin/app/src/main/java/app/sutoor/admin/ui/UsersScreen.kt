package app.sutoor.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sutoor.admin.ui.glass.E3
import app.sutoor.admin.ui.glass.Glass
import app.sutoor.admin.ui.glass.GlassListRow
import app.sutoor.admin.ui.glass.GlassSearchField
import app.sutoor.admin.ui.glass.GlassSegmented
import app.sutoor.admin.ui.glass.GlassSheet
import org.json.JSONObject
import java.net.URLEncoder

/** Signed-in (Plus) accounts, memberships, promo codes and Plus pricing. Anonymous readers never appear here. */
@Composable
fun UsersScreen() {
    val s = LocalState.current
    var q by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val users = rememberLoad(query) { s.backend.call("GET", "/admin/users?q=" + URLEncoder.encode(query, "UTF-8")) }
    val promos = rememberLoad { s.backend.call("GET", "/admin/promos") }
    val cfg = rememberLoad { s.backend.call("GET", "/admin/config") }
    var open by remember { mutableStateOf<JSONObject?>(null) }
    var promoEdit by remember { mutableStateOf(false) }
    ScreenList {
        item { GlassSearchField(q, { q = it }, t("ابحث بالبريد أو المعرّف", "Search by email or id"), Modifier.fillMaxWidth(), onSearch = { query = q.trim() }) }
        item {
            LoadView(users) { j ->
                val list = j.optJSONArray("users").objects()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.isEmpty()) Text(t("لا يوجد مستخدمون مسجّلون بعد (القراءة لا تحتاج حسابًا).", "No signed-in users yet (reading needs no account)."), style = Glass.type.callout, color = Glass.colors.textSecondary)
                    list.forEach { u ->
                        val mem = u.optJSONObject("membership")
                        GlassListRow(
                            title = u.str("email").ifEmpty { u.optString("id") },
                            subtitle = "${u.optString("id")} · " + t("آخر ظهور ", "seen ") + fmtTime(u.optLong("lastSeen")),
                            emoji = if (u.optBoolean("suspended")) E3.CrossMark else if (mem != null && mem.optString("plan") != "none") E3.Crown else E3.SmilingFace,
                            onClick = { open = u },
                            trailing = { if (u.optBoolean("suspended")) Pill(t("موقوف", "suspended"), statusColor("suspended")) else mem?.let { Pill(it.optString("plan"), statusColor("active")) } },
                        )
                    }
                }
            }
        }
        item { SectionTitle(t("أكواد الترويج", "Promo codes"), E3.Gift) }
        item {
            LoadView(promos) { j ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    j.optJSONArray("promos").objects().forEach { p ->
                        GlassListRow(p.optString("code"), subtitle = "${p.optString("plan")} · ${p.optInt("days")}d · ${p.optInt("used")}/${p.optInt("maxUses")} · " + t("ينتهي ", "ends ") + fmtTime(p.optLong("expiresAt")), emoji = E3.Label,
                            trailing = { Pill(if (p.optBoolean("active", true)) "active" else "off", statusColor(if (p.optBoolean("active", true)) "active" else "ended")) })
                    }
                    SmallButton(t("+ كود جديد", "+ New code"), prominent = true) { promoEdit = true }
                }
            }
        }
        item { SectionTitle(t("أسعار بلس والتجربة", "Plus prices & trial"), E3.Gem) }
        item {
            LoadView(cfg) { j ->
                val plus = j.optJSONObject("plus") ?: JSONObject()
                Panel(t("للعرض فقط حتى تفعيل Google Play Billing", "Display only until Play Billing is approved"), E3.Crown) {
                    KeyValue(t("أيام التجربة", "Trial days"), plus.optInt("trialDays", 7).toString())
                    val prices = plus.optJSONObject("prices")
                    prices?.keys()?.forEach { c ->
                        val p = prices.getJSONObject(c)
                        KeyValue(c, "${p.opt("monthly")} / ${p.opt("yearly")} / ${p.opt("lifetime")} ${p.optString("currency")}")
                    }
                    KeyValue(t("الدفع مفعّل", "Billing live"), if (plus.optBoolean("billingLive")) "✓" else t("لا (بانتظار موافقة عمر)", "no (awaiting Omar's OK)"))
                }
            }
        }
    }
    open?.let { UserSheet(it, onClose = { open = null }) }
    if (promoEdit) PromoSheet(onClose = { promoEdit = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserSheet(u: JSONObject, onClose: () -> Unit) {
    val s = LocalState.current
    val id = u.optString("id")
    val mem = u.optJSONObject("membership")
    val plans = listOf("monthly", "yearly", "lifetime")
    var plan by remember { mutableStateOf(0) }
    var days by remember { mutableStateOf("30") }
    val tSusp = t("إيقاف/تفعيل الحساب", "Suspend / unsuspend")
    val tOut = t("تسجيل الخروج من كل الأجهزة", "Sign out everywhere")
    val tSync = t("إعادة ضبط المزامنة", "Reset sync")
    val tDel = t("حذف الحساب نهائيًا (طلب المستخدم)", "Delete account (user request)")
    val tMem = t("تعديل العضوية", "Change membership")
    val delSum = t("لا يمكن التراجع. السجل يحتفظ بهاش للبريد فقط.", "Cannot be undone. The log keeps only an email hash.")
    GlassSheet(onDismiss = onClose, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Text(u.str("email").ifEmpty { id }, style = Glass.type.title2)
            KeyValue(t("المعرّف", "Id"), id)
            KeyValue(t("الفئة", "Tier"), u.optString("tier"))
            KeyValue(t("الأجهزة", "Devices"), u.optInt("devices").toString())
            KeyValue(t("آخر ظهور", "Last seen"), fmtTime(u.optLong("lastSeen")))
            KeyValue(t("حجم المزامنة", "Sync size"), fmtBytes(u.optLong("syncBytes")))
            KeyValue(t("العضوية", "Membership"), mem?.let { it.optString("plan") + " · " + (if (it.isNull("until")) "∞" else fmtTime(it.optLong("until"))) } ?: "—")
            if (u.optBoolean("suspended")) KeyValue(t("سبب الإيقاف", "Suspension reason"), u.str("suspendReason"))
            SectionTitle(t("إجراءات الحساب", "Account actions"), E3.Key)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val susp = u.optBoolean("suspended")
                SmallButton(if (susp) t("إلغاء الإيقاف", "Unsuspend") else t("إيقاف", "Suspend")) { s.change(tSusp, id) { r, at -> s.backend.call("POST", "/admin/users/$id/suspend", JSONObject().put("suspended", !susp), r, at); onClose(); null } }
                SmallButton(t("خروج من الكل", "Sign out all")) { s.change(tOut, id) { r, at -> s.backend.call("POST", "/admin/users/$id/signout-all", JSONObject(), r, at); null } }
                SmallButton(t("ضبط المزامنة", "Reset sync")) { s.change(tSync, id) { r, at -> s.backend.call("POST", "/admin/users/$id/reset-sync", JSONObject(), r, at); null } }
                SmallButton(t("حذف", "Delete")) { s.change(tDel, delSum) { r, at -> s.backend.call("DELETE", "/admin/users/$id", null, r, at); onClose(); null } }
            }
            SectionTitle(t("العضوية", "Membership"), E3.Crown)
            GlassSegmented(listOf(t("شهري", "Monthly"), t("سنوي", "Yearly"), t("مدى الحياة", "Lifetime")), plan, { plan = it; days = when (it) { 0 -> "30"; 1 -> "365"; else -> "" } })
            if (plan != 2) GlassField(days, { days = it.filter(Char::isDigit) }, t("عدد الأيام", "Days"), number = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                for ((op, label) in listOf("grant" to t("منح", "Grant"), "extend" to t("تمديد", "Extend"), "revoke" to t("سحب", "Revoke"))) {
                    SmallButton(label, prominent = op == "grant") {
                        val b = JSONObject().put("op", op).put("plan", plans[plan]).put("days", days.toIntOrNull() ?: 30)
                        s.change(tMem, "$op · ${plans[plan]} · $days") { r, at -> s.backend.call("POST", "/admin/memberships/$id", b, r, at); onClose(); null }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromoSheet(onClose: () -> Unit) {
    val s = LocalState.current
    var code by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf(0) }
    var days by remember { mutableStateOf("30") }
    var uses by remember { mutableStateOf("100") }
    var validDays by remember { mutableStateOf("30") }
    val plans = listOf("monthly", "yearly", "lifetime")
    val tNew = t("إنشاء كود ترويج", "Create promo code")
    GlassSheet(onDismiss = onClose, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            Text(t("كود ترويج جديد", "New promo code"), style = Glass.type.title2)
            GlassField(code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' }.take(32) }, t("الكود", "Code"))
            GlassSegmented(listOf(t("شهري", "Monthly"), t("سنوي", "Yearly"), t("مدى الحياة", "Lifetime")), plan, { plan = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassField(days, { days = it.filter(Char::isDigit) }, t("أيام بلس", "Plus days"), Modifier.weight(1f), number = true)
                GlassField(uses, { uses = it.filter(Char::isDigit) }, t("أقصى استخدام", "Max uses"), Modifier.weight(1f), number = true)
                GlassField(validDays, { validDays = it.filter(Char::isDigit) }, t("صالح لمدة (يوم)", "Valid for (days)"), Modifier.weight(1f), number = true)
            }
            SmallButton(t("إنشاء", "Create"), prominent = true, enabled = code.length >= 3) {
                val p = JSONObject().put("plan", plans[plan]).put("days", days.toIntOrNull() ?: 30).put("maxUses", uses.toIntOrNull() ?: 100)
                    .put("expiresAt", System.currentTimeMillis() + (validDays.toLongOrNull() ?: 30) * 86_400_000L).put("active", true)
                s.change(tNew, code) { r, at -> s.backend.call("PUT", "/admin/promos/$code", JSONObject().put("promo", p), r, at); onClose(); null }
            }
        }
    }
}
