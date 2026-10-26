#!/usr/bin/env python3
"""Erzeugt die synthetischen Testdaten für tools/protokoll-pruefen.sh (Selbsttest).

Format wie kern/protokoll/Kette.kt (E-45): Zeile {n, wandMs, laufMs, typ, inhalt, prev, sig | mac},
hash = SHA-256("vigil-protokoll/1\n" n "\n" wandMs "\n" laufMs "\n" typ "\n" prev "\n" inhalt "\n" auth).
Die sig-/mac-Werte der Fixtures 1–11 sind Platzhalter (Base64 fester Bytes, KEINE gültigen Signaturen) – ohne
schluessel.json prüft das PC-Werkzeug sie nicht. Die N13-Fixtures (echt-*, ab Nr. 12) tragen echte ECDSA-Signaturen
einer synthetischen Test-PKI (Python-Paket `cryptography`). Keine echten Nutzdaten.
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

# 9b. Feature-Test 4 (1.1.4): nach „Protokoll löschen“ beginnt die neue Kette mit dem Löschvermerk (Typ SICHERHEIT,
#     nur Zahlen und Kopf-Hash der gelöschten Kette, keine Inhalte) -> INTAKT, Hinweis „Löschvermerk in Zeile n=1“
loesch = (
    f"Protokoll gelöscht (vorherige Kette: Zeilen {len(kette)}, letzte Laufnummer {kette[-1]['n']}, "
    f"Kopf-Hash {kettenhash(kette[-1])}, archivierte Ketten 0) – mit gelöscht: Netzprotokoll, Sperrverlauf"
)
nach_loeschen = zeilen_bauen([("SICHERHEIT", loesch), "Eintrag nach dem Löschen"])
zip_schreiben("geloescht-neue-kette.zip", {"protokoll.jsonl": text(nach_loeschen), "kopf.json": kopf(nach_loeschen)})

# 9c. N-B1 (Feature-Test 5, 1.1.5): Löschvermerk mit dem Anker des letzten Exports. Gelöschte Kette = `kette` (5 Zeilen,
#     wie intakt-sig.zip) + die Zeile „Export geschrieben (… bis Laufnummer 5 …)“ (#6) [+ 3 weitere Zeilen]. Abgleich mit
#     `--loeschvermerk` (Selbsttest): intakt-sig.zip passt (nach-export) bzw. Lücke 3 (luecke); vor-loeschen-frueh.zip
#     (bis 3) nicht prüfbar; intakt-mac-alt.zip (andere Kette, ebenfalls n=5) passt NICHT. Alle drei INTAKT, Exit 0.
def loeschvermerk(alt, anker=None, mit="Netzprotokoll"):
    teil = f", letzter Export bis Laufnummer {anker['n']} mit Kopf-Hash {kettenhash(anker)}" if anker else ""
    return (
        f"Protokoll gelöscht (vorherige Kette: Zeilen {len(alt)}, letzte Laufnummer {alt[-1]['n']}, "
        f"Kopf-Hash {kettenhash(alt[-1])}, archivierte Ketten 0{teil}) – mit gelöscht: {mit}"
    )


exportzeile = ("SICHERHEIT", "Export geschrieben (signiert, 5 Zeilen bis Laufnummer 5, 0 Archive, Manifest 0123456789ab…)")
mit_export = kette + zeilen_bauen([exportzeile], start_n=6, prev=kettenhash(kette[-1]))
nach_export = zeilen_bauen([("SICHERHEIT", loeschvermerk(mit_export, kette[-1])), "Eintrag nach dem Löschen"])
zip_schreiben("geloescht-nach-export.zip", {"protokoll.jsonl": text(nach_export), "kopf.json": kopf(nach_export)})
weiter = [f"Eintrag nach dem Export {i}" for i in range(1, 4)]
mit_luecke = mit_export + zeilen_bauen(weiter, start_n=7, prev=kettenhash(mit_export[-1]))
luecke = zeilen_bauen([("SICHERHEIT", loeschvermerk(mit_luecke, kette[-1])), "Eintrag nach dem Löschen"])
zip_schreiben("geloescht-luecke.zip", {"protokoll.jsonl": text(luecke), "kopf.json": kopf(luecke)})
zip_schreiben("vor-loeschen-frueh.zip", {"protokoll.jsonl": text(kette[:3]), "kopf.json": kopf(kette[:3])})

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


# ---------------------------------------------------------------------------------------------------------------
# N13 Echtheit am PC: Exporte mit schluessel.json (öffentlicher Schlüssel + Attestierungskette), Manifest und
# Export-Signatur – mit **echten** ECDSA-Signaturen einer synthetischen Test-PKI (Muster `AttestierungsbefundTest`).
# Braucht das Python-Paket `cryptography` (>= 44, deterministisches ECDSA nach RFC 6979 ⇒ die Fixtures sind
# byte-stabil). Alle Schlüssel sind fest aus kleinen Zahlen abgeleitet, nur für Tests, nie produktiv. Die
# Testwurzel ist **nicht** gepinnt: der Selbsttest übergibt sie ausdrücklich mit `--wurzel testwurzel.pem`.
# ---------------------------------------------------------------------------------------------------------------
import datetime  # noqa: E402

from cryptography import x509  # noqa: E402
from cryptography.hazmat.primitives import hashes, serialization  # noqa: E402
from cryptography.hazmat.primitives.asymmetric import ec  # noqa: E402
from cryptography.x509.oid import NameOID  # noqa: E402

ATTEST_OID = x509.ObjectIdentifier("1.3.6.1.4.1.11129.2.1.17")
ECDSA = ec.ECDSA(hashes.SHA256(), deterministic_signing=True)
UTC = datetime.timezone.utc
ERSTELLT = datetime.datetime(2026, 10, 13, tzinfo=UTC)  # creationDateTime des Protokollschlüssels


def schluessel(zahl: int) -> ec.EllipticCurvePrivateKey:
    return ec.derive_private_key(zahl, ec.SECP256R1())


def der(tag: bytes, inhalt: bytes) -> bytes:
    n = len(inhalt)
    laenge = bytes([n]) if n < 0x80 else bytes([0x80 | ((n.bit_length() + 7) // 8)]) + n.to_bytes(
        (n.bit_length() + 7) // 8, "big"
    )
    return tag + laenge + inhalt


def ganz(wert: int, tag: int = 0x02) -> bytes:
    roh = wert.to_bytes(max(1, (wert.bit_length() + 8) // 8), "big", signed=True)
    return der(bytes([tag]), roh)


def explizit(nummer: int, inhalt: bytes) -> bytes:
    """Kontextspezifisches EXPLICIT [nummer] (Langform für nummer >= 31, wie die AuthorizationList)."""
    if nummer < 31:
        return der(bytes([0xA0 | nummer]), inhalt)
    teile = []
    while True:
        teile.insert(0, nummer & 0x7F)
        nummer >>= 7
        if not nummer:
            break
    tagbytes = bytes([0xBF]) + bytes([b | 0x80 for b in teile[:-1]] + [teile[-1]])
    return der(tagbytes, inhalt)


def seq(*teile: bytes) -> bytes:
    return der(b"\x30", b"".join(teile))


def key_description(stufe=1, gesperrt=True, bootzustand=0, erstellt=ERSTELLT, ids=False) -> bytes:
    """AOSP KeyDescription (Attestierung v200): Stufe 1 = TEE, 0 = Software; RootOfTrust + Patchlevel."""
    rot = seq(
        der(b"\x04", bytes([0xAA]) * 32),  # verifiedBootKey
        der(b"\x01", b"\xff" if gesperrt else b"\x00"),  # deviceLocked
        ganz(bootzustand, 0x0A),  # verifiedBootState
        der(b"\x04", bytes([0xBB]) * 32),  # verifiedBootHash
    )
    hardware = [explizit(704, rot), explizit(706, ganz(202609)), explizit(718, ganz(20260905)),
                explizit(719, ganz(20260905))]
    if ids:
        hardware.append(explizit(717, der(b"\x04", b"Testmodell")))  # attestationIdModel
    software = seq(
        explizit(701, ganz(int(erstellt.timestamp() * 1000))),  # creationDateTime
        explizit(709, der(b"\x04", b"de.ble1st.vigil")),  # attestationApplicationId (vereinfacht)
    )
    return seq(
        ganz(200), ganz(stufe, 0x0A), ganz(200), ganz(stufe, 0x0A),
        der(b"\x04", bytes(range(32))),  # attestationChallenge
        der(b"\x04", b""),  # uniqueId (leer)
        software,
        seq(*hardware),
    )


def name(cn: str) -> x509.Name:
    return x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, cn)])


def zertifikat(subjekt, oeffentlich, aussteller, ausstellerschluessel, seriennr, von, bis, ca, erweiterung=None):
    b = (
        x509.CertificateBuilder()
        .subject_name(name(subjekt))
        .issuer_name(name(aussteller))
        .public_key(oeffentlich)
        .serial_number(seriennr)
        .not_valid_before(von)
        .not_valid_after(bis)
    )
    if ca:
        b = b.add_extension(x509.BasicConstraints(ca=True, path_length=None), critical=True)
    if erweiterung is not None:
        b = b.add_extension(x509.UnrecognizedExtension(ATTEST_OID, erweiterung), critical=False)
    return b.sign(ausstellerschluessel, hashes.SHA256(), ecdsa_deterministic=True)


def d(j, m, t):
    return datetime.datetime(j, m, t, tzinfo=UTC)


WURZEL_KEY, FREMDWURZEL_KEY = schluessel(1001), schluessel(1002)
ZWISCHEN_KEY = schluessel(2001)
PROTOKOLL_KEY, FREMD_KEY = schluessel(3001), schluessel(3002)
ZWISCHEN_SERIE = 0x1A2B3C4D5E6F7081

wurzel = zertifikat("Vigil Test Attestation Root", WURZEL_KEY.public_key(), "Vigil Test Attestation Root",
                    WURZEL_KEY, 1, d(2026, 1, 1), d(2046, 1, 1), ca=True)
fremdwurzel = zertifikat("Vigil Fremde Wurzel", FREMDWURZEL_KEY.public_key(), "Vigil Fremde Wurzel",
                         FREMDWURZEL_KEY, 1, d(2026, 1, 1), d(2046, 1, 1), ca=True)
(HIER / "testwurzel.pem").write_bytes(wurzel.public_bytes(serialization.Encoding.PEM))


def kette_bauen(wurzel_cert=wurzel, wurzel_key=WURZEL_KEY, zwischen_von=d(2026, 10, 1), zwischen_bis=d(2026, 11, 15),
                leaf_key=PROTOKOLL_KEY, **kd):
    """Leaf (Protokollschlüssel, Attestierungs-Erweiterung) ← kurzlebiges Zwischenzertifikat (wie RKP) ← Wurzel."""
    wurzel_cn = wurzel_cert.subject.get_attributes_for_oid(NameOID.COMMON_NAME)[0].value
    zwischen = zertifikat("Vigil Test Zwischen", ZWISCHEN_KEY.public_key(), wurzel_cn, wurzel_key,
                          ZWISCHEN_SERIE, zwischen_von, zwischen_bis, ca=True)
    leaf = zertifikat("Android Keystore Key", leaf_key.public_key(), "Vigil Test Zwischen", ZWISCHEN_KEY, 1,
                      d(1970, 1, 1), d(2048, 1, 1), ca=False, erweiterung=key_description(**kd))
    return [leaf, zwischen, wurzel_cert]


def spki(key) -> bytes:
    return key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)


def beleg(oeffentlich_key, kette) -> str:
    roh = spki(oeffentlich_key)
    return json.dumps({
        "v": 1, "alias": "vigil_protokoll_sig", "verfahren": "SHA256withECDSA",
        "id": hashlib.sha256(roh).hexdigest(), "publicKey": base64.b64encode(roh).decode(),
        "kette": [base64.b64encode(c.public_bytes(serialization.Encoding.DER)).decode() for c in kette],
    }, separators=(",", ":"))


def signieren(key, daten: bytes) -> str:
    return base64.b64encode(key.sign(daten, ECDSA)).decode()


def rumpf(z) -> str:
    return f"vigil-protokoll/1\n{z['n']}\n{z['wandMs']}\n{z['laufMs']}\n{z['typ']}\n{z['prev']}\n{z['inhalt']}"


def signiert_bauen(inhalte, key, signierschluessel=None):
    """Wie zeilen_bauen, aber mit echter ECDSA-Signatur über den Rumpf (Kette.rumpf)."""
    ergebnis, prev = [], ANFANG
    for n, inhalt in enumerate(inhalte, start=1):
        z = {"n": n, "wandMs": 1_800_000_000_000 + n * 1000, "laufMs": n * 1000, "typ": "BERICHT",
             "inhalt": inhalt, "prev": prev}
        z["sig"] = signieren(signierschluessel or key, rumpf(z).encode())
        ergebnis.append(z)
        prev = kettenhash(z)
    return ergebnis


def neu_verketten(zeilen):
    """Hashes neu durchrechnen (Angreifer ohne Schlüssel: Verkettung und Kopf stimmen, die sig nicht mehr)."""
    prev = ANFANG
    for z in zeilen:
        z["prev"] = prev
        prev = kettenhash(z)
    return zeilen


def export_bauen(zeilen, key, beleg_text, nachher=None):
    """protokoll.jsonl + kopf.json + lagebericht.json + schluessel.json, Manifest und Export-Signatur."""
    inhalt = {
        "protokoll.jsonl": text(zeilen).encode(),
        "kopf.json": kopf(zeilen).encode(),
        "lagebericht.json": b'{"v":1}',
        "schluessel.json": beleg_text.encode(),
    }
    manifest = json.dumps({
        "format": "vigil-export/1", "erstelltWandMs": 1_800_000_100_000,
        "dateien": [{"name": n, "sha256": hashlib.sha256(b).hexdigest(), "bytes": len(b)}
                    for n, b in sorted(inhalt.items())],
    }, separators=(",", ":")).encode()
    signatur = json.dumps({
        "format": "vigil-export/1", "verfahren": "ECDSA-P256-SHA256", "schluessel": "vigil_protokoll_sig",
        "manifestSha256": hashlib.sha256(manifest).hexdigest(),
        "signatur": signieren(key, b"vigil-export/1\nmanifest\n" + manifest), "grund": None,
    }, separators=(",", ":")).encode()
    alle = dict(inhalt, **{"manifest.json": manifest, "signatur.json": signatur})
    if nachher:
        nachher(alle)
    return alle


def zip_bytes(name, dateien):
    pfad = HIER / name
    pfad.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(pfad, "w", zipfile.ZIP_DEFLATED) as z:
        for dateiname, inhalt in sorted(dateien.items()):
            info = zipfile.ZipInfo(dateiname, date_time=(2026, 10, 16, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, inhalt)


echt_inhalte = [f"Echtheitstest {i} – äöü" for i in range(1, 6)]
kette_ok = kette_bauen()
beleg_ok = beleg(PROTOKOLL_KEY, kette_ok)
zeilen_ok = signiert_bauen(echt_inhalte, PROTOKOLL_KEY)

# 12. echt: Signaturen, Manifest, Export-Signatur und Kette bis zur (per --wurzel übergebenen) Testwurzel -> INTAKT
zip_bytes("echt-intakt.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg_ok))

# 13. Inhalt von Zeile 3 umgeschrieben, Hashes und Kopf neu gerechnet (Verkettung stimmt), sig alt -> BRUCH
umgeschrieben = neu_verketten([dict(z) for z in zeilen_ok])
umgeschrieben[2]["inhalt"] = "Echtheitstest 3 – UMGESCHRIEBEN"
neu_verketten(umgeschrieben)
zip_bytes("echt-manipuliert-sig.zip", export_bauen(umgeschrieben, PROTOKOLL_KEY, beleg_ok))

# 14. fremder Schlüssel: Zeilen, Export-Signatur und schluessel.json vom Angreifer, Kette die echte -> UNBELEGT
zip_bytes(
    "echt-fremder-schluessel.zip",
    export_bauen(signiert_bauen(echt_inhalte, FREMD_KEY), FREMD_KEY, beleg(FREMD_KEY, kette_ok)),
)

# 15. Kette zum Erzeugungszeitpunkt abgelaufen (Zwischenzertifikat endete 2025) -> UNBELEGT
abgelaufen = kette_bauen(zwischen_von=d(2025, 1, 1), zwischen_bis=d(2025, 6, 30))
zip_bytes("echt-abgelaufen.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg(PROTOKOLL_KEY, abgelaufen)))

# 16. Kette endet bei einer nicht gepinnten Wurzel -> UNBELEGT
fremd_kette = kette_bauen(wurzel_cert=fremdwurzel, wurzel_key=FREMDWURZEL_KEY)
zip_bytes("echt-wurzel-fremd.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg(PROTOKOLL_KEY, fremd_kette)))

# 17. Attestierung nur in Software (attestationSecurityLevel 0) -> UNBELEGT
software = kette_bauen(stufe=0)
zip_bytes("echt-software.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg(PROTOKOLL_KEY, software)))


# 18. Datei nach dem Manifest verändert (Lagebericht) -> BRUCH
def lage_aendern(alle):
    alle["lagebericht.json"] = b'{"v":1,"x":1}'


zip_bytes("echt-manifest-veraendert.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg_ok, nachher=lage_aendern))

# 19. Bootloader offen (deviceLocked=false, Unverified): nur Bericht, Echtheit trotzdem belegt -> INTAKT
offen = kette_bauen(gesperrt=False, bootzustand=2)
zip_bytes("echt-bootloader-offen.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg(PROTOKOLL_KEY, offen)))

# 20. Sperrliste (eigener Ordner, attestation-status.json daneben): Zwischenzertifikat widerrufen -> UNBELEGT
zip_bytes("gesperrt/echt-gesperrt.zip", export_bauen(zeilen_ok, PROTOKOLL_KEY, beleg_ok))
(HIER / "gesperrt" / "attestation-status.json").write_text(
    json.dumps({"entries": {f"{ZWISCHEN_SERIE:x}": {"status": "REVOKED", "reason": "KEY_COMPROMISE"},
                            "c35747a084470c3135aeefe2b8d40cd6": {"status": "SUSPENDED", "reason": "SOFTWARE_FLAW"}}},
               indent=2) + "\n",
    encoding="utf-8",
)
