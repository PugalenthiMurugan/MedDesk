package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

object FirebaseProvider {
    @Volatile
    private var cachedFirestore: FirebaseFirestore? = null

    fun auth(): FirebaseAuth = Firebase.auth

    fun crashlytics(): FirebaseCrashlytics = FirebaseCrashlytics.getInstance()

    fun firestore(context: Context): FirebaseFirestore {
        cachedFirestore?.let { return it }
        return synchronized(this) {
            cachedFirestore?.let { return@synchronized it }
            val appCtx = context.applicationContext
            val databaseId = appCtx.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(databaseId)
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
