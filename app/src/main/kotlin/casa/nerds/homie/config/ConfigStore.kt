package casa.nerds.homie.config

import android.content.Context
import android.util.AtomicFile
import java.io.File

/**
 * The choice on disk, shared by the screen and the VPN process. Read fresh on every call, since
 * the other process may have written it; files are a few hundred bytes.
 */
object ConfigStore {
  private fun file(context: Context) = AtomicFile(File(context.filesDir, "config.txt"))

  fun read(context: Context): Config =
    runCatching { Config.decode(file(context).readFully().decodeToString()) }.getOrDefault(Config())

  @Synchronized
  fun write(context: Context, config: Config) {
    val f = file(context)
    val out = f.startWrite()
    try {
      out.write(config.encode().encodeToByteArray())
      f.finishWrite(out)
    } catch (e: Exception) {
      f.failWrite(out)
      throw e
    }
  }
}
