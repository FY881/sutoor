#!/usr/bin/env python3
"""Sutoor i18n generator (track C).

Source of truth
  app/src/main/res/values/strings*.xml      default UI language (Arabic) — defines which keys exist and in which file
  app/src/main/res/values-en/strings*.xml   English: the source text translators work from
  tools/i18n/translations/<qualifier>.json  one flat JSON per locale: {"key": "text", "plural_key": {"one": "...", "other": "..."}}

Commands (run from the repo root; pure Python 3, no deps, takes < 2 s):
  python3 tools/i18n/i18n.py build            regenerate every values-<q>/strings*.xml + res/xml/locales_config.xml
                                              + tools/i18n/coverage.json; exits 1 on any placeholder/escaping error
  python3 tools/i18n/i18n.py check            validate translations only (no writes)
  python3 tools/i18n/i18n.py missing <q>      print the English strings <q> still lacks, as JSON ready to translate
  python3 tools/i18n/i18n.py export-en        print every English string as JSON (for a full re-translation)

Rerunnable by the integrator: it walks EVERY values/strings*.xml (strings.xml, strings_a.xml, strings_b.xml, …) and writes
values-<q>/<same file name>. A key without a translation falls back to the English text (never Arabic for a non-Arabic user)
and is counted as missing in coverage.json (feature #184, translation coverage). Strings marked translatable="false" are skipped.
The unit test I18nResourcesTest re-checks the generated XML in CI (placeholders, plural quantities, stray %), so a bad
translation fails the build.
"""
import json, os, re, sys
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "app", "src", "main", "res")
TR = os.path.join(ROOT, "tools", "i18n", "translations")

# (resource qualifier, BCP-47 tag for locales_config / setApplicationLocales, native name, rtl)
LOCALES = [
    ("", "ar", "العربية", True),
    ("en", "en", "English", False),
    ("fr", "fr", "Français", False),
    ("es", "es", "Español", False),
    ("de", "de", "Deutsch", False),
    ("pt-rBR", "pt-BR", "Português (Brasil)", False),
    ("tr", "tr", "Türkçe", False),
    ("ru", "ru", "Русский", False),
    ("in", "id", "Bahasa Indonesia", False),
    ("ms", "ms", "Bahasa Melayu", False),
    ("hi", "hi", "हिन्दी", False),
    ("zh-rCN", "zh-CN", "简体中文", False),
    ("ja", "ja", "日本語", False),
    ("fa", "fa", "فارسی", True),
    ("ur", "ur", "اردو", True),
    ("iw", "he", "עברית", True),
    ("b+ckb", "ckb", "کوردیی ناوەندی", True),
]

# CLDR plural categories Android uses for each language (integers only).
PLURAL_CATS = {
    "ar": {"zero", "one", "two", "few", "many", "other"}, "en": {"one", "other"}, "fr": {"one", "many", "other"},
    "es": {"one", "many", "other"}, "de": {"one", "other"}, "pt": {"one", "many", "other"}, "tr": {"one", "other"},
    "ru": {"one", "few", "many", "other"}, "in": {"other"}, "ms": {"other"}, "hi": {"one", "other"}, "zh": {"other"},
    "ja": {"other"}, "fa": {"one", "other"}, "ur": {"one", "other"}, "iw": {"one", "two", "other"}, "ckb": {"one", "other"},
}

PH = re.compile(r"%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[sdfxXc]|%%|%n")


def lang_of(q):
    return "ar" if q == "" else q.replace("b+", "").split("-")[0]


def placeholders(s):
    return sorted(m.group(0) for m in PH.finditer(s or "") if m.group(0) not in ("%%", "%n"))


def stray_percent(s):
    return re.sub(PH, "", s or "").count("%") > 0


def unescape(t):
    """Android resource text → plain text."""
    if t is None:
        return ""
    t = t.strip()
    if len(t) >= 2 and t[0] == '"' and t[-1] == '"':
        t = t[1:-1]
    out, i = [], 0
    while i < len(t):
        c = t[i]
        if c == "\\" and i + 1 < len(t):
            n = t[i + 1]
            out.append({"n": "\n", "t": "\t"}.get(n, n)); i += 2; continue
        out.append(c); i += 1
    return "".join(out)


def escape(s):
    """Plain text → Android resource text (aapt2 rules)."""
    s = s.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    if s[:1] in ("@", "?"):
        s = "\\" + s
    if s != s.strip() or "  " in s:
        s = '"' + s + '"'
    return s


def read_res(path):
    """→ (ordered list of (kind, name), dict name→str|dict, set of untranslatable names)."""
    order, vals, untr = [], {}, set()
    if not os.path.exists(path):
        return order, vals, untr
    for e in ET.parse(path).getroot():
        name = e.get("name")
        if e.get("translatable") == "false":
            untr.add(name); continue
        if e.tag == "string":
            order.append(("string", name)); vals[name] = unescape("".join(e.itertext()))
        elif e.tag == "plurals":
            order.append(("plurals", name)); vals[name] = {i.get("quantity"): unescape("".join(i.itertext())) for i in e}
    return order, vals, untr


