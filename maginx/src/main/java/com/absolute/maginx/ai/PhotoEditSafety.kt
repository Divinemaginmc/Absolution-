package com.absolute.maginx.ai

/** Do not pass a request for a faithful cutout to a generative JPEG editor. */
object PhotoEditSafety {
    private val cutout = Regex("(?i)\\b(?:remove|erase|delete|cut|isolate|extract|separate|transparent|transparency)\\b")
    private val background = Regex("(?i)\\b(?:background|backdrop|bg)\\b")
    private val isolation = Regex("(?i)\\b(?:isolate|extract|cutout|cut-out)\\b")
    private val subject = Regex("(?i)\\b(?:person|people|human|subject|face|body|portrait|me|him|her|them)\\b")
    private val out = Regex("(?i)\\b(?:cut|isolate|extract|separate)\\b.*\\b(?:out|only|from)\\b|\\b(?:only|just)\\s+(?:the\\s+)?(?:person|human|subject)\\b")
    fun needsFaithfulCutout(text: String): Boolean =
        (cutout.containsMatchIn(text) && background.containsMatchIn(text)) ||
            ((out.containsMatchIn(text) || isolation.containsMatchIn(text)) && subject.containsMatchIn(text)) ||
            (text.contains("transparent", true) && subject.containsMatchIn(text))

    const val unavailable = "I can't reliably remove the background while preserving the original person yet. The current photo editor generates a new image and can't produce a faithful transparent cutout. Your original photo was not changed."
    const val generatedWarning = "This is AI-generated or edited, not a verified pixel-accurate edit; faces, text and other details may change."
}
