/*
 * Copyright 2026 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package com.google.j2kt.k2k.passes

import com.google.common.truth.Truth.assertThat
import com.google.j2kt.k2k.frontend.Frontend
import com.google.j2kt.k2k.model.Library
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RedundantPrimitiveConversionRemoverTest {
  @get:Rule val tempFolder = TemporaryFolder()

  private val javaFlexDepJar: File
    get() = File(checkNotNull(System.getProperty("java_flex_dep_jar")))

  private val kotlinStdlibJar: File
    get() = File(Unit::class.java.protectionDomain.codeSource.location.toURI())

  @Test
  fun transform_removesIdentityUnboxingCallsForAllPrimitiveTypes() {
    val source =
      """
      fun unboxByte(b: Byte?): Byte = b!!.toByte()
      fun unboxShort(s: Short?): Short = s!!.toShort()
      fun unboxInt(i: Int?): Int = i!!.toInt()
      fun unboxLong(l: Long?): Long = l!!.toLong()
      fun unboxFloat(f: Float?): Float = f!!.toFloat()
      fun unboxDouble(d: Double?): Double = d!!.toDouble()
      fun unboxChar(c: Char?): Char = c!!.toChar()
      """
        .trimIndent()

    val expected =
      """
      fun unboxByte(b: Byte?): Byte = b!!
      fun unboxShort(s: Short?): Short = s!!
      fun unboxInt(i: Int?): Int = i!!
      fun unboxLong(l: Long?): Long = l!!
      fun unboxFloat(f: Float?): Float = f!!
      fun unboxDouble(d: Double?): Double = d!!
      fun unboxChar(c: Char?): Char = c!!
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_removesIdentityConversionsOnPrimitivesSmartCastsAndChains() {
    val source =
      """
      typealias IntAlias = Int

      class InsideClass {
        fun memberRun(i: Int): Int = run { i }.toInt()
      }

      fun test(i: Int, boxed: Int?, alias: IntAlias): Double {
        val a = i.toInt()
        val b = i.toInt().toInt()
        val c = alias.toInt()
        val d = boxed!!.toInt().toDouble()
        val e = (i + a).toInt()
        val f = run { i }.toInt()
        val namedRun = run(block = { i }).toInt()
        var g = 0
        if (boxed != null) {
          g = boxed.toInt() + 1
        }
        return d + e + f + namedRun + g + b + c
      }
      """
        .trimIndent()

    val expected =
      """
      typealias IntAlias = Int

      class InsideClass {
        fun memberRun(i: Int): Int = run { i }
      }

      fun test(i: Int, boxed: Int?, alias: IntAlias): Double {
        val a = i
        val b = i
        val c = alias
        val d = boxed!!.toDouble()
        val e = (i + a)
        val f = run { i }
        val namedRun = run(block = { i })
        var g = 0
        if (boxed != null) {
          g = boxed + 1
        }
        return d + e + f + namedRun + g + b + c
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_keepsWideningNarrowingAndNonPrimitiveConversions() {
    val source =
      """
      fun test(b: Byte, i: Int, l: Long, d: Double, c: Char, n: Number, s: String) {
        val v1: Int = b.toInt()
        val v2: Long = i.toLong()
        val v3: Byte = i.toByte()
        val v4: Int = l.toInt()
        val v5: Float = d.toFloat()
        val v6: Int = c.code.toInt()
        val v7: Int = n.toInt()
        val v8: Int = s.toInt()
      }
      """
        .trimIndent()

    val expected =
      """
      fun test(b: Byte, i: Int, l: Long, d: Double, c: Char, n: Number, s: String) {
        val v1: Int = b.toInt()
        val v2: Long = i.toLong()
        val v3: Byte = i.toByte()
        val v4: Int = l.toInt()
        val v5: Float = d.toFloat()
        val v6: Int = c.code
        val v7: Int = n.toInt()
        val v8: Int = s.toInt()
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_keepsSafeCallsLiteralsAndImplicitThis() {
    val source =
      """
      class InsideClass {
        fun memberRunLit() = run { 1 }.toInt()
      }

      fun Int.ext(): Int = toInt()

      fun test(i: Int?, cond: Boolean) {
        val safe: Int? = i?.toInt()
        val litInt = 1.toInt()
        val litExpr = (1 + 2).toInt()
        val litLong = 1L.toLong()
        val litDouble = 1.0.toDouble()
        val litFloat = 1.0f.toFloat()
        val litChar = 'a'.toChar()
        val branchLit = (if (cond) 1 else 2).toInt()
        val runLit = run { 1 }.toInt()
        val namedRunLit = run(block = { 1 }).toInt()
        val extRunLit = 1.run { this }.toInt()
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(source)
  }

  @Test
  fun transform_keepsFlexiblePlatformTypeConversion() {
    val source =
      """
      import com.google.j2kt.k2k.passes.JavaFlexDep

      fun test(dep: JavaFlexDep, supplier: JavaFlexDep.GenericSupplier<Int>): Any {
        val a: Any = dep.boxedInt().toInt()
        val b: Any = run<Int> { supplier.get() }.toInt()
        return a.hashCode() + b.hashCode()
      }
      """
        .trimIndent()

    assertThat(clean(source, classpath = listOf(javaFlexDepJar))).isEqualTo(source)
  }

  @Test
  fun transform_keepsErasedGenericConversionWithoutExplicitNullCheck() {
    val source =
      """
      interface Supplier<T> {
        fun get(): T
      }

      class Holder<T>(val value: T)

      fun test(supplier: Supplier<Int>, list: List<Int>, holder: Holder<Int>, cond: Boolean) {
        val a: Any = supplier.get().toInt()
        val b: Any = list[0].toInt()
        val c: Any = holder.value.toInt()
        val d: Any = (if (cond) supplier.get() else 0).toInt()
        val e: Any = run { supplier.get() }.toInt()
        val f: Any = supplier.get().run { this }.toInt()
        val checked: Any = supplier.get()!!.toInt()
      }
      """
        .trimIndent()

    val expected =
      """
      interface Supplier<T> {
        fun get(): T
      }

      class Holder<T>(val value: T)

      fun test(supplier: Supplier<Int>, list: List<Int>, holder: Holder<Int>, cond: Boolean) {
        val a: Any = supplier.get().toInt()
        val b: Any = list[0].toInt()
        val c: Any = holder.value.toInt()
        val d: Any = (if (cond) supplier.get() else 0).toInt()
        val e: Any = run { supplier.get() }.toInt()
        val f: Any = supplier.get().run { this }.toInt()
        val checked: Any = supplier.get()!!
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_keepsTypeParameterBoundedByNumber() {
    val source =
      """
      fun <T : Number> test(t: T?): Byte = t!!.toByte()
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(source)
  }

  @Test
  fun transform_keepsSideEffectFreeStatementToAvoidUnusedExpressionWarning() {
    val source =
      """
      fun produce(): Int = 1

      var prop: Int
        get() = 0
        set(value) {
          value.toInt()
        }

      fun test(i: Int, j: Int, nullable: Int?, cond: Boolean, list: List<Int>) {
        i.toInt()
        i.toInt().toInt()
        val local = i
        local.toInt()
        if (nullable != null) {
          nullable.toInt()
        }
        (if (cond) i else j).toInt()
        (if (cond) produce() else i).toInt()
        (if (cond) produce() else produce()).toInt()
        (try { i } catch (e: Exception) { j }).toInt()
        try {
          produce()
        } finally {
          i.toInt()
        }
        list.forEach { it.toInt() }
        val anon = fun(x: Int) { x.toInt() }
        val usedLambda: (Int) -> Int = { it.toInt() }
        nullable!!.toInt()
        produce().toInt()
      }
      """
        .trimIndent()

    val expected =
      """
      fun produce(): Int = 1

      var prop: Int
        get() = 0
        set(value) {
          value.toInt()
        }

      fun test(i: Int, j: Int, nullable: Int?, cond: Boolean, list: List<Int>) {
        i.toInt()
        i.toInt()
        val local = i
        local.toInt()
        if (nullable != null) {
          nullable.toInt()
        }
        (if (cond) i else j).toInt()
        (if (cond) produce() else i).toInt()
        (if (cond) produce() else produce())
        (try { i } catch (e: Exception) { j }).toInt()
        try {
          produce()
        } finally {
          i.toInt()
        }
        list.forEach { it.toInt() }
        val anon = fun(x: Int) { x.toInt() }
        val usedLambda: (Int) -> Int = { it }
        nullable!!
        produce()
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_keepsCustomToIntMemberOrExtension() {
    val source =
      """
      class Custom {
        fun toInt(): Int = 1
      }

      fun test(c: Custom): Int = c.toInt()
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(source)
  }

  @Test
  fun transform_keepsErasedGenericConversionWhenPrecedingPassRemovesAssertion() {
    val source =
      """
      interface Supplier<T> {
        fun get(): T
      }

      fun test(supplier: Supplier<Int>): Any = supplier.get()!!.toInt()
      """
        .trimIndent()

    val expected =
      """
      interface Supplier<T> {
        fun get(): T
      }

      fun test(supplier: Supplier<Int>): Any = supplier.get().toInt()
      """
        .trimIndent()

    assertThat(
        clean(
          source,
          transformers = listOf(UnnecessaryAssertionRemover, RedundantPrimitiveConversionRemover),
        )
      )
      .isEqualTo(expected)
  }

  @Test
  fun transform_keepsStatementConversionWhenPrecedingPassRemovesAssertion() {
    val source =
      """
      fun test(i: Int) {
        i!!.toInt()
      }
      """
        .trimIndent()

    val expected =
      """
      fun test(i: Int) {
        i.toInt()
      }
      """
        .trimIndent()

    assertThat(
        clean(
          source,
          transformers = listOf(UnnecessaryAssertionRemover, RedundantPrimitiveConversionRemover),
        )
      )
      .isEqualTo(expected)
  }

  @Test
  fun transform_unwrapsDeadCastRemovedByPrecedingPass() {
    val source =
      """
      interface Supplier<T> {
        fun get(): T
      }

      fun test(supplier: Supplier<Int>, i: Int) {
        val erased: Any = (supplier.get() as Int).toInt()
        val lit = (1L as Long).toLong()
        (i as Int).toInt()
      }
      """
        .trimIndent()

    val expected =
      """
      interface Supplier<T> {
        fun get(): T
      }

      fun test(supplier: Supplier<Int>, i: Int) {
        val erased: Any = (supplier.get()).toInt()
        val lit = (1L).toLong()
        (i).toInt()
      }
      """
        .trimIndent()

    assertThat(
        clean(
          source,
          transformers = listOf(UnnecessaryCastRemover, RedundantPrimitiveConversionRemover),
        )
      )
      .isEqualTo(expected)
  }

  @Test
  fun transform_keepsConversionPassedToDoNotAutoboxParameter() {
    val doNotAutoboxSource =
      """
      package javaemul.internal.annotations

      @Target(AnnotationTarget.VALUE_PARAMETER)
      @Retention(AnnotationRetention.BINARY)
      annotation class DoNotAutobox
      """
        .trimIndent()

    val source =
      """
      import javaemul.internal.annotations.DoNotAutobox

      fun accept(@DoNotAutobox o: Any?) {}
      fun acceptVararg(@DoNotAutobox vararg os: Any?) {}
      fun acceptRegular(o: Any?) {}
      fun identity(i: Int): Int = i

      fun test(i: Int?, b: Byte?, cond: Boolean) {
        accept(i!!.toInt())
        accept(i!!.toInt().toInt())
        accept(o = b!!.toByte())
        accept(if (cond) i!!.toInt() else b!!.toByte())
        accept(try { i!!.toInt() } catch (e: Exception) { b!!.toByte() })
        accept(i ?: b!!.toByte())
        accept(run { i!!.toInt() })
        accept(run(block = { i!!.toInt() }))
        accept(run { val inner = i!!.toInt(); b!! })
        accept((i!!.toInt())!!)
        acceptVararg(i!!.toInt(), b!!.toByte())
        acceptVararg(*arrayOf<Any?>(i!!.toInt()))
        accept(i!!.toInt() + 1)
        accept(identity(i!!.toInt()))
        acceptRegular(i!!.toInt())
      }
      """
        .trimIndent()

    val expected =
      """
      import javaemul.internal.annotations.DoNotAutobox

      fun accept(@DoNotAutobox o: Any?) {}
      fun acceptVararg(@DoNotAutobox vararg os: Any?) {}
      fun acceptRegular(o: Any?) {}
      fun identity(i: Int): Int = i

      fun test(i: Int?, b: Byte?, cond: Boolean) {
        accept(i!!.toInt())
        accept(i!!.toInt())
        accept(o = b!!.toByte())
        accept(if (cond) i!!.toInt() else b!!.toByte())
        accept(try { i!!.toInt() } catch (e: Exception) { b!!.toByte() })
        accept(i ?: b!!.toByte())
        accept(run { i!!.toInt() })
        accept(run(block = { i!!.toInt() }))
        accept(run { val inner = i!!; b!! })
        accept((i!!.toInt())!!)
        acceptVararg(i!!.toInt(), b!!.toByte())
        acceptVararg(*arrayOf<Any?>(i!!))
        accept(i!! + 1)
        accept(identity(i!!))
        acceptRegular(i!!)
      }
      """
        .trimIndent()

    assertThat(clean(source, extraSources = mapOf("DoNotAutobox.kt" to doNotAutoboxSource)))
      .isEqualTo(expected)
  }

  @Test
  fun transform_keepsDoNotAutoboxConversionWhenEnclosingCastRemovedLater() {
    val doNotAutoboxSource =
      """
      package javaemul.internal.annotations

      @Target(AnnotationTarget.VALUE_PARAMETER)
      @Retention(AnnotationRetention.BINARY)
      annotation class DoNotAutobox
      """
        .trimIndent()

    val source =
      """
      import javaemul.internal.annotations.DoNotAutobox

      fun accept(@DoNotAutobox o: Any?) {}

      fun test(i: Int?) {
        accept(i!!.toInt() as Int)
        accept(i!!.toInt().toInt() as Int)
        accept(i!!.toInt() is Int)
      }
      """
        .trimIndent()

    val expected =
      """
      import javaemul.internal.annotations.DoNotAutobox

      fun accept(@DoNotAutobox o: Any?) {}

      fun test(i: Int?) {
        accept(i!!.toInt())
        accept(i!!.toInt())
        accept(i!! is Int)
      }
      """
        .trimIndent()

    assertThat(
        clean(
          source,
          extraSources = mapOf("DoNotAutobox.kt" to doNotAutoboxSource),
          transformers = listOf(UnnecessaryCastRemover, RedundantPrimitiveConversionRemover),
        )
      )
      .isEqualTo(expected)
  }

  private fun clean(
    source: String,
    classpath: List<File> = emptyList(),
    extraSources: Map<String, String> = emptyMap(),
    transformers: List<FirTransformer> = listOf(RedundantPrimitiveConversionRemover),
  ): String {
    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    val extraFiles = extraSources.map { (name, text) ->
      tempFolder.newFile(name).apply { writeText(text) }
    }
    val library: Library =
      Frontend.parseLibrary(
        sources = listOf(file) + extraFiles,
        classpath = listOf(kotlinStdlibJar) + classpath,
        kotlincOptions = emptyList(),
      )
    library.use {
      Frontend.resolveFir(it, emptyList())
      val unit = it.compilationUnits.first()
      FirTransformer.run(unit, transformers)
      return unit.ktFile.text
    }
  }
}
