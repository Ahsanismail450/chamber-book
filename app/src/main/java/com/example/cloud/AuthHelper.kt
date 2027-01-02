package com.example.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Unwraps ContextWrapper chains to locate the hosting Activity required by CredentialManager.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

sealed class AuthFlowResult {
    data class Success(val user: FirebaseUser) : AuthFlowResult()
    data class Cancelled(val reason: String? = null) : AuthFlowResult()
    data class Failure(val message: String, val errorCode: String? = null) : AuthFlowResult()
}

object AuthHelper {
    private const val TAG = "Auth"

    private fun ensureFirebaseReady(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        return runCatching {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) return@runCatching true
            FirebaseApp.initializeApp(appContext) != null
        }.getOrDefault(false)
    }

    private fun resolveDefaultWebClientId(context: Context): String {
        val pkgNames = linkedSetOf(
            context.packageName,
            context.applicationContext?.packageName.orEmpty(),
        ).filter { it.isNotBlank() }

        for (pkg in pkgNames) {
            val resId = context.resources.getIdentifier("default_web_client_id", "string", pkg)
            if (resId != 0) {
                val value = runCatching { context.getString(resId).trim() }.getOrDefault("")
                if (value.isNotBlank()) return value
            }
        }
        return ""
    }

    @Suppress("DEPRECATION")
    private fun getInstalledAppSha1(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val sigs = info.signingInfo?.apkContentsSigners
                    ?: info.signingInfo?.signingCertificateHistory
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching null

            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    }

    private fun formatConfigMismatchMessage(context: Context, detail: String): String {
        val sha1 = getInstalledAppSha1(context)
        val shaHint = if (!sha1.isNullOrBlank()) "\nInstalled APK SHA-1: $sha1" else ""
        return "Google Sign-In setup mismatch: $detail$shaHint\nVerify this SHA-1 is added in Firebase Console → Project Settings → Android app (${context.packageName}) and Google Sign-In is enabled."
    }

    private fun isGenuineUserCancellation(e: GetCredentialCancellationException): Boolean {
        val msg = e.message?.trim().orEmpty().lowercase()
        if (msg.isBlank()) return true
        val errorHints = listOf(
            "28444",
            "developer",
            "console",
            "sha",
            "fingerprint",
            "reauth",
            "mismatch",
            "unauthorized",
            "invalid",
            "not configured",
            "10:",
            "16:",
            "failed",
            "client id",
            "cannot find",
            "server",
        )
        return errorHints.none { msg.contains(it) }
    }

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val auth = runCatching { Firebase.auth }.getOrNull()
        if (auth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Silent startup auto sign-in using previously authorized Google accounts.
     * Single option per GetCredentialRequest for API 36+ responsiveness.
     */
    suspend fun attemptAutoSignIn(context: Context): AuthFlowResult {
        if (!ensureFirebaseReady(context)) return AuthFlowResult.Cancelled("firebase_not_ready")
        val existing = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (existing != null) return AuthFlowResult.Success(existing)

        val activity = context.findActivity() ?: return AuthFlowResult.Cancelled("no_activity")
        val serverClientId = resolveDefaultWebClientId(context)
        if (serverClientId.isBlank()) return AuthFlowResult.Cancelled("missing_client_id")

        return try {
            val credentialManager = CredentialManager.create(activity)
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            Log.d(TAG, "Auto sign-in requesting authorized Google credential (client=…${serverClientId.takeLast(18)})")
            val response = credentialManager.getCredential(activity, request)
            // From here on the user/system returned a credential — surface any exchange failure!
            signInWithCredentialResult(response.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "Silent sign-in: no authorized credential yet (${e.message})")
            AuthFlowResult.Cancelled("no_credential")
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Auto Sign-In cancelled or dismissed [${e.type}]: ${e.message}", e)
            if (isGenuineUserCancellation(e)) {
                AuthFlowResult.Cancelled(e.message)
            } else {
                AuthFlowResult.Failure(
                    message = formatConfigMismatchMessage(context, e.message ?: e.type),
                    errorCode = e.type,
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "Silent sign-in skipped: ${e.message}")
            AuthFlowResult.Cancelled(e.message)
        }
    }

    /**
     * Interactive Google Sign-In flow via Jetpack Credential Manager (GetSignInWithGoogleOption).
     * Single option per GetCredentialRequest for API 36+ responsiveness.
     */
    suspend fun onGoogleSignInClicked(
        context: Context,
        onStatusUpdate: (String) -> Unit = {},
    ): AuthFlowResult {
        val activity = context.findActivity()
            ?: return AuthFlowResult.Failure("Unable to open Google Sign-In from the current screen context.")

        if (!ensureFirebaseReady(context)) {
            return AuthFlowResult.Failure(
                "Firebase is not configured in this build. Include app/google-services.json or set the GOOGLE_SERVICES_JSON GitHub secret.",
            )
        }
        val serverClientId = resolveDefaultWebClientId(context)
        if (serverClientId.isBlank()) {
            return AuthFlowResult.Failure(
                "Google Sign-In configuration missing (default_web_client_id). Include app/google-services.json when building.",
            )
        }

        return try {
            val credentialManager = CredentialManager.create(activity)
            val googleOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()
            Log.i(TAG, "Interactive Google Sign-In started (pkg=${context.packageName}, client=…${serverClientId.takeLast(18)})")
            onStatusUpdate("Choose your Google account…")
            val response = credentialManager.getCredential(activity, request)
            onStatusUpdate("Verifying account with ChamberBook…")
            signInWithCredentialResult(response.credential)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed [${e.type}]: ${e.message}", e)
            if (isGenuineUserCancellation(e)) {
                AuthFlowResult.Cancelled(e.message)
            } else {
                AuthFlowResult.Failure(
                    message = formatConfigMismatchMessage(context, e.message ?: e.type),
                    errorCode = e.type,
                )
            }
        } catch (e: CancellationException) {
            // Re-throw so LeftCompositionCancellationException on AuthScreen unmount never logs as failure
            throw e
        } catch (e: NoCredentialException) {
            Log.e(TAG, "No Google credential returned: ${e.message}", e)
            AuthFlowResult.Failure(
                message = formatConfigMismatchMessage(
                    context,
                    e.message ?: "No matching Google account credential was returned by Play Services.",
                ),
                errorCode = "NO_CREDENTIAL",
            )
        } catch (e: GetCredentialInterruptedException) {
            Log.w(TAG, "CredentialManager interrupted: ${e.message}", e)
            AuthFlowResult.Failure(
                message = "Google Sign-In was interrupted. Please tap Sign in with Google again.",
                errorCode = "INTERRUPTED",
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(TAG, "Credential provider misconfigured: ${e.message}", e)
            AuthFlowResult.Failure(
                message = "Google Play Services credential provider is unavailable or outdated on this device. Please update Google Play Services and retry.",
                errorCode = "PROVIDER_CONFIG",
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e(TAG, "CredentialManager unsupported: ${e.message}", e)
            AuthFlowResult.Failure(
                message = "Google Sign-In is not supported on this device profile. Ensure Google Play Services is installed and enabled.",
                errorCode = "UNSUPPORTED",
            )
        } catch (e: GetCredentialException) {
            Log.e(TAG, "CredentialManager error [${e.type}]: ${e.message}", e)
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: e.message ?: e.type
            val msg = if (detail.contains("28444") || detail.contains("developer", ignoreCase = true) || detail.contains("10:")) {
                formatConfigMismatchMessage(context, detail)
            } else {
                "Google Sign-In failed: $detail"
            }
            AuthFlowResult.Failure(message = msg, errorCode = e.type)
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In unexpected error: ${e.message}", e)
            AuthFlowResult.Failure(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
        }
    }

    private suspend fun signInWithCredentialResult(credential: Credential): AuthFlowResult {
        Log.i(TAG, "Credential returned from Google: class=${credential::class.java.simpleName}, type=${credential.type}")
        return try {
            when (credential) {
                is CustomCredential -> {
                    val isGoogleIdToken = credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ||
                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
                    if (!isGoogleIdToken) {
                        return AuthFlowResult.Failure("Unsupported credential type returned: ${credential.type}")
                    }
                    val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
                    val idToken = tokenCred.idToken
                    if (idToken.isBlank()) {
                        return AuthFlowResult.Failure("Google did not return a valid ID token. Please try again.")
                    }
                    Log.i(TAG, "Parsed Google ID token for ${tokenCred.id}; exchanging with Firebase Auth…")
                    val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
                    val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
                    val user = authResult.user ?: Firebase.auth.currentUser
                    if (user != null) {
                        Log.i(TAG, "Firebase Auth sign-in succeeded: uid=${user.uid}")
                        AuthFlowResult.Success(user)
                    } else {
                        AuthFlowResult.Failure("Firebase Auth returned no active user after Google Sign-In.")
                    }
                }
                else -> AuthFlowResult.Failure("Unexpected credential returned (${credential.type}). Please try again.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Failed to parse Google ID token: ${e.message}", e)
            AuthFlowResult.Failure("Could not verify Google account token (${e.message ?: "parse error"}). Update Google Play Services and retry.")
        } catch (e: FirebaseNetworkException) {
            Log.e(TAG, "Firebase network error during sign-in: ${e.message}", e)
            AuthFlowResult.Failure("No internet connection to complete Firebase Sign-In. Check your network and retry.", "NETWORK")
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "FirebaseAuthException [${e.errorCode}]: ${e.message}", e)
            val humanMessage = when (e.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "Google Sign-In is disabled in Firebase Auth. Enable Google provider in Firebase Console → Authentication → Sign-in method."
                "ERROR_INVALID_CREDENTIAL" ->
                    "Google Sign-In token was rejected by Firebase (${e.errorCode}). Verify the Web Client ID matches this Firebase project."
                "ERROR_USER_DISABLED" ->
                    "This Google account has been disabled in ChamberBook. Contact support."
                "ERROR_INVALID_API_KEY" ->
                    "Firebase API key in app/google-services.json is invalid or restricted."
                else -> "Firebase Sign-In failed [${e.errorCode}]: ${e.message ?: "Unknown error"}"
            }
            AuthFlowResult.Failure(humanMessage, e.errorCode)
        } catch (e: Exception) {
            Log.e(TAG, "Firebase credential exchange failed: ${e.message}", e)
            AuthFlowResult.Failure("Could not finish sign-in: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    /**
     * Sign out safely from Credential Manager and Firebase Auth.
     */
    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            runCatching {
                val cm = CredentialManager.create(context.applicationContext)
                cm.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { e ->
                Log.w(TAG, "clearCredentialState skipped: ${e.message}")
            }
            runCatching { Firebase.auth.signOut() }
        }
    }
}

@Composable
fun GoogleSignInButton(
    text: String = "Continue with Google",
    loadingText: String = "Signing in…",
    isLoading: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = { if (!isLoading) onClick() },
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("google_sign_in_button"),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFDADCE0)),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = Color(0xFF1A73E8),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = loadingText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFF1F2937),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = Color(0xFF1A73E8),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF1F2937),
                )
            }
        }
    }
}
