package com.termux.terminal

/**
 * One search hit. Rows are absolute (`0` = oldest scrollback row); [endCol] is exclusive, matching
 * the engine's `TerminalMatch`.
 */
data class SearchMatch(
    val startRow: Int,
    val startCol: Int,
    val endRow: Int,
    val endCol: Int,
)
