package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OPENROUTER_FREE_MODEL
import com.example.ai.OpenRouterChatRequest
import com.example.ai.OpenRouterMessage
import com.example.ai.OpenRouterResponseFormat
import com.example.ai.OpenRouterServiceFactory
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
  fun `openrouter service factory serializes openrouter free default and builds retrofit service`() {
    val moshi = OpenRouterServiceFactory.createMoshi()
    val adapter = moshi.adapter(OpenRouterChatRequest::class.java)

    val streamRequest = OpenRouterChatRequest(
      messages = listOf(OpenRouterMessage(role = "user", content = "Summarize my tasks")),
      stream = true
    )
    val streamJson = adapter.toJson(streamRequest)
    assertEquals(OPENROUTER_FREE_MODEL, streamRequest.model)
    assertTrue(streamJson.contains("\"model\":\"openrouter/free\""))
    assertTrue(streamJson.contains("\"stream\":true"))
    assertFalse(streamJson.contains("response_format"))

    val structuredRequest = OpenRouterChatRequest(
      messages = listOf(OpenRouterMessage(role = "user", content = "Organize note")),
      responseFormat = OpenRouterResponseFormat(type = "json_object")
    )
    val structuredJson = adapter.toJson(structuredRequest)
    assertTrue(structuredJson.contains("\"response_format\":{\"type\":\"json_object\"}"))

    val service = OpenRouterServiceFactory.create(OkHttpClient())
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
}
