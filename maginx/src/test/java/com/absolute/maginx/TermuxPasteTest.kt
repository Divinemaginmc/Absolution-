package com.absolute.maginx

import com.absolute.maginx.linux.Termux
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Paste mode for Google Play Termux (no RUN_COMMAND): the line MAGIN X shows must match the script the site serves. */
class TermuxPasteTest {

    @Test
    fun pasteLineRunsTheServedScriptWithThisPhonesKey() {
        val secret = "ab".repeat(24)
        val line = Termux.pasteLine(secret)
        assertTrue(line, line.endsWith("| bash -s $secret"))
        // Quoted: the "?" in the address must not be treated as a shell wildcard.
        assertTrue(line, line.contains("curl -fsSL '${Termux.PASTE_URL}'"))
        assertTrue(line, line.startsWith("(command -v curl >/dev/null || pkg install -y curl) && "))
        assertEquals("https://maginx-apps.vercel.app/api/linux?get=termux-paste.sh", Termux.PASTE_URL)
    }

    @Test
    fun servedScriptAndBridgeAreInTheRepo() {
        // Gradle runs unit tests in the module folder (maginx/).
        val script = File("../apps-site/linux/termux-paste.sh")
        assertTrue("apps-site/linux/termux-paste.sh is missing", script.isFile)
        val text = script.readText()
        assertTrue(text.contains("mx-bridge.js") && text.contains("\"port\":%s") && text.contains("127.0.0.1"))
        val api = File("../apps-site/api/linux.js").readText()
        assertTrue("api/linux.js must serve termux-paste.sh", api.contains("\"termux-paste.sh\""))
        assertEquals(
            "the cloud copy of the bridge must equal the app's",
            File("src/main/assets/linux/mx-bridge.js").readText(), File("../apps-site/linux/mx-bridge.js").readText()
        )
    }
}
