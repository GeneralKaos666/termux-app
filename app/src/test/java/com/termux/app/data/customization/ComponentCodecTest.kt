package com.termux.app.data.customization

import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysGlyphSet
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.SessionStatusAppearance
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.shared.logger.Logger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ComponentCodecTest {

    @Test
    fun `session bar codec roundtrips styles and custom actions`() {
        val customization = SessionBarCustomization(
            style = SessionBarStyle(
                bar = PartStyle(
                    fill = 0xFF102030.toInt(),
                    content = 0xFFA0B0C0.toInt(),
                    outline = 0xFF010203.toInt(),
                    outlineWidthDp = 3,
                    transparencyPercent = 40,
                    cornerStyle = CornerStyle.CUT,
                    cornerRadiusDp = 12,
                    size = 56f,
                ),
                tabActive = PartStyle(fill = 0xFF203040.toInt(), size = 10f),
                tabInactive = PartStyle(fill = 0xFF304050.toInt(), size = 12f),
                indicator = PartStyle(content = 0xFF405060.toInt(), size = 4f),
                collapse = PartStyle(fill = 0xFF506070.toInt(), size = 24f),
                newSession = PartStyle(fill = 0xFF607080.toInt(), size = 28f),
                actionButton = PartStyle(
                    content = 0xFF708090.toInt(),
                    cornerStyle = CornerStyle.ROUNDED,
                    size = 20f,
                ),
            ),
            controls = listOf(
                SessionBarControl(
                    id = "custom.send",
                    action = SessionBarAction.SendText("echo hi", true),
                    slot = SessionBarSlot.LEADING,
                    label = "Say",
                    icon = SessionBarIcon.PLAY,
                    style = PartStyle(fill = 0xFF8090A0.toInt(), size = 22f),
                ),
                SessionBarControl(
                    id = "custom.command",
                    action = SessionBarAction.RunCommand("ls -la"),
                    slot = SessionBarSlot.TRAILING,
                    label = "Run",
                    icon = SessionBarIcon.PROMPT,
                ),
                SessionBarControl(
                    id = "custom.snippet",
                    action = SessionBarAction.InsertSnippet("snippet-1", false),
                    slot = SessionBarSlot.TRAILING,
                    enabled = false,
                    label = "Snip",
                    icon = SessionBarIcon.SNIPPET,
                ),
            ),
            status = SessionStatusCustomization(
                idle = SessionStatusAppearance(SessionStatusGlyph.PAUSE, 0xFF112233.toInt()),
                busy = SessionStatusAppearance(SessionStatusGlyph.PLAY, 0xFF445566.toInt()),
                unseen = SessionStatusAppearance(SessionStatusGlyph.BELL, 0xFF778899.toInt()),
                exited = SessionStatusAppearance(SessionStatusGlyph.CHECK, 0xFF99AABB.toInt()),
                error = SessionStatusAppearance(SessionStatusGlyph.CROSS, 0xFFCCDDEE.toInt()),
            ),
        )

        assertEquals(
            customization,
            ComponentCodec.decodeSessionBar(ComponentCodec.encodeSessionBar(customization)),
        )
    }

    @Test
    fun `old session bar json without status decodes defaults`() {
        val decoded = ComponentCodec.decodeSessionBar("""{"style":{},"controls":null}""")
        assertEquals(SessionStatusCustomization(), decoded.status)
    }

    @Test
    fun `unknown status glyph decodes as default and colour is forced opaque`() {
        val decoded = ComponentCodec.decodeSessionBar(
            """{"status":{"busy":{"glyph":"nope","color":1193046}}}""",
        )
        assertNull(decoded.status.busy.glyph)
        assertEquals(0xFF123456.toInt(), decoded.status.busy.color)
    }

    @Test
    fun `extra keys codec roundtrips pages, labels and popups`() {
        val customization = ExtraKeysCustomization(
            glyphSet = ExtraKeysGlyphSet.SYMBOLS,
            style = ExtraKeysStyle(
                bar = PartStyle(fill = 0xFF112233.toInt(), transparencyPercent = 30),
                keyNormal = PartStyle(fill = 0xFF223344.toInt(), content = 0xFFDDEECC.toInt(), size = 14f),
                keyModifier = PartStyle(fill = 0xFF334455.toInt(), size = 13f),
                keyModifierActive = PartStyle(fill = 0xFF445566.toInt(), size = 13f),
                keyPressed = PartStyle(fill = 0xFF556677.toInt(), size = 15f),
                keyPopup = PartStyle(fill = 0xFF667788.toInt(), outline = 0xFF778899.toInt()),
                writingField = PartStyle(fill = 0xFF8899AA.toInt(), size = 60f),
                pageDots = PartStyle(
                    fill = 0xFF99AABB.toInt(),
                    content = 0xFFCCDDEE.toInt(),
                    outline = 0xFFBBCCDD.toInt(),
                    transparencyPercent = 35,
                    cornerStyle = CornerStyle.CUT,
                    cornerRadiusDp = 9,
                    size = 6f,
                ),
                snippetChip = PartStyle(fill = 0xFF99AABB.toInt(), size = 14f),
            ),
            page1 = ExtraKeysPage(
                listOf(
                    listOf(
                        ExtraKeySpec(
                            value = "ESC",
                            label = "Esc",
                            popup = ExtraKeySpec(value = "ESC2"),
                        ),
                        ExtraKeySpec(value = "/"),
                    ),
                    listOf(
                        ExtraKeySpec(value = "CTRL", label = "Ctrl"),
                        ExtraKeySpec(value = "ALT", label = "Alt"),
                    ),
                ),
            ),
            page2 = ExtraKeysPage(
                listOf(
                    listOf(
                        ExtraKeySpec(
                            value = "HOME",
                            label = "Home",
                            popup = ExtraKeySpec(value = "END", label = "End"),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(
            customization,
            ComponentCodec.decodeExtraKeys(ComponentCodec.encodeExtraKeys(customization)),
        )
    }

    @Test
    fun `extra keys codec roundtrips macro flags on keys and popups`() {
        val customization = ExtraKeysCustomization(
            page1 = ExtraKeysPage(
                listOf(
                    listOf(
                        ExtraKeySpec(
                            value = "CTRL c",
                            label = "Copy",
                            popup = ExtraKeySpec(
                                value = "CTRL d",
                                label = "Exit",
                                isMacro = true,
                            ),
                            isMacro = true,
                        ),
                        ExtraKeySpec(value = "HOME RIGHT", isMacro = true),
                        ExtraKeySpec(value = "A"),
                    ),
                ),
            ),
        )
        assertEquals(
            customization,
            ComponentCodec.decodeExtraKeys(ComponentCodec.encodeExtraKeys(customization)),
        )
        assertEquals(
            customization,
            ComponentCodec.decodeExtraKeysDraft(
                ComponentCodec.encodeExtraKeysDraft(customization),
            ),
        )
    }

    @Test
    fun `draft codec preserves invalid studio values until save`() {
        val sessionBar = SessionBarCustomization(
            style = SessionBarStyle(bar = PartStyle(size = 999f, outlineWidthDp = 99)),
            controls = listOf(
                SessionBarControl(
                    id = "blank",
                    action = SessionBarAction.SendText("   ", false),
                    slot = SessionBarSlot.TRAILING,
                    label = "  ",
                    style = PartStyle(size = 999f),
                ),
                SessionBarControl(
                    id = "long",
                    action = SessionBarAction.RunCommand("x".repeat(100)),
                    slot = SessionBarSlot.LEADING,
                    label = "L".repeat(50),
                ),
            ),
        )
        assertEquals(
            sessionBar,
            ComponentCodec.decodeSessionBarDraft(
                ComponentCodec.encodeSessionBarDraft(sessionBar),
            ),
        )
        val sanitizedBar = ComponentCodec.decodeSessionBar(ComponentCodec.encodeSessionBar(sessionBar))
        assertEquals(4, sanitizedBar.style.bar.outlineWidthDp)
        assertEquals(72f, sanitizedBar.style.bar.size)
        assertEquals(listOf("long"), sanitizedBar.controls?.map { it.id })

        val extraKeys = ExtraKeysCustomization(
            style = ExtraKeysStyle(keyNormal = PartStyle(size = 999f)),
            page1 = ExtraKeysPage(
                listOf(
                    emptyList(),
                    listOf(
                        ExtraKeySpec(
                            value = "",
                            label = "toolonglabel",
                            popup = ExtraKeySpec(
                                value = "",
                                label = "poptoolong",
                                popup = ExtraKeySpec("nested"),
                            ),
                        ),
                    ),
                ),
            ),
            page2 = ExtraKeysPage(emptyList()),
        )
        assertEquals(
            extraKeys,
            ComponentCodec.decodeExtraKeysDraft(
                ComponentCodec.encodeExtraKeysDraft(extraKeys),
            ),
        )
        val sanitizedExtra = ComponentCodec.decodeExtraKeys(
            ComponentCodec.encodeExtraKeys(extraKeys),
        )
        assertEquals(20f, sanitizedExtra.style.keyNormal.size)
        assertEquals(null, sanitizedExtra.page1)
        assertEquals(null, sanitizedExtra.page2)
    }

    @Test
    fun `extra keys codec decodes app glyph set`() {
        val decoded = ComponentCodec.decodeExtraKeys("""{"glyph_set":"symbols"}""")
        assertEquals(ExtraKeysGlyphSet.SYMBOLS, decoded.glyphSet)
        assertNull(
            ComponentCodec.decodeExtraKeys("""{"glyph_set":"nope"}""").glyphSet,
        )
    }

    @Test
    fun `corrupt json decodes to defaults without throwing`() {
        assertEquals(SessionBarCustomization(), ComponentCodec.decodeSessionBar("{bad"))
        assertEquals(ExtraKeysCustomization(), ComponentCodec.decodeExtraKeys("null"))
    }

    @Test
    fun `wrong types decode to defaults`() {
        assertEquals(SessionBarCustomization(), ComponentCodec.decodeSessionBar("[1,2]"))
    }

    @Test
    fun `corrupt json logs the fallback without leaking the stored payload`() {
        val previousLevel = Logger.getLogLevel()
        Logger.setLogLevel(null, Logger.LOG_LEVEL_DEBUG)
        try {
            ShadowLog.clear()
            assertEquals(
                SessionBarCustomization(),
                ComponentCodec.decodeSessionBar("{bad secret-token"),
            )
            val logs = ShadowLog.getLogs()
            assertTrue(logs.any { it.msg?.contains("Ignoring unreadable session bar preferences") == true })
            assertTrue(logs.none { it.msg?.contains("secret-token") == true })
        } finally {
            Logger.setLogLevel(null, previousLevel)
        }
    }
}
