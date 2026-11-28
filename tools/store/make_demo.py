"""Builds a demo backup (AppData JSON) with two invented collectors for store screenshots.

Usage: python make_demo.py <lang> <out.json>
Cards come from the public TCGdex API, parsed the same way as Tcgdex.parseCard in the app.
"""
import json
import sys
import time
import urllib.request

LANG, OUT = sys.argv[1], sys.argv[2]
BASE = "https://api.tcgdex.net/v2"
SET = "sv03.5"  # "151": well-known set, good for the set-progress screen

NORMAL = ["trend", "avg7", "avg30", "avg", "trend-holo", "avg30-holo", "avg-holo"]
FOIL = ["trend-holo", "avg7-holo", "avg30-holo", "avg-holo"]
TP_NORMAL = ["normal", "holofoil", "1stEditionNormal", "1stEditionHolofoil", "unlimitedHolofoil"]


def get(path):
    req = urllib.request.Request(BASE + path, headers={"User-Agent": "demo-builder"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def price(o, keys):
    cm = (o.get("pricing") or {}).get("cardmarket") or {}
    for k in keys:
        v = cm.get(k)
        if isinstance(v, (int, float)) and v > 0:
            return float(v)
    return None


def usd(v):
    if not v:
        return None
    for k in ("marketPrice", "midPrice"):
        x = v.get(k)
        if isinstance(x, (int, float)) and x > 0:
            return float(x)
    return None


def card(local_id):
    o = get(f"/{LANG}/cards/{SET}-{local_id}")
    normal = price(o, NORMAL)
    foil = price(o, FOIL)
    foil = foil if foil != normal else None
    tp = (o.get("pricing") or {}).get("tcgplayer") or {}
    n = next((usd(tp.get(k)) for k in TP_NORMAL if usd(tp.get(k)) is not None), None)
    f = usd(tp.get("reverse-holofoil"))
    u, uf = (f, None) if n is None else (n, f if f != n else None)
    s = o.get("set") or {}
    cc = s.get("cardCount") or {}
    c = {"id": o["id"], "lang": LANG, "name": o.get("name", "?"), "localId": o.get("localId", ""),
         "setId": s.get("id", SET), "setName": s.get("name", ""), "setOfficial": cc.get("official", 0),
         "setTotal": cc.get("total", 0), "usdKnown": True, "priceAt": int(time.time() * 1000)}
    for k_out, v in [("setLogo", s.get("logo")), ("image", o.get("image")), ("rarity", o.get("rarity")),
                     ("category", o.get("category")), ("hp", o.get("hp")), ("stage", o.get("stage")),
                     ("illustrator", o.get("illustrator")), ("priceEur", normal), ("priceFoilEur", foil),
                     ("priceUsd", u), ("priceFoilUsd", uf)]:
        if v is not None:
            c[k_out] = v
    if o.get("types"):
        c["types"] = o["types"]
    return c


# Invented collectors. Mia: a good part of 151 plus a few valuable cards; Leo: fewer, with duplicates Mia lacks.
mia_ids = [1, 2, 4, 5, 7, 8, 10, 11, 13, 16, 19, 21, 23, 25, 27, 29, 32, 35, 37, 39, 41, 43, 46, 48, 50, 52, 54,
           56, 58, 60, 63, 66, 69, 72, 74, 77, 79, 81, 84, 86, 88, 90, 92, 95, 98, 100, 102, 104, 109, 113, 116,
           120, 123, 129, 133, 143, 147, 151, 166, 173]
leo_ids = [1, 4, 7, 25, 26, 6, 3, 9, 12, 15, 18, 20, 24, 28, 30, 33, 36, 38, 40, 45, 52, 63, 74, 92, 94, 104,
           130, 131, 132, 133, 134, 137, 144, 150]
mia_dupes = {25, 133, 41}
leo_dupes = {6, 3, 18, 94, 130}
mia_favs = {25, 151, 133}
leo_favs = {6, 150}

cache = {}
owned = []
now = int(time.time() * 1000)
for pid, ids, dupes, favs in [("demo-mia", mia_ids, mia_dupes, mia_favs), ("demo-leo", leo_ids, leo_dupes, leo_favs)]:
    for i, lid in enumerate(ids):
        key = f"{lid:03d}"
        if key not in cache:
            try:
                cache[key] = card(key)
            except Exception as e:  # a missing card is skipped, not fatal
                print("skip", key, e)
                cache[key] = None
            time.sleep(0.1)
        if cache[key]:
            owned.append({"profileId": pid, "card": cache[key], "qty": 2 if lid in dupes else 1,
                          "favorite": lid in favs, "addedAt": now - i * 3_600_000})

data = {"profiles": [{"id": "demo-mia", "name": "Mia", "color": 0, "avatar": "🦊"},
                     {"id": "demo-leo", "name": "Leo", "color": 5, "avatar": "🐉"}],
        "owned": owned, "activeProfileId": "demo-mia"}
json.dump(data, open(OUT, "w", encoding="utf-8"), ensure_ascii=False)
print(OUT, len(owned), "entries;", "sum EUR",
      round(sum((o["card"].get("priceEur") or 0) * o["qty"] for o in owned), 2))
