package com.drdisagree.teledrive.presentation.onboarding

import com.drdisagree.teledrive.core.telegram.openBuildIdentity
import com.drdisagree.teledrive.core.telegram.ApplicationIdentity
import com.drdisagree.teledrive.presentation.di.sharedUiModule
import org.koin.dsl.koinApplication
import org.junit.Assert.*
import org.junit.Test

class BuildIdentityTest {
    @Test fun startupAndOnboardingResolveTheSameBuildThroughKoin() {
        val app = koinApplication { modules(sharedUiModule) }
        try {
            val source = app.koin.get<ApplicationIdentity>()
            val first = source.read()
            assertTrue(first == bambooIdentity)
            if (!isBambooPreview) {
                assertNotNull(first)
                assertNotSame(first, source.read())
            }
        } finally {
            app.close()
        }
    }

    @Test fun previewIsEmptyAndConnectedCanStartTwiceWithoutCachingTheCredentials() {
        val first = bambooIdentity
        val second = bambooIdentity
        if (isBambooPreview) {
            assertNull(first)
            assertNull(second)
            return
        }
        checkNotNull(first)
        assertTrue(first.apiId > 0)
        assertTrue(first.apiHash.matches(Regex("[a-fA-F0-9]{32}")))
        assertTrue(first == second)
        assertNotSame(first, second)
        assertFalse(first.toString().contains(first.apiId.toString()))
        assertFalse(first.toString().contains(first.apiHash))
    }

    @Test fun invalidBuildDataIsRejectedWithoutPrintingIt() {
        assertNull(openBuildIdentity(ByteArray(32), ByteArray(64)))
        assertNull(openBuildIdentity(ByteArray(0), ByteArray(64)))
        assertNull(openBuildIdentity(ByteArray(32), ByteArray(1)))
    }
}
