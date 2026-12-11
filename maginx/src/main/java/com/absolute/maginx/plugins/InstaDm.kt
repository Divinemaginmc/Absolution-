package com.absolute.maginx.plugins

import org.json.JSONObject

/** Read-only boundary: credentials are never accepted as tool arguments. */
internal interface InstaDmReader {
    fun mailbox(limit: Int): String
    fun thread(threadId: String, limit: Int): String
}

internal object InstaDmCookies {
    fun accountId(json: String): String? = runCatching {
        require(json.length in 1..65536)
        val obj = JSONObject(json)
        val names = listOf("sessionid", "csrftoken", "ds_user_id")
        val values = names.map { obj.get(it) as? String ?: error("invalid cookie") }
        require(values.all { it.isNotBlank() && it.none { ch -> Character.isISOControl(ch) } })
        values[2]
    }.getOrNull()
}

/** Injectable core seam for offline lifecycle tests; no send capability. */
internal interface InstaDmCoreClient {
    fun request(method: String, vararg args: Any): String
    fun exportCookies(): String
    fun sendTextOnce(threadId: String, text: String): String = throw UnsupportedOperationException("No send capability")
    fun close()
}

internal class InstaDmReflectionClient(cookies: String) : InstaDmCoreClient {
    private val client: Any = Class.forName("com.goldrift.instadm.core.mobile.Mobile")
        .getMethod("new_", String::class.java).invoke(null, cookies)
        ?: throw IllegalStateException("InstaDM client unavailable")
    override fun request(method: String, vararg args: Any): String {
        val types = if (method == "mailboxJSON") arrayOf(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            else arrayOf(String::class.java, Int::class.javaPrimitiveType, String::class.java, Int::class.javaPrimitiveType)
        return client.javaClass.getMethod(method, *types).invoke(client, *args) as String
    }
    override fun exportCookies(): String = client.javaClass.getMethod("exportCookiesJSON").invoke(client) as String
    override fun sendTextOnce(threadId: String, text: String): String = client.javaClass.getMethod("sendTextJSON",
        String::class.java, String::class.java, String::class.java, String::class.java, Int::class.javaPrimitiveType)
        .invoke(client, threadId, text, "", "", 30) as String
    override fun close() { client.javaClass.getMethod("close").invoke(client) }
}

/** Single sequential reader: persist valid rotations only for the exact session used by the request. */
internal class InstaDmCoreReader(
    private val session: InstaDmSessionAccess,
    private val createClient: (String) -> InstaDmCoreClient = { InstaDmReflectionClient(it) }
) : InstaDmReader {
    @Synchronized private fun request(method: String, vararg args: Any): String {
        val snapshot = session.snapshot()
        val cookies = snapshot.cookies ?: throw IllegalStateException("No readable Instagram session")
        val account = InstaDmCookies.accountId(cookies) ?: throw IllegalStateException("Invalid Instagram session")
        val client = createClient(cookies)
        try {
            // Do not automatically retry failures: they may be challenges or an expired login.
            val result = client.request(method, *args)
            val rotated = runCatching { client.exportCookies() }.getOrNull()
            if (rotated != null && InstaDmCookies.accountId(rotated) == account) {
                if (!session.replaceIfCurrent(snapshot.revision, rotated)) throw IllegalStateException("Session changed")
            } else if (!session.isCurrent(snapshot.revision)) throw IllegalStateException("Session changed")
            return result
        } finally {
            runCatching { client.close() }
        }
    }
    override fun mailbox(limit: Int): String = request("mailboxJSON", limit, 30)
    override fun thread(threadId: String, limit: Int): String = request("threadJSON", threadId, limit, "", 30)
}

/** No send, login, session export, search-by-partial-name or account-management tools are exposed. */
internal class InstaDmServer(private val reader: () -> InstaDmReader?) : NativeRuntime {
    override val tools = listOf(
        ToolDef("list_threads", "Experimental read-only Instagram inbox. Never claim it connected without a successful result.",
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
        val client = reader() ?: return ToolResult("InstaDM is not connected, switched off, or the Android core is not included in this build. No Instagram request was made.", true)
        return try {
            ToolResult(if (tool == "list_threads") client.mailbox(limit) else client.thread(id, limit))
        } catch (_: Exception) {
            // Protocol errors may include cookies, request bodies or other private information.
            ToolResult("Instagram read failed. The session may have expired, require a challenge, or there may be a network problem. No message was sent.", true)
        } catch (_: LinkageError) {
            ToolResult("The InstaDM Android core is not available in this build. No Instagram request was made.", true)
        }
    }
}
