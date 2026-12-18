package unnecessaryassertion

import dep.Dep

fun useDependency(dep: Dep) {
  val value: String? = dep.getValue()
  if (value != null) {
    println(value!!)
  }
  val casted = dep
  println(casted.greet())
}
