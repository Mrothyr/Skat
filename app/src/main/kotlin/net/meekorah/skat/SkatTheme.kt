package net.meekorah.skat

import androidx.compose.runtime.Composable
import net.meekorah.forma.FormaTheme
import net.meekorah.forma.provider.rememberSharedFormaConfig

/** App theme: follows the device-wide shared Forma config, falls back to Forma defaults. */
@Composable
fun SkatTheme(content: @Composable () -> Unit) {
    FormaTheme(config = rememberSharedFormaConfig(), content = content)
}
