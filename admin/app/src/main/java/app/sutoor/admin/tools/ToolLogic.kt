package app.sutoor.admin.tools

import app.sutoor.admin.net.Canonical
import org.json.JSONArray
import org.json.JSONObject

/** Pure logic behind the Tools screens (JVM-testable, no Android types). */
object ToolLogic {
    val FLAGS = listOf("ai", "sync", "ocr", "ttsVoices", "dictionary", "converters", "broadcasts", "metrics")

    // ------------------------------------------------------------------ #162 overrides
    data class Override(val flag: String, val value: Boolean, val minVc: Int?, val maxVc: Int?, val tier: String?, val note: String = "") {
        fun toJson(): JSONObject = JSONObject().put("flag", flag).put("value", value).put("note", note).apply {
            minVc?.let { put("minVc", it) }; maxVc?.let { put("maxVc", it) }; tier?.let { put("tier", it) }
        }
        /** Same matching rule as publicConfig() in backend/src/core.ts. */
        fun matches(vc: Int, t: String): Boolean = (minVc == null || vc >= minVc) && (maxVc == null || vc <= maxVc) && (tier == null || tier == t)
    }

    fun parseOverrides(a: JSONArray?): List<Override> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        Override(o.optString("flag"), o.optBoolean("value"), if (o.has("minVc") && !o.isNull("minVc")) o.optInt("minVc") else null,
            if (o.has("maxVc") && !o.isNull("maxVc")) o.optInt("maxVc") else null, o.optString("tier").takeIf { it == "free" || it == "plus" }, o.optString("note"))
    }

    /** Validates one new override the way the server will (flag known, range sane). Returns an error key or null. */
    fun validate(o: Override): String? = when {
        o.flag !in FLAGS -> "flag"
        o.minVc != null && o.maxVc != null && o.minVc > o.maxVc -> "range"
        o.minVc != null && o.minVc < 0 -> "range"
        else -> null
    }

    /** Effective flags for one install, mirroring the server: global flags, then each matching override in order. */
    fun resolve(flags: Map<String, Boolean>, overrides: List<Override>, vc: Int, tier: String): Map<String, Boolean> {
        val out = flags.toMutableMap()
        for (o in overrides) if (o.matches(vc, tier)) out[o.flag] = o.value
        return out
    }

    // ------------------------------------------------------------------ #183 experiments
    data class Variant(val name: String, val pct: Int)

    /** "a:50, b:50" → variants; null when invalid (2–6 unique names, 0–100 each, total ≤ 100). */
    fun parseVariants(text: String): List<Variant>? {
        val parts = text.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size !in 2..6) return null
        val v = parts.map { p ->
            val name = p.substringBefore(':').trim().lowercase().filter { it.isLetterOrDigit() || it == '_' }
            val pct = p.substringAfter(':', "").trim().removeSuffix("%").toIntOrNull() ?: return null
            if (name.isEmpty() || name.length > 16 || pct !in 0..100) return null
            Variant(name, pct)
        }
        if (v.map { it.name }.toSet().size != v.size || v.sumOf { it.pct } > 100) return null
        return v
    }

    // ------------------------------------------------------------------ #182 pack manifest
    data class Pack(val id: String, val kind: String, val name: String, val lang: String, val url: String, val sha256: String, val size: Long, val license: String, val source: String = "", val minVc: Int = 0) {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind).put("name", name).put("lang", lang).put("url", url).put("sha256", sha256)
            .put("size", size).put("license", license).put("source", source).put("minVc", minVc)
    }

    fun validatePack(p: Pack): String? = when {
        !Regex("^[a-z0-9._-]{2,48}$").matches(p.id) -> "id"
        p.kind !in listOf("dict", "font", "ocr") -> "kind"
        !p.url.startsWith("https://") || p.url.length > 400 -> "url"
        !Regex("^[0-9a-f]{64}$").matches(p.sha256) -> "sha256"
        p.size <= 0 || p.size >= 500L * 1024 * 1024 -> "size"
        p.license.isBlank() -> "license"
        else -> null
    }

    fun parsePacks(manifest: JSONObject?): List<Pack> {
        val a = manifest?.optJSONArray("packs") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map {
            Pack(it.optString("id"), it.optString("kind"), it.optString("name"), it.optString("lang"), it.optString("url"), it.optString("sha256"), it.optLong("size"), it.optString("license"), it.optString("source"), it.optInt("minVc"))
        }
    }

    /** Manifest exactly as the server normalises it (sanitizeManifest in extra.ts), so the signature matches. */
    fun manifest(version: Int, packs: List<Pack>): JSONObject = JSONObject().put("version", version).put("packs", JSONArray(packs.map { it.toJson() }))

    fun manifestSigningMessage(manifest: JSONObject): String = "SUTOOR-PACKS-v1\n" + Canonical.of(manifest)

    // ------------------------------------------------------------------ #181 signed exports
    fun csvCell(v: String): String = if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    fun auditCsv(entries: List<JSONObject>): String {
        val sb = StringBuilder("seq,ts,actor,action,coll,docId,reason,ref,hash,prev\n")
        for (e in entries.sortedBy { it.optInt("seq") }) {
            sb.append(listOf(e.optInt("seq").toString(), e.optLong("ts").toString(), e.optString("actor"), e.optString("action"), e.optString("coll").takeUnless { e.isNull("coll") } ?: "",
                e.optString("docId").takeUnless { e.isNull("docId") } ?: "", e.optString("reason"), if (e.isNull("ref")) "" else e.optString("ref"), e.optString("hash"), e.optString("prev")).joinToString(",") { csvCell(it) }).append('\n')
        }
        return sb.toString()
    }

    /** Signed envelope: {kind, createdAt, deviceId, publicKey, sha256, sig, payload}. sig = Ed25519 over "SUTOOR-EXPORT-v1\n" + sha256. */
    fun exportSigningMessage(sha256Hex: String) = "SUTOOR-EXPORT-v1\n$sha256Hex"
}
