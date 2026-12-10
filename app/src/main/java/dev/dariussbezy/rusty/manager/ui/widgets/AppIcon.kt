package dev.dariussbezy.rusty.manager.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import dev.dariussbezy.rusty.manager.R

/** Rusty's logo, as the patched app's launcher shows it. */
@Composable
fun AppIcon(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.rusty_logo),
        contentDescription = null,
        modifier = modifier
    )
}
