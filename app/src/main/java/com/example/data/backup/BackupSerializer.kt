package com.example.data.backup

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class BackupSerializer {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(DiaryBackupPayload::class.java).indent("  ")

    fun toJson(payload: DiaryBackupPayload): String = adapter.toJson(payload)

    fun fromJson(json: String): DiaryBackupPayload? {
        return try {
            adapter.fromJson(json)
        } catch (_: Exception) {
            null
        }
    }
}
