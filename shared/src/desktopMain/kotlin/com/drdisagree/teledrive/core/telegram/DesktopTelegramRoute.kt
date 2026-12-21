package com.drdisagree.teledrive.core.telegram

import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI

/** TDLib opens its own sockets and does not inherit the Windows proxy from the JVM. */
internal object DesktopTelegramRoute {
    private val telegram = URI("https://api.telegram.org/")

    fun resolve(
        manual: TelegramProxy?,
        selector: ProxySelector? = ProxySelector.getDefault()
    ): TelegramProxy? {
        if (manual != null) return manual
        // Respect the first choice, including an explicit DIRECT bypass.
        val route = runCatching { selector?.select(telegram)?.firstOrNull() }.getOrNull()
            ?: return null
        val endpoint = route.address() as? InetSocketAddress ?: return null
        val type = when (route.type()) {
            Proxy.Type.HTTP -> TelegramProxyType.HTTP
            Proxy.Type.SOCKS -> TelegramProxyType.SOCKS5
            else -> return null
        }
        if (endpoint.hostString.isBlank() || endpoint.port !in 1..65535) return null
        return TelegramProxy(type, endpoint.hostString, endpoint.port)
    }
}
