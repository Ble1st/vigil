# Eingefrorene Warden-Testvektoren (Prüfstelle)

**Herkunft:** `Warden/testvectors/gate/` (Repository Warden, Commit `9c251bf03dbdfc8fd7b028054dd84768360e2f42`,
07.10.2026 10:48), unverändert kopiert am 07.10.2026 für Vigil M1 (Plan §6.1, V7). Format
`warden-testvektoren` v1 (Funktion `GATE`, `quelle: rust`) bzw. `warden-relevanz` v1. Erzeugt wurden sie vom
Rust-Kern `warden-kern::pruefstelle`; Vigil prüft dieselben Urteile mit der Kotlin-Prüfstelle in `:kern`.

**Nicht ändern.** Ein Abgleich mit neueren Warden-Ständen nur bewusst: Dateien ersetzen, Prüfsummen unten
erneuern, Ausschlussliste im Test prüfen. `WardenVektorenTest` vergleicht die Prüfsummen bei jedem Build.

Leser und Abbildung Warden → Vigil: `testing/src/main/kotlin/de/ble1st/vigil/testing/WardenVektoren.kt`;
Ausschlüsse mit Begründung: `WardenVektorenTest.AUSSCHLUESSE`.

## Prüfsummen (SHA-256)

`df1413e321d86fd204fa0135431921a568508a21e5a409ff861a4ffd4ffd6b22`  `l11_freigaben.json`
`d165423b6cd3c8a84b806b579a180f8a3f07e17aeaa9156a1b6a5f1585dd2ce1`  `l1_adb.json`
`37c59830ff61158d69a374a6159c7fe669a39b769fcc8a965a50a1c69ad6e47c`  `l1_trio.json`
`2175d2cd5eaf890fc8cd9d0580d5c85a36b66f4f7f123d6f1e9321eca808f675`  `l2_kiosk.json`
`7e45bc79e33b0b701de9dd38c82d869a8021a8ce4de0f57bd2011ffdf6d78fd7`  `l3_l4.json`
`7e69db73bd0b7b8ec9d9804c07eae4b94c624b3230a035de44ae85bded14ff22`  `l4_system_ime.json`
`788cd1a2cc762fdac953d0f827d2fefb5ff12eb568f73ad34a266a36e39b5604`  `l5_netzweg.json`
`7d238c51e56810a224b6292b6b3e345b815f565003c7af2d3284e2bd2f7efc46`  `l6_l9.json`
`1ea1fc99e45261c94dbfc4cf47fb6a31f568d80f50fbda6206d2670a43781e3a`  `l7_install.json`
`65072d9c372bd8c81fdd4ec309c5f2ee1accff2a0864c4fb949031a0af65f8e5`  `lockerung.json`
`2de953a78babb1fa4c4227ee7d6d751b756dc82937172299e0b94058ae6b104c`  `relevanz.json`
`762b1e8d8c1bdac2f946cf0c0580e4ec47edbd52760789431e925102de2996dc`  `schema.json`
