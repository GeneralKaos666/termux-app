package com.termux.app.data.help

import java.util.Locale

/** Wraps rendered `mandoc` HTML in a minimal offline, theme-colored document. */
object HelpManPageHtml {

    private val pairedScript = Regex("(?is)<script\\b[^>]*>.*?</script\\s*>")
    private val selfClosingScript = Regex("(?is)<script\\b[^>]*/>")
    private val remainingScript = Regex("(?is)<script\\b.*")

    fun wrap(
        manPageHtml: String,
        backgroundArgb: Int,
        foregroundArgb: Int,
        accentArgb: Int,
    ): String {
        val background = hex(backgroundArgb)
        val foreground = hex(foregroundArgb)
        val accent = hex(accentArgb)
        val body = sanitize(manPageHtml)
        return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
            * { box-sizing: border-box; }
            html, body { margin: 0; padding: 0; background-color: $background; color: $foreground; }
            body { padding: 16px; font-family: sans-serif; font-size: 16px; line-height: 1.5; overflow-wrap: anywhere; }
            h1, h2, h3, h4, h5, h6 { color: $accent; line-height: 1.25; }
            a { color: $accent; }
            pre, code, tt, kbd, samp { font-family: monospace; }
            pre { padding: 12px; border: 1px solid $accent; overflow-x: auto; white-space: pre-wrap; }
            code { color: $foreground; }
            table { border-collapse: collapse; width: 100%; margin: 12px 0; }
            th, td { border: 1px solid $accent; padding: 6px 8px; text-align: left; vertical-align: top; }
            th { color: $accent; }
            hr { border: 0; border-top: 1px solid $accent; }
            img { max-width: 100%; height: auto; }
            </style>
            </head>
            <body>
            $body
            </body>
            </html>
        """.trimIndent()
    }

    private fun sanitize(manPageHtml: String): String {
        var cleaned = pairedScript.replace(manPageHtml, "")
        cleaned = selfClosingScript.replace(cleaned, "")
        return remainingScript.replace(cleaned, "")
    }

    private fun hex(argb: Int): String =
        String.format(Locale.US, "#%06X", argb and 0x00FFFFFF)
}
