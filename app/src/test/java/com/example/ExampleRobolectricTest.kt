package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.BAZAARLINK_DEFAULT_MODEL
import com.example.ai.BazaarlinkChatRequest
import com.example.ai.BazaarlinkMessage
import com.example.ai.BazaarlinkResponseFormat
import com.example.ai.BazaarlinkServiceFactory
import com.example.ai.RecallAiService
import com.example.model.MemoryCategory
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
  fun `memory item overdue and enum fallbacks work safely`() {
    val now = 1_700_000_000_000L
    val overdueItem = com.example.model.MemoryItem(
      id = "m1",
      title = "Test",
      category = "URGENT",
      status = "ACTIVE",
      reminderAtMillis = now - 60_000L
    )
    assertEquals(true, overdueItem.isOverdue(now))
    assertEquals(false, overdueItem.isUpcoming(now))

    val unknownEnum = com.example.model.MemoryItem(
      category = "UNKNOWN_VALUE",
      status = "UNKNOWN_STATUS"
    )
    assertEquals(com.example.model.MemoryCategory.PERSONAL, unknownEnum.categoryEnum)
    assertEquals(com.example.model.MemoryStatus.ACTIVE, unknownEnum.statusEnum)
  }

  @Test
  fun `bazaarlink service factory serializes qwen model default and builds retrofit service`() {
    val moshi = BazaarlinkServiceFactory.createMoshi()
    val adapter = moshi.adapter(BazaarlinkChatRequest::class.java)

    val streamRequest = BazaarlinkChatRequest(
      messages = listOf(BazaarlinkMessage(role = "user", content = "Summarize my tasks")),
      stream = true
    )
    val streamJson = adapter.toJson(streamRequest)
    assertEquals(BAZAARLINK_DEFAULT_MODEL, streamRequest.model)
    assertTrue(streamJson.contains("\"model\":\"qwen/qwen3.7-flash:free\""))
    assertTrue(streamJson.contains("\"stream\":true"))
    assertFalse(streamJson.contains("response_format"))

    val structuredRequest = BazaarlinkChatRequest(
      messages = listOf(BazaarlinkMessage(role = "user", content = "Organize note")),
      responseFormat = BazaarlinkResponseFormat(type = "json_object")
    )
    val structuredJson = adapter.toJson(structuredRequest)
    assertTrue(structuredJson.contains("\"response_format\":{\"type\":\"json_object\"}"))

    val service = BazaarlinkServiceFactory.create(OkHttpClient())
    assertNotNull(service)
  }

  @Test
  fun `recall ai service extracts fenced json and parses organized result`() {
    val rawFencedResponse = """
      Here is your organized capture:
      ```json
      {
        "title": "Submit Q3 budget report",
        "category": "WORK",
        "actionableTask": true,
        "tags": ["#finance", "Quarterly"],
        "subtasks": ["Verify totals", "Email leadership"],
        "suggestedReminderIso": "2026-11-22T09:30:00",
        "suggestedReminderLabel": "Tomorrow 9:30 AM",
        "aiNote": "Scheduled for tomorrow morning before the review."
      }
      ```
    """.trimIndent()

    val extracted = RecallAiService.extractJsonObjectString(rawFencedResponse)
    assertTrue(extracted.startsWith("{"))
    assertTrue(extracted.endsWith("}"))

    val parsed = RecallAiService.parseOrganizedResult(rawFencedResponse, "submit q3 budget")
    assertEquals("Submit Q3 budget report", parsed.title)
    assertEquals(MemoryCategory.WORK, parsed.category)
    assertTrue(parsed.actionableTask)
    assertEquals(listOf("finance", "quarterly"), parsed.tags)
    assertEquals(listOf("Verify totals", "Email leadership"), parsed.subtasks)
    assertNotNull(parsed.suggestedReminderMillis)
    assertEquals("Tomorrow 9:30 AM", parsed.suggestedReminderLabel)
    assertEquals("Scheduled for tomorrow morning before the review.", parsed.aiNote)
  }

  @Test
  fun `youtube utils extracts video ids and builds thumbnails correctly`() {
    val standardUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    val shortUrl = "https://youtu.be/dQw4w9WgXcQ"
    val embedUrl = "https://www.youtube.com/embed/dQw4w9WgXcQ"
    val queryUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"

    assertEquals("dQw4w9WgXcQ", com.example.model.YouTubeUtils.extractVideoId(standardUrl))
    assertEquals("dQw4w9WgXcQ", com.example.model.YouTubeUtils.extractVideoId(shortUrl))
    assertEquals("dQw4w9WgXcQ", com.example.model.YouTubeUtils.extractVideoId(embedUrl))
    assertEquals("dQw4w9WgXcQ", com.example.model.YouTubeUtils.extractVideoId(queryUrl))

    val thumb = com.example.model.YouTubeUtils.getThumbnailUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
    assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg", thumb)

    val invalidUrl = "https://example.com/not-youtube"
    assertEquals(null, com.example.model.YouTubeUtils.extractVideoId(invalidUrl))
  }

  @Test
  fun `photos and writings memory category and spaces category behave safely`() {
    val category = MemoryCategory.PHOTOS_AND_WRITINGS
    assertEquals("Photos & Writings", category.displayName)

    val item = com.example.model.MemoryItem(
      category = "PHOTOS_AND_WRITINGS",
      photoUri = "content://media/external/images/media/123",
      youtubeUrl = "https://youtu.be/dQw4w9WgXcQ"
    )
    assertEquals(MemoryCategory.PHOTOS_AND_WRITINGS, item.categoryEnum)
    assertEquals("content://media/external/images/media/123", item.photoUri)
    assertEquals("https://youtu.be/dQw4w9WgXcQ", item.youtubeUrl)

    val spaceCategories = com.example.model.SpaceCategory.entries.map { it.displayName }
    assertTrue(spaceCategories.contains("Creative & Studio"))
    assertTrue(spaceCategories.contains("Projects & Tasks"))
    assertTrue(spaceCategories.contains("Personal Archive"))
    assertTrue(spaceCategories.contains("Community & Shared"))
  }

  @Test
  fun `task timer state computes formatted string and progress percentage accurately`() {
    val timer = com.example.model.TaskTimerState(
      taskId = "task_1",
      taskTitle = "Deep Work Session",
      totalDurationSeconds = 1500,
      remainingSeconds = 1500,
      isRunning = true
    )
    assertEquals("25:00", timer.formattedRemaining)
    assertEquals(0f, timer.progress, 0.001f)

    val halfwayTimer = timer.copy(remainingSeconds = 750)
    assertEquals("12:30", halfwayTimer.formattedRemaining)
    assertEquals(0.5f, halfwayTimer.progress, 0.001f)

    val oneMinuteTimer = timer.copy(remainingSeconds = 65)
    assertEquals("01:05", oneMinuteTimer.formattedRemaining)

    val zeroTimer = timer.copy(remainingSeconds = 0)
    assertEquals("00:00", zeroTimer.formattedRemaining)
    assertEquals(1f, zeroTimer.progress, 0.001f)
  }
}
