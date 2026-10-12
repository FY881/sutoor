#!/usr/bin/env python3
"""Generates res/values/strings_e.xml (Arabic), res/values-en/strings_e.xml and ui/design/DesignStrings.kt (Track E)."""
import re, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
J = os.path.join(ROOT, "app/src/main")
S = {
 "e_hub_title": ("التصميم والأوضاع", "Design & modes"),
 "e_page_themes": ("الثيمات", "Themes"),
 "e_page_custom": ("منشئ الثيمات", "Theme builder"),
 "e_page_icons": ("أيقونة التطبيق", "App icon"),
 "e_page_motion": ("الحركة والاهتزاز", "Motion & haptics"),
 "e_page_modes": ("الأوضاع", "Modes"),
 "e_page_surprises": ("المفاجآت", "Surprises"),
 "e_back": ("رجوع", "Back"),
 "e_custom_sub": ("ألوانك أنت مع فحص تباين تلقائي", "Your own colours with an automatic contrast check"),
 "e_motion_sub": ("تقليب الصفحة، تقليل الحركة، الاهتزازات", "Page turns, reduce motion, haptics"),
 "e_modes_sub": ("التركيز، الليل، الأطفال، القرآن وغيرها", "Focus, night, kids, Quran and more"),
 "e_section_free": ("مجانية", "Free"),
 "e_section_plus": ("مع Plus", "With Plus"),
 "e_section_seasonal": ("موسمية وأيام خاصة (تلقائية)", "Seasonal & special days (automatic)"),
 "e_accent": ("لون التمييز", "Accent colour"),
 "e_accent_auto": ("لون الثيم نفسه", "The theme's own colour"),
 "e_reduce_transparency": ("تقليل الشفافية", "Reduce transparency"),
 "e_reduce_transparency_sub": ("الزجاج يصبح أسطحًا صلبة بنفس الألوان", "Glass becomes solid surfaces in the same colours"),
 "e_seasonal_switch": ("ثيمات موسمية تلقائية", "Automatic seasonal themes"),
 "e_seasonal_sub": ("رمضان والعيد والشتاء — تقترح نفسها مرة واحدة", "Ramadan, Eid and winter — suggested once"),
 "e_plus_locked": ("متاح مع سطور Plus", "Available with Sutoor Plus"),
 "e_material_you": ("ألوان ديناميكية من خلفية الهاتف", "Dynamic colours from your wallpaper"),
 "e_custom_page_bg": ("الصفحة", "Page"),
 "e_custom_text": ("النص", "Text"),
 "e_custom_link": ("الروابط", "Links"),
 "e_custom_selection": ("التحديد", "Selection"),
 "e_custom_accent": ("التمييز", "Accent"),
 "e_custom_glass": ("الزجاج", "Glass"),
 "e_custom_mesh": ("الشبكة", "Mesh"),
 "e_custom_lightness": ("الإضاءة", "Lightness"),
 "e_custom_saturation": ("التشبّع", "Saturation"),
 "e_custom_contrast": ("التباين %1$s:1", "Contrast %1$s:1"),
 "e_custom_ok": ("يجتاز معيار WCAG AA", "Passes WCAG AA"),
 "e_custom_fail": ("تباين النص أقل من 4.5:1 — لا يمكن الحفظ", "Text contrast below 4.5:1 — can't save"),
 "e_custom_fix": ("إصلاح تلقائي", "Auto-fix"),
 "e_custom_counterpart": ("نسخة داكنة/فاتحة", "Dark/light version"),
 "e_custom_save": ("حفظ واستخدام", "Save & use"),
 "e_custom_saved": ("تم الحفظ وتطبيق ثيمك", "Saved and applied"),
 "e_custom_export": ("تصدير (نسخ JSON)", "Export (copy JSON)"),
 "e_custom_import": ("استيراد من الحافظة", "Import from clipboard"),
 "e_custom_imported": ("تم استيراد الثيم", "Theme imported"),
 "e_custom_import_bad": ("لا يوجد ثيم صالح في الحافظة", "No valid theme in the clipboard"),
 "e_custom_sample_ar": ("الكتاب صديقٌ لا يخون، ورفيقٌ لا يملّ، وبستانٌ تحمله في جيبك.", "الكتاب صديقٌ لا يخون، ورفيقٌ لا يملّ، وبستانٌ تحمله في جيبك."),
 "e_custom_sample_en": ("A reader lives a thousand lives before he dies.", "A reader lives a thousand lives before he dies."),
 "e_icon_note": ("قد يستغرق المشغّل لحظات حتى يحدّث الأيقونة.", "The launcher may take a moment to refresh the icon."),
 "e_motion_reduce": ("تقليل الحركة", "Reduce motion"),
 "e_motion_reduce_sub": ("كل الحركات تصبح تلاشيًا قصيرًا", "Every motion becomes a short fade"),
 "e_motion_haptics": ("الاهتزازات", "Haptics"),
 "e_motion_haptics_sub": ("نبضة للعلامة والاقتباس، ونمط نجاح للإنجاز", "A pulse for bookmarks and quotes, a success pattern for milestones"),
 "e_motion_haptic_page": ("نقرة خفيفة عند تقليب الصفحة", "Light tick on page turn"),
 "e_motion_rim": ("الحافة الضوئية تتبع ميل الجهاز", "Rim light follows device tilt"),
 "e_motion_cover": ("الخلفية تتلوّن بغلاف الكتاب", "Background takes the book cover's colours"),
 "e_motion_pageturn": ("حركة تقليب الصفحة", "Page-turn animation"),
 "e_turn_slide": ("انزلاق", "Slide"),
 "e_turn_fade": ("تلاشٍ", "Fade"),
 "e_turn_curl": ("التفاف ✦", "Curl ✦"),
 "e_turn_none": ("بلا", "None"),
 "e_motion_pageturn_sub": ("التفاف الورق (Plus) يبدأ من الحافة اليسرى في الكتب العربية كالكتاب الحقيقي.", "Paper curl (Plus) starts from the left edge in Arabic books, like a real book."),
 "e_mode_restore_note": ("كل وضع حزمة إعدادات مؤقتة؛ تعود إعداداتك كما كانت عند الخروج.", "Each mode is a temporary bundle of settings; yours come back exactly when you leave."),
 "e_mode_exit_all": ("إنهاء كل الأوضاع", "End all modes"),
 "e_focus_minutes": ("%1$d دقيقة", "%1$d min"),
 "e_focus_left": ("متبقٍ %1$s", "%1$s left"),
 "e_kids_exit_title": ("الخروج من وضع الأطفال", "Leave kids mode"),
 "e_kids_exit_q": ("للمتابعة: كم يساوي %1$s؟", "To continue: what is %1$s?"),
 "e_kids_limit": ("حد يومي (دقائق)", "Daily limit (min)"),
 "e_night_auto": ("تلقائي من 7 مساءً حتى 6 صباحًا", "Automatic from 7 pm to 6 am"),
 "e_quran_auto": ("تفعيل تلقائي عند اكتشاف نص قرآني", "Turn on automatically for Quranic text"),
 "e_ramadan_plan": ("ختمة رمضان: %1$d صفحة يوميًا", "Ramadan khatma: %1$d pages a day"),
 "e_ok": ("موافق", "OK"),
 "e_cancel": ("إلغاء", "Cancel"),
 "e_dismiss": ("إغلاق", "Close"),
 "e_sp_master": ("كل المفاجآت", "All surprises"),
 "e_sp_master_sub": ("محلية تمامًا، بلا إشعارات ملحّة ولا ضغط", "Fully on device, no nagging notifications, no pressure"),
 "e_sp_preview": ("معاينة", "Preview"),
 "e_amb_title": ("أصوات محيطة", "Ambient sounds"),
 "e_amb_volume": ("مستوى الصوت", "Volume"),
 "e_amb_blocked": ("غير متاحة في وضع احترام القرآن", "Not available in Quran-respect mode"),
 "e_amb_rain": ("مطر", "Rain"),
 "e_amb_library": ("مكتبة هادئة", "Quiet library"),
 "e_amb_fireplace": ("مدفأة", "Fireplace"),
 "e_amb_waves": ("موج", "Waves"),
 "e_finish_title": ("أنهيت الكتاب!", "You finished the book!"),
 "e_finish_minutes": ("%1$d دقيقة", "%1$d minutes"),
 "e_finish_sessions": ("%1$d جلسة", "%1$d sessions"),
 "e_finish_rate": ("قيّم الكتاب بلمسة", "Rate it with one tap"),
 "e_finish_dua": ("اللهم ارحمني بالقرآن، واجعله لي إمامًا ونورًا وهدىً ورحمة.", "O Allah, make the Quran a guide, a light and a mercy for me."),
 "e_badge_title": ("%1$d يومًا من القراءة", "%1$d days of reading"),
 "e_badge_7": ("بداية جميلة — أسبوع كامل مع الكتب.", "A lovely start — a whole week with books."),
 "e_badge_30": ("شهر من القراءة؛ عادة تكبر بهدوء.", "A month of reading — a habit growing quietly."),
 "e_badge_100": ("مئة يوم! القراءة صارت جزءًا منك.", "A hundred days! Reading is part of you now."),
 "e_badge_365": ("سنة كاملة من السطور. شكرًا لأنك قرأت.", "A whole year of lines. Thank you for reading."),
 "e_thousand": ("ألف صفحة معك", "A thousand pages together"),
 "e_thousand_sub": ("شكرًا لأنك اخترت سطور رفيقًا للقراءة.", "Thank you for reading with Sutoor."),
 "e_recap_title": ("حصادك القرائي %1$s", "Your reading year %1$s"),
 "e_recap_books": ("كتب أنهيتها", "Books finished"),
 "e_recap_hours": ("ساعات قراءة", "Hours of reading"),
 "e_recap_streak": ("أطول سلسلة (أيام)", "Longest streak (days)"),
 "e_recap_author": ("أكثر مؤلف قرأت له", "Most-read author"),
 "e_recap_quote": ("اقتباس السنة", "Quote of the year"),
 "e_past_title": ("رسالة من الماضي", "A letter from the past"),
 "e_past_sub": ("قبل سنة حفظت هذا من الكتاب:", "A year ago you saved this from this book:"),
 "e_comeback": ("اشتقنا لهذا الكتاب", "We missed this book"),
 "e_seasonal_suggest_title": ("ثيم «%1$s» متاح", "The “%1$s” theme is here"),
 "e_seasonal_suggest_body": ("لمسات خفيفة تناسب الموسم، ويمكنك إيقافها متى شئت.", "Light seasonal touches you can turn off any time."),
 "e_try": ("جرّبه", "Try it"),
 "e_not_now": ("ليس الآن", "Not now"),
 "e_day_book": ("يوم الكتاب العالمي سعيد!", "Happy World Book Day!"),
 "e_day_arabic": ("يوم اللغة العربية سعيد!", "Happy Arabic Language Day!"),
 "e_egg_thanks_title": ("شكرًا للمصادر المفتوحة", "Thank you, open source"),
 "e_about_tagline": ("سطور — قارئ كتب بالعربية أولًا", "Sutoor — an Arabic-first book reader"),
 "e_sample_quote": ("ليس المهم كم كتابًا قرأت، بل كم كتابًا قرأك.", "It is not how many books you read, but how many books read you."),
 "e_settings_row": ("التصميم والثيمات والأوضاع", "Design, themes & modes"),
 "e_settings_row_sub": ("24 ثيمًا، الأيقونات، الأوضاع والمفاجآت", "24 themes, icons, modes & surprises"),
 "e_tile_focus": ("تركيز سطور", "Sutoor focus"),
 "e_tile_night": ("ليل سطور", "Sutoor night"),
 "e_qod_channel": ("اقتباس اليوم", "Quote of the day"),
 "e_qod_empty": ("احفظ اقتباسات من كتبك لتظهر هنا كل يوم.", "Save quotes from your books and one will appear here each day."),
 "e_qod_notify": ("إشعار صباحي في وقت تختاره", "A morning notification at a time you choose"),
}
MODES = {
 "focus": ("التركيز", "Focus", "يخفي الأشرطة، سطر تركيز، ومؤقت جلسة 25/45 دقيقة", "Hides bars, a focus line and a 25/45-minute session timer"),
 "night": ("الليل / AMOLED", "Night / AMOLED", "أسود تام، ضوء دافئ وسطوع منخفض", "Pure black, warm light and low brightness"),
 "kids": ("الأطفال", "Kids", "رفوف الأطفال، خط كبير، ثيم ودود، بلا ذكاء اصطناعي ولا روابط", "Kids shelves, big text, a friendly theme, no AI or links"),
 "study": ("المذاكرة", "Study", "اقتباس + ملاحظة أولًا، لوحة ملاحظات وبطاقات مراجعة", "Quote + note first, a notes panel and review cards"),
 "quran": ("احترام القرآن", "Quran respect", "خط أميري، بلا ذكاء اصطناعي ولا حركات ولا أصوات", "Amiri font, no AI, no animations, no sounds"),
 "commute": ("التنقّل / يد واحدة", "Commute / one hand", "تقليب من النصف السفلي وأزرار في متناول الإبهام", "Turn pages from the lower half, buttons within thumb reach"),
 "ramadan": ("رمضان", "Ramadan", "ثيم رمضان وخطة ختمة بالتاريخ الهجري", "Ramadan theme and a khatma plan by Hijri date"),
 "exam": ("الامتحان", "Exam", "عد تنازلي وخطة صفحات يومية وتركيز تلقائي", "Countdown, a daily page plan and automatic focus"),
 "audiobook": ("الكتاب الصوتي", "Audiobook", "مشغّل كبير ومؤقت نوم وتخطٍّ ±30ث", "A big player, sleep timer and ±30 s skips"),
 "bedtime": ("قبل النوم", "Bedtime", "ضوء دافئ قوي وسطوع أدنى ومطر خافت", "Strong warm light, lowest brightness and soft rain"),
 "learner": ("المتعلّم", "Learner", "معانٍ بين السطور وقاموس بلمسة وبطاقات SRS", "Meanings between lines, one-tap dictionary and SRS cards"),
}
SURPRISES = {
 "finish": ("احتفال إنهاء الكتاب", "Finishing a book", "قصاصات زجاجية خفيفة وبطاقة المدة وأجمل اقتباس", "Light glass confetti and a card with time and best quote"),
 "streak": ("أوسمة السلسلة", "Streak badges", "7/30/100/365 يومًا؛ السلسلة تُجمَّد ولا تنكسر", "7/30/100/365 days; streaks freeze instead of breaking"),
 "thousand": ("أول ألف صفحة", "First 1000 pages", "بطاقة صغيرة مرة واحدة", "A small card, once"),
 "recap": ("حصاد السنة", "Year recap", "5 بطاقات في آخر السنة الميلادية أو الهجرية", "5 cards at the end of the Gregorian or Hijri year"),
 "quote_day": ("اقتباس اليوم", "Quote of the day", "من اقتباساتك أنت فقط", "Only from your own quotes"),
 "from_past": ("رسالة من الماضي", "A letter from the past", "أول اقتباس حفظته عند فتح كتاب بعد سنة", "Your first quote when you reopen a book after a year"),
 "quote_cards": ("بطاقات اقتباس للمشاركة", "Quote cards", "قوالب بخطوط عربية جميلة وألوان الثيم", "Templates with beautiful Arabic fonts and theme colours"),
 "ambience": ("أصوات محيطة", "Ambient sounds", "مطر ومكتبة ومدفأة وموج — مولّدة على الجهاز", "Rain, library, fireplace, waves — generated on device"),
 "seasonal": ("ثيمات موسمية", "Seasonal themes", "رمضان والعيد والشتاء، تقترح نفسها مرة", "Ramadan, Eid and winter, suggested once"),
 "cover_tint": ("خلفية بلون الغلاف", "Cover-tinted background", "ألوان الخلفية من غلاف الكتاب الحالي", "Background colours from the current cover"),
 "greeting": ("تحية حسب الوقت", "Time-of-day greeting", "سطر «صباح الخير/مساء الخير» أعلى المكتبة", "A good-morning/evening line above the library"),
 "comeback": ("الكتاب الذي عاد", "The book that came back", "«اشتقنا لهذا الكتاب» بعد 30 يومًا، مرة", "“We missed this book” after 30 days, once"),
 "gen_cover": ("غلاف مولّد جميل", "Beautiful generated covers", "غلاف طباعي أنيق لكل كتاب بلا غلاف", "An elegant typographic cover for coverless books"),
 "last_ten": ("العشر الأواخر", "The last ten nights", "تغيير لطيف في ألوان رمضان وخطة مضاعفة اختيارية", "A gentle Ramadan palette shift and an optional doubled plan"),
 "eggs": ("بيض عيد الفصح", "Easter eggs", "ابحث عن «سطور»، واضغط الشعار 7 مرات", "Search “Sutoor”, tap the logo 7 times"),
 "page_sound": ("صوت تقليب الورق", "Paper page sound", "صوت ناعم عند التقليب (مطفأ افتراضيًا)", "A soft sound on page turns (off by default)"),
 "days": ("أيام الكتاب واللغة العربية", "Book & Arabic days", "بطاقة وثيم ليوم 23 أبريل و18 ديسمبر", "A card and theme on 23 April and 18 December"),
}
ICONS = {"original": ("سطور الأصلية", "Sutoor original"), "petrol": ("بترولية", "Petrol"), "night": ("ليلية", "Night"), "paper": ("ورقية", "Paper"),
 "glass": ("زجاجية", "Glass"), "andalus": ("أندلس", "Andalus"), "lapis": ("لازورد", "Lapis"), "kufi": ("خط كوفي", "Kufic"),
 "mono": ("بسيطة أحادية", "Minimal mono"), "ramadan": ("رمضان", "Ramadan"), "dawn": ("فجر", "Dawn")}
