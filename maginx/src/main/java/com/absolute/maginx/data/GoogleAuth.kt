package com.absolute.maginx.data

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * "Continue with Google" through Android Credential Manager (no WebView, no password),
 * matching the main app's interactive `GetSignInWithGoogleOption` flow.
 * Returns the Google ID token, which the maginx-auth edge function verifies with Google.
 */
object GoogleAuth {
    private const val TAG = "MaginXAuth"

    sealed class Result {
        data class Token(val idToken: String) : Result()
        data class Error(val message: String) : Result()
        data object Cancelled : Result()
    }

    private fun resolveWebClientId(context: Context, configuredId: String): String {
        val fromConfig = configuredId.trim()
        if (fromConfig.isNotBlank()) return fromConfig
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (resId != 0) context.getString(resId).trim() else ""
    }

    suspend fun signIn(activity: Activity, webClientId: String): Result {
        val clientId = resolveWebClientId(activity, webClientId)
        if (clientId.isBlank()) {
            return Result.Error("Google sign-in isn't set up in this build yet (missing web client ID).")
        }
        val cm = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
        return when (val res = attempt(activity, cm, request)) {
            is Result.Error -> Result.Error(explain(res.message))
            else -> res
        }
    }

    private suspend fun attempt(activity: Activity, cm: CredentialManager, req: GetCredentialRequest): Result = try {
        val cred = cm.getCredential(activity, req).credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            Result.Token(GoogleIdTokenCredential.createFrom(cred.data).idToken)
        } else {
            Result.Error("Unexpected credential type received.")
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        Result.Cancelled
    } catch (e: NoCredentialException) {
        Log.w(TAG, "No Google credential available: ${e.message}", e)
        Result.Error(e.message ?: "No Google account available")
    } catch (e: Exception) {
        Log.e(TAG, "Google Sign-In failed", e)
        Result.Error(e.message ?: e.javaClass.simpleName)
    }

    private fun explain(raw: String): String {
        val r = raw.lowercase()
        return when {
            "developer console" in r || "10:" in r || "[10]" in r || "not set up" in r ->
                "Google sign-in isn't registered for this app build yet (Firebase needs the MAGIN X package + SHA-1). Details: $raw"
            "no credential" in r || "no google account" in r ->
                "No Google account on this phone. Add one in Android Settings, then try again."
            else -> "Google sign-in failed: $raw"
        }
    }

    suspend fun signOut(context: Context) {
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
