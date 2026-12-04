package com.example.data.remote

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class SignedInAccountSummary(
    val uid: String,
    val displayName: String,
    val email: String
)

object GoogleAuthHelper {

    fun observeAuthState(
        context: Context? = null,
        auth: FirebaseAuth? = FirebaseProvider.authOrNull(context)
    ): Flow<SignedInAccountSummary?> =
        callbackFlow {
            if (auth == null) {
                trySend(null)
                awaitClose { }
                return@callbackFlow
            }
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                trySend(firebaseAuth.currentUser?.toSummary())
            }
            runCatching { auth.addAuthStateListener(listener) }
            trySend(runCatching { auth.currentUser?.toSummary() }.getOrNull())
            awaitClose { runCatching { auth.removeAuthStateListener(listener) } }
        }

    fun FirebaseUser.toSummary(): SignedInAccountSummary = SignedInAccountSummary(
        uid = uid,
        displayName = displayName.orEmpty(),
        email = email.orEmpty()
    )

    suspend fun signInWithGoogle(
        activityContext: Context,
        auth: FirebaseAuth? = FirebaseProvider.authOrNull(activityContext)
    ): Result<SignedInAccountSummary> {
        return try {
            if (auth == null) {
                return Result.failure(
                    IllegalStateException("Google Sign-In requires Firebase setup on this build.")
                )
            }
            val resId = activityContext.resources.getIdentifier(
                "default_web_client_id",
                "string",
                activityContext.packageName
            )
            val webClientId = if (resId != 0) activityContext.getString(resId).trim() else ""
            if (webClientId.isEmpty()) {
                return Result.failure(
                    IllegalStateException("Google Sign-In requires Firebase Web Client ID setup")
                )
            }

            val credentialManager = CredentialManager.create(activityContext)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val result = credentialManager.getCredential(
                context = activityContext,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
                val authResult = auth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user
                    ?: return Result.failure(IllegalStateException("Google Sign-In completed without an active Firebase user."))
                Result.success(user.toSummary())
            } else {
                Result.failure(IllegalStateException("Unsupported credential type returned."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Google Sign-In was cancelled."))
        } catch (_: NoCredentialException) {
            Result.failure(
                IllegalStateException("No Google account found on this device. Add a Google account in Android Settings.")
            )
        } catch (e: GoogleIdTokenParsingException) {
            Result.failure(IllegalStateException("Could not read Google ID token (${e.message ?: "invalid"})."))
        } catch (e: GetCredentialException) {
            Result.failure(IllegalStateException(e.errorMessage?.toString() ?: "Google Sign-In failed."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Google Sign-In failed."))
        }
    }

    suspend fun signOut(
        context: Context,
        auth: FirebaseAuth? = FirebaseProvider.authOrNull(context),
        onBeforeSignOut: suspend () -> Unit = {}
    ) {
        withContext(NonCancellable) {
            runCatching { onBeforeSignOut() }
            runCatching {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            }
            runCatching { auth?.signOut() }
        }
    }
}
