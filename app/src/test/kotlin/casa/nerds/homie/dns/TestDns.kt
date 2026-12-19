package casa.nerds.homie.dns

import java.io.ByteArrayOutputStream

/** Builds DNS messages for tests. */
object TestDns {
  fun query(name: String, type: Int = 1, id: Int = 0x1234): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf((id ushr 8).toByte(), id.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
    for (label in name.split('.')) {
      out.write(label.length)
      out.write(label.toByteArray())
    }
    out.write(0)
    out.write(byteArrayOf((type ushr 8).toByte(), type.toByte(), 0, 1))
    return out.toByteArray()
  }

  /** An answer to [query] with [answers] A records of 192.0.2.n and the given rcode. */
  fun answer(query: ByteArray, answers: Int = 1, rcode: Int = 0, truncated: Boolean = false): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(query, 0, 2)
    out.write(0x81 or if (truncated) 0x02 else 0)
    out.write(0x80 or rcode)
    out.write(byteArrayOf(0, 1, 0, answers.toByte(), 0, 0, 0, 0))
    out.write(query, 12, query.size - 12)
    repeat(answers) { n ->
      out.write(byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 192.toByte(), 0, 2, (n + 1).toByte()))
    }
    return out.toByteArray()
  }
}
