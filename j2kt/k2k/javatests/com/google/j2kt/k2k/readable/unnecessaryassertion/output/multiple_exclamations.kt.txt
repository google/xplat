package unnecessaryassertion

fun process(a: String, b: String?, c: Int): String {
  val x = a!!
  val y = b!!
  val z = c!!
  return x + y + z
}
