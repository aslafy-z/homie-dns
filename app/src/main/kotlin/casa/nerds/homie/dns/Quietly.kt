package casa.nerds.homie.dns

/** Runs a cleanup step whose failure changes nothing (closing what may already be closed). */
inline fun quietly(block: () -> Unit) {
  try {
    block()
  } catch (_: Exception) {}
}
