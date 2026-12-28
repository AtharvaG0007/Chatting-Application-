package com.example.core.firebase

import android.content.Context
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Lazily configures the app's Firestore instance with bounded 50 MB offline
 * persistence on first actual use rather than inside Application.onCreate().
 * Keeps cold starts of the Calculator screen free of Firestore/gRPC/SQLite overhead
 * without holding a static reference to FirebaseFirestore.
 */
object NovaFirestore {
    const val CACHE_SIZE_BYTES = 50L * 1024L * 1024L

    @Volatile
    private var isConfigured: Boolean = false
    private val lock = Any()

    fun getInstance(context: Context): FirebaseFirestore {
        val appContext = context.applicationContext
        val dbId = appContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(dbId)
        if (!isConfigured) {
            synchronized(lock) {
                if (!isConfigured) {
                    runCatching {
                        val settings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(CACHE_SIZE_BYTES)
                                    .build()
                            )
                            .build()
                        db.firestoreSettings = settings
                    }
                    isConfigured = true
                }
            }
        }
        return db
    }
}
