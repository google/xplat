package redundantprimitiveconversion

interface PrimitiveSupplier<T> {
  fun get(): T
}

// K2K cleaner does not remove primitive conversion calls on implicit receivers because J2KT does
// not generate them.
fun Int.implicitReceiver(): Int = toInt()

fun keepNecessaryConversions(
  b: Byte,
  i: Int,
  l: Long,
  d: Double,
  n: Number,
  nullable: Int?,
  supplier: PrimitiveSupplier<Int>,
  javaSupplier: JavaSupplier<Int>,
) {
  val widening: Long = i.toLong()
  val narrowing: Byte = i.toByte()
  val fromByte: Int = b.toInt()
  val fromLong: Int = l.toInt()
  val fromDouble: Float = d.toFloat()
  val fromNumber: Int = n.toInt()
  val safe: Int? = nullable?.toInt()
  val literal = 1.toInt()
  val literalExpr = (1 + 2).toInt()
  val namedRunLiteral = run(block = { 1 }).toInt()
  val erased: Any = supplier.get().toInt()
  val javaErased: Any = run<Int> { javaSupplier.get() }.toInt()
}
