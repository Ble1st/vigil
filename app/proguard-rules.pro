# Projektspezifische R8/ProGuard-Regeln für Vigil.

# E-110 Datenschutz: Log-Aufrufe im Release entfernen (Android-Risk „Log Info Disclosure“ – Logs
# einer verteilten App dürfen keine Daten tragen; Vigil loggt nur Zustände, nie Geheimnisse).
# Gilt für den Build-Typ release und den R8-Prüfbau r8test (initWith release).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}
