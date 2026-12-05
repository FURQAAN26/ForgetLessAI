package com.forgetless.ai.domain.auth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import com.facebook.AccessToken
import com.facebook.CallbackManager
import com.facebook.FacebookSdk
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.FirebaseAuth

/** Small bridge around Facebook Login. It stays harmless until a real Facebook App ID is configured. */
object FacebookAuthBridge {
    val callbackManager: CallbackManager = CallbackManager.Factory.create()
}

class FacebookAuthHelper(private val context: Context) {
    fun isConfigured(): Boolean {
        val id = context.resources.getIdentifier("facebook_app_id", "string", context.packageName)
        if (id == 0) return false
        val value = context.getString(id)
        return value.isNotBlank() && value != "YOUR_FACEBOOK_APP_ID"
    }

    fun launch(activity: Activity, onResult: (Boolean, String?) -> Unit) {
        if (!isConfigured()) {
            onResult(false, "Facebook Login needs a real Facebook App ID in strings.xml and Firebase Facebook provider enabled.")
            return
        }
        try { FacebookSdk.sdkInitialize(context.applicationContext) } catch (_: Exception) {
            onResult(false, "Facebook SDK could not initialize. Check the Facebook App ID.")
            return
        }
        LoginManager.getInstance().registerCallback(FacebookAuthBridge.callbackManager, object : FacebookCallback<LoginResult> {
            override fun onSuccess(result: LoginResult) {
                val token = result.accessToken ?: return onResult(false, "Facebook did not return an access token.")
                try {
                    FirebaseAuth.getInstance().signInWithCredential(FacebookAuthProvider.getCredential(token.token))
                        .addOnSuccessListener { onResult(true, null) }
                        .addOnFailureListener { e -> onResult(false, e.message ?: "Facebook sign-in failed") }
                } catch (e: Exception) {
                    onResult(false, "Firebase is not configured yet. Add google-services.json first.")
                }
            }
            override fun onCancel() = onResult(false, "Facebook sign-in was cancelled.")
            override fun onError(error: FacebookException) = onResult(false, error.message ?: "Facebook sign-in failed")
        })
        LoginManager.getInstance().logInWithReadPermissions(activity, listOf("email", "public_profile"))
    }
}
