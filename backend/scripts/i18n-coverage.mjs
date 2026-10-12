// #184 translation coverage: compares every values-<locale>/strings*.xml with the default (Arabic) values/strings*.xml.
// Usage: node scripts/i18n-coverage.mjs ../app/src/main/res > i18n-coverage.json — the admin app imports this JSON
// (Tools ▸ Translation coverage) and stores it on the backend (PUT /admin/i18n-coverage).
import { readdirSync, readFileSync, existsSync } from "node:fs";
import { join } from "node:path";

const res = process.argv[2] ?? "../app/src/main/res";
const names = (dir) => {
  const out = new Map();
  if (!existsSync(dir)) return out;
  for (const f of readdirSync(dir).filter((f) => /^strings.*\.xml$/.test(f))) {
    const xml = readFileSync(join(dir, f), "utf8");
    for (const m of xml.matchAll(/<(string|plurals|string-array)\s+name="([^"]+)"([^>]*)>/g)) {
      if (/translatable="false"/.test(m[3])) continue;
      out.set(m[2], f);
    }
  }
  return out;
};
const base = names(join(res, "values"));
const locales = existsSync(res) ? readdirSync(res).filter((d) => /^values-(([a-z]{2,3})(-r[A-Z]{2})?|b\+[a-z]{2,3})$/.test(d)) : [];
const report = { generatedAt: new Date().toISOString(), base: "ar", total: base.size, locales: [] };
for (const d of locales.sort()) {
  const have = names(join(res, d));
  const missing = [...base.keys()].filter((k) => !have.has(k));
  report.locales.push({ locale: d.slice(7).replace(/^b\+/, ""), translated: base.size - missing.length, pct: base.size ? Math.round((1000 * (base.size - missing.length)) / base.size) / 10 : 100, missing: missing.slice(0, 200) });
}
process.stdout.write(JSON.stringify(report, null, 2) + "\n");
