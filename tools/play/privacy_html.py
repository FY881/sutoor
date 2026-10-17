#!/usr/bin/env python3
"""Builds docs/PLAY/site/privacy-policy.html (self-contained, no external requests) from privacy-policy.{ar,en}.md via pandoc."""
import subprocess, pathlib, html
D = pathlib.Path(__file__).resolve().parents[2] / "docs" / "PLAY"
def body(md):
    return subprocess.run(["pandoc", "-f", "gfm", "-t", "html5", str(D / md)], capture_output=True, text=True, check=True).stdout
ar, en = body("privacy-policy.ar.md"), body("privacy-policy.en.md")
css = """
:root{--teal:#0F4C5C;--amber:#E09F3E;--ink:#1B2B30;--muted:#5B6B70;--bg:#F7F5F0;--card:#fff;--line:#E3DED3}
@media (prefers-color-scheme:dark){:root{--ink:#E8EEF0;--muted:#A9B7BB;--bg:#081E24;--card:#0E2C34;--line:#1E4550}}
*{box-sizing:border-box}html{-webkit-text-size-adjust:100%}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.75 system-ui,-apple-system,"Segoe UI",Roboto,"Noto Sans","Noto Naskh Arabic","Noto Sans Arabic",Tahoma,sans-serif}
header{background:var(--teal);color:#fff;padding:28px 20px 22px;text-align:center}
header .brand{font-size:28px;font-weight:800;letter-spacing:.5px}header .brand span{color:var(--amber)}
header nav{margin-top:12px;display:flex;gap:10px;justify-content:center}
header nav a{color:#fff;text-decoration:none;border:1px solid rgba(255,255,255,.45);border-radius:999px;padding:6px 16px;font-weight:600}
header nav a:hover{background:rgba(255,255,255,.12)}
main{max-width:860px;margin:0 auto;padding:18px 16px 60px}
section.doc{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:8px 24px 18px;margin:22px 0;box-shadow:0 6px 24px rgba(15,76,92,.07)}
h1{color:var(--teal);font-size:1.6rem;line-height:1.35}@media (prefers-color-scheme:dark){h1,h2{color:#7FC4D3}}
h2{color:var(--teal);font-size:1.2rem;margin-top:1.8em;border-bottom:2px solid var(--amber);padding-bottom:4px;display:inline-block}
table{border-collapse:collapse;width:100%;font-size:.93rem;display:block;overflow-x:auto}
th,td{border:1px solid var(--line);padding:8px 10px;vertical-align:top;text-align:start}th{background:rgba(224,159,62,.14)}
code{background:rgba(15,76,92,.08);border-radius:6px;padding:1px 6px;font-size:.9em;unicode-bidi:isolate;direction:ltr;display:inline-block}
em{color:var(--muted)}footer{text-align:center;color:var(--muted);font-size:.85rem;padding:20px}
"""
page = f"""<!doctype html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>سطور — سياسة الخصوصية · Sutoor — Privacy Policy</title>
<meta name="description" content="Privacy policy of Sutoor, the offline e-book and PDF reader. سياسة خصوصية تطبيق سطور.">
<meta name="robots" content="index,follow">
<style>{css}</style>
</head>
<body>
<header>
  <div class="brand">سطور <span>·</span> Sutoor</div>
  <nav><a href="#ar" lang="ar">العربية</a><a href="#en" lang="en" dir="ltr">English</a></nav>
</header>
<main>
<section class="doc" id="ar" lang="ar" dir="rtl">
{ar}
</section>
<section class="doc" id="en" lang="en" dir="ltr">
{en}
</section>
</main>
<footer>Sutoor · app.sutoor.reader — this page loads no scripts, fonts, trackers or cookies.</footer>
</body>
</html>
"""
out = D / "site" / "privacy-policy.html"
out.write_text(page, encoding="utf-8")
print(out, len(page))
