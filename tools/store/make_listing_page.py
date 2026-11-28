"""Builds a local HTML page with copy buttons for the Play store texts (fastlane/metadata/android)."""
import html
import os
import sys

root, out = sys.argv[1], sys.argv[2]
names = {"de-DE": "Deutsch (de-DE)", "en-US": "English (en-US) – Standardsprache", "fr-FR": "Français (fr-FR)",
         "it-IT": "Italiano (it-IT)", "es-ES": "Español (es-ES)"}
fields = [("title.txt", "App-Name / Titel", 30), ("short_description.txt", "Kurzbeschreibung", 80),
          ("full_description.txt", "Vollständige Beschreibung", 4000)]
parts = []
i = 0
for loc in ["en-US", "de-DE", "fr-FR", "it-IT", "es-ES"]:
    parts.append(f"<h2>{names[loc]}</h2>")
    for f, label, lim in fields:
        text = open(os.path.join(root, loc, f), encoding="utf-8").read().rstrip("\n")
        i += 1
        parts.append(
            f'<div class="f"><div class="h"><b>{label}</b> <span>{len(text)}/{lim}</span>'
            f'<button onclick="c({i},this)">Kopieren</button></div>'
            f'<textarea id="t{i}" readonly rows="{min(30, text.count(chr(10)) + 2)}">{html.escape(text)}</textarea></div>')
page = """<!doctype html><meta charset="utf-8"><title>Store-Texte</title>
<style>body{font-family:system-ui,sans-serif;max-width:860px;margin:2em auto;padding:0 16px;background:#fff;color:#222}
h2{margin-top:2em;border-bottom:2px solid #ddd}.f{margin:1em 0}.h{display:flex;gap:1em;align-items:center}
.h span{color:#777}button{margin-left:auto;padding:.3em 1em}textarea{width:100%;font:inherit;padding:.5em;box-sizing:border-box}</style>
<h1>Store-Eintrag: Texte zum Kopieren</h1>
<script>function c(i,b){navigator.clipboard.writeText(document.getElementById('t'+i).value);b.textContent='Kopiert ✓';setTimeout(()=>b.textContent='Kopieren',1500)}</script>
""" + "\n".join(parts)
open(out, "w", encoding="utf-8").write(page)
print(out)
