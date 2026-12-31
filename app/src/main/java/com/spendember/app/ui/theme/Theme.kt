package com.spendember.app.ui.theme

import android.app.Activity
import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

internal val CardShape = RoundedCornerShape(20.dp)
internal val FieldShape = RoundedCornerShape(14.dp)
internal val PillShape: RoundedCornerShape = CircleShape

/** Only the date and time pickers read these; the app's own parts use [Tone]. */
private fun scheme(colors: Palette, dark: Boolean) = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = colors.accent,
    onPrimary = colors.onAccent,
    primaryContainer = colors.accentFill,
    onPrimaryContainer = colors.accentText,
    secondary = colors.accentText,
    onSecondary = colors.surface,
    secondaryContainer = colors.accentFill,
    onSecondaryContainer = colors.accentText,
    tertiary = colors.warning,
    onTertiary = colors.surface,
    tertiaryContainer = colors.warningFill,
    onTertiaryContainer = colors.warning,
    background = colors.surface,
    onBackground = colors.text,
    surface = colors.surface,
    onSurface = colors.text,
    surfaceVariant = colors.field,
    onSurfaceVariant = colors.muted,
    surfaceTint = colors.panel,
    surfaceContainerLowest = colors.surface,
    surfaceContainerLow = colors.panel,
    surfaceContainer = colors.panel,
    surfaceContainerHigh = colors.raised,
    surfaceContainerHighest = colors.field,
    outline = colors.muted,
    outlineVariant = colors.field,
    error = colors.danger,
    onError = colors.surface,
)

@Composable
fun SpendemberTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalPalette provides colors) {
        MaterialTheme(
            colorScheme = scheme(colors, dark),
            typography = MoneyTypography,
            shapes = Shapes(FieldShape, FieldShape, FieldShape, CardShape, CardShape),
            content = content,
        )
    }
}

/** Switches this app between light and dark. Android remembers the choice, and redraws the app. */
fun setDarkTheme(context: Context, dark: Boolean) {
    context.getSystemService(UiModeManager::class.java)
        .setApplicationNightMode(if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
}

/**
 * The app is light until the user chooses dark, also on a dark phone. Does something at the first screen only: a
 * process that Android starts for a widget shows no colours.
 */
internal fun startLight(app: Application) {
    val prefs = app.getSharedPreferences("look", Context.MODE_PRIVATE)
    if (prefs.getBoolean(STARTED, false)) return
    app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
            app.unregisterActivityLifecycleCallbacks(this)
            val phone = app.getSystemService(UiModeManager::class.java).nightMode
            // On a light phone the app is light already, or dark because the user chose that in version 0.5.0 or
            // older. That stays. Right after an update, Android tells about the choice only a moment later.
            val delay = if (phone == UiModeManager.MODE_NIGHT_NO) SETTLED else 0
            Handler(Looper.getMainLooper()).postDelayed({
                val night = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                if (delay == 0L || night != Configuration.UI_MODE_NIGHT_YES) setDarkTheme(app, dark = false)
                prefs.edit { putBoolean(STARTED, true) }
            }, delay)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    })
}

private const val STARTED = "started"
private const val SETTLED = 3_000L
