package com.absolute.maginx.plugins

/** Read-only boundary for the experimental Android-native InstaDM core. Never accepts credentials from the model. */
internal interface InstaDmReader {
    fun mailbox(limit: Int): String
    fun thread(threadId: String, limit: Int): String
}

/**
 * Gomobile binds the pinned upstream package as com.goldrift.instadm.core.mobile.Mobile.
 * Reflection keeps ordinary MAGIN X builds independent of the experimental AAR. This adapter is
 * intentionally not connected to a session provider yet: never pass credentials via a tool argument.
 * A fresh client is closed after each request; persistent/rotated cookies need a secure session store.
 */
internal class InstaDmCoreReader(private val session: () -> String?) : InstaDmReader {
    private fun request(method: String, vararg args: Any): String {
        val cookies = session()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Instagram sign-in is not available in this experimental build.")
        val mobile = Class.forName("com.goldrift.instadm.core.mobile.Mobile")
        val client = mobile.getMethod("new_", String::class.java).invoke(null, cookies)
            ?: throw IllegalStateException("InstaDM client unavailable")
        try {
            val types = if (method == "mailboxJSON") arrayOf(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                else arrayOf(String::class.java, Int::class.javaPrimitiveType, String::class.java, Int::class.javaPrimitiveType)
            return client.javaClass.getMethod(method, *types).invoke(client, *args) as String
        } finally {
            runCatching { client.javaClass.getMethod("close").invoke(client) }
        }
    }

    override fun mailbox(limit: Int): String = request("mailboxJSON", limit, 30)
    override fun thread(threadId: String, limit: Int): String = request("threadJSON", threadId, limit, "", 30)
}

/** No send, login, session export, search-by-partial-name or account-management tools are exposed. */
internal class InstaDmServer(private val reader: () -> InstaDmReader?) : NativeRuntime {
    override val tools = listOf(
        ToolDef("list_threads", "Experimental read-only Instagram inbox. Sign-in is not yet implemented; never claim it connected without a successful result.",
            obj("limit" to n("Maximum threads, 1–50 (default 20).")), readOnly = true),
        ToolDef("read_thread", "Read one Instagram conversation by its exact thread ID returned by list_threads. Never guess an ID.",
            obj("thread_id" to s("Exact thread ID returned by list_threads."), "limit" to n("Maximum messages, 1–50 (default 20)."), required = listOf("thread_id")), readOnly = true)
    )

    override fun call(tool: String, args: Map<String, Any?>): ToolResult {
        if (tool !in setOf("list_threads", "read_thread")) return ToolResult("This experimental connector is read-only; that operation is unavailable.", true)
        val id = if (tool == "read_thread") (args["thread_id"] as? String)?.trim().orEmpty() else ""
        if (tool == "read_thread" && (id.isEmpty() || id.length > 256 || id.any { it.isWhitespace() || Character.isISOControl(it) }))
            return ToolResult("Provide an exact thread ID returned by list_threads.", true)
        val limit = ((args["limit"] as? Number)?.toInt() ?: 20).coerceIn(1, 50)
        val client = reader() ?: return ToolResult("InstaDM is not connected: secure sign-in and the Android core are not yet integrated into this build. No Instagram request was made.", true)
        return try {
            ToolResult(if (tool == "list_threads") client.mailbox(limit) else client.thread(id, limit))
        } catch (_: Exception) {
            // Protocol errors may include cookies, request bodies or other private information.
            ToolResult("Instagram read failed. No message was sent. The experimental connection may need attention.", true)
        } catch (_: LinkageError) {
            ToolResult("The InstaDM Android core is not available in this build. No Instagram request was made.", true)
        }
    }
}
