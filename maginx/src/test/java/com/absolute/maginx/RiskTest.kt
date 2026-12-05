package com.absolute.maginx

import com.absolute.maginx.ai.Risk
import com.absolute.maginx.plugins.ExposedTool
import com.absolute.maginx.plugins.PluginDef
import com.absolute.maginx.plugins.ToolDef
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskTest {
    private fun t(name: String, kind: String = "mcp", native: String? = null, readOnly: Boolean = false) =
        ExposedTool("p__$name", PluginDef(id = "p", name = "P", description = "", kind = kind, native = native), ToolDef(name, "", readOnly = readOnly))

    @Test
    fun actionsThatChangeTheWorldNeedAnOk() {
        listOf("create_issue", "add_issue_comment", "send_email", "sendMessage", "delete-file", "push_files", "merge_pull_request",
            "createPaymentLink", "book_table", "publish", "deploy_site", "post_tweet").forEach { assertTrue(it, Risk.sensitive(t(it))) }
        assertTrue(Risk.sensitive(t("create_issue", kind = "native", native = "github")))
    }

    @Test
    fun readingAndOwnSandboxNeverAsk() {
        listOf("search_repositories", "get_file_contents", "read_wiki_structure", "ask_question", "resolve-library-id",
            "microsoft_docs_search", "searchGitHub", "list_issues", "query-docs").forEach { assertFalse(it, Risk.sensitive(t(it))) }
        assertFalse(Risk.sensitive(t("delete_issue", readOnly = true)))
        assertFalse(Risk.sensitive(t("create_entities", kind = "native", native = "memory")))
        assertFalse(Risk.sensitive(t("write_file", kind = "native", native = "filesystem")))
        assertFalse(Risk.sensitive(t("install", kind = "local")))
        assertFalse(Risk.sensitive(null))
        // "address", "updated_since", "postal" are not verbs on their own.
        assertFalse(Risk.sensitive(t("get_address")))
        assertFalse(Risk.sensitive(t("list_postal_codes")))
    }
}
