package com.termux.app.ui.appearance

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import com.termux.R
import com.termux.app.TermuxApplication
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.ui.studio.StudioTab
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.io.File

/**
 * Robolectric tests for the appearance activity host. Staged-vs-applied behaviour is covered by
 * [AppearanceStateTest], [AppearanceControllerTest] and [AppearanceCommitterTest].
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceActivityTest {

    @Test
    fun `activity opens and renders its content`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val activity = controller.get()

        assertFalse("activity should not be finishing after setup", activity.isFinishing)
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull("activity has no content view", content)
        assertTrue("activity rendered no child view", content.childCount >= 1)
        assertTrue(
            "the appearance screen's Compose host was not installed",
            content.getChildAt(0) is ComposeView,
        )
    }

    @Test
    fun `invalid empty extra keys row blocks apply and records validation focus`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val colorsFile = TermuxConstants.TERMUX_COLOR_PROPERTIES_FILE
        val fontFile = TermuxConstants.TERMUX_FONT_FILE
        val colorsBefore = colorsFile.takeIf { it.isFile }?.readBytes()
        val fontBefore = fontFile.takeIf { it.isFile }?.readBytes()
        val appPreferences = TermuxAppSharedPreferences.build(activity)!!
        val backgroundBefore = appPreferences.terminalBackground
        val dimBefore = appPreferences.terminalBackgroundDim
        val transparencyBefore = appPreferences.interfaceTransparency
        val repository = (activity.application as TermuxApplication).customizationRepository
        val chromeBefore = repository.state.value.chrome
        val layoutBefore = repository.state.value.layout
        val componentRepository = CustomizationProvider.componentRepository
        val componentsBefore = componentRepository?.state?.value

        activity.controller.state.studio.update {
            it.copy(
                extraKeys = ExtraKeysCustomization(
                    page1 = ExtraKeysPage(listOf(emptyList())),
                ),
            )
        }
        activity.applyAppearance()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse("invalid apply must leave the screen open", activity.isFinishing)
        assertTrue("draft stays dirty for correction", activity.controller.hasUnsavedChanges)
        val alert = activity.controller.state.componentValidationAlert
        assertNotNull("invalid apply must focus the failing controls", alert)
        assertEquals(1, alert!!.issueCount)
        assertEquals("extraKeys.page1", alert.firstPath)
        assertArrayEquals(colorsBefore, colorsFile.takeIf { it.isFile }?.readBytes())
        assertArrayEquals(fontBefore, fontFile.takeIf { it.isFile }?.readBytes())
        assertEquals(backgroundBefore, appPreferences.terminalBackground)
        assertEquals(dimBefore, appPreferences.terminalBackgroundDim)
        assertEquals(transparencyBefore, appPreferences.interfaceTransparency)
        assertEquals(chromeBefore, repository.state.value.chrome)
        assertEquals(layoutBefore, repository.state.value.layout)
        assertEquals(componentsBefore, componentRepository?.state?.value)
    }

    @Test
    fun `failed apply leaves an inline retry state and keeps the screen open`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val missingCandidate = File(activity.cacheDir, "missing-image.jpg")
        activity.controller.stageBackgroundImage(missingCandidate)

        activity.applyAppearance()
        val deadline = System.currentTimeMillis() + 3_000
        while (
            System.currentTimeMillis() < deadline &&
            (activity.controller.state.busy || activity.controller.state.applyPhase != ApplyPhase.FAILED)
        ) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(ApplyPhase.FAILED, activity.controller.state.applyPhase)
        assertFalse("failed apply must leave the screen open", activity.isFinishing)
        assertTrue("draft stays dirty for retry", activity.controller.hasUnsavedChanges)
        assertFalse("busy clears after failure", activity.controller.state.busy)
    }

    @Test
    fun `stored hidden extra-keys chevron loads into the appearance draft`() {
        val appPreferences = TermuxAppSharedPreferences.build(RuntimeEnvironment.getApplication())!!
        val before = appPreferences.shouldShowExtraKeysHandle()
        try {
            appPreferences.setShowExtraKeysHandle(false)
            val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
            shadowOf(Looper.getMainLooper()).idle()

            assertFalse(controller.get().controller.state.showExtraKeysHandle)
            assertFalse(controller.get().controller.hasUnsavedChanges)
        } finally {
            appPreferences.setShowExtraKeysHandle(before)
        }
    }

    @Test
    fun `deep link extra opens bar and keys with matching sub-tab`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = Intent(context, AppearanceActivity::class.java).apply {
            putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, AppearanceTab.BAR_KEYS.name)
            putExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB, StudioTab.EXTRA_KEYS.name)
        }
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        assertEquals(AppearanceTab.BAR_KEYS, activity.parsedInitialTab)
        assertEquals(StudioTab.EXTRA_KEYS, activity.parsedInitialStudioTab)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `deep link extra opens status indicator tab`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = Intent(context, AppearanceActivity::class.java).apply {
            putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, AppearanceTab.STATUS_INDICATOR.name)
        }
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        assertEquals(AppearanceTab.STATUS_INDICATOR, activity.parsedInitialTab)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `screen destroy deletes staged candidates and keeps active files`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val cache = activity.cacheDir
        val fontCandidate = File(cache, "staged-font.ttf").apply { writeBytes(byteArrayOf(1, 2)) }
        val backgroundCandidate = File(cache, "staged-bg.img").apply { writeBytes(byteArrayOf(3, 4)) }
        val activeFile = File(activity.filesDir, "active-untouched").apply { writeBytes(byteArrayOf(5)) }
        activity.controller.chooseFont(fontCandidate)
        activity.controller.stageBackgroundImage(backgroundCandidate)

        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(fontCandidate.exists())
        assertFalse(backgroundCandidate.exists())
        assertTrue(activeFile.exists())
    }

    @Test
    fun `full draft and pending files restore from saved instance state`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val state = activity.controller.state
        val fontCandidate = File(activity.cacheDir, "draft-font.ttf").apply { writeBytes(byteArrayOf(1, 2)) }
        val backgroundCandidate = File(activity.cacheDir, "draft-bg.img").apply { writeBytes(byteArrayOf(3, 4)) }
        state.setForeground(0xFF123456.toInt())
        state.setFontSize(23)
        state.display = state.display.copy(dim = 17, fit = com.termux.app.domain.appearance.WallpaperFit.FIT)
        state.chrome = state.chrome.copy(accent = 0xFF654321.toInt())
        state.layout = state.layout.copy(cornerRadiusDp = 7)
        state.showExtraKeysHandle = false
        state.statusIndicator = com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings(
            template = "draft",
            durationMs = 1234,
        )
        activity.controller.chooseFont(fontCandidate)
        activity.controller.stageBackgroundImage(backgroundCandidate)
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val restoredActivity = Robolectric.buildActivity(
            AppearanceActivity::class.java,
            activity.intent,
        ).setup(saved).get()
        shadowOf(Looper.getMainLooper()).idle()
        val restored = restoredActivity.controller.state

        assertEquals(0xFF123456.toInt(), restored.draft.colors.foreground)
        assertEquals(23, restored.draft.fontSize)
        assertEquals(17, restored.display.dim)
        assertEquals(com.termux.app.domain.appearance.WallpaperFit.FIT, restored.display.fit)
        assertEquals(0xFF654321.toInt(), restored.chrome.accent)
        assertEquals(7, restored.layout.cornerRadiusDp)
        assertFalse(restored.showExtraKeysHandle)
        assertEquals("draft", restored.statusIndicator.template)
        assertEquals(1234, restored.statusIndicator.durationMs)
        assertEquals(fontCandidate, restored.pendingFontSource)
        assertEquals(backgroundCandidate, restored.pendingBackgroundImage)
        assertTrue(restoredActivity.controller.hasUnsavedChanges)
    }

    @Test
    fun `saved draft codec uses status_indicator and accepts legacy indicator key`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val state = controller.get().controller.state
        state.statusIndicator = state.statusIndicator.copy(template = "saved", durationMs = 2345)
        val encoded = AppearanceSavedStateCodec.encode(state)
        assertTrue(encoded.contains("\"status_indicator\":"))

        val legacy = encoded.replace("\"status_indicator\":", "\"indicator\":")
        val decoded = AppearanceSavedStateCodec.decode(legacy)
        assertEquals("saved", decoded?.statusIndicator?.template)
        assertEquals(2345, decoded?.statusIndicator?.durationMs)
    }

    @Test
    fun `studio draft and cleared pages restore from saved instance state`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val state = activity.controller.state
        state.studio.clearExtraKeysPage(1)
        state.studio.update {
            it.copy(
                sessionBar = SessionBarCustomization(
                    controls = emptyList(),
                    style = it.sessionBar.style.copy(bar = PartStyle(fill = 0xFF112233.toInt())),
                ),
                extraKeys = it.extraKeys.copy(
                    page1 = null,
                    page2 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("SAVED")))) ,
                ),
            )
        }
        val saved = Bundle()
        controller.saveInstanceState(saved)

        val restoredController = Robolectric.buildActivity(
            AppearanceActivity::class.java,
            activity.intent,
        ).setup(saved).get()
        shadowOf(Looper.getMainLooper()).idle()
        val restored = restoredController.controller.state.studio

        assertTrue(1 in restored.explicitlyClearedExtraKeysPages)
        assertEquals(0xFF112233.toInt(), restored.draft.sessionBar.style.bar?.fill)
        assertTrue(restored.draft.sessionBar.controls != null)
        assertEquals("SAVED", restored.draft.extraKeys.page2!!.rows.single().single().value)
        assertTrue(restoredController.controller.hasUnsavedChanges)
    }
}
