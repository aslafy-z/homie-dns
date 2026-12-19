package casa.nerds.homie.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads the GitHub releases of the app, with plain downloads only (no API call, so no rate
 * limit): edge from its fixed `edge` tag, stable from GitHub's newest non-prerelease release.
 */
class UpdateClient(
  private val releases: String,
  private val wait: (Long) -> Unit = { Thread.sleep(it) },
) {
  /** The newest release of [channel], or null when the channel has none yet. */
  fun latest(channel: Channel): ReleaseManifest? {
    val url =
      when (channel) {
        Channel.EDGE -> "$releases/download/edge/version.json"
        Channel.STABLE -> "$releases/latest/download/version.json"
      }
    var text = fetch(url)
    // Each push to main deletes the edge release and creates it again: a check in between
    // tries again within seconds.
    if (channel == Channel.EDGE) {
      for (pause in EDGE_RETRIES) {
        if (text != null) break
        wait(pause)
        text = fetch(url)
      }
    }
    return text?.let { ReleaseManifest.parse(it, channel) }
  }

  /** Downloads the APK of [release] to [into] and checks its size and SHA-256; a file that does not match is deleted. */
  fun download(release: ReleaseManifest, into: File, onProgress: (Float) -> Unit) {
    val part = File(into.parentFile, into.name + ".part")
    try {
      val conn = open("$releases/download/${release.tag}/${release.apk}")
      try {
        if (conn.responseCode == 404) throw UpdateException("${release.apk} is no longer published")
        if (conn.responseCode != 200) throw UpdateException("Download of ${release.apk} failed: HTTP ${conn.responseCode}")
        var written = 0L
        val hash =
          part.outputStream().use { out ->
            conn.inputStream.use { input ->
              copyHashing(input) { buffer, count ->
                written += count
                if (written > release.size) throw UpdateException("${release.apk} is larger than announced")
                out.write(buffer, 0, count)
                onProgress(written.toFloat() / release.size)
              }
            }
          }
        if (written != release.size || hash != release.sha256) throw UpdateException("${release.apk} does not match its checksum")
      } finally {
        conn.disconnect()
      }
      if (!part.renameTo(into)) throw UpdateException("${release.apk} could not be stored")
    } catch (e: UpdateException) {
      throw e
    } catch (e: IOException) {
      throw UpdateException("Download failed: ${e.message ?: e::class.java.simpleName}")
    } finally {
      part.delete()
    }
  }

  /** The body at [url], or null when it does not exist. */
  private fun fetch(url: String): String? =
    try {
      val conn = open(url)
      try {
        when (conn.responseCode) {
          200 -> conn.inputStream.use { it.readBytes().decodeToString() }
          404 -> null
          else -> throw UpdateException("GitHub answered HTTP ${conn.responseCode}")
        }
      } finally {
        conn.disconnect()
      }
    } catch (e: UpdateException) {
      throw e
    } catch (e: IOException) {
      throw UpdateException("GitHub could not be reached: ${e.message ?: e::class.java.simpleName}")
    }

  private fun open(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
      connectTimeout = 15_000
      readTimeout = 30_000
      // Release assets redirect to GitHub's storage host, also over HTTPS.
      instanceFollowRedirects = true
    }

  companion object {
    /** The pauses between tries while edge has no version.json: long enough for the release workflow to publish it again. */
    val EDGE_RETRIES = listOf(5_000L, 15_000L, 30_000L)
  }
}
