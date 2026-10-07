package de.ble1st.vigil.kern.modell

/**
 * Urteil der Prüfstelle (Warden `urteil.rs`). Nur [Bestaetigung] und [Verweigert] tragen Codes; die Codes
 * sind nach [Pruefcode] sortiert, [betroffen] nennt Richtlinien-IDs bzw. bei L3 Paketnamen (sortiert).
 *
 * @property ausstiege Zahl prüfbarer Ausstiege (PIN, Codes, Class-3-Biometrie, Displaysperre-Notweg).
 * @property strenge Ordnung `Erlaubt < Bestaetigung < Verweigert` (Eigenschaft „Monotonie“).
 */
sealed interface Urteil {
    val codes: List<Pruefcode>
    val betroffen: Set<String>
    val ausstiege: Int
    val strenge: Int

    fun hat(code: Pruefcode): Boolean = code in codes

    data class Erlaubt(override val ausstiege: Int) : Urteil {
        override val codes: List<Pruefcode> get() = emptyList()
        override val betroffen: Set<String> get() = emptySet()
        override val strenge: Int get() = 0
    }

    /** Rückfrage im Dialog; [wort] ist [BESTAETIGUNGSWORT], wenn ein Code es verlangt (L1, L7-Sperre). */
    data class Bestaetigung(
        override val codes: List<Pruefcode>,
        val wort: String?,
        override val betroffen: Set<String>,
        override val ausstiege: Int,
    ) : Urteil {
        override val strenge: Int get() = 1
    }

    data class Verweigert(
        override val codes: List<Pruefcode>,
        override val betroffen: Set<String>,
        override val ausstiege: Int,
    ) : Urteil {
        override val strenge: Int get() = 2
    }
}
