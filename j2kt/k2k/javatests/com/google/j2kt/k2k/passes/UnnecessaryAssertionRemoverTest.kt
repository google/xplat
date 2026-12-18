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

class UnnecessaryAssertionRemoverTest {
  @get:Rule val tempFolder = TemporaryFolder()

  private val javaFlexDepJar: File
    get() = File(checkNotNull(System.getProperty("java_flex_dep_jar")))

  @Test
  fun transform_removesRedundantAssertionsOnNonNullAndSmartCastExpressions() {
    val source =
      """
      typealias NonNullString = String

      fun test(s: String, aliased: NonNullString, nullable: String?): Int {
        val a = s!!.length
        val b = s!!!!.length
        val c = aliased!!.length
        val d = if (nullable != null) nullable!!.length else 0
        return a + b + c + d
      }
      """
        .trimIndent()

    val expected =
      """
      typealias NonNullString = String

      fun test(s: String, aliased: NonNullString, nullable: String?): Int {
        val a = s.length
        val b = s.length
        val c = aliased.length
        val d = if (nullable != null) nullable.length else 0
        return a + b + c + d
      }
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(expected)
  }

  @Test
  fun transform_keepsNecessaryAssertionsOnNullableAndFlexibleTypes() {
    val source =
      """
      import com.google.j2kt.k2k.passes.JavaFlexDep

      fun test(nullable: String?, dep: JavaFlexDep): Int {
        val a = nullable!!.length
        val b = dep.self()!!.hashCode()
        return a + b
      }
      """
        .trimIndent()

    assertThat(clean(source, classpath = listOf(javaFlexDepJar))).isEqualTo(source)
  }

  @Test
  fun transform_keepsAssertionOnUnresolvedErrorType() {
    val source =
      """
      fun test(x: UnknownType): Any = x!!
      """
        .trimIndent()

    assertThat(clean(source)).isEqualTo(source)
  }

  private fun clean(source: String, classpath: List<File> = emptyList()): String {
    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    val library: Library =
      Frontend.parseLibrary(
        sources = listOf(file),
        classpath = classpath,
        kotlincOptions = emptyList(),
      )
    library.use {
      Frontend.resolveFir(it, emptyList())
      val unit = it.compilationUnits.single()
      FirTransformer.run(unit, listOf(UnnecessaryAssertionRemover))
      return unit.ktFile.text
    }
  }
}
