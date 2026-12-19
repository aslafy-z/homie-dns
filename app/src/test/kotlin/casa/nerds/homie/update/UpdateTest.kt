package casa.nerds.homie.update

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReleaseTest {
  private fun manifest(channel: String = "edge", name: String = "edge-120-abc1234", apk: String = "homie-dns-edge.apk", sha: String = "a".repeat(64)) =
    """{"versionCode":120,"versionName":"$name","channel":"$channel","apk":"$apk","sha256":"$sha","size":10}"""

  @Test
  fun `a build's channel comes from its version name`() {
    assertEquals(Channel.EDGE, Channel.of("edge-120-abc1234"))
    assertEquals(Channel.STABLE, Channel.of("1.2.3"))
    assertNull(Channel.of("dev"))
    assertNull(Channel.of("1.2"))
  }

  @Test
  fun `reads a valid manifest and its tag`() {
    val m = ReleaseManifest.parse(manifest(), Channel.EDGE)
    assertEquals(120, m.versionCode)
    assertEquals("edge", m.tag)
    assertEquals("v1.0.0", ReleaseManifest.parse(manifest("stable", "1.0.0"), Channel.STABLE).tag)
    assertEquals(m, ReleaseManifest.parse(m.encode(), Channel.EDGE))
  }

  @Test
  fun `refuses anything off`() {
    for (bad in listOf(manifest(channel = "stable"), manifest(apk = "../evil.apk"), manifest(apk = "x.zip"), manifest(sha = "XYZ"), "{", "[]")) {
      try {
        ReleaseManifest.parse(bad, Channel.EDGE)
        fail("accepted $bad")
      } catch (_: UpdateException) {}
    }
  }

  @Test
  fun `only sideloads update themselves`() {
    assertTrue(isSideload(null, "casa.nerds.homie"))
    assertTrue(isSideload("casa.nerds.homie", "casa.nerds.homie"))
    assertTrue(isSideload("com.android.shell", "casa.nerds.homie"))
    assertTrue(isSideload("com.google.android.packageinstaller", "casa.nerds.homie"))
    assertFalse(isSideload("com.android.vending", "casa.nerds.homie"))
  }
}

class UpdateClientTest {
  private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { it.start() }
  private val files = mutableMapOf<String, ByteArray>()
  private val base = "http://127.0.0.1:${server.address.port}"
  private var hits = 0

  init {
    server.createContext("/") { ex ->
      hits++
      val body = files[ex.requestURI.path]
      if (body == null) ex.sendResponseHeaders(404, -1) else {
        ex.sendResponseHeaders(200, body.size.toLong())
        ex.responseBody.use { it.write(body) }
      }
      ex.close()
    }
  }

  @After
  fun stop() = server.stop(0)

  private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

  @Test
  fun `edge waits for the manifest while the release is being published`() {
    val waits = mutableListOf<Long>()
    val client = UpdateClient(base, wait = { waits += it; if (waits.size == 2) files["/download/edge/version.json"] = """{"versionCode":7,"versionName":"edge-7-abc","channel":"edge","apk":"a.apk","sha256":"${"b".repeat(64)}","size":1}""".toByteArray() })
    assertEquals(7, client.latest(Channel.EDGE)!!.versionCode)
    assertEquals(2, waits.size)
  }

  @Test
  fun `stable reads the latest release, and no release is no update`() {
    assertNull(UpdateClient(base, wait = {}).latest(Channel.STABLE))
    assertEquals(1, hits)
  }

  @Test
  fun `downloads and checks the apk, and deletes one that does not match`() {
    val apk = ByteArray(200_000) { (it % 251).toByte() }
    files["/download/edge/a.apk"] = apk
    val dir = createTempDir()
    val ok = ReleaseManifest(7, "edge-7-abc", "edge", "a.apk", sha(apk), apk.size.toLong())
    val into = File(dir, "a.apk")
    UpdateClient(base).download(ok, into) {}
    assertEquals(apk.size.toLong(), into.length())

    val wrong = ok.copy(sha256 = "c".repeat(64))
    val other = File(dir, "b.apk")
    try {
      UpdateClient(base).download(wrong, other) {}
      fail("accepted a wrong checksum")
    } catch (_: UpdateException) {}
    assertFalse(other.exists())
    assertTrue(dir.listFiles()!!.none { it.name.endsWith(".part") })
    dir.deleteRecursively()
  }

  private fun createTempDir(): File = kotlin.io.path.createTempDirectory("homie-update").toFile()
}
