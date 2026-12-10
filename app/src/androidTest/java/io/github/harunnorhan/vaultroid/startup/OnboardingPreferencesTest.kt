package io.github.harunnorhan.vaultroid.startup

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingPreferencesTest {
    @get:Rule
    val files = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    @Test
    fun missingFlagIsIncompleteAndCompletionSurvivesReopening() = runBlocking {
        val file = File(files.root, "onboarding.preferences_pb")

        withPreferences(file) { preferences ->
            assertFalse(preferences.isComplete())
            preferences.complete()
            preferences.complete()
        }

        withPreferences(file) { preferences ->
            assertTrue(preferences.isComplete())
        }
    }

    @Test
    fun aCorruptedOnboardingFileIsReplacedWithAnIncompletePreference() = runBlocking {
        val file = File(files.root, "onboarding.preferences_pb")
        val truncatedMessage = byteArrayOf(0x0A, 0x05, 0x0A)
        file.writeBytes(truncatedMessage)

        withPreferences(file) { preferences ->
            assertFalse(preferences.isComplete())
            assertFalse(file.readBytes().contentEquals(truncatedMessage))
            preferences.complete()
        }

        withPreferences(file) { preferences ->
            assertTrue(preferences.isComplete())
        }
    }

    @Test
    fun anUnreadableFileSurfacesAnIoFailureAndCanBeReadAgain() = runBlocking {
        val file = File(files.root, "onboarding.preferences_pb")
        assertTrue(file.mkdir())

        withPreferences(file) { preferences ->
            assertIoFailure { preferences.isComplete() }
            assertTrue(file.isDirectory)

            assertTrue(file.delete())
            assertFalse(preferences.isComplete())
        }
    }

    @Test
    fun aWriteFailureKeepsCompletionFalseAndCanBeRetried() = runBlocking {
        val parent = files.newFolder()
        val file = File(parent, "onboarding.preferences_pb")

        withPreferences(file) { preferences ->
            assertFalse(preferences.isComplete())
            assertTrue(parent.delete())
            parent.writeText("Test fixture blocking creation of the preference file")

            assertIoFailure { preferences.complete() }

            assertTrue(parent.delete())
            assertTrue(parent.mkdir())
            assertFalse(preferences.isComplete())
            preferences.complete()
        }

        withPreferences(file) { preferences ->
            assertTrue(preferences.isComplete())
        }
    }

    private suspend fun withPreferences(file: File, block: suspend (OnboardingPreferences) -> Unit) {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            block(OnboardingPreferences(createOnboardingDataStore(file, scope)))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun assertIoFailure(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected preferences I/O to fail")
        } catch (_: IOException) {
            // The file system condition is recoverable once the fixture is removed.
        }
    }
}
