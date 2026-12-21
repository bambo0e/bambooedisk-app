// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.data.local.dao

data class UploadQueue(
    val running: Int = 0,
    val queued: Int = 0,
    val paused: Int = 0,
    val failed: Int = 0,
    val completed: Int = 0,
    val cancelled: Int = 0,
    val totalBytes: Long = 0,
    val doneBytes: Long = 0,
    val awaitingSave: Int = 0
) {
    val active: Int get() = running + queued
    val unresolved: Int get() = active + paused + failed
}
