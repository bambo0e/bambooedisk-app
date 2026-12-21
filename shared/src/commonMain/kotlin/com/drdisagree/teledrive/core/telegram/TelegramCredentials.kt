// Modified for bambooedisk. See NOTICE for upstream attribution and changes.
package com.drdisagree.teledrive.core.telegram

/** Resolves the build identity on demand, without holding it for the life of the app. */
fun interface ApplicationIdentity {
    fun read(): TelegramCredentials?
}

/** Application identity bundled in connected builds, separate from a user session. Never log it. */
data class TelegramCredentials(
    val apiId: Int,
    val apiHash: String
) {
    override fun toString(): String = "TelegramCredentials(apiId=***, apiHash=***)"
}
