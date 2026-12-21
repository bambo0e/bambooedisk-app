package com.drdisagree.teledrive.core.telegram

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopTelegramRouteTest {
    private val endpoint = InetSocketAddress.createUnresolved("127.0.0.1", 12345)
    private val http = Proxy(Proxy.Type.HTTP, endpoint)
    private val socks = Proxy(Proxy.Type.SOCKS, endpoint)

    private fun routes(vararg choices: Proxy) = object : ProxySelector() {
        override fun select(uri: URI): List<Proxy> = choices.toList()
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    @Test fun followsSystemHttpAndSocksSettings() {
        assertEquals(TelegramProxy(TelegramProxyType.HTTP, "127.0.0.1", 12345),
            DesktopTelegramRoute.resolve(null, routes(http)))
        assertEquals(TelegramProxy(TelegramProxyType.SOCKS5, "127.0.0.1", 12345),
            DesktopTelegramRoute.resolve(null, routes(socks)))
    }

    @Test fun directAndAbsentSettingsStayDirect() {
        assertNull(DesktopTelegramRoute.resolve(null, null))
        assertNull(DesktopTelegramRoute.resolve(null, routes()))
        assertNull(DesktopTelegramRoute.resolve(null, routes(Proxy.NO_PROXY, http)))
    }

    @Test fun explicitChoiceAlwaysTakesPriority() {
        val manual = TelegramProxy(TelegramProxyType.MTPROTO, "proxy.example", 443)
        assertEquals(manual, DesktopTelegramRoute.resolve(manual, routes(http)))
    }
}
