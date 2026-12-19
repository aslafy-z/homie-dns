package casa.nerds.homie.dns

import java.io.IOException

/** Answers one DNS query through the current upstream and records it in [log]. */
class Forwarder(private val log: QueryLog, private val upstream: () -> Upstream?, private val clock: () -> Long = System::currentTimeMillis) {
  fun answer(query: ByteArray): ByteArray {
    val q = DnsMessage.question(query)
    val start = System.nanoTime()
    val result =
      try {
        val up = upstream() ?: throw IOException("no DNS server")
        val answer = up.exchange(query)
        if (!DnsMessage.isResponse(answer) || DnsMessage.id(answer) != DnsMessage.id(query)) throw IOException("bad answer")
        Result.success(answer)
      } catch (e: IOException) {
        Result.failure(e)
      }
    val ms = ((System.nanoTime() - start) / 1_000_000L).toInt()
    if (q != null) {
      val answer = result.getOrNull()
      val outcome =
        when {
          answer == null -> "failed: " + (result.exceptionOrNull()?.message ?: "error")
          DnsMessage.rcode(answer) == DnsMessage.NOERROR -> plural(DnsMessage.answerCount(answer), "answer")
          else -> DnsMessage.rcodeName(DnsMessage.rcode(answer))
        }
      // NXDOMAIN is an answer; SERVFAIL, REFUSED and the rest mean the server did not help.
      val ok = answer != null && DnsMessage.rcode(answer).let { it == DnsMessage.NOERROR || it == DnsMessage.NXDOMAIN }
      val refused = result.exceptionOrNull()?.let(Refusal::isRefused) == true
      log.add(QueryEntry(clock(), q.name, DnsMessage.typeName(q.type), outcome, ok, ms, answer?.let { DnsMessage.answers(it) }.orEmpty()), refused)
    }
    return result.getOrElse { DnsMessage.servfail(query) }
  }

  private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
