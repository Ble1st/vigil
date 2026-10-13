#!/usr/bin/env python3
"""Erzeugt die synthetischen Testdaten für tools/protokoll-pruefen.sh (Selbsttest).

Format wie kern/protokoll/Kette.kt (E-45): Zeile {n, wandMs, laufMs, typ, inhalt, prev, sig | mac},
hash = SHA-256("vigil-protokoll/1\n" n "\n" wandMs "\n" laufMs "\n" typ "\n" prev "\n" inhalt "\n" auth).
Die sig-/mac-Werte sind Platzhalter (Base64 fester Bytes, KEINE gültigen Signaturen) – das PC-Werkzeug prüft sie
ohnehin nicht (die Signatur bleibt am Gerät). Es entstehen keine Schlüssel und keine echten Nutzdaten.
Aufruf: python3 erzeugen.py   (schreibt neben das Skript; deterministisch, ZIP-Zeitstempel fest)
"""
import base64
import hashlib
import json
import zipfile
from pathlib import Path

HIER = Path(__file__).resolve().parent
ANFANG = "0" * 64


def b64(text: str) -> str:
    return base64.b64encode(hashlib.sha256(text.encode()).digest()).decode()


def zeilen_bauen(inhalte, start_n=1, prev=ANFANG, feld="sig", typ="BERICHT"):
    """Verkettete Zeilen; [inhalte] = Liste (typ, inhalt) oder str."""
    ergebnis, n, wand = [], start_n, 1_800_000_000_000
    for eintrag in inhalte:
        t, inhalt = eintrag if isinstance(eintrag, tuple) else (typ, eintrag)
        z = {"n": n, "wandMs": wand + n * 1000, "laufMs": n * 1000, "typ": t, "inhalt": inhalt, "prev": prev}
        z[feld] = b64(f"{feld}-{n}-{inhalt}")
        ergebnis.append(z)
        prev = kettenhash(z)
        n += 1
    return ergebnis


def kettenhash(z) -> str:
    auth = z.get("sig") or z.get("mac") or ""
    rumpf = f"vigil-protokoll/1\n{z['n']}\n{z['wandMs']}\n{z['laufMs']}\n{z['typ']}\n{z['prev']}\n{z['inhalt']}"
    return hashlib.sha256((rumpf + "\n" + auth).encode()).hexdigest()


def text(zeilen) -> str:
    return "".join(json.dumps(z, ensure_ascii=False, separators=(",", ":")) + "\n" for z in zeilen)


def kopf(zeilen) -> str:
    letzte = zeilen[-1]
    return json.dumps({"v": 1, "n": letzte["n"], "hash": kettenhash(letzte)}, separators=(",", ":"))


def zip_schreiben(name, dateien):
    with zipfile.ZipFile(HIER / name, "w", zipfile.ZIP_DEFLATED) as z:
        for dateiname, inhalt in sorted(dateien.items()):
            info = zipfile.ZipInfo(dateiname, date_time=(2026, 10, 13, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, inhalt.encode("utf-8"))


def schreiben(name, inhalt):
    (HIER / name).write_text(inhalt, encoding="utf-8")


inhalte = [f"Testeintrag {i} – äöü" for i in range(1, 6)]
kette = zeilen_bauen(inhalte)

# 1. intakt: aktuelles Format (sig), ZIP mit Kopf
zip_schreiben("intakt-sig.zip", {"protokoll.jsonl": text(kette), "kopf.json": kopf(kette)})

# 2. reine JSONL ohne Kopf: Dateiende nicht bestätigt -> ABBRUCH
schreiben("ohne-kopf.jsonl", text(kette))

# 3. Dateiende abgeschnitten (Zeile 5 fehlt, Kopf kennt sie noch) -> BRUCH
zip_schreiben("gekuerzt-ende.zip", {"protokoll.jsonl": text(kette[:4]), "kopf.json": kopf(kette)})

# 4. letzte Zeile unvollständig (Stromausfall), Kopf = Zeile 4 -> ABBRUCH
unvollstaendig = text(kette[:4]) + json.dumps(kette[4], separators=(",", ":"))[:40]
zip_schreiben("unvollstaendig-letzte-zeile.zip", {"protokoll.jsonl": unvollstaendig, "kopf.json": kopf(kette[:4])})

# 5. Zeile 3 verändert (Inhalt), Rest unverändert -> BRUCH Zeile 4
veraendert = [dict(z) for z in kette]
veraendert[2]["inhalt"] = "Testeintrag 3 – VERÄNDERT"
zip_schreiben("manipuliert-zeile.zip", {"protokoll.jsonl": text(veraendert), "kopf.json": kopf(kette)})

# 6. sig einer Zeile ausgetauscht (SHA-256-Verkettung bricht, da sig im Hash steckt) -> BRUCH Zeile 4
sigtausch = [dict(z) for z in kette]
sigtausch[2]["sig"] = b64("fremd")
zip_schreiben("manipuliert-sig.zip", {"protokoll.jsonl": text(sigtausch), "kopf.json": kopf(kette)})

# 7. beide Auth-Felder (sig und mac) -> Zeile unlesbar -> BRUCH (mitten in der Kette)
beide = [dict(z) for z in kette]
beide[1]["mac"] = b64("mac")
zip_schreiben("beide-auth-felder.zip", {"protokoll.jsonl": text(beide), "kopf.json": kopf(kette)})

# 8. Alt-Format (mac, vor E-45) -> INTAKT (SHA-256-Verkettung prüfbar)
alt = zeilen_bauen(inhalte, feld="mac")
zip_schreiben("intakt-mac-alt.zip", {"protokoll.jsonl": text(alt), "kopf.json": kopf(alt)})

# 9. Migration E-38/E-45: neue Kette (sig) beginnt mit Schlüsselwechsel-Vermerk, Archiv (mac) liegt bei -> INTAKT
archiv_name = "kette-20261013T000000Z.jsonl"
vermerk = (
    "Protokollschlüssel neu angelegt (E-38, mit PIN und Bestätigungswort); vorige Kette unprüfbar archiviert als "
    f"{archiv_name} ({len(alt)} Zeilen, letzte Laufnummer {alt[-1]['n']}, letzter Hash {kettenhash(alt[-1])})"
)
neu = zeilen_bauen([("SICHERHEIT", vermerk), "Eintrag nach dem Wechsel"])
zip_schreiben(
    "migration-mit-archiv.zip",
    {
        "protokoll.jsonl": text(neu),
        "kopf.json": kopf(neu),
        "archiv/" + archiv_name: text(alt),
        "archiv/" + archiv_name.removesuffix(".jsonl") + ".kopf.json": kopf(alt),
    },
)

# 10. Kürzung: Zeilen 1-2 entfernt, verketteter Vermerk als letzte Zeile -> INTAKT
lang = zeilen_bauen([f"Eintrag {i}" for i in range(1, 6)])
kv = json.dumps(
    {"von": 1, "bis": 2, "anzahl": 2, "letzterHash": kettenhash(lang[1])}, separators=(",", ":")
)
mit_vermerk = lang + zeilen_bauen([("KUERZUNG", kv)], start_n=6, prev=kettenhash(lang[-1]))
behalten = mit_vermerk[2:]
zip_schreiben("gekuerzt-mit-vermerk.zip", {"protokoll.jsonl": text(behalten), "kopf.json": kopf(behalten)})

# 11. gekürzter Anfang ohne Vermerk -> BRUCH
zip_schreiben("anfang-fehlt.zip", {"protokoll.jsonl": text(lang[2:]), "kopf.json": kopf(lang)})
