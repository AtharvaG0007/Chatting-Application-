package com.example

import android.app.Application
import com.example.core.firebase.NovaFirestore

/**
 * Keeps Application.onCreate() minimal so cold launches of the Calculator screen
 * never pay Firestore/gRPC/SQLite initialization cost up front.
 * Bounded 50 MB offline persistence is applied lazily via [NovaFirestore.getInstance].
 */
class NovaApplication : Application() {
    companion object {
        const val FIRESTORE_CACHE_SIZE_BYTES = NovaFirestore.CACHE_SIZE_BYTES
    }
}
