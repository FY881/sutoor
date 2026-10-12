package app.sutoor.admin.data

import app.sutoor.admin.net.Backend
import app.sutoor.admin.net.BackendException
import app.sutoor.admin.net.Canonical
import app.sutoor.admin.security.DeviceKey
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Offline / demo mode: an in-memory emulator of work/backend with SAMPLE data, so the whole admin app can be explored
 * and tested without any server or account. Same routes, same JSON shapes, same hash-chained audit log + rollback,
 * same agent-draft → owner-approval flow. Nothing here ever reaches real users.
 */
class DemoBackend(private val deviceId: String, private val publicKey: String) : Backend {
    override val demo = true
    companion object { /** 0 in screenshot tests so loads settle in one frame. */ @Volatile var latencyMs = 180L }
    private val docs = HashMap<String, LinkedHashMap<String, JSONObject>>()
    private val audit = ArrayList<JSONObject>()
    private val day = 86_400_000L
    private fun now() = System.currentTimeMillis()
    private fun coll(c: String) = docs.getOrPut(c) { LinkedHashMap() }
    private fun get(c: String, id: String) = coll(c)[id]?.let { JSONObject(it.toString()) }
    private fun list(c: String) = coll(c).values.reversed().map { JSONObject(it.toString()) }

    init { seed() }

    // ------------------------------------------------------------------ audit chain (same algorithm as core.ts)
    private fun append(actor: String, action: String, c: String?, id: String?, reason: String, before: JSONObject?, after: JSONObject?, ref: Int? = null): Int {
        val seq = audit.size + 1
        val prev = audit.lastOrNull()?.getString("hash") ?: "GENESIS"
        val ts = now()
        val b = before?.let { Canonical.of(it) }
        val a = after?.let { Canonical.of(it) }
        val body = linkedMapOf<String, Any?>("seq" to seq, "ts" to ts, "actor" to actor, "action" to action, "coll" to c, "docId" to id, "reason" to reason, "before" to b, "after" to a, "ref" to ref)
        val hash = DeviceKey.sha256Hex(prev + "|" + Canonical.of(body))
        audit += JSONObject().put("seq", seq).put("ts", ts).put("actor", actor).put("action", action).put("coll", c ?: JSONObject.NULL).put("docId", id ?: JSONObject.NULL)
            .put("reason", reason).put("beforeS", b ?: JSONObject.NULL).put("afterS", a ?: JSONObject.NULL).put("ref", ref ?: JSONObject.NULL).put("prev", prev).put("hash", hash)
        return seq
    }

    private fun mutate(actor: String, action: String, c: String, id: String, after: JSONObject?, reason: String, ref: Int? = null): Int {
        val before = get(c, id)
        if (after == null) coll(c).remove(id) else { coll(c).remove(id); coll(c)[id] = JSONObject(after.toString()) }
        return append(actor, action, c, id, reason, before, after, ref)
    }

    private fun verifyChain(): JSONObject {
        var prev = "GENESIS"
        for (e in audit) {
            val body = linkedMapOf<String, Any?>("seq" to e.getInt("seq"), "ts" to e.getLong("ts"), "actor" to e.getString("actor"), "action" to e.getString("action"),
                "coll" to e.opt("coll").takeIf { it != JSONObject.NULL }, "docId" to e.opt("docId").takeIf { it != JSONObject.NULL }, "reason" to e.getString("reason"),
                "before" to e.opt("beforeS").takeIf { it != JSONObject.NULL }, "after" to e.opt("afterS").takeIf { it != JSONObject.NULL }, "ref" to e.opt("ref").takeIf { it != JSONObject.NULL })
            val h = DeviceKey.sha256Hex(prev + "|" + Canonical.of(body))
            if (e.getString("prev") != prev || e.getString("hash") != h) return JSONObject().put("ok", false).put("count", audit.size).put("brokenAt", e.getInt("seq"))
            prev = e.getString("hash")
        }
        return JSONObject().put("ok", true).put("count", audit.size).put("head", prev)
    }

    private fun auditOut(e: JSONObject) = JSONObject(e.toString()).apply {
        put("before", (opt("beforeS") as? String)?.let { JSONObject(it) } ?: JSONObject.NULL)
        put("after", (opt("afterS") as? String)?.let { JSONObject(it) } ?: JSONObject.NULL)
        remove("beforeS"); remove("afterS")
    }

