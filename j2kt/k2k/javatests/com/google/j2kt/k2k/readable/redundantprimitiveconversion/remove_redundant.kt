package redundantprimitiveconversion

typealias IntAlias = Int

fun unboxPrimitives(b: Byte?, s: Short?, i: Int?, l: Long?, f: Float?, d: Double?, c: Char?) {
  val vb: Byte = b!!.toByte()
  val vs: Short = s!!.toShort()
  val vi: Int = i!!.toInt()
  val vl: Long = l!!.toLong()
  val vf: Float = f!!.toFloat()
  val vd: Double = d!!.toDouble()
  val vc: Char = c!!.toChar()
}

fun chainedAndSmartCast(i: Int, boxed: Int?, otherBoxed: Int?, alias: IntAlias, c: Char?): Double {
  val a = i.toInt().toInt()
  val b = alias.toInt()
  val d = boxed!!.toInt().toDouble()
  val code = c!!.toChar().code
  val namedRun = run(block = { i }).toInt()
  var sum = a + b + code + namedRun
  if (otherBoxed != null) {
    sum += otherBoxed.toInt()
  }
  return d + sum
}
