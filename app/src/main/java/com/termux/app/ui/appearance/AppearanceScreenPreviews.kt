package com.termux.app.ui.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.ui.theme.TermuxShellTheme
import java.io.File

private object AppearancePreviewPreferences : AppearancePreferences {
    override fun getFontSize(): Int = 14
    override fun setFontSize(size: Int) {}
    override fun getCursorStyleOverride(): Int? = null
    override fun getDefaultCursorStyle(): Int? = null
    override fun setCursorStyle(style: Int?) {}
    override fun getCursorBlinkRateOverride(): Int? = null
    override fun setCursorBlinkRate(rate: Int?) {}
    override fun getLigatures(): Boolean = true
    override fun setLigatures(enabled: Boolean) {}
}

private object AppearancePreviewDisplayPreferences : DisplayPreferences {
    override fun getMode(): String = "solid"
    override fun setMode(value: String) {}
    override fun getImagePath(): String? = null
    override fun setImagePath(value: String?) {}
    override fun getDim(): Int = 60
    override fun setDim(value: Int) {}
    override fun getBlur(): Int = 0
    override fun setBlur(value: Int) {}
    override fun getOpacity(): Int = 100
    override fun setOpacity(value: Int) {}
    override fun isMarginEnabled(): Boolean = false
    override fun setMarginEnabled(value: Boolean) {}
    override fun isLinkActionSheetEnabled(): Boolean = true
    override fun setLinkActionSheetEnabled(value: Boolean) {}
    override fun getInterfaceTransparency(): Int = 30
    override fun setInterfaceTransparency(value: Int) {}
    override fun imageExists(path: String): Boolean = false
}

@Preview(name = "Appearance screen", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun AppearanceScreenPreview() {
    val context = LocalContext.current
    val controller = remember(context) {
        val directory = File(context.cacheDir, "appearance-preview")
        AppearanceController(
            store = AppearanceStore(
                colorsFile = File(directory, "colors.properties"),
                fontFile = File(directory, "font.ttf"),
                preferences = AppearancePreviewPreferences,
            ),
            displayPreferences = AppearancePreviewDisplayPreferences,
        )
    }
    TermuxShellTheme {
        AppearanceScreen(
            controller = controller,
            fontSizeRange = 10..30,
            previewLines = listOf("~ $ echo hello", "hello", "~ █"),
            onPickFont = {},
            onImport = {},
            onExport = {},
            onPickBackgroundImage = {},
            onRemoveBackgroundImage = {},
            onApply = {},
        )
    }
}
