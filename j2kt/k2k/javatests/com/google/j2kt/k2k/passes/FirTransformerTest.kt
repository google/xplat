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
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.expressions.FirCheckNotNullCall
import org.jetbrains.kotlin.fir.expressions.FirSmartCastExpression
import org.jetbrains.kotlin.fir.psi
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FirTransformerTest {
  @get:Rule val tempFolder = TemporaryFolder()

  @Test
  fun run_visitsChildrenBeforeParent() {
    parseAndResolve("fun test(s: String) = s!!!!").use { library ->
      val unit = library.compilationUnits.single()
      val visited = mutableListOf<String>()

      FirTransformer.run(
        unit,
        listOf(
          FirTransformer { _, element ->
            if (element is FirCheckNotNullCall) {
              visited.add(checkNotNull(element.psi).text)
            }
          }
        ),
      )

      assertThat(visited).containsExactly("s!!", "s!!!!").inOrder()
    }
  }

  @Test
  fun run_exposesAncestorsFromFileToImmediateParent() {
    parseAndResolve("fun test(s: String) = s!!").use { library ->
      val unit = library.compilationUnits.single()
      var capturedAncestors: List<FirElement>? = null

      FirTransformer.run(
        unit,
        listOf(
          FirTransformer { context, element ->
            if (element is FirCheckNotNullCall) {
              capturedAncestors = context.ancestors.toList()
            }
          }
        ),
      )

      val ancestors = checkNotNull(capturedAncestors)
      assertThat(ancestors.first()).isInstanceOf(FirFile::class.java)
      assertThat(ancestors.any { it is FirNamedFunction }).isTrue()
      assertThat(ancestors.none { it is FirCheckNotNullCall }).isTrue()
    }
  }

  @Test
  fun run_shortCircuitsRemainingTransformersWhenElementReplaced() {
    parseAndResolve("fun test(s: String) = s!!").use { library ->
      val unit = library.compilationUnits.single()
      val seenCheckNotNulls = mutableListOf<FirCheckNotNullCall>()
      var sawFunction = false

      FirTransformer.run(
        unit,
        listOf(
          FirTransformer { context, element ->
            val postfix =
              (element as? FirCheckNotNullCall)?.psi as? KtPostfixExpression
                ?: return@FirTransformer
            context.unit.replace(postfix, checkNotNull(postfix.baseExpression))
          },
          FirTransformer { _, element ->
            when (element) {
              is FirCheckNotNullCall -> seenCheckNotNulls.add(element)
              is FirNamedFunction -> sawFunction = true
            }
          },
        ),
      )

      assertThat(unit.ktFile.text).isEqualTo("fun test(s: String) = s")
      assertThat(seenCheckNotNulls).isEmpty()
      assertThat(sawFunction).isTrue()
    }
  }

  @Test
  fun run_runsRemainingTransformersWhenElementRemainsLive() {
    parseAndResolve("fun test(s: String) = s!!").use { library ->
      val unit = library.compilationUnits.single()
      var firstSawCall = false

      FirTransformer.run(
        unit,
        listOf(
          FirTransformer { _, element ->
            if (element is FirCheckNotNullCall) {
              firstSawCall = true
            }
          },
          FirTransformer { context, element ->
            val postfix =
              (element as? FirCheckNotNullCall)?.psi as? KtPostfixExpression
                ?: return@FirTransformer
            context.unit.replace(postfix, checkNotNull(postfix.baseExpression))
          },
        ),
      )

      assertThat(firstSawCall).isTrue()
      assertThat(unit.ktFile.text).isEqualTo("fun test(s: String) = s")
    }
  }

  @Test
  fun run_skipsAllTransformersWhenSharedPsiAlreadyDetached() {
    parseAndResolve("fun test(x: Any): Int = if (x is String) x.length else 0").use { library ->
      val unit = library.compilationUnits.single()
      val factory = KtPsiFactory(library.environment.project)

      val smartCasts = mutableListOf<FirSmartCastExpression>()
      checkNotNull(unit.firFile)
        .accept(
          object : FirVisitorVoid() {
            override fun visitElement(element: FirElement) {
              if (element is FirSmartCastExpression) {
                smartCasts.add(element)
              }
              element.acceptChildren(this)
            }
          }
        )
      val smartCast = smartCasts.single()
      assertThat(smartCast.psi).isSameInstanceAs(smartCast.originalExpression.psi)

      val seenSmartCasts = mutableListOf<FirSmartCastExpression>()
      FirTransformer.run(
        unit,
        listOf(
          FirTransformer { context, element ->
            when (element) {
              smartCast.originalExpression -> {
                val expr = checkNotNull(element.psi as? KtExpression)
                context.unit.replace(expr, factory.createExpression("\"replaced\""))
              }
              is FirSmartCastExpression -> seenSmartCasts.add(element)
            }
          }
        ),
      )

      assertThat(unit.ktFile.text)
        .isEqualTo("fun test(x: Any): Int = if (x is String) \"replaced\".length else 0")
      assertThat(seenSmartCasts).isEmpty()
    }
  }

  @Test
  fun run_skipsUnitWithoutFir() {
    val file = tempFolder.newFile("Test.kt").apply { writeText("fun test(s: String) = s!!") }
    Frontend.parseLibrary(
        sources = listOf(file),
        classpath = emptyList(),
        kotlincOptions = emptyList(),
      )
      .use { library ->
        val unit = library.compilationUnits.single()
        var called = false

        FirTransformer.run(unit, listOf(FirTransformer { _, _ -> called = true }))

        assertThat(called).isFalse()
      }
  }

  private fun parseAndResolve(source: String): Library {
    val file = tempFolder.newFile("Test.kt").apply { writeText(source) }
    val library =
      Frontend.parseLibrary(
        sources = listOf(file),
        classpath = emptyList(),
        kotlincOptions = emptyList(),
      )
    Frontend.resolveFir(library, emptyList())
    return library
  }
}
