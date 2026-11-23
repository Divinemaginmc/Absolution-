package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RecallAiService
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.SearchEngineOption
import com.example.model.SharedList
import com.example.model.SpaceCategory
import com.example.model.YouTubeUtils
import com.example.util.WebSearchUtils
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Absolute Magin", appName)
  }

  @Test
  fun `memory category maps legacy raw values cleanly`() {
    assertEquals(MemoryCategory.PHOTOS, MemoryCategory.fromRaw("PHOTOS_AND_WRITINGS"))
    assertEquals(MemoryCategory.WRITINGS, MemoryCategory.fromRaw("WORK"))
    assertEquals(MemoryCategory.REMINDERS, MemoryCategory.fromRaw("URGENT"))
    assertEquals(MemoryCategory.PERSONAL, MemoryCategory.fromRaw("UNKNOWN_VALUE"))
  }

  @Test
  fun `local ai infers tomato culinary tip and natural reminder without api key`() = runTest {
    val service = RecallAiService()
    val result = service.organizeMemory(
      rawText = "Today I should cook tomato pasta tomorrow at 5pm",
      hasPhoto = false
    ).getOrThrow()

    assertTrue(result.aiNote.contains("tomato", ignoreCase = true) || result.aiNote.contains("Roast", ignoreCase = true))
    assertTrue(result.tags.contains("cooking"))
    assertNotNull(result.suggestedReminderMillis)
  }

  @Test
  fun `local ai assistant searches saved memories and streams answer locally`() = runTest {
    val service = RecallAiService()
    val memories = listOf(
      MemoryItem(
        id = "m1",
        title = "Grandma tomato sauce recipe",
        content = "Simmer crushed tomatoes with garlic and basil for 40 minutes.",
        category = MemoryCategory.IDEAS.name,
        tags = listOf("cooking", "tomato")
      )
    )
    val chunks = service.askAssistantStream(
      question = "How should I cook tomato?",
      memories = memories,
      recentHistory = emptyList()
    ).toList()

    val finalAnswer = chunks.last()
    assertTrue(finalAnswer.contains("Grandma tomato sauce recipe"))
    assertTrue(finalAnswer.contains("Culinary Tip"))
  }

  @Test
  fun `youtube utils extracts all url forms and normalizes channels`() {
    val id = "dQw4w9WgXcQ"
    assertEquals(id, YouTubeUtils.extractVideoId("https://www.youtube.com/watch?v=$id"))
    assertEquals(id, YouTubeUtils.extractVideoId("https://youtu.be/$id"))
    assertEquals(id, YouTubeUtils.extractVideoId("https://youtube.com/shorts/$id"))
    assertEquals(id, YouTubeUtils.extractVideoId("https://m.youtube.com/live/$id?feature=share"))
    assertEquals(id, YouTubeUtils.extractVideoId(id))
    assertNull(YouTubeUtils.extractVideoId("https://example.com/not-youtube"))

    assertEquals("https://www.youtube.com/watch?v=$id", YouTubeUtils.normalizeVideoUrl("youtu.be/$id"))
    assertEquals("https://www.youtube.com/embed/$id?playsinline=1&rel=0", YouTubeUtils.getEmbedUrl(id))
    assertEquals("https://img.youtube.com/vi/$id/hqdefault.jpg", YouTubeUtils.getThumbnailUrl(id))
    assertEquals("https://www.youtube.com/@mkbhd", YouTubeUtils.normalizeChannelUrl("mkbhd"))
    assertEquals("https://www.youtube.com/@mkbhd", YouTubeUtils.normalizeChannelUrl("@mkbhd"))
  }

  @Test
  fun `web search utils builds google images and fact check urls`() {
    val imgUrl = WebSearchUtils.buildGoogleImagesUrl("heirloom tomato")
    assertEquals("https://www.google.com/search?tbm=isch&q=heirloom+tomato", imgUrl)

    val factGoogle = WebSearchUtils.buildFactCheckUrl("tomato lycopene", SearchEngineOption.GOOGLE)
    assertEquals("https://www.google.com/search?q=tomato+lycopene", factGoogle)

    val factWiki = WebSearchUtils.buildFactCheckUrl("tomato", SearchEngineOption.WIKIPEDIA)
    assertEquals("https://en.wikipedia.org/wiki/Special:Search?search=tomato", factWiki)
  }

  @Test
  fun `default app settings match youtube dark and local ai defaults`() {
    val defaults = AppSettings()
    assertEquals(AppThemeMode.YOUTUBE_DARK, defaults.themeMode)
    assertTrue(defaults.aiAutoOrganize)
    assertTrue(defaults.aiProactiveReminders)
    assertEquals(SearchEngineOption.GOOGLE, defaults.searchEngine)
  }

  @Test
  fun `local search ranks matching memories and space category maps cleanly`() {
    val memories = listOf(
      MemoryItem(
        id = "p1",
        title = "Sunset garden photo",
        content = "Golden hour picture by the patio",
        category = MemoryCategory.PHOTOS.name,
        photoUri = "content://media/external/images/media/42"
      ),
      MemoryItem(
        id = "t1",
        title = "Tomato pasta idea",
        content = "Roast cherry tomatoes with garlic",
        category = MemoryCategory.IDEAS.name,
        tags = listOf("cooking", "tomato")
      )
    )

    val results = RecallAiService.searchMemoriesLocally("tomato photo", memories)
    assertEquals(2, results.size)
    assertEquals(SpaceCategory.CREATIVE, SpaceCategory.fromRaw("CREATIVE"))
    val space = SharedList(id = "s1", name = "Kitchen", category = SpaceCategory.PROJECTS.name)
    assertEquals(SpaceCategory.PROJECTS, space.categoryEnum)
  }
}
