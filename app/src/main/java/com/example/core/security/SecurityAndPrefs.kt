package com.example.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.fragment.app.FragmentActivity
import com.example.core.auth.findActivity
import com.example.core.designsystem.GlobalThemeBackground
import com.example.feature.calculator.CalculatorAutoLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.novaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_chat_prefs")

class LocalPrefsStore(private val context: Context) {
    private val keyIntroSeen = booleanPreferencesKey("intro_splash_seen")
    private val keyLockedChats = stringSetPreferencesKey("locked_chat_ids")
    private val keyPendingFullName = stringPreferencesKey("pending_full_name")
    private val keyPendingUsername = stringPreferencesKey("pending_username")
    private val keyAppTheme = stringPreferencesKey("app_theme_key")
    private val keyAppThemeBgType = stringPreferencesKey("app_theme_bg_type")
    private val keyAppThemeBgValue = stringPreferencesKey("app_theme_bg_value")
    private val keyAppThemeBgDim = floatPreferencesKey("app_theme_bg_dim")

    val introSeenFlow: Flow<Boolean> = context.novaPrefsDataStore.data.map { prefs ->
        prefs[keyIntroSeen] ?: false
    }

    val appThemeKeyFlow: Flow<String> = context.novaPrefsDataStore.data.map { prefs ->
        prefs[keyAppTheme] ?: "mocha"
    }

    val appThemeBackgroundFlow: Flow<GlobalThemeBackground> = context.novaPrefsDataStore.data.map { prefs ->
        GlobalThemeBackground(
            type = prefs[keyAppThemeBgType] ?: "none",
            value = prefs[keyAppThemeBgValue] ?: "",
            dim = (prefs[keyAppThemeBgDim] ?: 0.45f).coerceIn(0.15f, 0.78f)
        )
    }

    val lockedChatIdsFlow: Flow<Set<String>> = context.novaPrefsDataStore.data.map { prefs ->
        prefs[keyLockedChats] ?: emptySet()
    }

    val pendingRegistrationFlow: Flow<Pair<String, String>> = context.novaPrefsDataStore.data.map { prefs ->
        (prefs[keyPendingFullName] ?: "") to (prefs[keyPendingUsername] ?: "")
    }

    suspend fun markIntroSeen() {
        context.novaPrefsDataStore.edit { it[keyIntroSeen] = true }
    }

    suspend fun saveAppThemeKey(themeKey: String) {
        context.novaPrefsDataStore.edit { it[keyAppTheme] = themeKey }
    }

    suspend fun saveAppThemeBackground(type: String, value: String, dim: Float) {
        context.novaPrefsDataStore.edit {
            it[keyAppThemeBgType] = type
            it[keyAppThemeBgValue] = value
            it[keyAppThemeBgDim] = dim.coerceIn(0.15f, 0.78f)
        }
    }

    suspend fun clearAppThemeBackground() {
        context.novaPrefsDataStore.edit {
            it[keyAppThemeBgType] = "none"
            it[keyAppThemeBgValue] = ""
            it[keyAppThemeBgDim] = 0.45f
        }
    }

    suspend fun savePendingRegistration(fullName: String, username: String) {
        context.novaPrefsDataStore.edit {
            it[keyPendingFullName] = fullName.trim()
            it[keyPendingUsername] = username.trim().lowercase()
        }
    }

    suspend fun clearPendingRegistration() {
        context.novaPrefsDataStore.edit {
            it.remove(keyPendingFullName)
            it.remove(keyPendingUsername)
        }
    }

    suspend fun setChatLocked(conversationId: String, locked: Boolean) {
        context.novaPrefsDataStore.edit { prefs ->
            val current = prefs[keyLockedChats]?.toMutableSet() ?: mutableSetOf()
            if (locked) current.add(conversationId) else current.remove(conversationId)
            prefs[keyLockedChats] = current
        }
    }

    fun draftFlow(conversationId: String): Flow<String> {
        val key = stringPreferencesKey("draft_$conversationId")
        return context.novaPrefsDataStore.data.map { it[key] ?: "" }
    }

    suspend fun saveDraft(conversationId: String, draft: String) {
        val key = stringPreferencesKey("draft_$conversationId")
        context.novaPrefsDataStore.edit {
            if (draft.isBlank()) it.remove(key) else it[key] = draft
        }
    }
}

object BiometricLockHelper {
    fun canAuthenticate(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val activity = context.findActivity() as? FragmentActivity
        if (activity == null) {
            onFailure("Device authentication unavailable")
            return
        }
        if (!canAuthenticate(context)) {
            // Device has no screen lock configured; allow action with clear feedback handled by caller
            onSuccess()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onFailure(errString.toString())
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        CalculatorAutoLock.suppressNextAutoLock()
        prompt.authenticate(promptInfo)
    }
}