    // ------------------------------------------------------------------ sample data
    private fun seed() {
        val t = now()
        coll("devices")[deviceId] = JSONObject().put("id", deviceId).put("publicKey", publicKey).put("label", "هذا الجهاز (تجريبي)").put("createdAt", t).put("revoked", false)
        append("pairing", "device.pair", "devices", deviceId, "demo: this device paired", null, get("devices", deviceId))
        coll("config")["global"] = defaultConfig()
        coll("plus")["global"] = JSONObject().put("trialDays", 7).put("billingLive", false).put("prices", JSONObject()
            .put("EG", JSONObject().put("monthly", 49).put("yearly", 349).put("lifetime", 699).put("currency", "EGP"))
            .put("US", JSONObject().put("monthly", 2.99).put("yearly", 19.99).put("lifetime", 39.99).put("currency", "USD")))
        mutate("owner:demo", "version.upsert", "versions", "old-builds", JSONObject().put("id", "old-builds").put("action", "warn").put("minVc", 1).put("maxVc", 3)
            .put("messageAr", "يتوفر إصدار أحدث من سطور بإصلاحات مهمة.").put("messageEn", "A newer Sutoor is available with important fixes.").put("url", "https://play.google.com/store/apps/details?id=app.sutoor.reader")
            .put("rolloutPct", 100).put("changelogAr", "").put("changelogEn", "").put("enabled", true), "demo: nudge old versions")
        mutate("owner:demo", "version.upsert", "versions", "vc4-crash", JSONObject().put("id", "vc4-crash").put("action", "force").put("minVc", 4).put("maxVc", 4)
            .put("messageAr", "هذا الإصدار به خلل في فتح ملفات MOBI، حدّث الآن.").put("messageEn", "This build fails on MOBI files, please update.").put("url", JSONObject.NULL)
            .put("rolloutPct", 100).put("changelogAr", "إصلاح فتح MOBI").put("changelogEn", "MOBI fix").put("enabled", true), "demo: broken converter build")
        mutate("owner:demo", "broadcast.upsert", "broadcasts", "welcome", broadcast("welcome", "live", "banner", "أهلًا بك في سطور", "Welcome to Sutoor", "اقرأ كل صيغ الكتب بالعربية، بلا إعلانات.", "Read every book format, no ads.", JSONObject().put("langs", JSONArray())), "demo: welcome banner")
        mutate("owner:demo", "broadcast.upsert", "broadcasts", "plus-intro", broadcast("plus-intro", "draft", "card", "سطور بلس", "Sutoor Plus", "مزامنة وإحصاءات وثيمات أكثر.", "Sync, stats and more themes.", JSONObject().put("tiers", JSONArray().put("free"))), "demo: plus card draft")
        val names = listOf("u_1001" to "reader.one@example.com", "u_1002" to "noura.demo@example.com", "u_1003" to "ahmed.demo@example.com", "u_1004" to "sara.demo@example.com", "u_1005" to "test.user@example.com", "u_1006" to "kareem.demo@example.com")
        names.forEachIndexed { i, (id, email) ->
            coll("users")[id] = JSONObject().put("id", id).put("email", email).put("tier", if (i % 3 == 0) "plus" else "free").put("devices", 1 + i % 2)
                .put("lastSeen", t - i * 7 * 3_600_000L).put("syncBytes", (i + 1) * 812_345L).put("suspended", i == 4).put("suspendReason", if (i == 4) "spam reports" else JSONObject.NULL).put("sessionsEpoch", 0)
        }
        coll("memberships")["u_1001"] = JSONObject().put("userId", "u_1001").put("plan", "yearly").put("until", t + 200 * day).put("source", "play")
        coll("memberships")["u_1004"] = JSONObject().put("userId", "u_1004").put("plan", "lifetime").put("until", JSONObject.NULL).put("source", "admin")
        coll("promos")["LAUNCH50"] = JSONObject().put("code", "LAUNCH50").put("plan", "monthly").put("days", 30).put("maxUses", 500).put("used", 37).put("expiresAt", t + 30 * day).put("active", true)
        coll("grants")["grant_demo_health"] = JSONObject().put("id", "grant_demo_health").put("agent", "health").put("scopes", JSONArray(listOf("draft:broadcast", "draft:flag", "read:dashboard")))
            .put("exp", t + 6 * day).put("issuedAt", t - day).put("deviceId", deviceId).put("revoked", false).put("note", "demo").put("createdAt", t - day)
        createDraft("agent:health", "grant_demo_health", "flag", JSONObject().put("flag", "converters").put("value", false),
            "فشل فتح ملفات MOBI ارتفع إلى 63 اليوم مقابل متوسط 6 يوميًا. اقتراح: إيقاف المحوّلات مؤقتًا حتى ينزل إصلاح (EPUB وPDF لا يتأثران).")
    }

