package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.example.core.notifications.DiscreetNotificationWatcher
import com.example.feature.calculator.CalculatorAutoLock
import com.example.feature.calculator.CalculatorLaunchGate
import com.example.navigation.NovaAppRoot

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            CalculatorLaunchGate {
                NovaAppRoot()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Defer listener startup until after the first frame so Calculator cold-start stays instant.
        // No-op if nobody is signed in; never triggers login prompts or affects offline calculator.
        window.decorView.post {
            if (!isFinishing && !isDestroyed) {
                DiscreetNotificationWatcher.startIfSignedIn(applicationContext)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CalculatorAutoLock.onHostResumed()
    }

    override fun onStop() {
        super.onStop()
        com.example.core.notifications.DiscreetNotificationWatcher.setAppUnlockedAndVisible(false)
        com.example.core.firebase.PresenceSessionController.stopForegroundSession(releaseOnlineFlag = true)
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = isChangingConfigurations)
    }
}
