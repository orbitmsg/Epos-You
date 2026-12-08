package ru.eposyou.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.eposyou.app.data.local.AppPreferences

val LocalAppPreferences = compositionLocalOf { AppPreferences() }

@Composable
fun cardShapeFromPrefs(): RoundedCornerShape {
    val prefs = LocalAppPreferences.current
    return RoundedCornerShape(prefs.cardCornerRadiusDp.dp)
}

@Composable
fun cardPaddingFromPrefs(): Dp {
    val prefs = LocalAppPreferences.current
    return if (prefs.compactCards) 12.dp else 16.dp
}