def default_files():
    return sorted(f for f in os.listdir(os.path.join(RES, "values")) if re.fullmatch(r"strings(_[a-z0-9]+)?\.xml", f))


def english():
    en = {}
    for f in default_files():
        en.update(read_res(os.path.join(RES, "values-en", f))[1])
    return en


def load_tr(q):
    p = os.path.join(TR, q + ".json")
    return json.load(open(p, encoding="utf-8")) if os.path.exists(p) else {}


def validate(q, tr, en, defaults):
    errs = []
    lang = lang_of(q)
    for k, v in tr.items():
        if k not in defaults:
            continue  # stale key, ignored (string removed from the app)
        src = en.get(k, defaults[k])
        if isinstance(src, dict):
            if not isinstance(v, dict):
                errs.append(f"{q}:{k} must be a plural object"); continue
            need = PLURAL_CATS.get(lang, {"other"})
            if not need <= set(v):
                errs.append(f"{q}:{k} plural lacks {sorted(need - set(v))}")
            ref = placeholders(src.get("other", ""))
            for qty, text in v.items():
                if stray_percent(text): errs.append(f"{q}:{k}[{qty}] has a stray % (write %%)")
                if qty == "other" and placeholders(text) != ref:
                    errs.append(f"{q}:{k}[other] placeholders {placeholders(text)} != {ref}")
        else:
            if not isinstance(v, str):
                errs.append(f"{q}:{k} must be a string"); continue
            if placeholders(v) != placeholders(src):
                errs.append(f"{q}:{k} placeholders {placeholders(v)} != {placeholders(src)}")
            if stray_percent(v):
                errs.append(f"{q}:{k} has a stray % (write %%)")
    return errs


def build(write=True):
    en = english()
    files = default_files()
    per_file = {f: read_res(os.path.join(RES, "values", f)) for f in files}
    defaults = {}
    for order, vals, _ in per_file.values():
        defaults.update(vals)
    errs, coverage = [], {}
    for q, tag, native, rtl in LOCALES:
        if q in ("", "en"):
            continue
        tr = load_tr(q)
        errs += validate(q, tr, en, defaults)
        missing = [k for k in defaults if k not in tr]
        coverage[tag] = {"qualifier": q, "native": native, "rtl": rtl, "total": len(defaults),
                         "translated": len(defaults) - len(missing), "missing": missing}
        if not write:
            continue
        d = os.path.join(RES, "values-" + q)
        os.makedirs(d, exist_ok=True)
        need = PLURAL_CATS.get(lang_of(q), {"other"})
        for f in files:
            order, _, _ = per_file[f]
            lines = ['<?xml version="1.0" encoding="utf-8"?>',
                     "<!-- GENERATED by tools/i18n/i18n.py from tools/i18n/translations/%s.json — do not edit by hand. -->" % q,
                     "<resources>"]
            for kind, name in order:
                v = tr.get(name, en.get(name, defaults[name]))
                if kind == "string":
                    if isinstance(v, dict): v = v.get("other", "")
                    lines.append('    <string name="%s">%s</string>' % (name, escape(v)))
                else:
                    if not isinstance(v, dict): v = {"other": v}
                    if name not in tr:  # English fallback → map to this language's categories
                        v = {c: v.get(c, v.get("other", "")) for c in need}
                    lines.append('    <plurals name="%s">' % name)
                    for qty in ("zero", "one", "two", "few", "many", "other"):
                        if qty in v:
                            lines.append('        <item quantity="%s">%s</item>' % (qty, escape(v[qty])))
                    lines.append("    </plurals>")
            lines.append("</resources>")
            open(os.path.join(d, f), "w", encoding="utf-8").write("\n".join(lines) + "\n")
    if write:
        lc = ['<?xml version="1.0" encoding="utf-8"?>',
              "<!-- GENERATED by tools/i18n/i18n.py: the 17 UI languages (Android 13+ per-app language). -->",
              '<locale-config xmlns:android="http://schemas.android.com/apk/res/android">']
        lc += ['    <locale android:name="%s"/>' % tag for _, tag, _, _ in LOCALES]
        lc.append("</locale-config>")
        open(os.path.join(RES, "xml", "locales_config.xml"), "w", encoding="utf-8").write("\n".join(lc) + "\n")
        json.dump(coverage, open(os.path.join(ROOT, "tools", "i18n", "coverage.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    for tag, c in coverage.items():
        print("%-6s %3d/%d" % (tag, c["translated"], c["total"]))
    if errs:
        print("\n".join(errs), file=sys.stderr)
        sys.exit(1)


def main():
    cmd = sys.argv[1] if len(sys.argv) > 1 else "build"
    if cmd == "build":
        build(True)
    elif cmd == "check":
        build(False)
    elif cmd == "missing":
        q = sys.argv[2]; tr = load_tr(q); en = english()
        print(json.dumps({k: v for k, v in en.items() if k not in tr}, ensure_ascii=False, indent=0))
    elif cmd == "export-en":
        print(json.dumps(english(), ensure_ascii=False, indent=0))
    else:
        print(__doc__); sys.exit(2)


if __name__ == "__main__":
    main()
