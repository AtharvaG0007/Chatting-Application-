package com.example.core.firebase

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

data class AppNotice(
    val message: String,
    val isError: Boolean = false
)

fun friendlyUserMessage(
    error: Throwable?,
    fallback: String = "Something went wrong. Please try again."
): String {
    if (error == null) return fallback
    val causes = generateSequence(error) { it.cause }.toList()
    val firestoreError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    val rootError = firestoreError
        ?: causes.firstOrNull { it !is CancellationException }
        ?: error

    if (causes.any {
            it is UnknownHostException ||
                it is ConnectException ||
                it is NoRouteToHostException ||
                it is SocketTimeoutException ||
                it is InterruptedIOException
        }
    ) {
        return "No internet connection. Please check your Wi-Fi or mobile data and try again."
    }

    if (firestoreError != null) {
        return when (firestoreError.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "No internet connection. Please check your Wi-Fi or mobile data and try again."
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "You don't have permission to do that right now."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Your session expired. Please sign in again."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Too many requests right now. Please wait a moment and try again."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "This item is no longer available."
            FirebaseFirestoreException.Code.ALREADY_EXISTS ->
                "That already exists. Please try something else."
            FirebaseFirestoreException.Code.INVALID_ARGUMENT,
            FirebaseFirestoreException.Code.FAILED_PRECONDITION,
            FirebaseFirestoreException.Code.OUT_OF_RANGE ->
                "Couldn't save that change. Please check your details and try again."
            else -> fallback
        }
    }

    val raw = causes.mapNotNull { it.message?.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    val lower = raw.lowercase()
    return when {
        listOf(
            "unable to resolve host",
            "failed to connect",
            "network is unreachable",
            "no address associated",
            "software caused connection abort",
            "client is offline",
            "offline",
            "network error",
            "internet",
            "timed out",
            "timeout"
        ).any { lower.contains(it) } ->
            "No internet connection. Please check your Wi-Fi or mobile data and try again."
        lower.contains("permission_denied") || lower.contains("missing or insufficient permissions") ->
            "You don't have permission to do that right now."
        lower.contains("unauthenticated") || lower.contains("token expired") || lower.contains("session expired") ->
            "Your session expired. Please sign in again."
        lower.contains("resource_exhausted") || lower.contains("too many requests") ->
            "Too many requests right now. Please wait a moment and try again."
        lower.contains("not_found") ->
            "This item is no longer available."
        lower.contains("already_exists") ->
            "That already exists. Please try something else."
        rootError is IllegalArgumentException && raw.isNotEmpty() && !looksTechnical(raw) ->
            raw
        else -> fallback
    }
}

private fun looksTechnical(message: String): Boolean {
    if (message.length > 110) return true
    val technicalTokens = listOf(
        "exception",
        "firebase",
        "firestore",
        "permission_",
        "unavailable",
        "deadline_",
        "unauthenticated",
        "invalid_argument",
        "failed_precondition",
        "resource_exhausted",
        "http",
        "://",
        "json",
        "null",
        "stack",
        "grpc",
        "status{",
        "code=",
        "{",
        "}"
    )
    val lower = message.lowercase()
    return technicalTokens.any { lower.contains(it) }
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    if (com.example.BuildConfig.DEBUG) {
        Log.e("FirestoreError", "Firestore Error: $jsonString")
    } else {
        val codeName = (rootError as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
        Log.e("FirestoreError", "Firestore operation failed: op=${operationType.value} code=$codeName")
    }
    return jsonString
}
