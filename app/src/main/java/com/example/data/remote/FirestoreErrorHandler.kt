package com.example.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE
}

data class FirestoreErrorInfo(
    val error: String,
    val operationType: OperationType,
    val path: String?,
    val code: String?,
    val userId: String?,
    val providerId: String?
)

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun handleFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth? = FirebaseProvider.authOrNull()
    ): FirestoreErrorInfo {
        val currentUser = runCatching { auth?.currentUser }.getOrNull()
        val code = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
            ?.code
            ?.name
        val info = FirestoreErrorInfo(
            error = error.message ?: error.javaClass.simpleName,
            operationType = operationType,
            path = path,
            code = code,
            userId = currentUser?.uid,
            providerId = currentUser?.providerData?.firstOrNull()?.providerId
        )
        Log.e(
            TAG,
            "Firestore ${info.operationType} failed at path=${info.path} code=${info.code} uid=${info.userId}: ${info.error}",
            error
        )
        runCatching {
            val crashlytics = FirebaseProvider.crashlyticsOrNull() ?: return@runCatching
            crashlytics.setCustomKey("firestore_op", info.operationType.name)
            crashlytics.setCustomKey("firestore_path", info.path.orEmpty())
            crashlytics.setCustomKey("firestore_code", info.code.orEmpty())
            crashlytics.recordException(error)
        }
        return info
    }
}
