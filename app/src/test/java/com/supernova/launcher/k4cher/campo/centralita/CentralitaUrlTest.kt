package com.supernova.launcher.k4cher.campo.centralita

import com.supernova.launcher.k4cher.campo.centralita.CentralitaUrl.Parsed
import com.supernova.launcher.k4cher.campo.centralita.CentralitaUrl.Reason
import org.junit.Assert.assertEquals
import org.junit.Test

// Made-up hosts only: no real address belongs in the repo.
class CentralitaUrlTest {

    private fun ok(base: String) = Parsed.Ok(base)
    private fun refused(reason: Reason) = Parsed.Refused(reason)

    @Test
    fun `a bare host is taken as https`() {
        assertEquals(ok("https://box.example-net.ts.net"), CentralitaUrl.parse("  box.example-net.ts.net "))
    }

    @Test
    fun `https goes to any host, port kept, trailing slash and case dropped`() {
        assertEquals(ok("https://central.example.org:8443"), CentralitaUrl.parse("HTTPS://Central.Example.org:8443/"))
        assertEquals(ok("https://100.64.1.2"), CentralitaUrl.parse("https://100.64.1.2"))
    }

    @Test
    fun `plain http only to a Tailscale name`() {
        val tailnet = "http://box.example-net.ts.net:8765"
        assertEquals(ok(tailnet), CentralitaUrl.parse(tailnet))
        assertEquals(refused(Reason.CLEARTEXT), CentralitaUrl.parse("http://central.example.org"))
        assertEquals(refused(Reason.CLEARTEXT), CentralitaUrl.parse("http://ts.net.example.org"))
    }

    @Test
    fun `a Tailscale IP over http is refused, since the security config can't name a range`() {
        assertEquals(refused(Reason.CLEARTEXT), CentralitaUrl.parse("http://100.101.102.103:8765"))
    }

    @Test
    fun `the emulator's host only where allowed`() {
        assertEquals(refused(Reason.CLEARTEXT), CentralitaUrl.parse("http://10.0.2.2:8765"))
        assertEquals(ok("http://10.0.2.2:8765"), CentralitaUrl.parse("http://10.0.2.2:8765", emulatorHost = true))
    }

    @Test
    fun `paths, queries, credentials and other schemes are refused`() {
        assertEquals(refused(Reason.EMPTY), CentralitaUrl.parse("   "))
        assertEquals(refused(Reason.PATH), CentralitaUrl.parse("https://box.example-net.ts.net/api"))
        assertEquals(refused(Reason.MALFORMED), CentralitaUrl.parse("https://box.example-net.ts.net/?a=1"))
        assertEquals(refused(Reason.MALFORMED), CentralitaUrl.parse("https://me:pw@box.example-net.ts.net"))
        assertEquals(refused(Reason.MALFORMED), CentralitaUrl.parse("ftp://box.example-net.ts.net"))
        assertEquals(refused(Reason.MALFORMED), CentralitaUrl.parse("https://bad host"))
    }
}