    private fun defaultConfig() = JSONObject()
        .put("maintenance", JSONObject().put("on", false).put("messageAr", "").put("messageEn", "").put("until", JSONObject.NULL))
        .put("flags", JSONObject().put("ai", true).put("sync", true).put("ocr", true).put("ttsVoices", true).put("broadcasts", true).put("converters", true).put("metrics", true).put("dictionary", true))
        .put("overrides", JSONArray()).put("minSupportedVc", 1).put("latestVc", 6).put("configTtlSec", 3600)

    private fun broadcast(id: String, status: String, style: String, tAr: String, tEn: String, bAr: String, bEn: String, target: JSONObject) = JSONObject()
        .put("id", id).put("status", status).put("style", style).put("titleAr", tAr).put("titleEn", tEn).put("bodyAr", bAr).put("bodyEn", bEn)
        .put("ctaLabel", JSONObject.NULL).put("ctaUrl", JSONObject.NULL).put("startAt", JSONObject.NULL).put("endAt", JSONObject.NULL).put("target", target)

    private fun createDraft(actor: String, grantId: String?, kind: String, payload: JSONObject, rationale: String): JSONObject {
        val id = "d_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val d = JSONObject().put("id", id).put("kind", kind).put("payload", payload).put("rationale", rationale).put("agent", actor).put("grantId", grantId ?: JSONObject.NULL).put("status", "pending").put("createdAt", now())
        mutate(actor, "draft.create", "drafts", id, d, "agent draft ($kind)")
        return d
    }

    // ------------------------------------------------------------------ dashboard (sample metrics)
    private fun dashboard(): JSONObject {
        val failures = JSONObject().put("mobi", 63).put("djvu", 4).put("docx", 3).put("chm", 2)
        val alerts = JSONArray().put(JSONObject().put("kind", "error_spike").put("key", "fail_mobi").put("today", 63).put("avg7", 6.1))
        val plus = list("memberships").count { it.optString("plan") != "none" && (it.isNull("until") || it.optLong("until") > now()) }
        return JSONObject().put("ok", true).put("ts", now()).put("dau", 1240).put("wau", 5310)
            .put("byVersion", JSONArray().put(JSONObject().put("vc", 6).put("n", 812)).put(JSONObject().put("vc", 5).put("n", 301)).put(JSONObject().put("vc", 4).put("n", 88)).put(JSONObject().put("vc", 3).put("n", 39)))
            .put("opens", JSONObject().put("epub", 2210).put("pdf", 1830).put("mobi", 402).put("fb2", 121).put("docx", 96).put("txt", 77).put("cbz", 40))
            .put("failures", failures).put("ai", JSONObject().put("summarize", 310).put("explain", 522).put("translate", 140))
            .put("syncErrors", 3).put("requestsToday", 18_400).put("plusCount", plus).put("users", coll("users").size).put("alerts", alerts)
            .put("pendingDrafts", list("drafts").count { it.optString("status") == "pending" })
            .put("maintenance", get("config", "global")!!.getJSONObject("maintenance").optBoolean("on"))
            .put("auditHead", JSONObject().put("seq", audit.size).put("hash", audit.lastOrNull()?.getString("hash") ?: ""))
    }

