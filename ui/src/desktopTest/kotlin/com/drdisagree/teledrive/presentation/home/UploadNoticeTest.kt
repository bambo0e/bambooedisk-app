package com.drdisagree.teledrive.presentation.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.drdisagree.teledrive.data.local.dao.UploadQueue
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class UploadCompletionTest {
    @Test fun idleAndHistoryOnEntryDoNotAnnounceSuccess() {
        val completion = UploadCompletion()
        assertFalse(completion.update(UploadQueue(completed = 20)))
        assertFalse(completion.update(UploadQueue(completed = 21)))
    }

    @Test fun waitsForEntireQueueIncludingPausedTasks() {
        val completion = UploadCompletion()
        assertFalse(completion.update(UploadQueue(running = 1, queued = 1)))
        assertFalse(completion.update(UploadQueue(paused = 1, completed = 1)))
        assertTrue(completion.update(UploadQueue(completed = 2)))
    }

    @Test fun cancelAndLostRowsDoNotAnnounceSuccess() {
        for (cancelled in listOf(0, 1)) {
            val completion = UploadCompletion()
            completion.update(UploadQueue(running = 2, completed = 4))
            assertFalse(completion.update(UploadQueue(completed = 5, cancelled = cancelled)))
        }
    }

    @Test fun waitsForRetryAfterFailure() {
        val completion = UploadCompletion()
        completion.update(UploadQueue(running = 2))
        assertFalse(completion.update(UploadQueue(completed = 1, failed = 1)))
        assertFalse(completion.update(UploadQueue(completed = 1, queued = 1)))
        assertTrue(completion.update(UploadQueue(completed = 2)))
    }
}

@OptIn(ExperimentalTestApi::class)
class UploadNoticeTest {
    @get:Rule val rule = createComposeRule()

    private var queue by mutableStateOf(UploadQueue())
    private var driveId by mutableStateOf(1L)
    private var action: String? = null

    private fun show() {
        rule.setContent {
            MaterialTheme {
                val success = rememberUploadSuccess(driveId, queue)
                UploadNotice(
                    state = HomeUiState(loading = false),
                    queue = queue,
                    success = success,
                    saving = false,
                    onSave = { action = "save" },
                    onPause = {},
                    onResume = {},
                    onResumeUploads = { action = "resume" },
                    onCancel = {},
                    onOpenTransfers = {},
                    onRetry = { action = "retry" }
                )
            }
        }
    }

    @Test fun successIsTemporaryAndFreshWorkReplacesIt() {
        show()
        rule.onNodeWithText("Uploading files").assertDoesNotExist()
        rule.runOnIdle { queue = UploadQueue(running = 1) }
        rule.onNodeWithText("Uploading files").assertIsDisplayed()

        rule.mainClock.autoAdvance = false
        rule.runOnIdle { queue = UploadQueue(completed = 1) }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("All files uploaded").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(2_000)
        rule.onNodeWithText("All files uploaded").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(1_100)
        rule.onNodeWithText("All files uploaded").assertDoesNotExist()

        rule.runOnIdle { queue = UploadQueue(running = 1, completed = 1) }
        rule.mainClock.advanceTimeBy(300)
        rule.runOnIdle { queue = UploadQueue(completed = 2) }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("All files uploaded").assertIsDisplayed()
        rule.runOnIdle { queue = UploadQueue(queued = 1, completed = 2) }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Uploads queued").assertIsDisplayed()
        rule.onNodeWithText("All files uploaded").assertDoesNotExist()
    }

    @Test fun actionsAndDriveSwitch() {
        show()
        rule.runOnIdle { queue = UploadQueue(awaitingSave = 1) }
        rule.onNodeWithText("Save").performClick()
        assertEquals("save", action)
        rule.runOnIdle { queue = UploadQueue(paused = 1) }
        rule.onNodeWithText("Resume").performClick()
        assertEquals("resume", action)
        rule.runOnIdle { queue = UploadQueue(failed = 1) }
        rule.onNodeWithText("Retry").performClick()
        assertEquals("retry", action)
        rule.runOnIdle {
            driveId = 2L
            queue = UploadQueue(completed = 30)
        }
        rule.onNodeWithText("All files uploaded").assertDoesNotExist()
        rule.onNodeWithText("Uploads failed").assertDoesNotExist()
    }
}
