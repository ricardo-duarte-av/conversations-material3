package eu.siacs.conversations.m3

import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/** Toolchain smoke test: ensures Kotlin + Compose compile alongside the Java code base. */
@Composable
internal fun BootstrapProbe() {
    MaterialExpressiveTheme { Text("Conversations M3") }
}
