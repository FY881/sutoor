package app.sutoor.reader.ui.design

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import app.sutoor.reader.R

/**
 * #139 / §3.5 — 10 launcher icons via activity-alias (4 Free, 6 Plus). All adaptive, with a monochrome layer for
 * Android 13 themed icons, drawn as original vectors for Sutoor (res/drawable/ic_e_*). Exactly one alias is enabled.
 * [bgColor]/[bgRes] + [fgRes] let Compose draw an in-app preview (painterResource can't load adaptive-icon XML).
 */
data class AppIconSpec(
    val id: String, val alias: String, val nameAr: String, val nameEn: String, val tier: Tier,
    val fgRes: Int, val bgColor: Int = 0, val bgRes: Int = 0,
) {
    fun name(ar: Boolean) = if (ar) nameAr else nameEn
}

object AppIcons {
    private const val PKG = "app.sutoor.reader"
    val all = listOf(
        // the current brand icon (open book of «سطور» lines on ink teal) stays the default and is not redrawn
        AppIconSpec("original", "$PKG.IconOriginal", "سطور الأصلية", "Sutoor original", Tier.FREE, R.drawable.ic_launcher_foreground, bgColor = 0xFF0F4C5C.toInt()),
        // «س» gold on petrol, §3.5 #1 artwork, offered as "Petrol" next to the brand icon
        AppIconSpec("petrol", "$PKG.IconPetrol", "بترولية", "Petrol", Tier.FREE, R.drawable.ic_e_fg_night, bgColor = 0xFF005C75.toInt()),
        AppIconSpec("night", "$PKG.IconNight", "ليلية", "Night", Tier.FREE, R.drawable.ic_e_fg_night, bgColor = 0xFF000000.toInt()),
        AppIconSpec("paper", "$PKG.IconPaper", "ورقية", "Paper", Tier.FREE, R.drawable.ic_e_fg_paper, bgColor = 0xFFF7DFC6.toInt()),
        AppIconSpec("glass", "$PKG.IconGlass", "زجاجية", "Glass", Tier.FREE, R.drawable.ic_e_fg_glass, bgRes = R.drawable.ic_e_bg_glass),
        AppIconSpec("andalus", "$PKG.IconAndalus", "أندلس", "Andalus", Tier.PLUS, R.drawable.ic_e_fg_andalus, bgColor = 0xFF062A22.toInt()),
        AppIconSpec("lapis", "$PKG.IconLapis", "لازورد", "Lapis", Tier.PLUS, R.drawable.ic_e_fg_lapis, bgColor = 0xFF0B1B3F.toInt()),
        AppIconSpec("kufi", "$PKG.IconKufi", "خط كوفي", "Kufic", Tier.PLUS, R.drawable.ic_e_fg_kufi, bgColor = 0xFF0F4C5C.toInt()),
        AppIconSpec("mono", "$PKG.IconMono", "بسيطة أحادية", "Minimal mono", Tier.PLUS, R.drawable.ic_e_fg_mono, bgColor = 0xFF1F2326.toInt()),
        AppIconSpec("ramadan", "$PKG.IconRamadan", "رمضان", "Ramadan", Tier.PLUS, R.drawable.ic_e_fg_ramadan, bgColor = 0xFF0E1A2B.toInt()),
        AppIconSpec("dawn", "$PKG.IconDawn", "فجر", "Dawn", Tier.PLUS, R.drawable.ic_e_fg_dawn, bgRes = R.drawable.ic_e_bg_dawn),
    )

    val ids get() = all.map { it.id }

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()

    /** Which aliases to enable/disable for [id] (pure → unit-tested). */
    fun states(id: String): Map<String, Boolean> { val chosen = byId(id); return all.associate { it.alias to (it.alias == chosen.alias) } }

    /** Switches the launcher icon. Plus icons need Plus; returns false when refused. The launcher may take a moment to refresh. */
    fun apply(context: Context, id: String): Boolean {
        val spec = byId(id)
        if (spec.tier == Tier.PLUS && !PlusAccess.isPlus()) return false
        val pm = context.packageManager
        // enable the new one first so the app is never without a launcher entry
        val ordered = states(spec.id).entries.sortedByDescending { it.value }
        for ((alias, on) in ordered) {
            runCatching {
                pm.setComponentEnabledSetting(ComponentName(context.packageName, alias),
                    if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP)
            }
        }
        DesignPrefs.get(context).update { it.copy(appIcon = spec.id) }
        return true
    }
}
