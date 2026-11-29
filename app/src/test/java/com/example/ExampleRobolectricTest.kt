package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.NvidiaChatMessage
import com.example.ai.NvidiaNimClient
import com.example.ai.RecallAiService
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.FontStylePreset
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.SearchEngineOption
import com.example.model.SharedList
import com.example.model.SpaceCategory
import com.example.model.YouTubeUtils
import com.example.data.LocalVaultStore
import com.example.model.AccentPalette
import com.example.model.BackdropMode
import com.example.model.MemoriesLayoutMode
import com.example.model.MemoryStatus
import com.example.model.SpaceAccent
import com.example.model.YouTubeStarBehavior
import com.example.ui.components.AbsoluteMaginCodex
import com.example.util.WebSearchUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    assertEquals("Absolution", appName)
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
    val service = RecallAiService(enableCloudAi = false)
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
    val service = RecallAiService(enableCloudAi = false)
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
  fun `youtube utils extracts video ids, channels, and star targets`() {
    val id = "dQw4w9WgXcQ"
    assertEquals(id, YouTubeUtils.extractVideoId("https://www.youtube.com/watch?v=$id"))
    assertEquals(id, YouTubeUtils.extractVideoId("https://youtu.be/$id"))
    assertEquals(id, YouTubeUtils.extractVideoId("https://youtube.com/shorts/$id"))
    assertEquals(id, YouTubeUtils.extractVideoId("https://m.youtube.com/live/$id?feature=share"))
    assertEquals(id, YouTubeUtils.extractVideoId(id))
    assertNull(YouTubeUtils.extractVideoId("https://example.com/not-youtube"))

    assertEquals("https://www.youtube.com/watch?v=$id", YouTubeUtils.normalizeVideoUrl("youtu.be/$id"))
    assertEquals("https://m.youtube.com/watch?v=$id", YouTubeUtils.buildMobileWatchUrl(id))
    assertEquals("https://www.youtube.com/embed/$id?playsinline=1&rel=0", YouTubeUtils.getEmbedUrl(id))
    assertEquals("https://img.youtube.com/vi/$id/hqdefault.jpg", YouTubeUtils.getThumbnailUrl(id))
    assertEquals("https://www.youtube.com/@mkbhd", YouTubeUtils.normalizeChannelUrl("mkbhd"))
    assertEquals("https://www.youtube.com/@mkbhd", YouTubeUtils.normalizeChannelUrl("@mkbhd"))

    assertTrue(YouTubeUtils.isYouTubeChannelUrl("https://m.youtube.com/@veritasium"))
    assertTrue(YouTubeUtils.isYouTubeChannelUrl("@mkbhd"))
    assertFalse(YouTubeUtils.isYouTubeChannelUrl("https://www.youtube.com/watch?v=$id"))
    assertEquals("@veritasium", YouTubeUtils.extractChannelDisplayLabel("https://m.youtube.com/@veritasium/videos"))
    assertEquals(
      "https://www.youtube.com/@veritasium",
      YouTubeUtils.normalizeStarTarget("https://m.youtube.com/@veritasium")
    )
    assertEquals(
      "https://www.youtube.com/watch?v=$id",
      YouTubeUtils.normalizeStarTarget("https://m.youtube.com/shorts/$id")
    )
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
  fun `default app settings match ichigo neon cyber hud, photo grid, watermark, and local ai defaults`() {
    val defaults = AppSettings()
    assertEquals(AppThemeMode.ICHIGO_NEON, defaults.themeMode)
    assertEquals(AccentPalette.NEON_CYAN, defaults.accentPalette)
    assertEquals(BackdropMode.ICHIGO_ARTWORK, defaults.backdropMode)
    assertEquals(MemoriesLayoutMode.GRID, defaults.memoriesLayout)
    assertTrue(defaults.watermarkEnabled)
    assertEquals("ABSOLUTION", defaults.watermarkText)
    assertTrue(defaults.aiAutoOrganize)
    assertTrue(defaults.aiTrendingSuggestions)
    assertTrue(defaults.aiProactiveReminders)
    assertEquals(YouTubeStarBehavior.SAVE_MEMORY_AND_FAVORITES, defaults.youtubeStarBehavior)
    assertEquals(SearchEngineOption.GOOGLE, defaults.searchEngine)
    assertFalse(defaults.hasSeenManifesto)
    assertTrue(defaults.showWelcomeOnLaunch)
    assertTrue(defaults.showWelcomeBanner)
    assertEquals("Shadow_01", defaults.shinobiHandle)
    assertEquals("KAGE-904", defaults.squadRoomCode)
  }

  @Test
  fun `local ai trending suggestions adapts when user has saved memories`() {
    val emptySuggestions = RecallAiService.generateTrendingSuggestions(emptyList())
    assertTrue(emptySuggestions.isNotEmpty())

    val populated = listOf(
      MemoryItem(id = "m1", title = "Kyoto shrine evening lights", content = "Warm lanterns", category = MemoryCategory.PHOTOS.name, photoUri = "content://img/1"),
      MemoryItem(id = "m2", title = "Matcha whisking technique", content = "Use 175F water", category = MemoryCategory.IDEAS.name)
    )
    val echoSuggestions = RecallAiService.generateTrendingSuggestions(populated)
    assertEquals("trend_recall_recent", echoSuggestions.first().id)
    assertTrue(echoSuggestions.first().title.contains("Kyoto shrine"))
  }

  @Test
  fun `local vault store persists memories, videos, spaces, and starred youtube items`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vault = LocalVaultStore(context)
    vault.clearAfterCloudSync()

    val memId = vault.createMemory(
      ownerId = "local_guest",
      title = "Sunset Reference",
      content = "Golden hour palette",
      category = MemoryCategory.PHOTOS,
      status = MemoryStatus.ACTIVE,
      actionableTask = false,
      tags = listOf("lighting"),
      subtasks = emptyList(),
      sharedListId = null,
      sharedListName = "Personal",
      reminderAtMillis = null,
      photoUri = "content://photo/1",
      videoUri = "content://video/99",
      youtubeUrl = null,
      aiOrganized = true,
      aiNote = "Saved locally"
    )
    val spaceId = vault.createSpace(
      ownerId = "local_guest",
      name = "Studio Moodboard",
      description = "Visual shots",
      accent = SpaceAccent.FOREST,
      category = SpaceCategory.CREATIVE
    )
    vault.setSavedVideos(listOf("https://www.youtube.com/@mkbhd"))

    val (memories, spaces, videos) = vault.snapshotAllForSync()
    assertEquals(1, memories.size)
    assertEquals(memId, memories.first().id)
    assertEquals("Sunset Reference", memories.first().title)
    assertEquals("content://video/99", memories.first().videoUri)
    assertEquals(1, spaces.size)
    assertEquals(spaceId, spaces.first().id)
    assertEquals(listOf("https://www.youtube.com/@mkbhd"), videos)

    val cleared = vault.clearAllMemories()
    assertEquals(1, cleared)
    assertTrue(vault.memoriesFlow.first().isEmpty())
    vault.clearAfterCloudSync()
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

  @Test
  fun `font style preset cycles smoothly and codex chapters are populated`() {
    assertEquals(FontStylePreset.EDITORIAL, FontStylePreset.MODERN.next())
    assertEquals(FontStylePreset.HANDWRITTEN, FontStylePreset.EDITORIAL.next())
    assertEquals(FontStylePreset.MONO, FontStylePreset.HANDWRITTEN.next())
    assertEquals(FontStylePreset.MODERN, FontStylePreset.MONO.next())
    assertEquals(FontStylePreset.MODERN, FontStylePreset.fromRaw("UNKNOWN"))

    assertTrue(AbsoluteMaginCodex.chapters.size >= 3)
    assertTrue(AbsoluteMaginCodex.preface.contains("Absolute Magin"))
  }

  @Test
  fun `webview safety handles null teardown, scheme resolution, error filtering, and layer mode safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dummyView = android.view.View(context)
    assertEquals(android.view.View.LAYER_TYPE_NONE, dummyView.layerType)
    com.example.util.WebViewSafety.destroyWebViewSafely(null)
    assertFalse(com.example.util.WebViewSafety.didRenderProcessCrash(null))

    assertEquals(
      com.example.util.WebNavigationDecision.AllowInWebView,
      com.example.util.WebViewSafety.resolveNavigationUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
    )
    assertEquals(
      com.example.util.WebNavigationDecision.LoadRedirect("https://m.youtube.com/watch?v=dQw4w9WgXcQ"),
      com.example.util.WebViewSafety.resolveNavigationUrl("vnd.youtube://dQw4w9WgXcQ")
    )
    assertEquals(
      com.example.util.WebNavigationDecision.LoadRedirect("https://m.youtube.com/watch?v=abc123"),
      com.example.util.WebViewSafety.resolveNavigationUrl(
        "intent://m.youtube.com/watch?v=abc123#Intent;package=com.google.android.youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3Dabc123;end"
      )
    )
    assertEquals(
      com.example.util.WebNavigationDecision.Block,
      com.example.util.WebViewSafety.resolveNavigationUrl("javascript:alert(1)")
    )
    assertEquals(
      com.example.util.WebNavigationDecision.Block,
      com.example.util.WebViewSafety.resolveNavigationUrl("file:///etc/passwd")
    )

    assertFalse(com.example.util.WebViewSafety.shouldSurfaceMainFrameError(-1, true))
    assertFalse(com.example.util.WebViewSafety.shouldSurfaceMainFrameError(-2, false))
    assertTrue(com.example.util.WebViewSafety.shouldSurfaceMainFrameError(-2, true))
  }

  @Test
  fun `nvidia client switches automatically from broken model to next available model without error`() = runTest {
    val server = java.net.ServerSocket(0)
    val port = server.localPort
    val serverThread = Thread {
      try {
        // 1. GET /models
        server.accept().use { s ->
          val reader = s.getInputStream().bufferedReader()
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val body = """{"data":[{"id":"nvidia/embed-qa-4"},{"id":"meta/llama-3.3-70b-instruct"},{"id":"meta/llama-3.1-8b-instruct"}]}"""
          val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
          s.getOutputStream().write(resp.toByteArray())
        }
        // 2. POST /chat/completions -> first model fails with 503
        server.accept().use { s ->
          val reader = s.getInputStream().bufferedReader()
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val body = """{"error":"model unavailable"}"""
          val resp = "HTTP/1.1 503 Service Unavailable\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
          s.getOutputStream().write(resp.toByteArray())
        }
        // 3. POST /chat/completions -> switches to next available model and succeeds
        server.accept().use { s ->
          val reader = s.getInputStream().bufferedReader()
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val body = """{"choices":[{"message":{"content":"Switched cleanly to available model."}}]}"""
          val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
          s.getOutputStream().write(resp.toByteArray())
        }
      } catch (_: Exception) {
      }
    }.apply { isDaemon = true; start() }

    try {
      val client = NvidiaNimClient(
        baseUrl = "http://127.0.0.1:$port/v1",
        apiKeyProvider = { "nvapi-test-key-123" }
      )
      val result = client.streamChatCompletion(
        messages = listOf(NvidiaChatMessage(role = "user", text = "Hello"))
      ) {}

      assertNotNull(result)
      assertEquals("meta/llama-3.1-8b-instruct", result?.modelId)
      assertEquals("Switched cleanly to available model.", result?.content)
      assertEquals("meta/llama-3.1-8b-instruct", client.activeModelId)
      assertFalse(NvidiaNimClient.isChatCapableModel("nvidia/embed-qa-4"))
    } finally {
      runCatching { server.close() }
      serverThread.join(1000L)
    }
  }

  @Test
  fun `daily task stats tracks 0 percent to 100 percent achievement`() {
    val emptyStats = com.example.ui.components.computeDailyTaskStats(emptyList())
    assertEquals(0f, emptyStats.tasksProgress)
    assertFalse(emptyStats.isAchieved)

    val partial = com.example.ui.components.computeDailyTaskStats(
      listOf(
        MemoryItem(id = "a", title = "Task 1", content = "Do 1", actionableTask = true, status = MemoryStatus.COMPLETED.name),
        MemoryItem(id = "b", title = "Task 2", content = "Do 2", actionableTask = true, status = MemoryStatus.ACTIVE.name)
      )
    )
    assertEquals(1, partial.completedTasks)
    assertEquals(2, partial.totalTasks)
    assertEquals(0.5f, partial.tasksProgress)
    assertFalse(partial.isAchieved)

    val full = com.example.ui.components.computeDailyTaskStats(
      listOf(
        MemoryItem(id = "a", title = "Task 1", content = "Do 1", actionableTask = true, status = MemoryStatus.COMPLETED.name),
        MemoryItem(id = "b", title = "Task 2", content = "Do 2", actionableTask = true, status = MemoryStatus.COMPLETED.name)
      )
    )
    assertEquals(2, full.completedTasks)
    assertEquals(2, full.totalTasks)
    assertEquals(1f, full.tasksProgress)
    assertTrue(full.isAchieved)
  }

  @Test
  fun `squad json codec round trips pin messages and reactions cleanly`() {
    val msg = com.example.model.SquadMessage(
      id = "pin_test_1",
      roomCode = "KAGE-904",
      senderHandle = "Shadow_01",
      senderId = "peer_abc",
      text = "Check this sakuga breakdown",
      timestampMillis = 1_760_000_000_000L,
      sharedPin = com.example.model.SquadPinPayload(
        title = "Dynamic Sakuga Motion Clip",
        content = "Impact frame study",
        category = MemoryCategory.YOUTUBE.name,
        youtubeUrl = "https://www.youtube.com/watch?v=aqz-KE-bpKQ",
        elementMood = "LIGHTNING"
      ),
      reactions = mapOf("fire" to listOf("Shadow_01", "Kage_02"))
    )

    val json = com.example.util.SquadJsonCodec.messageToJson(msg).toString()
    val decoded = com.example.util.SquadJsonCodec.messageFromJson(json)
    assertNotNull(decoded)
    assertEquals(msg.id, decoded!!.id)
    assertEquals("KAGE-904", decoded.roomCode)
    assertEquals("Dynamic Sakuga Motion Clip", decoded.sharedPin?.title)
    assertEquals("https://www.youtube.com/watch?v=aqz-KE-bpKQ", decoded.sharedPin?.youtubeUrl)
    assertEquals(listOf("Shadow_01", "Kage_02"), decoded.reactions["fire"])
  }

  @Test
  fun `vault backup capsule v2 round trips identity, boards, memories, and chat history`() {
    val boards = listOf(
      SharedList(id = "b1", ownerId = "local_guest", name = "Anime Sakuga", description = "Frames", accentKey = SpaceAccent.FOREST.name)
    )
    val memories = listOf(
      MemoryItem(
        id = "m1",
        ownerId = "local_guest",
        title = "Itachi Crow Study",
        content = "Red moon silhouette",
        category = MemoryCategory.PHOTOS.name,
        sharedListId = "b1",
        sharedListName = "Anime Sakuga",
        photoUri = "https://example.com/itachi.jpg"
      )
    )
    val identity = com.example.util.VaultIdentityBackup(
      absUid = "abs_test_uid_12",
      shinobiHandle = "Kage_Hokage",
      displayName = "Hokage",
      avatarUri = "https://example.com/avatar.png",
      squadRoomCode = "DM-AAA-BBB"
    )
    val chatHistory = mapOf(
      "DM-AAA-BBB" to listOf(
        com.example.model.SquadMessage(
          id = "chat_1",
          roomCode = "DM-AAA-BBB",
          senderHandle = "Kage_Hokage",
          senderId = "abs_test_uid_12",
          senderAvatar = "https://example.com/avatar.png",
          text = "Yo! Check this arcade game",
          timestampMillis = 1_760_000_060_000L
        )
      )
    )

    val exported = com.example.util.VaultBackupCodec.exportVaultJson(
      memories = memories,
      spaces = boards,
      savedVideos = listOf("https://www.youtube.com/watch?v=aqz-KE-bpKQ"),
      identity = identity,
      squadChatHistory = chatHistory
    )

    val imported = com.example.util.VaultBackupCodec.importVaultJson(exported, "local_guest").getOrThrow()
    assertEquals("abs_test_uid_12", imported.identity?.absUid)
    assertEquals("Kage_Hokage", imported.identity?.shinobiHandle)
    assertEquals("https://example.com/avatar.png", imported.identity?.avatarUri)
    assertEquals(1, imported.spaces.size)
    assertEquals(1, imported.memories.size)
    assertEquals("Itachi Crow Study", imported.memories.first().title)
    assertEquals(1, imported.savedVideos.size)
    assertEquals("Yo! Check this arcade game", imported.squadChatHistory["DM-AAA-BBB"]?.firstOrNull()?.text)
  }

  @Test
  fun `direct room code is symmetric regardless of user id order`() {
    val roomAB = com.example.util.generateDirectRoomCode("abs_9f12a", "abs_1b22c")
    val roomBA = com.example.util.generateDirectRoomCode("abs_1b22c", "abs_9f12a")
    assertEquals(roomAB, roomBA)
    assertTrue(roomAB.startsWith("DM-"))
  }

  @Test
  fun `compact avatar data uri round trips local image file and mqtt json codec`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tempFile = java.io.File(context.cacheDir, "test_avatar.png")
    val bmp = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
    bmp.eraseColor(android.graphics.Color.CYAN)
    java.io.FileOutputStream(tempFile).use { fos ->
      bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos)
    }
    bmp.recycle()

    val dataUri = com.example.util.BitmapStudioUtils.encodeCompactAvatarDataUri(
      context,
      android.net.Uri.fromFile(tempFile).toString()
    )
    assertNotNull(dataUri)
    assertTrue(dataUri!!.startsWith("data:image/jpeg;base64,"))

    val decoded = com.example.util.BitmapStudioUtils.decodeDataImageUri(dataUri)
    assertNotNull(decoded)
    assertTrue(decoded!!.width <= 72 && decoded.height <= 72)
    decoded.recycle()

    val msg = com.example.model.SquadMessage(
      id = "msg_avatar_1",
      roomCode = "KAGE-904",
      senderHandle = "Hokage",
      senderId = "abs_uid_99",
      senderAvatar = dataUri,
      text = "Avatar synced!"
    )
    val encodedMsg = com.example.util.SquadJsonCodec.messageToJson(msg).toString()
    val decodedMsg = com.example.util.SquadJsonCodec.messageFromJson(encodedMsg)
    assertEquals(dataUri, decodedMsg?.senderAvatar)
    tempFile.delete()
  }

  @Test
  fun `arcade catalog ships curated games and parses supabase rows`() {
    val builtIn = com.example.data.ArcadeCatalog.builtInGames
    assertEquals(10, builtIn.size)
    assertTrue(builtIn.all { it.url.startsWith("https://") && it.title.isNotBlank() && it.category.isNotBlank() })
    assertEquals(builtIn.size, builtIn.map { it.id }.toSet().size)
    assertEquals("thumb_astray", builtIn.first { it.id == "astray" }.bundledThumbnailName)

    val rows = """
      [
        {"id":"b","title":"Hextris","category":"Puzzle","description":"Hex","thumbnail_url":"https://hextris.io/images/facebook-opengraph.png","url":"https://hextris.io/","embed_mode":"auto","sort_order":60},
        {"id":"a","title":"Om Nom Run","category":"Action","description":null,"thumbnail_url":"bundled:thumb_astray","url":"http://play.famobi.com/om-nom-run","embed_mode":"IFRAME","sort_order":10},
        {"id":"c","title":"Broken","url":null},
        {"id":"d","title":"Weird mode","url":"https://example.com/game","embed_mode":"popup"}
      ]
    """.trimIndent()
    val parsed = com.example.data.ArcadeCatalog.parseSupabaseRows(rows)
    assertEquals(listOf("a", "b", "d"), parsed.map { it.id })
    assertEquals("https://play.famobi.com/om-nom-run", parsed[0].url)
    assertEquals(com.example.data.ArcadeEmbedMode.IFRAME, parsed[0].embedMode)
    assertEquals("", parsed[0].description)
    assertEquals("thumb_astray", parsed[0].bundledThumbnailName)
    assertEquals(com.example.data.ArcadeEmbedMode.AUTO, parsed[2].embedMode)
    assertEquals("Arcade", parsed[2].category)

    assertTrue(com.example.data.ArcadeCatalog.isUsableConfig("https://abc.supabase.co", "sb_publishable_x"))
    assertFalse(com.example.data.ArcadeCatalog.isUsableConfig("https://abc.supabase.co", "SUPABASE_ANON_KEY_DEFAULT_VALUE"))
    assertFalse(com.example.data.ArcadeCatalog.isUsableConfig("", "key"))
  }

  @Test
  fun `arcade framing detection and iframe shell have no sandbox`() {
    val c = com.example.data.ArcadeCatalog
    assertTrue(c.headersBlockFraming("DENY", null))
    assertTrue(c.headersBlockFraming("sameorigin", null))
    assertTrue(c.headersBlockFraming(null, "default-src 'self'; frame-ancestors 'self' https://example.com"))
    assertFalse(c.headersBlockFraming(null, "default-src 'self'; frame-ancestors *"))
    assertFalse(c.headersBlockFraming(null, "default-src 'self'"))
    assertFalse(c.headersBlockFraming(null, null))

    assertEquals(
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.7204.63 Mobile Safari/537.36",
      c.chromeLikeUserAgent(
        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP2A.240905.003; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/138.0.7204.63 Mobile Safari/537.36"
      )
    )
    assertEquals("Custom", c.chromeLikeUserAgent("Custom"))

    val html = com.example.ui.components.buildGameIframeHtml(c.builtInGames.first())
    assertFalse(html.contains("sandbox"))
    assertTrue(html.contains("class=\"w-full h-full border-0\""))
    assertTrue(html.contains("class=\"w-screen h-screen\""))
    assertTrue(html.contains("allow=\"autoplay; fullscreen; gamepad; accelerometer; gyroscope; payment; clipboard-write\""))
    assertTrue(html.contains("src=\"https://play.famobi.com/om-nom-run\""))
    assertEquals("Absolution", ApplicationProvider.getApplicationContext<Context>().getString(R.string.app_name))
  }
}
