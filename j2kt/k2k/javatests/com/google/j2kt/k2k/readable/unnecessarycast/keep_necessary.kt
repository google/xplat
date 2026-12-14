package unnecessarycast

fun downcast(x: Any): String = x as String

fun unnull(x: String?): String = x as String

fun safeCast(x: String): String? = x as? String

fun untypedNullCast() = null as String?

fun <T> genericNullCast(): T = null as T

fun nullCastAssertion(): Int = (null as Int?)!!.toInt()

fun overloadedNullable(x: String?) {}

fun overloadedNullable(x: Int?) {}

fun callOverloadedNullable() {
  overloadedNullable(null as String?)
}

interface A

interface B

fun intersectionCast(x: Any) {
  if (x is A && x is B) {
    val a = x as A
  }
}

interface Box<T>

fun <T : Any> acceptBoxOfAny(box: Box<Any>) {}

fun <T : Any> acceptBoxOfT(box: Box<T>) {}

fun <T : Any> cancelIntersectionSmartCast(box: Box<T>) {
  acceptBoxOfAny<T>(box as Box<Any>)
  acceptBoxOfT<T>(box as Box<T>)
}

fun overloaded(x: Any) {}

fun overloaded(x: String) {}

fun callOverloaded() {
  overloaded("foo" as Any)
}

open class Base {
  open fun foo(x: Any): String = "Base"
}

class Sub : Base() {
  fun foo(x: String): String = "Sub"
}

class OtherSub : Base()

fun receiverCast(s: Sub) {
  val r1 = (s as Base).foo("")
  val r2 = (s as Base?)!!.foo("")
}

fun untypedVarUpcast(sub: Sub, other: OtherSub): Base {
  var b = sub as Base
  b = other
  return b
}

fun untypedFunctionUpcast(sub: Sub) = sub as Base

fun <T> genericReturn(): T = error("unused")

fun inferredTypeArgCasts(): Any {
  val a: Any = genericReturn() as String
  val b = genericReturn() as String
  return a.toString() + b
}

fun smartCastWideningInAssertion(nullable: String?): String {
  val nonNull = nullable!!
  return (nullable as String?)!!
}

fun localVarUpcastAssignment(sub: Sub): String {
  var b: Base = Base()
  b = sub as Base
  return b.foo("")
}

fun localVarSmartCastInitializer(o: Any): String {
  if (o is Sub) {
    var b: Base = o as Base
    return b.foo("")
  }
  return ""
}

class OverloadedIndexed {
  operator fun set(k: Int, v: Any) {}

  operator fun set(k: Int, v: String) {}
}

fun indexedAssignmentUpcast(map: OverloadedIndexed) {
  map[0] = "foo" as Any
}
