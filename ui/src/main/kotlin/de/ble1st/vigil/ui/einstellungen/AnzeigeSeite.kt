package de.ble1st.vigil.ui.einstellungen

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.Anzeigemangel
import de.ble1st.vigil.kern.modell.Anzeigetexte
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge

/**
 * Seite „Anzeige auf dem Sperrbildschirm“ (0.9.7, Offen 22) mit dem Einstellungs-ViewModel: Speichern und
 * Zurücksetzen mit frischer PIN ([EinstellungenViewModel.anzeige]).
 */
@Composable
fun AnzeigeSeite(vm: EinstellungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    AnzeigeInhalt(z, zurueck, vm::anzeige)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Anzeige auf dem Sperrbildschirm: **Organisationsname** (steht im system-gerenderten Satz „Dieses Gerät wird von
 * <Name> verwaltet“ – der Satz selbst ist nicht änderbar, das sagt die Seite ehrlich) und **eigener Text**
 * (Device-Owner-Info). Je Feld Zeichenzähler, Speichern, Zurücksetzen auf Systemstandard (leer) und eine Vorschau;
 * darüber der Hinweis, dass beides auf dem gesperrten Gerät für jeden sichtbar ist. Die Seite validiert mit
 * [Anzeigetexte] (dieselben Regeln wie die Speicherung); Fehlerzustände: kein Device Owner, Gerät hat den Wert nicht
 * übernommen, nicht lesbar. [uebernehmen] bekommt die **ganzen** Werte (wie die anderen Wertseiten).
 */
@Composable
fun AnzeigeInhalt(z: EinstellungenZustand, zurueck: (() -> Unit)?, uebernehmen: (Einstellwerte) -> Unit) {
    VigilSeite(
        titel = stringResource(R.string.seite_anzeige),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        Text(stringResource(R.string.anzeige_text), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.anzeige_oeffentlich), style = MaterialTheme.typography.bodyLarge)
        val l = z.lage
        val w = l?.werte
        if (w == null) {
            Text(
                stringResource(if (l == null) R.string.einst_laedt else R.string.werte_nicht_lesbar),
                style = MaterialTheme.typography.bodyLarge,
            )
            return@VigilSeite
        }
        if (!l.deviceOwner) {
            StatusBanner(StatusStufe.WARNUNG, stringResource(R.string.anzeige_kein_do))
        }
        if (l.anzeigeVerworfen) {
            StatusBanner(
                StatusStufe.WARNUNG,
                stringResource(R.string.anzeige_verworfen_titel),
                text = stringResource(R.string.anzeige_verworfen_text),
            )
        }
        if (lehntAb(z)) {
            StatusBanner(
                StatusStufe.WARNUNG,
                stringResource(R.string.anzeige_lehnt_ab_titel),
                text = stringResource(R.string.anzeige_lehnt_ab_text),
            )
        }
        val aenderbar = l.deviceOwner && !z.laeuft
        Anzeigefeld(
            art = Feldart.NAME,
            gespeichert = w.organisationsname,
            stand = stand(l, Einstellwerte.ORGANISATIONSNAME_ID),
            aenderbar = aenderbar,
        ) { uebernehmen(w.copy(organisationsname = it)) }
        Anzeigefeld(
            art = Feldart.TEXT,
            gespeichert = w.sperrbildschirmText,
            stand = stand(l, Einstellwerte.SPERRBILDSCHIRM_ID),
            aenderbar = aenderbar,
        ) { uebernehmen(w.copy(sperrbildschirmText = it)) }
        Text(stringResource(R.string.anzeige_systemsatz), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.anzeige_pin), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Hat das Gerät eine der Anzeigen im letzten Auftrag nicht übernommen (Setzen scheiterte oder Rücklesen ≠ Soll)? */
private fun lehntAb(z: EinstellungenZustand): Boolean = z.ergebnis?.schritte.orEmpty().any {
    it.schritt.id in Einstellwerte.ANZEIGE_IDS &&
        (it.ergebnis == Schrittergebnis.FEHLER || it.ergebnis == Schrittergebnis.ABWEICHUNG)
}

/** Welches der zwei Felder. */
private enum class Feldart(
    @param:StringRes val titel: Int,
    @param:StringRes val feld: Int,
    val max: Int,
    val tag: String,
) {
    NAME(R.string.anzeige_name_titel, R.string.anzeige_name_feld, Anzeigetexte.NAME_MAX, "anzeige_name"),
    TEXT(R.string.anzeige_text_titel, R.string.anzeige_text_feld, Anzeigetexte.TEXT_MAX, "anzeige_text"),
}

/** Zustand der Richtlinie zu einem Feld auf dem Gerät. */
private enum class Standart { OK, ABWEICHEND, NICHT_AKTIV, UNLESBAR }

private fun stand(l: Einstellungslage, id: KatalogId): Standart = when {
    id !in l.soll -> Standart.NICHT_AKTIV
    !l.anzeigeIst.containsKey(id) -> Standart.UNLESBAR
    else -> when (l.anzeigeIst[id]) {
        true -> Standart.OK
        false -> Standart.ABWEICHEND
        null -> Standart.UNLESBAR
    }
}

/**
 * Ein Feld mit Zähler, Fehlertext, Speichern/Zurücksetzen, Vorschau und Stand. [gespeichert] ist der Soll-Wert;
 * `onWert` bekommt den **bereinigten** neuen Wert (leer = Systemstandard).
 */
@Composable
private fun Anzeigefeld(
    art: Feldart,
    gespeichert: String,
    stand: Standart,
    aenderbar: Boolean,
    onWert: (String) -> Unit,
) {
    var eingabe by remember(gespeichert) { mutableStateOf(gespeichert) }
    val bereinigt = if (art ==
        Feldart.NAME) Anzeigetexte.bereinigtName(eingabe) else Anzeigetexte.bereinigtText(eingabe)
    val mangel = if (art == Feldart.NAME) Anzeigetexte.mangelName(bereinigt) else Anzeigetexte.mangelText(bereinigt)
    ListenAbschnitt(titel = stringResource(art.titel)) {
        Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            // B-08: Tastatur ohne personalisiertes Lernen – Name und Telefonnummer gehören nicht ins Nutzerwörterbuch.
            InterceptPlatformTextInput(OhneLernen) {
                OutlinedTextField(
                    value = eingabe,
                    // Riesige Einfügungen nie ganz annehmen; „zu lang“ zeigt sich schon bei einem Zeichen mehr. Gekürzt
                    // wird an Graphem-Grenzen, nie mitten in einem Surrogatpaar oder einer Emoji-Sequenz.
                    onValueChange = { eingabe = Anzeigetexte.kuerzen(it, art.max * EINGABE_FAKTOR) },
                    label = { Text(stringResource(art.feld)) },
                    singleLine = art == Feldart.NAME,
                    minLines = if (art == Feldart.TEXT) TEXT_ZEILEN else 1,
                    maxLines = if (art == Feldart.TEXT) TEXT_ZEILEN + 2 else 1,
                    isError = mangel != null,
                    enabled = aenderbar,
                    supportingText = { Zaehler(art, bereinigt, mangel) },
                    // Kein `contentType`: Compose bietet das Feld damit nicht dem Autofill an. Ein Name ist keine
                    // Satzanfang-Eingabe (B-08): Wörter groß, der Sperrbildschirm-Text satzweise.
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = if (art == Feldart.NAME) {
                            KeyboardCapitalization.Words
                        } else {
                            KeyboardCapitalization.Sentences
                        },
                        autoCorrectEnabled = false,
                        imeAction = if (art == Feldart.NAME) ImeAction.Done else ImeAction.Default,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag(art.tag + "_feld"),
                )
            }
            Button(
                onClick = { onWert(bereinigt) },
                enabled = aenderbar && mangel == null && bereinigt != gespeichert,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                    .testTag(art.tag + "_speichern"),
            ) { Text(stringResource(R.string.anzeige_speichern)) }
            OutlinedButton(
                onClick = { onWert("") },
                enabled = aenderbar && gespeichert.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                    .testTag(art.tag + "_zuruecksetzen"),
            ) { Text(stringResource(R.string.anzeige_zuruecksetzen)) }
            Vorschau(art, if (mangel == null) bereinigt else gespeichert)
            Text(
                stringResource(R.string.anzeige_stand_titel) + ": " + stringResource(standText(stand)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(art.tag + "_stand"),
            )
        }
    }
}

/** Zeichenzähler (bei [Feldart.TEXT] mit Zeilen) bzw. der Fehlertext zum [mangel]. */
@Composable
private fun Zaehler(art: Feldart, bereinigt: String, mangel: Anzeigemangel?) {
    val zeichen = Anzeigetexte.zeichen(bereinigt)
    val text = when {
        mangel == Anzeigemangel.ZU_LANG ->
            stringResource(R.string.anzeige_fehler_lang) + " " +
                pluralStringResource(R.plurals.anzeige_zaehler, art.max, zeichen, art.max)
        mangel == Anzeigemangel.ZEILEN ->
            pluralStringResource(R.plurals.anzeige_fehler_zeilen, Anzeigetexte.ZEILEN_MAX, Anzeigetexte.ZEILEN_MAX)
        mangel != null -> stringResource(
            if (art == Feldart.NAME) R.string.anzeige_fehler_zeichen_name else R.string.anzeige_fehler_zeichen_text,
        )
        art == Feldart.TEXT -> stringResource(
            R.string.anzeige_zaehler_zeilen,
            pluralStringResource(R.plurals.anzeige_zaehler, art.max, zeichen, art.max),
            pluralStringResource(
                R.plurals.anzeige_zaehler_zeilenteil,
                Anzeigetexte.ZEILEN_MAX,
                bereinigt.count { it == '\n' } + 1,
                Anzeigetexte.ZEILEN_MAX,
            ),
        )
        else -> pluralStringResource(R.plurals.anzeige_zaehler, art.max, zeichen, art.max)
    }
    // B-09: Ein Fehler wird von TalkBack angesagt, sobald er erscheint; der Zähler selbst bleibt still (kein Ansagen je
    // Tastendruck).
    val modifier = if (mangel != null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
    Text(text, modifier)
}

/** Vorschau: der Systemsatz mit dem Namen (klar als Android-Satz gekennzeichnet) bzw. der Text, wie er steht. */
@Composable
private fun Vorschau(art: Feldart, wert: String) {
    VigilKarte(Modifier.testTag(art.tag + "_vorschau")) {
        Text(stringResource(R.string.anzeige_vorschau), style = MaterialTheme.typography.labelLarge)
        when {
            art == Feldart.NAME && wert.isEmpty() ->
                Text(stringResource(R.string.anzeige_vorschau_name_leer), style = MaterialTheme.typography.bodyMedium)
            art == Feldart.NAME -> {
                Text(stringResource(R.string.anzeige_vorschau_system), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.anzeige_vorschau_name, wert),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            wert.isEmpty() ->
                Text(stringResource(R.string.anzeige_vorschau_text_leer), style = MaterialTheme.typography.bodyMedium)
            else -> {
                Text(stringResource(R.string.anzeige_vorschau_text), style = MaterialTheme.typography.bodyMedium)
                Text(wert, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@StringRes
private fun standText(s: Standart): Int = when (s) {
    Standart.OK -> R.string.anzeige_stand_ok
    Standart.ABWEICHEND -> R.string.anzeige_stand_abweichend
    Standart.NICHT_AKTIV -> R.string.anzeige_stand_nicht_aktiv
    Standart.UNLESBAR -> R.string.anzeige_stand_unlesbar
}

/** Eingabe-Obergrenze als Vielfaches der Grenze: genug für „zu lang“, zu wenig für eine Zwischenablage-Flut. */
private const val EINGABE_FAKTOR = 3
private const val TEXT_ZEILEN = 3

/**
 * B-08: setzt `IME_FLAG_NO_PERSONALIZED_LEARNING` am Eingabefeld – die Tastatur lernt weder den Namen noch die
 * Telefonnummer des Sperrbildschirm-Texts in ihr Nutzerwörterbuch (Compose bietet das Flag nicht direkt an).
 */
private object OhneLernen : PlatformTextInputInterceptor {
    override suspend fun interceptStartInputMethod(
        request: PlatformTextInputMethodRequest,
        nextHandler: PlatformTextInputSession,
    ): Nothing = nextHandler.startInputMethod(
        object : PlatformTextInputMethodRequest {
            override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                val verbindung = request.createInputConnection(outAttributes)
                outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                return verbindung
            }
        },
    )
}
