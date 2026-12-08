package com.termux.app.domain.appearance

import java.io.File

/**
 * Whether a stored background-image path can actually be shown. Image mode without a usable file
 * must fall back to the solid colour: the terminal would otherwise draw no background at all.
 */
fun isUsableBackgroundImage(path: String?): Boolean = path != null && File(path).isFile
