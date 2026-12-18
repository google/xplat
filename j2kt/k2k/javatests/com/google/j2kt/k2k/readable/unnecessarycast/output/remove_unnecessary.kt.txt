package unnecessarycast

import dep.Dep

typealias StrAlias = String

interface CastSupplier<T> {
  fun get(): T
}

open class CastBase

class CastSub : CastBase()

interface CastA

interface CastB

fun exactCasts(s: String, nullable: String?, otherNullable: String?, list: List<String>, dep: Dep) {
  val a: String = s as String
  val b = s as String
  val c: String? = nullable as String?
  val d: String = (nullable as String?)!!
  val e: String = (otherNullable!!) as String
  val f: Int = (1 + 2) as Int
  val g: String = s as StrAlias
  val h: List<String> = list as List<String>
  val i: String = dep.greet() as String
  val j: List<String> = emptyList<String>() as List<String>
}

fun genericReceiverCasts(supplier: CastSupplier<String>, list: List<String>): String {
  val a = supplier.get() as String
  val b = list.get(0) as String
  return a + b
}

fun smartCastExact(x: Any): Int {
  if (x is String) {
    val s = x as String
    return s.length
  }
  return 0
}

var memberVarUpcast: CastBase = CastSub() as CastBase

fun typedContextUpcasts(sub: CastSub, s: String): CastBase {
  val a: Any = s as Any
  val b: String? = s as String?
  val c: CastBase = sub as CastBase
  val d: CastBase = ((sub as CastBase))
  val n: String? = null as String?
  return sub as CastBase
}

fun typedNullCast(): String? = null as String?

fun typedIntersectionCast(x: Any) {
  if (x is CastA && x is CastB) {
    val a: CastA = x as CastA
  }
}

fun typedExpressionBodyUpcast(sub: CastSub): CastBase = sub as CastBase

val typedGetterUpcast: CastBase
  get() = CastSub() as CastBase

fun combinedWithAssertion(s: String, nullable: String?): String {
  val a = (s as String)!!
  val b = s!! as String
  val c = (nullable as String?)!!
  return a + b + c
}
