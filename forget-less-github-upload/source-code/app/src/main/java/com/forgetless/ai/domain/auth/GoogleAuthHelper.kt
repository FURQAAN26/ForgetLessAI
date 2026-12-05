package com.forgetless.ai.domain.auth

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException

sealed class GoogleSignInOutcome {
    data class Success(val idToken: String) : GoogleSignInOutcome()
    data class Failure(val message: String) : GoogleSignInOutcome()
}

/**
 * Wraps the classic GoogleSignInClient flow (simpler to follow step-by-step than the newer
 * Credential Manager API, which is a reasonable beginner trade-off). Needs the
 * "default_web_client_id" string that google-services.json auto-generates once you've done
 * README Step 4 — without it this will fail gracefully with a clear message, not a crash.
 */
class GoogleAuthHelper(private val context: Context) {

    fun buildSignInIntent(): Intent? {
        val webClientId = webClientIdOrNull() ?: return null
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(context, options).signInIntent
    }

    fun extractIdToken(data: Intent?): GoogleSignInOutcome {
        return try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
            val token = account?.idToken
            if (token != null) GoogleSignInOutcome.Success(token)
            else GoogleSignInOutcome.Failure("No ID token returned by Google Sign-In")
        } catch (e: ApiException) {
            GoogleSignInOutcome.Failure("Sign-in failed (code ${e.statusCode})")
        }
    }

    private fun webClientIdOrNull(): String? {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (resId != 0) context.getString(resId) else null
    }
}
