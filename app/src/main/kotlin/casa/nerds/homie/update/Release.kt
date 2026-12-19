package casa.nerds.homie.update

import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/** A line of releases a build follows. A build only updates to releases of its own channel. */
enum class Channel(val id: String) {
  /** The `edge` release, rebuilt from each push to main. */
  EDGE("edge"),

  /** Releases tagged `vX.Y.Z`. */
  STABLE("stable");

  companion object {
    /** The channel a build belongs to, from its versionName; null for a local build, which follows none. */
    fun of(versionName: String): Channel? =
      when {
        versionName.startsWith("edge-") -> EDGE
        isVersion(versionName) -> STABLE
        else -> null
      }

    /** `1.2.3`: three numbers of one to six digits. */
    private fun isVersion(s: String): Boolean {
      val parts = s.split('.')
      return parts.size == 3 && parts.all { p -> p.length in 1..6 && p.all { it in '0'..'9' } }
    }
  }
}

/** The `version.json` asset the release workflow publishes next to each APK. */
data class ReleaseManifest(
  /** Counts builds across both channels: a higher code was built later and installs over a lower one. */
  val versionCode: Long,
  val versionName: String,
  val channel: String,
  /** The APK's asset name in the same release. */
  val apk: String,
  val sha256: String,
  val size: Long,
) {
  /** The release tag the assets are downloaded from. */
  val tag: String
    get() = if (channel == Channel.EDGE.id) "edge" else "v$versionName"

  fun isNewerThan(installedCode: Long) = versionCode > installedCode

  fun encode(): String =
    JSONObject()
      .put("versionCode", versionCode)
      .put("versionName", versionName)
      .put("channel", channel)
      .put("apk", apk)
      .put("sha256", sha256)
      .put("size", size)
      .toString()

  companion object {
    /** Reads a `version.json` of [channel]. Its fields name a file to fetch and install, so anything off is refused. */
    fun parse(text: String, channel: Channel): ReleaseManifest {
      val m =
        try {
          val o = JSONObject(text)
          ReleaseManifest(
            o.getLong("versionCode"),
            o.getString("versionName"),
            o.getString("channel"),
            o.getString("apk"),
            o.getString("sha256"),
            o.getLong("size"),
          )
        } catch (e: JSONException) {
          throw UpdateException("The release description could not be read")
        }
      val valid =
        m.channel == channel.id &&
          Channel.of(m.versionName) == channel &&
          m.versionCode > 0 &&
          m.size > 0 &&
          isApkName(m.apk) &&
          m.sha256.length == 64 &&
          m.sha256.all { it in '0'..'9' || it in 'a'..'f' }
      if (!valid) throw UpdateException("The ${channel.id} release description is not valid")
      return m
    }

    /** A plain file name ending in .apk: no path, nothing to escape a URL or a directory with. */
    private fun isApkName(s: String): Boolean =
      s.endsWith(".apk") && s.length in 5..100 && s[0].isLetterOrDigit() &&
        s.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '.' || it == '_' || it == '-' }
  }
}

/** A failed check, download or install, with a sentence fit to show. */
class UpdateException(message: String) : IOException(message)

/**
 * Whether [installer], the package that installed the app, is a sideload: adb (no installer, or
 * the shell), a system package installer opened on an APK file, or the app updating itself.
 * Anything else is taken for an app store, which then owns the updates.
 */
fun isSideload(installer: String?, self: String): Boolean =
  installer == null || installer == self || installer == "com.android.shell" || installer.endsWith(".packageinstaller")

/** Copies [input] to [sink] and returns the SHA-256 of what went through, in lowercase hex. */
fun copyHashing(input: InputStream, sink: (ByteArray, Int) -> Unit): String {
  val digest = MessageDigest.getInstance("SHA-256")
  val buffer = ByteArray(64 * 1024)
  while (true) {
    val read = input.read(buffer)
    if (read < 0) break
    digest.update(buffer, 0, read)
    sink(buffer, read)
  }
  return digest.digest().joinToString("") { "%02x".format(it) }
}
