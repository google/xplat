package unnecessaryassertion

fun check(s: String?): Int {
  if (s != null) {
    return s!!.length
  }
  return 0
}
