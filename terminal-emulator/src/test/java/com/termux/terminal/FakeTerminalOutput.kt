package com.termux.terminal

import java.nio.charset.StandardCharsets

class FakeTerminalOutput : TerminalOutput() {
    val written = StringBuilder()
    override fun write(data: ByteArray, offset: Int, count: Int) {
        written.append(String(data, offset, count, StandardCharsets.UTF_8))
    }
    override fun titleChanged(oldTitle: String?, newTitle: String?) {}
    override fun onCopyTextToClipboard(text: String?) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() {}
}