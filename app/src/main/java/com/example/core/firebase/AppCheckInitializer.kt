package com.example.core.firebase

import android.content.Context
import android.util.Log

/**
 * Firebase App Check status & configuration guide for NOVA CHAT.
 *
 * IMPORTANT: App Check is a bot/abuse attestation layer and NEVER replaces
 * Firestore Authentication + Security Rules authorization. Both are required.
 *
 * Required manual Firebase Console & Gradle setup before enabling enforcement:
 * 1. Register this Android app (`com.aistudio.novachat.k4m9qx`) with SHA-256
 *    fingerprints under Firebase Console -> App Check -> Apps -> Play Integrity.
 * 2. Add the Play Integrity / Debug dependencies in `gradle/libs.versions.toml`
 *    and uncomment in `app/build.gradle.kts` (debug builds only for Debug provider):
 *      - implementation(libs.firebase.appcheck.playintegrity)
 *      - debugImplementation(libs.firebase.appcheck.debug)
 * 3. Install `PlayIntegrityAppCheckProviderFactory` (release) or
 *    `DebugAppCheckProviderFactory` (debug) BEFORE creating Firestore instances.
 * 4. Monitor metrics in Firebase Console in UNENFORCED mode first; enable
 *    enforcement only after valid token coverage is verified across real devices.
 *
 * Never hardcode debug tokens in source code or commit them to version control.
 */
object AppCheckConfig {
    private const val TAG = "AppCheckConfig"

    @Volatile
    var isInitialized: Boolean = false
        private set

    fun logReadiness(@Suppress("UNUSED_PARAMETER") context: Context) {
        if (isInitialized) return
        Log.i(
            TAG,
            "App Check enforcement is deferred until Play Integrity registration is completed in Firebase Console. " +
                "Firestore access remains protected by Firebase Auth + zero-trust security rules."
        )
    }
}
