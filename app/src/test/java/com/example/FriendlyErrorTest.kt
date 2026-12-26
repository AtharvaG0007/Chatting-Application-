package com.example

import com.example.core.firebase.friendlyUserMessage
import com.example.ui.theme.AppThemePreset
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FriendlyErrorTest {

    @Test
    fun networkExceptionsReturnPlainInternetMessage() {
        val msg1 = friendlyUserMessage(UnknownHostException("firestore.googleapis.com"))
        val msg2 = friendlyUserMessage(SocketTimeoutException("timeout after 10000ms"))
        val msg3 = friendlyUserMessage(
            FirebaseFirestoreException("UNAVAILABLE: Unable to resolve host", FirebaseFirestoreException.Code.UNAVAILABLE)
        )
        val msg4 = friendlyUserMessage(
            FirebaseFirestoreException("DEADLINE_EXCEEDED", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
        )

        listOf(msg1, msg2, msg3, msg4).forEach { msg ->
            assertTrue("Expected plain internet guidance, got: $msg", msg.contains("internet", ignoreCase = true))
            assertNoTechnicalTokens(msg)
        }
    }

    @Test
    fun firestoreCodesMapWithoutTechnicalJargon() {
        val permissionMsg = friendlyUserMessage(
            FirebaseFirestoreException("PERMISSION_DENIED: Missing or insufficient permissions", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
        val authMsg = friendlyUserMessage(
            FirebaseFirestoreException("UNAUTHENTICATED", FirebaseFirestoreException.Code.UNAUTHENTICATED)
        )
        val quotaMsg = friendlyUserMessage(
            FirebaseFirestoreException("RESOURCE_EXHAUSTED", FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED)
        )
        val notFoundMsg = friendlyUserMessage(
            FirebaseFirestoreException("NOT_FOUND", FirebaseFirestoreException.Code.NOT_FOUND)
        )

        assertTrue(permissionMsg.contains("permission", ignoreCase = true))
        assertTrue(authMsg.contains("session", ignoreCase = true))
        assertTrue(quotaMsg.contains("wait", ignoreCase = true))
        assertTrue(notFoundMsg.contains("no longer available", ignoreCase = true))

        listOf(permissionMsg, authMsg, quotaMsg, notFoundMsg).forEach(::assertNoTechnicalTokens)
    }

    @Test
    fun technicalGenericExceptionsUseFallbackMessage() {
        val fallback = "Couldn't save wallpaper. Please try again."
        val msg = friendlyUserMessage(
            RuntimeException("com.google.firebase.firestore.FirebaseFirestoreException: INTERNAL code=13"),
            fallback = fallback
        )
        assertEquals(fallback, msg)
    }

    @Test
    fun expandedThemePresetsHaveUniqueKeysAndAtLeastTwelveOptions() {
        val presets = AppThemePreset.entries
        assertTrue("Expected at least 12 theme presets, got ${presets.size}", presets.size >= 12)
        val uniqueKeys = presets.map { it.key }.toSet()
        assertEquals(presets.size, uniqueKeys.size)
        presets.forEach { preset ->
            assertEquals(preset, AppThemePreset.fromKey(preset.key))
        }
    }

    private fun assertNoTechnicalTokens(message: String) {
        val forbidden = listOf(
            "PERMISSION_DENIED",
            "UNAVAILABLE",
            "DEADLINE_EXCEEDED",
            "UNAUTHENTICATED",
            "RESOURCE_EXHAUSTED",
            "FirebaseFirestoreException",
            "UnknownHostException",
            "SocketTimeoutException",
            "googleapis",
            "code="
        )
        forbidden.forEach { token ->
            assertFalse("Message leaked technical token '$token': $message", message.contains(token, ignoreCase = true))
        }
    }
}
