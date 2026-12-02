package com.example

import com.example.ui.cinema.CutsceneDirector
import com.example.ui.cinema.CutsceneDirector.Cut
import com.example.ui.cinema.CutsceneDirector.Decision
import com.example.ui.cinema.CutsceneDirector.Mode
import com.example.ui.cinema.CutsceneLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 🎬 When cutscenes may play: gaps, no repeats, Social-EQ freeze, keyboard rule, Settings. */
class CutsceneDirectorTest {
    private var now = 1_000_000L
    private fun dir(mode: Mode = Mode.BIG) = CutsceneDirector { now }.also { it.mode = mode }
    private fun big(kind: String = "killSkeleton") = Cut(kind, true, 7)
    private fun micro(kind: String = "golem") = Cut(kind, false, 7)

    @Test
    fun `off never plays`() {
        val d = dir(Mode.OFF)
        assertEquals(Decision.DROP, d.request(big()))
        assertEquals(Decision.DROP, d.request(micro()))
    }

    @Test
    fun `a big moment plays and the next one waits its turn`() {
        val d = dir()
        assertEquals(Decision.PLAY, d.request(big("ambush")))
        assertEquals(Decision.DEFER, d.request(big("killSkeleton")))
        assertNull("still playing", d.pollPending())
        now += 7_000; d.onEnded()
        assertNull("gap after the cut", d.pollPending())
        now += CutsceneDirector.BIG_GAP_MS
        assertEquals("killSkeleton", d.pollPending()?.kind)
        assertTrue(d.isPlaying)
    }

    @Test
    fun `a waiting big moment expires`() {
        val d = dir()
        d.request(big("ambush")); d.request(big("mvp"))
        now += CutsceneDirector.PENDING_TTL_MS + 1; d.onEnded()
        now += CutsceneDirector.BIG_GAP_MS
        assertNull(d.pollPending())
    }

    @Test
    fun `micro cuts are spaced out and never repeat`() {
        val d = dir(Mode.BIG)
        assertEquals(Decision.PLAY, d.request(micro("golem")))
        assertEquals("dropped while playing", Decision.DROP, d.request(micro("warden")))
        now += 4_000; d.onEnded()
        now += 30_000
        assertEquals("BIG mode needs 45 s", Decision.DROP, d.request(micro("warden")))
        now += 16_000
        assertEquals("same kind twice in a row", Decision.DROP, d.request(micro("golem")))
        assertEquals(Decision.PLAY, d.request(micro("warden")))
        now += 4_000; d.onEnded(); now += 50_000
        assertEquals("golem seen < 2 min ago", Decision.DROP, d.request(micro("golem")))
        now += CutsceneDirector.MICRO_REPEAT_MS
        assertEquals(Decision.PLAY, d.request(micro("golem")))
    }

    @Test
    fun `max mode allows micro cuts every 20 s`() {
        val d = dir(Mode.MAX)
        d.request(micro("golem")); now += 3_000; d.onEnded(); now += 20_000
        assertEquals(Decision.PLAY, d.request(micro("allay")))
    }

    @Test
    fun `social eq freeze blocks everything`() {
        val d = dir()
        d.frozenUntil = now + 60_000
        assertEquals(Decision.DROP, d.request(big()))
        assertEquals(Decision.DROP, d.request(micro()))
        now += 61_000
        assertEquals(Decision.PLAY, d.request(big()))
    }

    @Test
    fun `keyboard rule - big waits until you send, micro is dropped`() {
        val d = dir()
        d.keyboardOpen = true
        assertEquals(Decision.DEFER, d.request(big("beatTwin")))
        assertEquals(Decision.DROP, d.request(micro()))
        assertNull(d.pollPending())
        d.keyboardOpen = false
        assertEquals("beatTwin", d.pollPending()?.kind)
    }

    @Test
    fun `a cut that never reports its end frees the slot`() {
        val d = dir()
        d.request(big("ambush"))
        now += CutsceneDirector.STUCK_MS + 1
        now += CutsceneDirector.BIG_GAP_MS
        assertEquals(Decision.PLAY, d.request(big("mvp")))
    }

    @Test
    fun `hp marks trigger the twin beatdown at 75, 50 and 25 percent`() {
        assertEquals(0.75, CutsceneDirector.crossedMark(100, 70, 100)!!, 1e-9)
        assertEquals(0.5, CutsceneDirector.crossedMark(60, 45, 100)!!, 1e-9)
        assertEquals(0.25, CutsceneDirector.crossedMark(30, 20, 100)!!, 1e-9)
        assertNull("no mark crossed", CutsceneDirector.crossedMark(70, 60, 100))
        assertNull("0 HP = twinDown instead", CutsceneDirector.crossedMark(20, 0, 100))
        assertNull("healing", CutsceneDirector.crossedMark(40, 60, 100))
        assertNotNull("big max hp", CutsceneDirector.crossedMark(400, 350, 480))
    }

    @Test
    fun `same seed on every phone, old ops are recognisable`() {
        assertEquals(CutsceneDirector.seedOf("abc-1-2killSkeleton"), CutsceneDirector.seedOf("abc-1-2killSkeleton"))
        assertTrue(CutsceneDirector.seedOf("x") > 0)
        val t = 1_764_000_000_000L
        assertEquals(t, CutsceneDirector.sidTime(t.toString(36) + "-zz-3"))
        assertEquals(0L, CutsceneDirector.sidTime("nonsense!"))
    }

    @Test
    fun `kotlin kind lists match the cutscene engine`() {
        val js = listOf(File("src/main/assets/cinema/cutscene.js"), File("app/src/main/assets/cinema/cutscene.js")).first { it.exists() }.readText()
        val kinds = Regex("""CUTS\.([A-Za-z]+) = function""").findAll(js).map { it.groupValues[1] }.toSet()
        assertEquals(kinds, CutsceneDirector.BIG_KINDS + CutsceneDirector.MICRO_KINDS)
        val bigJs = Regex("""var BIG = \{([^}]*)\}""").find(js)!!.groupValues[1]
        CutsceneDirector.BIG_KINDS.forEach { assertTrue("$it in BIG", bigJs.contains("$it:")) }
    }

    @Test
    fun `every cutscene with a voice has bank lines for offline play`() {
        val voiced = setOf("magin", "herobrine", "e303", "twin", "warden", "dragon", "golem", "creeper_s", "skeleton", "creeper_w", "allay", "villager")
        (CutsceneDirector.BIG_KINDS + CutsceneDirector.MICRO_KINDS).forEach { k ->
            CutsceneLines.script(k, "herobrine", "e303", "Shadow").forEach { b ->
                assertTrue("$k speaker ${b.who}", b.who in voiced)
                assertTrue("$k bank", b.bank.isNotEmpty() && b.bank.all { it.length in 3..120 })
            }
        }
        assertTrue(CutsceneLines.script("wolf").isEmpty())
        assertEquals(2, CutsceneLines.script("killSkeleton").size)
    }
}
