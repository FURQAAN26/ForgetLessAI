package com.forgetless.ai.domain.auth

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.api.services.calendar.CalendarScopes
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed class GoogleSignInOutcome {
    data class Success(val idToken: String) : GoogleSignInOutcome()
    data class Failure(val message: String) : GoogleSignInOutcome()
}

sealed class CalendarAuthOutcome {
    data class Token(val accessToken: String) : CalendarAuthOutcome()
    data class NeedsConsent(val pendingIntent: PendingIntent) : CalendarAuthOutcome()
    data class Failure(val message: String) : CalendarAuthOutcome()
}

/**
 * Uses Android Credential Manager + Google ID for authentication and
 * Play Services AuthorizationClient for OAuth 2.0 `calendar.readonly` scope.
 */
class GoogleAuthHelper(private val context: Context) {

    fun isConfigured(): Boolean = webClientIdOrNull() != null

    suspend fun signInWithCredentialManager(activity: Activity): GoogleSignInOutcome {
        val webClientId = webClientIdOrNull()
            ?: return GoogleSignInOutcome.Failure(
                "Firebase isn't configured yet — add google-services.json first (see README Step 4)."
            )
        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(context = activity, request = request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdCredential = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInOutcome.Success(googleIdCredential.idToken)
            } else {
                GoogleSignInOutcome.Failure("Unexpected credential type returned by Credential Manager.")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Failure("Google sign-in was cancelled.")
        } catch (e: GetCredentialException) {
            GoogleSignInOutcome.Failure(e.message ?: "Google sign-in failed.")
        } catch (e: Exception) {
            GoogleSignInOutcome.Failure(e.message ?: "Google sign-in failed.")
        }
    }

    suspend fun requestCalendarReadScope(activity: Activity): CalendarAuthOutcome {
        val request = AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(CalendarScopes.CALENDAR_READONLY)))
            .build()
        return suspendCancellableCoroutine { cont ->
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    val token = result.accessToken
                    val pendingIntent = result.pendingIntent
                    when {
                        result.hasResolution() && pendingIntent != null ->
                            cont.resume(CalendarAuthOutcome.NeedsConsent(pendingIntent))
                        !token.isNullOrBlank() ->
                            cont.resume(CalendarAuthOutcome.Token(token))
                        else ->
                            cont.resume(CalendarAuthOutcome.Failure("Google Calendar access token was not returned."))
                    }
                }
                .addOnFailureListener { e ->
                    cont.resume(CalendarAuthOutcome.Failure(e.message ?: "Calendar authorization failed."))
                }
        }
    }

    fun extractCalendarToken(activity: Activity, data: Intent?): String? {
        return try {
            Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data).accessToken
        } catch (_: Exception) {
            null
        }
    }

    private fun webClientIdOrNull(): String? {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (resId != 0) context.getString(resId) else null
    }
}
