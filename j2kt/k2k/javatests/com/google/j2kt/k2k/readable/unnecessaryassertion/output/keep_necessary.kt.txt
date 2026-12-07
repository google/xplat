package unnecessaryassertion

fun exclamateNullable(s: String?): String = s!! + "!"

fun nullableListElement(list: List<String?>): String = list.get(0)!!

fun nullableArrayElement(array: Array<String?>): String = array[0]!!

fun <T> unconstrainedTypeParam(supplier: Supplier<T>): Any = supplier.get()!!

fun <X : Throwable?> nullableBoundThrow(supplier: Supplier<X>) {
  throw supplier.get()!!
}
