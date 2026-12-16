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
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.expressions.FirCheckNotNullCall
import org.jetbrains.kotlin.fir.expressions.FirElvisExpression
import org.jetbrains.kotlin.fir.expressions.FirIntegerLiteralOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirTryExpression
import org.jetbrains.kotlin.fir.expressions.FirTypeOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirWhenExpression
import org.jetbrains.kotlin.fir.expressions.argument
import org.jetbrains.kotlin.fir.types.ConeErrorType
import org.jetbrains.kotlin.fir.types.ConeFlexibleType
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.contains
import org.jetbrains.kotlin.fir.types.isInt
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UnnecessaryCastRemoverTest {
  @get:Rule val tempFolder = TemporaryFolder()

  private val javaFlexDepJar: File
    get() = File(checkNotNull(System.getProperty("java_flex_dep_jar")))

  @Test
  fun transform_keepsNestedFlexibleTypeCast() {
    val source =
      """
      import com.google.j2kt.k2k.passes.JavaFlexDep

      class Box<T>(val v: T)

      fun test(dep: JavaFlexDep): Box<JavaFlexDep> {
        val box = Box(dep.self())
        val narrowed = box as Box<JavaFlexDep>
        return narrowed
      }
      """
        .trimIndent()

    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    Frontend.parseLibrary(
        sources = listOf(file),
        classpath = listOf(javaFlexDepJar),
        kotlincOptions = emptyList(),
      )
      .use { library ->
        Frontend.resolveFir(library, emptyList())
        val unit = library.compilationUnits.single()
        val casts = mutableListOf<FirTypeOperatorCall>()
        checkNotNull(unit.firFile)
          .accept(
            object : FirVisitorVoid() {
              override fun visitElement(element: FirElement) {
                if (element is FirTypeOperatorCall) casts.add(element)
                element.acceptChildren(this)
              }
            }
          )
        val sourceType = casts.single().argument.resolvedType
        assertThat(sourceType is ConeFlexibleType).isFalse()
        assertThat(sourceType.contains { it is ConeErrorType }).isFalse()
        assertThat(sourceType.contains { it is ConeFlexibleType }).isTrue()

        FirTransformer.run(unit, listOf(UnnecessaryCastRemover))

        assertThat(unit.ktFile.text).isEqualTo(source)
      }
  }

  @Test
  fun transform_keepsUntypedExtensionFunctionCast() {
    val source =
      """
      fun test(fn: (String) -> Unit) {
        val ext = fn as String.() -> Unit
        "".ext()
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(source)
  }

  @Test
  fun transform_keepsUntypedNestedExtensionFunctionCast() {
    val source =
      """
      class Box<T>(val v: T)

      fun test(box: Box<(String) -> Unit>) {
        val extBox = box as Box<String.() -> Unit>
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(source)
  }

  @Test
  fun transform_keepsUntypedAliasedNestedExtensionFunctionCast() {
    val source =
      """
      class Box<T>(val v: T)

      typealias ExtFn = String.() -> Unit

      typealias BoxExt = Box<ExtFn>

      fun test(box: Box<(String) -> Unit>) {
        val a = box as Box<ExtFn>
        val b = box as BoxExt
      }
      """
        .trimIndent()

    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    Frontend.parseLibrary(
        sources = listOf(file),
        classpath = emptyList(),
        kotlincOptions = emptyList(),
      )
      .use { library ->
        Frontend.resolveFir(library, emptyList())
        val unit = library.compilationUnits.single()
        val casts = mutableListOf<FirTypeOperatorCall>()
        checkNotNull(unit.firFile)
          .accept(
            object : FirVisitorVoid() {
              override fun visitElement(element: FirElement) {
                if (element is FirTypeOperatorCall) casts.add(element)
                element.acceptChildren(this)
              }
            }
          )
        assertThat(casts).hasSize(2)
        for (cast in casts) {
          assertThat(cast.argument.resolvedType.contains { it is ConeErrorType }).isFalse()
          assertThat(cast.conversionTypeRef.coneType.contains { it is ConeErrorType }).isFalse()
        }

        FirTransformer.run(unit, listOf(UnnecessaryCastRemover))

        assertThat(unit.ktFile.text).isEqualTo(source)
      }
  }

  @Test
  fun transform_removesMatchingOrExplicitlyTypedExtensionFunctionCasts() {
    val source =
      """
      fun test(fn: (String) -> Unit, extFn: String.() -> Unit) {
        val a: String.() -> Unit = fn as String.() -> Unit
        val b = extFn as String.() -> Unit
        "".a()
        "".b()
      }
      """
        .trimIndent()
    val expected =
      """
      fun test(fn: (String) -> Unit, extFn: String.() -> Unit) {
        val a: String.() -> Unit = fn
        val b = extFn
        "".a()
        "".b()
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_keepsIntegerLiteralCastsOutsideExplicitTargetType() {
    val source =
      """
      fun pick(x: Any) {}

      fun pick(x: Long) {}

      fun <T> pair(a: T, b: T): T = a

      fun test(cond: Boolean) {
        pick(1 as Int)
        pick(-1 as Int)
        pick((1 + 2) as Int)
        pick((if (cond) 1 else 2) as Int)
        pick((if (cond) 1 else null)!! as Int)
        pick((null ?: 1) as Int)
        pick((try { 1 } catch (e: Throwable) { 2 }) as Int)
        val branch = if (cond) 1 as Int else 2L
        val generic = pair(1 as Int, 2L)
      }
      """
        .trimIndent()

    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    Frontend.parseLibrary(
        sources = listOf(file),
        classpath = emptyList(),
        kotlincOptions = emptyList(),
      )
      .use { library ->
        Frontend.resolveFir(library, emptyList())
        val unit = library.compilationUnits.single()
        val casts = mutableListOf<FirTypeOperatorCall>()
        checkNotNull(unit.firFile)
          .accept(
            object : FirVisitorVoid() {
              override fun visitElement(element: FirElement) {
                if (element is FirTypeOperatorCall) casts.add(element)
                element.acceptChildren(this)
              }
            }
          )
        assertThat(casts).hasSize(9)
        for (cast in casts) {
          assertThat(cast.argument.resolvedType.contains { it is ConeErrorType }).isFalse()
          assertThat(cast.conversionTypeRef.coneType.contains { it is ConeErrorType }).isFalse()
          assertThat(cast.argument.resolvedType.isInt).isTrue()
        }
        assertThat(casts[0].argument).isInstanceOf(FirLiteralExpression::class.java)
        assertThat(casts[1].argument).isInstanceOf(FirLiteralExpression::class.java)
        assertThat(casts[2].argument).isInstanceOf(FirIntegerLiteralOperatorCall::class.java)
        assertThat(casts[3].argument).isInstanceOf(FirWhenExpression::class.java)
        assertThat(casts[4].argument).isInstanceOf(FirCheckNotNullCall::class.java)
        assertThat(casts[5].argument).isInstanceOf(FirElvisExpression::class.java)
        assertThat(casts[6].argument).isInstanceOf(FirTryExpression::class.java)

        FirTransformer.run(unit, listOf(UnnecessaryCastRemover))

        assertThat(unit.ktFile.text).isEqualTo(source)
      }
  }

  @Test
  fun transform_removesIntegerLiteralCastsInExplicitTargetTypeAndConcreteExpressions() {
    val source =
      """
      fun pick(x: Any) {}

      fun pick(x: Long) {}

      fun returnInt(): Int = 1 as Int

      fun test(x: Int) {
        val a: Int = 1 as Int
        val b: Int = (1 + 2) as Int
        val c: Any = 1 as Int
        pick(1L as Long)
        pick(2147483648 as Long)
        pick((1 + x) as Int)
      }
      """
        .trimIndent()
    val expected =
      """
      fun pick(x: Any) {}

      fun pick(x: Long) {}

      fun returnInt(): Int = 1

      fun test(x: Int) {
        val a: Int = 1
        val b: Int = (1 + 2)
        val c: Any = 1
        pick(1L)
        pick(2147483648)
        pick((1 + x))
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  private fun clean(source: String): String {
    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    val library: Library =
      Frontend.parseLibrary(
        sources = listOf(file),
        classpath = emptyList(),
        kotlincOptions = emptyList(),
      )
    library.use {
      Frontend.resolveFir(it, emptyList())
      val unit = it.compilationUnits.single()
      FirTransformer.run(unit, listOf(UnnecessaryCastRemover))
      return unit.ktFile.text
    }
  }
}
