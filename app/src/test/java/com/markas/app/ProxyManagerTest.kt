package com.markas.app

import com.markas.app.data.ProxyManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProxyManagerTest {
    @Test fun blankIsDirect() {
        assertNull(ProxyManager.parse(""))
        assertNull(ProxyManager.parse("   "))
    }
    @Test fun hostPortDefaultsHttp() {
        assertEquals(
            "http://127.0.0.1:8080",
            ProxyManager.parse("127.0.0.1:8080")
        )
    }
    @Test fun socksSchemeKept() {
        assertEquals(
            "socks5://127.0.0.1:1080",
            ProxyManager.parse("socks5://127.0.0.1:1080")
        )
    }
    @Test fun invalidRejected() {
        assertNull(ProxyManager.parse("127.0.0.1:99999"))
        assertNull(ProxyManager.parse("bukan-proxy"))
        assertNull(ProxyManager.parse("user@127.0.0.1:8080"))
    }
    @Test fun slotWinsOverGlobal() {
        assertEquals(
            "http://10.0.0.1:1",
            ProxyManager.effectiveRule("10.0.0.1:1", "10.0.0.2:2")
        )
        assertEquals(
            "http://10.0.0.2:2",
            ProxyManager.effectiveRule("", "10.0.0.2:2")
        )
    }
}