    // ------------------------------------------------------------------ router
    override suspend fun call(method: String, path: String, body: JSONObject?, reason: String?, reauthAt: Long): JSONObject {
        if (latencyMs > 0) delay(latencyMs) // feel like a network call
        val b = body ?: JSONObject()
        val r = (reason ?: b.optString("reason")).trim()
        val actor = "owner:" + deviceId.take(8)
        val isWrite = method != "GET"
        if (isWrite && reauthAt <= 0) throw BackendException(401, "reauth_required", "Re-auth required")
        if (isWrite && r.length < 3 && !path.startsWith("/admin/agents/")) throw BackendException(400, "reason_required", "Reason required")
        val p = path.substringBefore('?')
        val q = path.substringAfter('?', "")
        fun ok() = JSONObject().put("ok", true)
        var m: MatchResult?

        if (p == "/admin/dashboard") return dashboard()
        if (p == "/admin/config" && method == "GET") return ok().put("config", get("config", "global")).put("plus", get("plus", "global"))
        if (p == "/admin/config" && method == "PUT") {
            val next = get("config", "global")!!
            val c = b.getJSONObject("config")
            for (k in listOf("maintenance", "flags", "overrides", "minSupportedVc", "latestVc", "configTtlSec")) if (c.has(k)) next.put(k, c.get(k))
            return ok().put("config", next).put("seq", mutate(actor, "config.update", "config", "global", next, r))
        }
        if (p == "/admin/plus" && method == "PUT") {
            val next = get("plus", "global")!!
            val c = b.getJSONObject("plus")
            for (k in listOf("trialDays", "prices")) if (c.has(k)) next.put(k, c.get(k))
            next.put("billingLive", false)
            return ok().put("plus", next).put("seq", mutate(actor, "plus.update", "plus", "global", next, r))
        }
        if (p == "/admin/versions") return ok().put("rules", JSONArray(list("versions")))
        m = Regex("^/admin/versions/([\\w-]{1,48})$").find(p)
        if (m != null) {
            val id = m.groupValues[1]
            return if (method == "DELETE") ok().put("seq", mutate(actor, "version.delete", "versions", id, null, r))
            else ok().put("seq", mutate(actor, "version.upsert", "versions", id, b.getJSONObject("rule").put("id", id), r))
        }
        if (p == "/admin/broadcasts") return ok().put("broadcasts", JSONArray(list("broadcasts").map {
            val live = it.optString("status") == "live"
            it.put("stats", JSONObject().put("delivered", if (live) 3920 else 0).put("seen", if (live) 2875 else 0).put("clicked", if (live) 214 else 0).put("dismissed", if (live) 640 else 0))
        }))
        m = Regex("^/admin/broadcasts/([\\w-]{1,48})$").find(p)
        if (m != null) {
            val id = m.groupValues[1]
            return if (method == "DELETE") ok().put("seq", mutate(actor, "broadcast.delete", "broadcasts", id, null, r))
            else ok().put("seq", mutate(actor, "broadcast.upsert", "broadcasts", id, b.getJSONObject("broadcast").put("id", id), r))
        }
        if (p == "/admin/users") {
            val query = java.net.URLDecoder.decode(q.substringAfter("q=", "").substringBefore('&'), "UTF-8").lowercase()
            return ok().put("users", JSONArray(list("users").filter { query.isEmpty() || it.getString("id").lowercase().contains(query) || it.optString("email").lowercase().contains(query) }
                .map { it.put("membership", get("memberships", it.getString("id")) ?: JSONObject.NULL) }))
        }
        m = Regex("^/admin/users/([\\w@.+-]{1,96})(?:/(suspend|signout-all|reset-sync))?$").find(p)
        if (m != null) {
            val id = m.groupValues[1]; val op = m.groupValues[2]
            val u = get("users", id) ?: throw BackendException(404, "user_not_found", "User not found")
            return when {
                method == "GET" -> ok().put("user", u).put("membership", get("memberships", id) ?: JSONObject.NULL)
                op == "suspend" -> { val s = b.optBoolean("suspended", true); ok().put("seq", mutate(actor, if (s) "user.suspend" else "user.unsuspend", "users", id, u.put("suspended", s).put("suspendReason", if (s) r else JSONObject.NULL), r)) }
                op == "signout-all" -> ok().put("seq", mutate(actor, "user.signout_all", "users", id, u.put("sessionsEpoch", u.optInt("sessionsEpoch") + 1), r))
                op == "reset-sync" -> ok().put("seq", mutate(actor, "user.reset_sync", "users", id, u.put("syncEpoch", u.optInt("syncEpoch") + 1).put("syncBytes", 0), r))
                method == "DELETE" -> {
                    coll("users").remove(id); coll("memberships").remove(id)
                    ok().put("seq", append(actor, "user.delete", "users", id, r, JSONObject().put("emailHash", DeviceKey.sha256Hex(u.optString("email")).take(16)), null))
                }
                else -> throw BackendException(404, "not_found", "Not found")
            }
        }
        m = Regex("^/admin/memberships/([\\w@.+-]{1,96})$").find(p)
        if (m != null) {
            val id = m.groupValues[1]
            val cur = get("memberships", id) ?: JSONObject().put("userId", id).put("plan", "none").put("until", JSONObject.NULL)
            val op = b.optString("op", "grant")
            val next = if (op == "revoke") JSONObject(cur.toString()).put("plan", "none").put("until", JSONObject.NULL).put("source", "admin") else {
                val plan = b.optString("plan", "monthly").takeIf { it in listOf("monthly", "yearly", "lifetime") } ?: "monthly"
                val days = if (plan == "lifetime") null else b.optLong("days", if (plan == "yearly") 365 else 30).coerceIn(1, 3660)
                val base = if (op == "extend" && !cur.isNull("until") && cur.optLong("until") > now()) cur.optLong("until") else now()
                JSONObject().put("userId", id).put("plan", plan).put("until", days?.let { base + it * day } ?: JSONObject.NULL).put("source", "admin").put("note", b.optString("note"))
            }
            return ok().put("membership", next).put("seq", mutate(actor, "membership.$op", "memberships", id, next, r))
        }
        if (p == "/admin/promos") return ok().put("promos", JSONArray(list("promos")))
        m = Regex("^/admin/promos/([A-Z0-9_-]{3,32})$").find(p)
        if (m != null) {
            val code = m.groupValues[1]
            return if (method == "DELETE") ok().put("seq", mutate(actor, "promo.delete", "promos", code, null, r))
            else ok().put("seq", mutate(actor, "promo.upsert", "promos", code, b.getJSONObject("promo").put("code", code).put("used", get("promos", code)?.optInt("used") ?: 0), r))
        }
        if (p == "/admin/devices") return ok().put("devices", JSONArray(list("devices")))
        m = Regex("^/admin/devices/([A-Za-z0-9_-]{8,64})$").find(p)
        if (m != null && method == "DELETE") {
            val id = m.groupValues[1]
            if (id == deviceId) throw BackendException(400, "cannot_revoke_self", "You cannot revoke the device you are using")
            val d = get("devices", id) ?: throw BackendException(404, "not_found", "Not found")
            return ok().put("seq", mutate(actor, "device.revoke", "devices", id, d.put("revoked", true), r))
        }
        if (p == "/admin/audit") return ok().put("entries", JSONArray(audit.reversed().take(100).map { auditOut(it) })).put("chain", verifyChain())
        m = Regex("^/admin/audit/(\\d+)/rollback$").find(p)
        if (m != null) {
            val e = audit.getOrNull(m.groupValues[1].toInt() - 1) ?: throw BackendException(404, "entry_not_found", "Entry not found")
            val c = e.opt("coll") as? String
            if (c == null || c !in setOf("config", "versions", "broadcasts", "memberships", "promos", "plus", "users") || e.getString("action") == "user.delete")
                throw BackendException(400, "not_rollbackable", "This entry cannot be rolled back")
            val id = e.getString("docId")
            val cur = get(c, id)?.let { Canonical.of(it) }
            if (!b.optBoolean("force") && cur != (e.opt("afterS") as? String)) throw BackendException(409, "changed_since", "Changed since; roll back the newer entry first")
            val restored = (e.opt("beforeS") as? String)?.let { JSONObject(it) }
            return ok().put("restored", restored ?: JSONObject.NULL).put("seq", mutate(actor, "rollback", c, id, restored, r, e.getInt("seq")))
        }
        if (p == "/admin/grants" && method == "GET") return ok().put("grants", JSONArray(list("grants")))
        if (p == "/admin/grants" && method == "POST") {
            val g = b.getJSONObject("grant")
            if (b.optString("ownerSig").length < 40) throw BackendException(401, "bad_grant_signature", "Grant must be owner-signed")
            val doc = JSONObject(g.toString()).put("deviceId", deviceId).put("ownerSig", b.getString("ownerSig")).put("revoked", false).put("createdAt", now())
            val seq = mutate(actor, "grant.create", "grants", g.getString("id"), doc, r)
            return ok().put("grant", doc).put("token", "sgt_" + g.getString("id") + ".DEMO-" + UUID.randomUUID().toString().take(8)).put("seq", seq)
        }
        m = Regex("^/admin/grants/([\\w-]{8,64})$").find(p)
        if (m != null && method == "DELETE") {
            val g = get("grants", m.groupValues[1]) ?: throw BackendException(404, "not_found", "Not found")
            return ok().put("seq", mutate(actor, "grant.revoke", "grants", g.getString("id"), g.put("revoked", true).put("revokedAt", now()), r.ifEmpty { "revoked" }))
        }
        if (p == "/admin/drafts") return ok().put("drafts", JSONArray(list("drafts")))
        m = Regex("^/admin/drafts/([\\w-]{8,64})/(approve|reject)$").find(p)
        if (m != null) {
            val d = get("drafts", m.groupValues[1]) ?: throw BackendException(404, "not_found", "Not found")
            if (d.optString("status") != "pending") throw BackendException(409, "already_decided", "Already decided")
            val approve = m.groupValues[2] == "approve"
            var applied: Any = JSONObject.NULL
            if (approve) {
                val by = "$actor (draft ${d.getString("id")} by ${d.getString("agent")})"
                val pl = d.getJSONObject("payload")
                applied = when (d.getString("kind")) {
                    "broadcast" -> { val id = pl.optString("id").ifEmpty { "b_" + d.getString("id").drop(2) }; JSONObject().put("seq", mutate(by, "broadcast.upsert", "broadcasts", id, JSONObject(pl.toString()).put("id", id), r)) }
                    "version-rule" -> { val id = pl.optString("id").ifEmpty { "r_" + d.getString("id").drop(2) }; JSONObject().put("seq", mutate(by, "version.upsert", "versions", id, JSONObject(pl.toString()).put("id", id).put("enabled", true), r)) }
                    "flag" -> { val c = get("config", "global")!!; c.getJSONObject("flags").put(pl.getString("flag"), pl.getBoolean("value")); JSONObject().put("seq", mutate(by, "config.update", "config", "global", c, r)) }
                    "promo" -> { val code = pl.optString("code").uppercase(); JSONObject().put("seq", mutate(by, "promo.upsert", "promos", code, JSONObject(pl.toString()).put("code", code).put("used", 0).put("active", true), r)) }
                    else -> JSONObject().put("note", "approved text; the owner sends it himself")
                }
            }
            val next = d.put("status", if (approve) "approved" else "rejected").put("decidedAt", now()).put("applied", applied)
            mutate(actor, "draft." + m.groupValues[2], "drafts", next.getString("id"), next, r)
            return ok().put("draft", next)
        }
        m = Regex("^/admin/agents/(health|release|support|growth)/run$").find(p)
        if (m != null) {
            val agent = m.groupValues[1]
            val g = list("grants").firstOrNull { it.optString("agent") == agent && !it.optBoolean("revoked") && it.optLong("exp") > now() }
                ?: throw BackendException(403, "no_active_grant", "Grant this agent first (owner-signed, scoped, expiring).")
            val scopes = g.getJSONArray("scopes").let { a -> (0 until a.length()).map { a.getString(it) } }
            val out = JSONArray()
            when (agent) {
                "health" -> if ("draft:broadcast" in scopes) out.put(createDraft("agent:health", g.getString("id"), "broadcast", broadcast("", "draft", "banner", "نعمل على إصلاح", "Fix on the way", "لاحظنا مشكلة في فتح بعض ملفات MOBI والإصلاح في الطريق.", "Some MOBI files fail to open; a fix is coming.", JSONObject().put("minVc", 4).put("maxVc", 4)).apply { remove("id") }, "ارتفاع فشل MOBI على الإصدار 4."))
                "release" -> if ("draft:version-rule" in scopes) out.put(createDraft("agent:release", g.getString("id"), "version-rule", JSONObject().put("action", "warn").put("minVc", 1).put("maxVc", 4).put("messageAr", "يتوفر إصدار أحدث من سطور.").put("messageEn", "A newer Sutoor is available.").put("rolloutPct", 100), "الإصدارات الأقدم من 5 تتلقى تذكيرًا لطيفًا."))
                "growth" -> if ("draft:broadcast" in scopes) out.put(createDraft("agent:growth", g.getString("id"), "broadcast", broadcast("", "draft", "card", "جرّب سطور بلس 7 أيام", "Try Sutoor Plus for 7 days", "مزامنة بين أجهزتك وإحصاءات قراءة.", "Sync and reading stats.", JSONObject().put("tiers", JSONArray().put("free"))).apply { remove("id") }, "بطاقة لطيفة للمستخدمين المجانيين فقط."))
                "support" -> if ("draft:support-reply" in scopes) out.put(createDraft("agent:support", g.getString("id"), "support-reply", JSONObject().put("question", b.optString("question")).put("replyAr", "أهلًا بك، شكرًا لتواصلك مع سطور. حدّث التطبيق لآخر إصدار، وإن استمرت المشكلة أرسل لنا نوع الملف وإصدار أندرويد.").put("replyEn", "Hi, thanks for contacting Sutoor. Please update to the latest version; if it persists send us the file type and Android version."), "ردّ مقترح؛ أنت تعدّله وترسله بنفسك."))
            }
            return ok().put("agent", agent).put("drafts", out)
        }
        throw BackendException(404, "not_found", "Not found: $p")
    }
}
