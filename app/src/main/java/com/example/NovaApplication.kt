package com.example

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Configures bounded Firestore offline disk persistence (50 MB) once at startup
 * before any Firestore reads or writes execute. Avoids duplicating Firestore data
 * in a redundant Room database while keeping disk usage predictable on low-end devices.
 */
class NovaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            val dbId = getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(FIRESTORE_CACHE_SIZE_BYTES)
                        .build()
                )
                .build()
            db.firestoreSettings = settings
        }
    }

    companion object {
        const val FIRESTORE_CACHE_SIZE_BYTES = 50L * 1024L * 1024L
    }
}
