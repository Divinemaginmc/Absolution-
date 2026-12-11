package com.absolute.maginx.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.absolute.maginx.MainActivity
import com.absolute.maginx.MxViewModel
import com.absolute.maginx.data.ChatMsg
import com.absolute.maginx.data.ChatThread
import com.absolute.maginx.plugins.Catalog
import com.absolute.maginx.plugins.InstaDmCoreClient
import com.absolute.maginx.plugins.InstaDmDraftApproval
import com.absolute.maginx.plugins.InstaDmSession
import com.absolute.maginx.plugins.InstaDmTargetParser
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** This supplies a fake client and fake credentials. No Instagram request is made. */
@RunWith(AndroidJUnit4::class)
class InstaDmChatApprovalTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun appReviewAndTypedOkUsePrivateBridgeOnlyOnce() {
        val vm = ViewModelProvider(compose.activity)[MxViewModel::class.java]
        val context = compose.activity.applicationContext
        val store = InstaDmSession(context)
        val fakeCookies = """{"sessionid":"fake","csrftoken":"fake","ds_user_id":"1"}"""
        val mailbox = """{"viewer":{"ig_id":"1","username":"owner"}}"""
        val detail = """{"thread":{"id":"thread.9","is_group":false,"participants":[{"ig_id":"2","username":"friend"}]}}"""
        val target = InstaDmTargetParser.parse("1", "thread.9", mailbox, detail)!!
        val calls = AtomicInteger()
        val installed = AtomicBoolean(false)
        val factoryField = MxViewModel::class.java.getDeclaredField("instaDraftClientFactory").apply { isAccessible = true }
        val gateField = MxViewModel::class.java.getDeclaredField("instaDraftGate").apply { isAccessible = true }
        val originalFactory = factoryField.get(vm)
        val fakeFactory: (String) -> InstaDmCoreClient = { object : InstaDmCoreClient {
            override fun request(method: String, vararg args: Any): String = if (method == "mailboxJSON") mailbox else detail
            override fun exportCookies() = fakeCookies
            override fun close() {}
            override fun sendTextOnce(threadId: String, text: String): String {
                calls.incrementAndGet()
                assertEquals("thread.9", threadId); assertEquals("hello", text)
                return """{"thread_id":"thread.9","text":"hello","offline_threading_id":"1","message_id":"2"}"""
            }
        } }
        val chatId = UUID.randomUUID().toString()
        try {
            store.clear()
            assertTrue(store.replaceIfCurrent(store.snapshot().revision, fakeCookies))
            compose.runOnUiThread {
                factoryField.set(vm, fakeFactory)
                vm.setPluginsOnPref(true)
                vm.installPlugin(Catalog.instaDmExperimental) { installed.set(it == null) }
            }
            compose.waitUntil(20_000) { installed.get() }
            compose.runOnUiThread {
                val gate = gateField.get(vm) as InstaDmDraftApproval
                val review = gate.stage(chatId, "preview", store.snapshot().revision, target, "hello")!!
                val now = System.currentTimeMillis()
                val preview = ChatMsg("preview", "assistant", InstaDmDraftApproval.display(review), now,
                    studio = "instadm-review:" + review.id)
                vm.threads.add(0, ChatThread(chatId, "Offline approval test", now, now, "auto", messages = listOf(preview)))
                vm.currentId = chatId
                vm.send("OK")
            }
            compose.waitUntil(20_000) { calls.get() == 1 && !vm.streaming }
            compose.runOnUiThread {
                val current = vm.threads.first { it.id == chatId }
                assertTrue(current.messages.last().text.contains("accepted"))
                vm.regenerate() // retrying the approval must not call the model or resend
                assertTrue(vm.threads.first { it.id == chatId }.messages.last().text.contains("single-use"))
                vm.send("OK") // another approval-like message cannot retry or fall through to another plugin
                assertTrue(vm.threads.first { it.id == chatId }.messages.last().text.contains("no longer active"))
                vm.send("yes")
                assertTrue(vm.threads.first { it.id == chatId }.messages.last().text.contains("no longer active"))
                vm.send("please send it again")
                assertTrue(vm.threads.first { it.id == chatId }.messages.last().text.contains("no longer active"))
            }
            assertEquals(1, calls.get())
            compose.runOnUiThread {
                val gate = gateField.get(vm) as InstaDmDraftApproval
                val review = gate.stage(chatId, "tampered", store.snapshot().revision, target, "hello")!!
                val index = vm.threads.indexOfFirst { it.id == chatId }
                val t = vm.threads[index]
                val badPreview = ChatMsg("tampered", "assistant", InstaDmDraftApproval.display(review) + " changed", System.currentTimeMillis(),
                    studio = "instadm-review:" + review.id)
                vm.threads[index] = t.copy(messages = t.messages + badPreview)
                vm.send("OK")
            }
            compose.waitUntil(20_000) { !vm.streaming }
            compose.runOnUiThread {
                assertTrue(vm.threads.first { it.id == chatId }.messages.last().text.contains("Nothing was sent"))
                assertNull(vm.toolConfirm)
            }
            assertEquals(1, calls.get())
        } finally {
            compose.runOnUiThread {
                factoryField.set(vm, originalFactory)
                vm.deleteThread(chatId)
                vm.uninstallPlugin(Catalog.instaDmExperimental.id)
            }
            store.clear()
        }
    }
}