# themes + accents from AppThemes.kt
src = open(os.path.join(J, "java/app/sutoor/reader/ui/design/AppThemes.kt"), encoding="utf-8").read()
THEMES = {m.group(1): (m.group(2), m.group(3)) for m in re.finditer(r'AppThemeSpec\("(\w+)", \d+, "([^"]*)", "([^"]*)"', src)}
THEMES["system"] = ("النظام (Material You)", "System (Material You)")
ACC = {m.group(1): (m.group(2), m.group(3)) for m in re.finditer(r'AccentSpec\("(\w+)", "([^"]*)", "([^"]*)"', src)}
for k, v in THEMES.items(): S[f"e_theme_{k}"] = v
for k, v in ACC.items(): S[f"e_accent_{k}"] = v
for k, v in ICONS.items(): S[f"e_icon_{k}"] = v
for k, (a, e, ad, ed) in MODES.items(): S[f"e_mode_{k}"] = (a, e); S[f"e_mode_{k}_desc"] = (ad, ed)
for k, (a, e, ad, ed) in SURPRISES.items(): S[f"e_sp_{k}"] = (a, e); S[f"e_sp_{k}_desc"] = (ad, ed)
for k in ["rain", "library", "fireplace", "waves"]: pass

def esc(s):
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "\\'").replace('"', '\\"')
    if s.startswith("@") or s.startswith("?"): s = "\\" + s
    return s

