package com.example

import com.example.feature.avatar.SnapAvatarConfig
import com.example.feature.calculator.CalculatorAutoLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarAndAutoLockTest {

    @Test
    fun snapAvatarConfigEncodesDecodesAndIsDeterministic() {
        val original = SnapAvatarConfig(
            skinIndex = 3,
            hairStyleIndex = 5,
            hairColorIndex = 6,
            eyesIndex = 2,
            browsIndex = 1,
            mouthIndex = 4,
            glassesIndex = 2,
            hatIndex = 4,
            outfitIndex = 0,
            backdropIndex = 3
        )
        val encoded = original.encode()
        assertTrue(encoded.startsWith("v1:"))
        assertEquals(original, SnapAvatarConfig.decode(encoded))
        assertEquals(SnapAvatarConfig.fromSeed("alice"), SnapAvatarConfig.fromSeed("alice"))
        assertNotEquals(SnapAvatarConfig.fromSeed("alice"), SnapAvatarConfig.fromSeed("bob_xyz"))
    }

    @Test
    fun calculatorAutoLockLocksImmediatelyUnlessSuppressed() {
        CalculatorAutoLock.unlock()
        assertTrue(CalculatorAutoLock.isUnlocked.value)

        // Rotation should NOT lock
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = true)
        assertTrue(CalculatorAutoLock.isUnlocked.value)

        // One-shot picker suppression preserves session once
        CalculatorAutoLock.suppressNextAutoLock()
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = false)
        assertTrue(CalculatorAutoLock.isUnlocked.value)

        // Next stop (leaving the app!) MUST lock immediately
        CalculatorAutoLock.onHostStopped(isChangingConfigurations = false)
        assertFalse(CalculatorAutoLock.isUnlocked.value)
    }
}
