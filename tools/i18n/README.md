# Sutoor i18n — 17 UI languages

Default resources (`res/values/strings*.xml`) are **Arabic**; `res/values-en/strings*.xml` is the **English source** translators
work from. Every other locale is **generated** — never edit `values-<q>/strings*.xml` by hand.

| Language | qualifier | BCP-47 | RTL |
|---|---|---|---|
| العربية | (default) | ar | ✔ |
| English | en | en | |
| Français, Español, Deutsch, Português (Brasil), Türkçe, Русский | fr, es, de, pt-rBR, tr, ru | same / pt-BR | |
| Bahasa Indonesia, Bahasa Melayu, हिन्दी, 简体中文, 日本語 | in, ms, hi, zh-rCN, ja | id, ms, hi, zh-CN, ja | |
| فارسی, اردو, עברית, کوردیی ناوەندی | fa, ur, iw, b+ckb | fa, ur, he, ckb | ✔ |

## Commands (repo root, Python 3, no deps)
```
python3 tools/i18n/i18n.py build        # regenerate all values-<q>/strings*.xml + res/xml/locales_config.xml + tools/i18n/coverage.json
python3 tools/i18n/i18n.py check        # validate only (exit 1 on placeholder / plural / stray-% errors)
python3 tools/i18n/i18n.py missing fr   # English strings fr still lacks, as JSON → translate → merge into translations/fr.json
python3 tools/i18n/i18n.py export-en    # every English string as JSON
```

## Integrator: after merging tracks A–F
1. Each track adds `values/strings_<x>.xml` (Arabic) + `values-en/strings_<x>.xml` (English).
2. Run `python3 tools/i18n/i18n.py build`. It walks **every** `values/strings*.xml` and writes `values-<q>/<same file>`;
   untranslated keys fall back to **English** (never Arabic for a non-Arabic user) and are listed per locale in `coverage.json`
   (feeds the admin "translation coverage" screen, #184).
3. For each locale: `missing <q>` → translate → add to `translations/<q>.json` → `build` again until coverage is 100 %.
4. Commit. CI's `I18nResourcesTest` fails the build if any translation's placeholders differ from the default string, a `%` is
   unescaped, a plural lacks a CLDR category its language needs, a locale misses a key, or `locales_config.xml` ≠ 17 languages.

## Translation JSON
Flat `{"key": "text"}`; plurals as objects with that language's CLDR categories (`ar`: zero/one/two/few/many/other,
`ru`: one/few/many/other, `fr/es/pt`: one/many/other, `he`: one/two/other, `id/ms/zh/ja`: other, others one/other).
Write plain text — the generator escapes `' " & < > @ ?` and newlines for aapt2. Keep `%1$s`/`%1$d` exactly; write `%%` for a literal percent.
`translatable="false"` strings are skipped. `merge_c.py` holds track C's own `c_*` strings for the 15 locales.

## Pseudo-locales
Debug builds set `isPseudoLocalesEnabled`: pick **en-XA** (accented, 30 % longer) or **ar-XB** (mirrored) in
Settings › Language (debug only) to find hard-coded text, truncation and RTL mirroring bugs.
