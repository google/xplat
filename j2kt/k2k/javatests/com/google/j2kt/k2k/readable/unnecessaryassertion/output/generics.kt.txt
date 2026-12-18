package unnecessaryassertion

interface Supplier<T> {
  fun get(): T
}

fun <X : Throwable> orElseThrow(supplier: Supplier<X>) {
  throw supplier.get()!!
}

fun <X : Throwable> orElseThrowLocal(supplier: Supplier<X>) {
  val e = supplier.get()
  throw e!!
}

fun nonNullListElement(list: List<String>): String = list.get(0)!!

fun nonNullArrayElement(array: Array<String>): String = array[0]!!