def write(path, idx):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- [track-e] generated by tools/strings_e.py — do not edit by hand -->\n<resources>\n')
        for k, v in S.items():
            fmt = "%1$" in v[idx]
            f.write(f'    <string name="{k}"{"" if fmt or "%" not in v[idx] else " formatted=\"false\""}>{esc(v[idx])}</string>\n')
        f.write("</resources>\n")

write(os.path.join(J, "res/values/strings_e.xml"), 0)
write(os.path.join(J, "res/values-en/strings_e.xml"), 1)

def when(name, prefix, keys, default):
    lines = "\n".join(f'        "{k}" -> R.string.{prefix}{k}' for k in keys)
    return f"    fun {name}(id: String): Int = when (id) {{\n{lines}\n        else -> R.string.{default}\n    }}\n"
kt = "package app.sutoor.reader.ui.design\n\nimport app.sutoor.reader.R\n\n/** [track-e] generated by tools/strings_e.py — id → string resource for theme/accent/icon/mode/surprise names. */\nobject DesignStrings {\n"
kt += when("theme", "e_theme_", THEMES, "e_theme_teal")
kt += when("accent", "e_accent_", ACC, "e_accent_auto")
kt += when("icon", "e_icon_", ICONS, "e_icon_original")
kt += when("mode", "e_mode_", MODES, "e_mode_focus")
kt += "    fun modeDesc(id: String): Int = when (id) {\n" + "\n".join(f'        "{k}" -> R.string.e_mode_{k}_desc' for k in MODES) + "\n        else -> R.string.e_mode_focus_desc\n    }\n"
kt += when("surprise", "e_sp_", SURPRISES, "e_sp_finish")
kt += "    fun surpriseDesc(id: String): Int = when (id) {\n" + "\n".join(f'        "{k}" -> R.string.e_sp_{k}_desc' for k in SURPRISES) + "\n        else -> R.string.e_sp_finish_desc\n    }\n"
kt += when("ambient", "e_amb_", ["rain", "library", "fireplace", "waves"], "e_amb_rain")
kt += "}\n"
open(os.path.join(J, "java/app/sutoor/reader/ui/design/DesignStrings.kt"), "w", encoding="utf-8").write(kt)
print(len(S), "strings")
