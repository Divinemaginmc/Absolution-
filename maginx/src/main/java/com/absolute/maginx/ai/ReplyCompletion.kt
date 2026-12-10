package com.absolute.maginx.ai

/** A cautious presentation hint, not a claim about the provider's finish reason. */
object ReplyCompletion {
    private val dangling = Regex("(?i)(?:\\b(?:you|we|they|i|it|he|she)(?:['’](?:re|ve|ll|m|d|s))|\\b(?:and|but|because|although|while|the|a|an|to|of))$")
    fun storyMayBeIncomplete(text: String): Boolean {
        val t = text.trimEnd()
        return t.length >= 200 && dangling.containsMatchIn(t)
    }
    const val storyWarning = "The story may have ended early. Ask me to continue if it was cut off."
}
