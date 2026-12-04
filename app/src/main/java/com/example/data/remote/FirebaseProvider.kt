package com.example.data.remote

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

object FirebaseProvider {
    private const val TAG = "FirebaseProvider"

    @Volatile
    private var cachedFirestore: FirebaseFirestore? = null

    @Volatile
    private var appContextRef: Context? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ensureInitialized(appCtx)
    }

    fun isAvailable(context: Context? = appContextRef): Boolean {
        val ctx = context?.applicationContext ?: appContextRef
        return if (ctx != null) {
            ensureInitialized(ctx)
        } else {
            runCatching { FirebaseApp.getInstance() != null }.getOrDefault(false)
        }
    }

    private fun ensureInitialized(context: Context): Boolean {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        return runCatching {
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                true
            } else {
                FirebaseApp.initializeApp(appCtx) != null || FirebaseApp.getApps(appCtx).isNotEmpty()
            }
        }.onFailure { err ->
            Log.w(TAG, "Firebase not initialized; continuing offline with Room.", err)
        }.getOrDefault(false)
    }

    fun authOrNull(context: Context? = appContextRef): FirebaseAuth? {
        if (!isAvailable(context)) return null
        return runCatching { FirebaseAuth.getInstance() }
            .onFailure { Log.w(TAG, "FirebaseAuth unavailable; staying offline.", it) }
            .getOrNull()
    }

    fun crashlyticsOrNull(context: Context? = appContextRef): FirebaseCrashlytics? {
        if (!isAvailable(context)) return null
        return runCatching { FirebaseCrashlytics.getInstance() }
            .onFailure { Log.w(TAG, "FirebaseCrashlytics unavailable.", it) }
            .getOrNull()
    }

    fun firestoreOrNull(context: Context): FirebaseFirestore? {
        val appCtx = context.applicationContext
        if (!ensureInitialized(appCtx)) return null
        cachedFirestore?.let { return it }
        return synchronized(this) {
            cachedFirestore?.let { return@synchronized it }
            val instance = runCatching {
                val resId = appCtx.resources.getIdentifier(
                    "firestore_database_id",
                    "string",
                    appCtx.packageName
                )
                val databaseId = if (resId != 0) appCtx.getString(resId).trim() else ""
                if (databaseId.isNotEmpty()) {
                    FirebaseFirestore.getInstance(databaseId)
                } else {
                    null
                }
            }.onFailure { err ->
                Log.w(TAG, "FirebaseFirestore unavailable; continuing offline with Room.", err)
            }.getOrNull() ?: return@synchronized null

            runCatching {
                instance.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(persistentCacheSettings {})
                }
            }
            cachedFirestore = instance
            instance
        }
    }
}
