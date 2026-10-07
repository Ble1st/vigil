package de.ble1st.vigil

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import de.ble1st.vigil.ui.theme.VigilTheme

/** Einstiegspunkt der App. Zeigt vorerst nur den App-Namen. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VigilTheme {
                Startseite()
            }
        }
    }
}

/** Platzhalter-Startseite: einfaches Scaffold mit dem Text „Vigil". */
@Composable
fun Startseite(modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier.fillMaxSize()) { innenAbstand ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innenAbstand),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StartseiteVorschau() {
    VigilTheme {
        Startseite()
    }
}
