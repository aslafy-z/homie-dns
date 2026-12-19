package casa.nerds.homie.dns

/** Why Android refuses the forwarder's own sockets, when it does. */
enum class Block {
  NONE,

  /** The DNS server is on the local network and the app may not reach it (Android 17 and later). */
  LOCAL_NETWORK,

  /** Battery or data restrictions cut the network of the app while it is in the background. */
  BACKGROUND,
}

/**
 * Tells a socket the system refused from a server that does not answer. A refused send or connect
 * fails at once with EPERM ("Operation not permitted"), whatever the transport; the servers are
 * fine and asking again changes nothing until the user lifts the restriction.
 */
object Refusal {
  /** Whether [e], or what caused it, is the system's EPERM. */
  fun isRefused(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(DEPTH).any { it.message?.contains("EPERM") == true }

  /**
   * The restriction behind refused queries. [local] is the plan forwarding to an address of the
   * local network, [localAllowed] the app being allowed to reach that network: only when the
   * first holds without the second is the local network the cause.
   */
  fun cause(refused: Boolean, local: Boolean, localAllowed: Boolean): Block =
    when {
      !refused -> Block.NONE
      local && !localAllowed -> Block.LOCAL_NETWORK
      else -> Block.BACKGROUND
    }

  /** How many of the last [WINDOW] queries must have been refused before the screen says so. */
  const val THRESHOLD = 3
  const val WINDOW = 10
  private const val DEPTH = 8
}
