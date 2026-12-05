@file:Suppress("DEPRECATION")

package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Log
import com.example.R
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val AUTH_TAG = "Auth"

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

internal suspend fun <T> Task<T>.awaitFirebaseTask(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { error ->
            if (cont.isActive) cont.resumeWithException(error)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }

object AuthManager {

    fun buildGoogleSignInClient(context: Context): GoogleSignInClient {
        val clientId = context.getString(R.string.default_web_client_id)
        require(clientId.isNotBlank()) { "default_web_client_id is blank in strings/google-services." }
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(clientId)
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    fun attemptAutoSignIn(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (Firebase.auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val activityContext = context.findActivity() ?: context
        val signInClient = try {
            buildGoogleSignInClient(activityContext)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }

        scope.launch {
            try {
                val account = signInClient.silentSignIn().awaitFirebaseTask()
                val idToken = account.idToken
                if (!idToken.isNullOrBlank()) {
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                        .awaitFirebaseTask()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun handleSignInResult(
        data: Intent?,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit
    ) {
        scope.launch {
            try {
                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                val account = task.getResult(ApiException::class.java)
                val idToken = account?.idToken
                if (idToken.isNullOrBlank()) {
                    onAuthError(
                        "IllegalStateException: Google Sign-In succeeded but idToken was null. Check default_web_client_id."
                    )
                    return@launch
                }
                FirebaseAuth.getInstance()
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .awaitFirebaseTask()
                onAuthSuccess()
            } catch (e: ApiException) {
                val statusLabel = CommonStatusCodes.getStatusCodeString(e.statusCode)
                Log.w(AUTH_TAG, "Google Sign-In ApiException (${e.statusCode}: $statusLabel)", e)
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: statusLabel
                onAuthError("ApiException (${e.statusCode} - $statusLabel): $detail")
            } catch (e: FirebaseAuthException) {
                Log.e(AUTH_TAG, "FirebaseAuth error (${e.errorCode})", e)
                onAuthError(
                    "FirebaseAuthException (${e.errorCode}): ${e.localizedMessage ?: "Firebase authentication failed."}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_TAG, "Google Sign-In failed", e)
                onAuthError(
                    "${e.javaClass.simpleName}: ${e.localizedMessage ?: e.message ?: "Sign-in failed."}"
                )
            }
        }
    }

    fun signOut(
        context: Context,
        scope: CoroutineScope,
        beforeAuthSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    beforeAuthSignOut()
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "Error during pre-signout cleanup: ${e.message}")
                }
                try {
                    buildGoogleSignInClient(context.applicationContext).signOut().awaitFirebaseTask()
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "Failed to sign out GoogleSignInClient: ${e.message}")
                } finally {
                    FirebaseAuth.getInstance().signOut()
                    onSignOutComplete()
                }
            }
        }
    }
}
