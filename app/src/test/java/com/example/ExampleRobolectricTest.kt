package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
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
}
