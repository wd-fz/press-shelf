package org.wd_fz.pressshelf.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowInsetsControllerCompat

@Composable
internal actual fun systemSeedColor(dark: Boolean): Color = when {
    Build.VERSION.SDK_INT < 31 -> Color(0xFF096653)
    dark -> colorResource(android.R.color.system_accent1_200)
    else -> colorResource(android.R.color.system_accent1_600)
}

@Composable
internal actual fun ApplySystemBarTheme(dark: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(context, dark) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

internal actual val supportsPredictiveBack: Boolean get() = Build.VERSION.SDK_INT >= 34
