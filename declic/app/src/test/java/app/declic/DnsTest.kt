package app.declic

import app.declic.data.DomainCatalog
import app.declic.model.WebCategory
import app.declic.service.Dns
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsTest {
    private fun query(name: String, id: Int = 0x1234): ByteArray =
        byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) +
            name.split('.').flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() }.toByteArray() +
            byteArrayOf(0, 0, 1, 0, 1)

    @Test
    fun `lit le domaine demande`() {
        assertEquals("www.youtube.com", Dns.queryName(query("www.YouTube.com")))
        assertEquals(WebCategory.VIDEO, DomainCatalog.categoryOf(Dns.queryName(query("m.youtube.com"))))
        assertNull(Dns.queryName(ByteArray(5)))
    }

    @Test
    fun `les reponses d'erreur gardent la question et son numero`() {
        val q = query("tiktok.com")
        for ((r, code) in listOf(Dns.nxdomain(q) to 3, Dns.servfail(q) to 2)) {
            assertEquals(code, r[3].toInt() and 0x0F)
            assertEquals(0x80, r[2].toInt() and 0x80)
            assertArrayEquals(q.copyOf(2), r.copyOf(2))
            assertEquals("tiktok.com", Dns.queryName(r))
        }
    }

    @Test
    fun `la reponse d'Android reprend le numero de la question`() {
        val q = query("lemonde.fr", 0x0102)
        val fixed = Dns.withIdOf(query("lemonde.fr", 0x7777), q)
        assertArrayEquals(q, fixed)
    }

    @Test
    fun `le paquet de reponse repart vers l'expediteur`() {
        val ip = ByteArray(28)
        ip[0] = 0x45; ip[9] = 17
        byteArrayOf(10, 111, 222.toByte(), 1).copyInto(ip, 12)
        byteArrayOf(10, 111, 222.toByte(), 2).copyInto(ip, 16)
        ip[20] = 0x30; ip[21] = 0x39; ip[23] = 53
        val r = Dns.udpReply(ip, 20, byteArrayOf(1, 2, 3))
        assertArrayEquals(ip.copyOfRange(16, 20), r.copyOfRange(12, 16))
        assertArrayEquals(ip.copyOfRange(12, 16), r.copyOfRange(16, 20))
        assertEquals(53, r[21].toInt())
        assertArrayEquals(ip.copyOfRange(20, 22), r.copyOfRange(22, 24))
        assertEquals(31, r.size)
        // Somme de contrôle IP : le total doit faire 0xFFFF.
        var sum = (0 until 20 step 2).sumOf { ((r[it].toInt() and 0xFF) shl 8) or (r[it + 1].toInt() and 0xFF) }
        while (sum > 0xFFFF) sum = (sum and 0xFFFF) + (sum shr 16)
        assertEquals(0xFFFF, sum)
    }
}
