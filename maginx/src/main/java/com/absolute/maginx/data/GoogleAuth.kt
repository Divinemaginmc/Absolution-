package com.absolute.maginx.data

import android.app.Activity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * "Continue with Google" through Android Credential Manager (no WebView, no password).
 * Returns the Google ID token, which the maginx-auth edge function verifies with Google.
 */
object GoogleAuth {
    sealed class Result {
        data class Token(val idToken: String) : Result()
        data class Error(val message: String) : Result()
        data object Cancelled : Result()
    }

    suspend fun signIn(activity: Activity, webClientId: String): Result {
        if (webClientId.isBlank()) {
            return Result.Error("Google sign-in isn't set up in this build yet (missing web client ID).")
        }
        val cm = CredentialManager.create(activity)
        // The branded button uses Google's explicit sign-in flow, rather than the quick credential sheet.
        // A provider cancellation can mean a failed account selection too; never silently sign in another way.
        val option = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
        val result = attempt(activity, cm, GetCredentialRequest.Builder().addCredentialOption(option).build())
        return if (result is Result.Error) Result.Error(explain(result.message)) else result
    }

    private suspend fun attempt(activity: Activity, cm: CredentialManager, req: GetCredentialRequest): Result = try {
        val cred = cm.getCredential(activity, req).credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            Result.Token(GoogleIdTokenCredential.createFrom(cred.data).idToken)
        } else {
            Result.Error("Unexpected credential type")
        }
    } catch (e: GetCredentialCancellationException) {
        Result.Cancelled
    } catch (e: NoCredentialException) {
        Result.Error("Google returned no usable credential. Check that a Google account is available on this phone and try again.")
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.Error(e.message ?: e.javaClass.simpleName)
    }

    private fun explain(raw: String): String {
        val r = raw.lowercase()
        return when {
            "developer console" in r || "10:" in r || "[10]" in r || "not set up" in r ->
                "Google sign-in isn't registered for this app build yet (Firebase needs the MAGIN X package + SHA-1). Details: $raw"
            "no credential" in r || "no google account" in r -> "Google returned no usable credential. Check that a Google account is available on this phone and try again."
            else -> "Google sign-in failed: $raw"
        }
    }

    suspend fun signOut(context: android.content.Context) {
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
