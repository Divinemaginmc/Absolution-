package com.absolute.maginx.termux

/** Normalize pasted newlines for a terminal without interpreting its contents as key names. */
internal object TerminalText {
    fun normalizePaste(text: String): String = text.replace("\r\n", "\r").replace('\n', '\r')
}
