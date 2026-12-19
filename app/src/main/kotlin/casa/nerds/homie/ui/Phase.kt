package casa.nerds.homie.ui

import casa.nerds.homie.config.Halt
import casa.nerds.homie.dns.Block
import casa.nerds.homie.vpn.State

/**
 * What the home screen says about HomieDNS. It keeps apart what the user asked for, whether the
 * tunnel is up, and whether there is somewhere to forward to; whether queries succeed is a fourth
 * thing, told by the counters of the recent queries, and one that fails changes none of this.
 */
enum class Phase {
  /** Turned off by the user, or never turned on. */
  OFF,

  /** Off: the user refused the system's VPN consent. */
  DECLINED,

  /** Off: it was on and found no VPN consent when it started. */
  NO_CONSENT,

  /** Off: Android or another VPN took the tunnel away. */
  REVOKED,

  /** Off for now: turned on, waiting for another app's VPN to go. */
  PAUSED,
  STARTING,
  ON,

  /** The tunnel is up and the device has no network. */
  OFFLINE,

  /** The tunnel is up and the choice gives no DNS server on this network. */
  TROUBLE,

  /** The tunnel is up and Android refuses the sockets the lookups are forwarded from. */
  BLOCKED;

  /** Something the user should read: shown in amber. */
  val warns: Boolean
    get() = this != OFF && this != STARTING && this != ON

  companion object {
    fun of(state: State, halt: Halt, declined: Boolean, block: Block = Block.NONE): Phase =
      when (state) {
        State.STARTING -> STARTING
        State.ON -> if (block == Block.NONE) ON else BLOCKED
        State.OFFLINE -> OFFLINE
        State.ERROR -> TROUBLE
        State.PAUSED -> PAUSED
        State.OFF ->
          when {
            declined -> DECLINED
            halt == Halt.REVOKED -> REVOKED
            halt == Halt.NO_CONSENT -> NO_CONSENT
            else -> OFF
          }
      }
  }
}
