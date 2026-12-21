// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.core.update

/** This local fork has no public release feed. Never install upstream updates over it. */
class UpdateChecker(@Suppress("UNUSED_PARAMETER") currentVersion: String) {
    suspend fun newerRelease(): Result<AppRelease?> = Result.success(null)
}
