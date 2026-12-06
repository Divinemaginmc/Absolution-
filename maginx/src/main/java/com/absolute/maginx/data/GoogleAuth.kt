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
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Native Google Sign-In via Android Credential Manager + Firebase Auth, matching the main app:
 *  - [attemptAutoSignIn] uses `GetGoogleIdOption` silently on launch.
 *  - [signIn] uses interactive `GetSignInWithGoogleOption` on user tap.
 *  - Always authenticates with `Firebase.auth` before allowing entry into MAGIN X.
 */
object GoogleAuth {
    private const val TAG = "MaginXAuth"

    sealed class Result {
        data class Token(val idToken: String) : Result()
        data class Error(val message: String) : Result()
        data object Cancelled : Result()
    }

    private fun isFirebaseInitialized(context: Context): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
    }.getOrDefault(false)

    private fun resolveWebClientId(context: Context, configuredId: String): String {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val fromRes = if (resId != 0) context.getString(resId).trim() else ""
        if (fromRes.isNotBlank()) return fromRes
        return configuredId.trim()
    }

    suspend fun attemptAutoSignIn(context: Context, configuredWebClientId: String): Result {
        if (!isFirebaseInitialized(context)) return Result.Cancelled
        val already = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
        if (already) return Result.Token("")

        val clientId = resolveWebClientId(context, configuredWebClientId)
        if (clientId.isBlank()) return Result.Cancelled

        val cm = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()

        return try {
            val cred = cm.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                Result.Token(idToken)
            } else {
                Result.Cancelled
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.Cancelled
        }
    }

    suspend fun signIn(activity: Activity, webClientId: String): Result {
        if (!isFirebaseInitialized(activity)) {
            return Result.Error("Cloud sign-in isn't configured in this build yet.")
        }
        val clientId = resolveWebClientId(activity, webClientId)
        if (clientId.isBlank()) {
            return Result.Error("Google sign-in isn't set up in this build yet.")
        }
        val cm = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
        return when (val res = attemptInteractive(activity, cm, request)) {
            is Result.Error -> Result.Error(explain(res.message))
            else -> res
        }
    }

    private suspend fun attemptInteractive(
        activity: Activity,
        cm: CredentialManager,
        req: GetCredentialRequest
    ): Result = try {
        val cred = cm.getCredential(activity, req).credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            Result.Token(idToken)
        } else {
            Result.Error("Unexpected credential type received.")
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        Result.Cancelled
    } catch (e: CancellationException) {
        throw e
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
                "Google sign-in isn't registered for this app build yet. Please check Firebase SHA-1 configuration."
            "no credential" in r || "no google account" in r ->
                "No Google account on this phone. Add a Google account in Android Settings and try again."
            else -> "Google sign-in failed: $raw"
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching {
                    if (isFirebaseInitialized(context)) {
                        Firebase.auth.signOut()
                    }
                }
            }
        }
    }
}
