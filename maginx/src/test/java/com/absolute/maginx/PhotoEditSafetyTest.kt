package com.absolute.maginx

import com.absolute.maginx.ai.PhotoEditSafety
import com.absolute.maginx.ai.ReplyCompletion
import org.junit.Assert.*
import org.junit.Test

class PhotoEditSafetyTest {
    @Test fun cutoutsDoNotUseAGenerativeEditor() {
        listOf("remove the background only the human to remain", "make the background transparent", "cut the person out", "isolate the subject", "isolate the subject from the background").forEach {
            assertTrue(it, PhotoEditSafety.needsFaithfulCutout(it))
        }
        listOf("turn this photo into an anime illustration", "add a mountain background", "remove my glasses", "make the background blue").forEach {
            assertFalse(it, PhotoEditSafety.needsFaithfulCutout(it))
        }
        assertTrue(PhotoEditSafety.unavailable.contains("original photo was not changed"))
        assertTrue(PhotoEditSafety.generatedWarning.contains("may change"))
    }
    @Test fun warningIsCautiousAndFocusedOnDanglingStoryWords() {
        val lead = "A story unfolds. ".repeat(20)
        assertTrue(ReplyCompletion.storyMayBeIncomplete(lead + "You're"))
        assertTrue(ReplyCompletion.storyMayBeIncomplete(lead + "and"))
        assertFalse(ReplyCompletion.storyMayBeIncomplete(lead + "The End."))
        assertFalse(ReplyCompletion.storyMayBeIncomplete("You're"))
        assertTrue(ReplyCompletion.storyWarning.contains("may"))
    }
}
