package com.absolute.maginx.plugins

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Private, separate-process login. No JavaScript bridge; no password or cookies leave through an Intent. */
class InstaDmLoginActivity : Activity() {
    private companion object { var suffixSet = false }
    private var browser: WebView? = null
    private var loginRevision: String? = null
    private lateinit var status: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // WebView cookie storage must be isolated from MAGIN X's ordinary in-app browser.
        if (Build.VERSION.SDK_INT < 28) {
            setContentView(TextView(this).apply { text = "InstaDM experimental login requires Android 9 or newer."; setPadding(24, 48, 24, 24) })
            return
        }
        loginRevision = state?.getString("session_revision") ?: runCatching { InstaDmSession(this).snapshot().revision }.getOrNull()
        if (loginRevision == null) {
            setContentView(TextView(this).apply { text = "Could not access the local session. Try again."; setPadding(24, 48, 24, 24) })
            return
        }
        if (!suffixSet) {
            WebView.setDataDirectorySuffix("instadm_login")
            suffixSet = true
        }
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        status = TextView(this).apply {
            text = "Experimental, unofficial Instagram connection. Sign in below, then tap Use this session. Instagram may restrict the account."
            setTextColor(Color.BLACK); setPadding(20, 16, 20, 16)
        }
        col.addView(status)
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancel = Button(this).apply { text = "Cancel"; setOnClickListener { finish() } }
        val connect = Button(this).apply { text = "Use this session"; isEnabled = false; setOnClickListener { capture() } }
        buttons.addView(cancel); buttons.addView(connect)
        col.addView(buttons)
        val w = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !InstaDmLoginPolicy.allowed(request.url.toString())
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    connect.isEnabled = false
                    if (!InstaDmLoginPolicy.allowed(url.orEmpty())) view.stopLoading()
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    connect.isEnabled = InstaDmLoginPolicy.ready(url.orEmpty())
                }
            }
        }
        browser = w
        col.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(col)
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(w, false)
        // The suffix gives this process its own store: never clear cookies in the normal app browser.
        cookies.removeAllCookies {
            WebStorage.getInstance().deleteAllData()
            if (!isFinishing && !isDestroyed) w.loadUrl("https://www.instagram.com/accounts/login/")
        }
    }

    private fun capture() {
        val w = browser ?: return
        if (!InstaDmLoginPolicy.ready(w.url.orEmpty())) { status.text = "Finish Instagram sign-in and any challenge first."; return }
        val header = CookieManager.getInstance().getCookie("https://www.instagram.com/")
        val json = InstaDmLoginPolicy.cookiesJson(header)
        if (json == null) { status.text = "Sign-in is not complete. Finish any Instagram challenge, then try again."; return }
        val saved = runCatching { InstaDmSession(this).replaceIfCurrent(loginRevision ?: return, json) }
        if (saved.isFailure) { status.text = "Couldn't save the encrypted session on this device."; return }
        if (saved.getOrNull() != true) { status.text = "The session changed while signing in. Cancel and start again."; return }
        setResult(RESULT_OK)
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("session_revision", loginRevision)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        browser?.let { w ->
            w.stopLoading(); w.clearHistory(); w.clearCache(true)
            (w.parent as? ViewGroup)?.removeView(w); w.destroy()
            CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush() }
            WebStorage.getInstance().deleteAllData()
        }
        browser = null
        super.onDestroy()
    }
}
