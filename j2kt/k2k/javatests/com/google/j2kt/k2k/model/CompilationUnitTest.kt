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
package com.google.j2kt.k2k.model

import com.google.common.truth.Truth.assertThat
import com.google.debugging.sourcemap.SourceMapConsumerV3
import com.google.j2kt.k2k.frontend.Frontend
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType
import org.jetbrains.kotlin.psi.psiUtil.findDescendantOfType
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompilationUnitTest {
  @get:Rule val tempFolder = TemporaryFolder()

  @Test
  fun isLive_tracksAttachmentToCompilationUnit() {
    parse("fun test(x: Int) = foo(x + 1)", "A.kt").use { library ->
      val unit = library.compilationUnits.single()
      val call = checkNotNull(unit.ktFile.findDescendantOfType<KtCallExpression>())
      val binary = checkNotNull(call.findDescendantOfType<KtBinaryExpression>())
      val detached = KtPsiFactory(library.environment.project).createExpression("a + b")

      assertThat(unit.isLive(unit.ktFile)).isTrue()
      assertThat(unit.isLive(call)).isTrue()
      assertThat(unit.isLive(binary)).isTrue()
      assertThat(unit.isLive(detached)).isFalse()

      parse("fun other(y: Int) = bar(y)", "B.kt").use { otherLibrary ->
        val otherCall =
          checkNotNull(
            otherLibrary.compilationUnits.single().ktFile.findDescendantOfType<KtCallExpression>()
          )
        assertThat(unit.isLive(otherCall)).isFalse()
      }

      unit.replace(call, binary)

      assertThat(unit.isLive(call)).isFalse()
      assertThat(unit.isLive(binary)).isTrue()
    }
  }

  @Test
  fun replace_movesSubtreeInPlaceWithoutCloning() {
    parse("fun test(x: Int) = foo(x + 1)").use { library ->
      val unit = library.compilationUnits.single()
      val ktFile = unit.ktFile
      val call = checkNotNull(ktFile.findDescendantOfType<KtCallExpression>())
      val binary = checkNotNull(call.findDescendantOfType<KtBinaryExpression>())
      val xRef = checkNotNull(binary.findDescendantOfType<KtNameReferenceExpression>())

      assertThat(unit.isModified).isFalse()
      unit.replace(call, binary)

      assertThat(unit.isModified).isTrue()
      assertThat(ktFile.text).isEqualTo("fun test(x: Int) = x + 1")
      assertThat(binary.isValid).isTrue()
      assertThat(xRef.isValid).isTrue()
      assertThat(call.isValid).isFalse()
      assertThat(unit.resolveNode(call.node)).isSameInstanceAs(binary.node)
      assertThat(unit.resolveNode(xRef.node)).isSameInstanceAs(xRef.node)
    }
  }

  @Test
  fun replace_chainedMovesPreserveIdentityAndSourceMapping() {
    parse("fun test(s: String) = s!!!!", captureOriginalText = true).use { library ->
      val unit = library.compilationUnits.single()
      val ktFile = unit.ktFile
      val outer = checkNotNull(ktFile.findDescendantOfType<KtPostfixExpression>())
      val inner = checkNotNull(outer.baseExpression as? KtPostfixExpression)
      val sRef = checkNotNull(inner.baseExpression as? KtNameReferenceExpression)

      unit.replace(inner, sRef)
      assertThat(outer.isValid).isTrue()
      assertThat(sRef.isValid).isTrue()

      unit.replace(outer, sRef)
      assertThat(ktFile.text).isEqualTo("fun test(s: String) = s")
      assertThat(sRef.isValid).isTrue()
      assertThat(unit.resolveNode(outer.node)).isSameInstanceAs(sRef.node)
      assertThat(unit.resolveNode(inner.node)).isSameInstanceAs(sRef.node)
      assertThat(unit.generateReadableSourceMap()).contains("[s!!!!] => [s]")
    }
  }

  @Test
  fun replace_transitiveChainResolvesOriginalNodeAndSourceMapping() {
    parse("fun test(x: Int) = foo(x)", "Sample.kt", captureOriginalText = true).use { library ->
      val unit = library.compilationUnits.single()
      val factory = KtPsiFactory(library.environment.project)
      val a = checkNotNull(unit.ktFile.findDescendantOfType<KtCallExpression>())
      val b = factory.createExpression("bar(x)")
      val c = factory.createExpression("baz(x)")

      unit.replace(a, b)
      unit.replace(b, c)

      assertThat(unit.ktFile.text).isEqualTo("fun test(x: Int) = baz(x)")
      assertThat(a.isValid).isFalse()
      assertThat(b.isValid).isFalse()
      assertThat(c.isValid).isTrue()
      assertThat(unit.resolveNode(a.node)).isSameInstanceAs(c.node)
      assertThat(unit.resolveNode(b.node)).isSameInstanceAs(c.node)
      assertThat(unit.generateReadableSourceMap()).contains("[foo(x)] => [baz(x)]")

      val consumer = SourceMapConsumerV3()
      consumer.parse(unit.generateSourceMap())
      // Line 1 (1-based), col 20 -> "baz(x)" maps back to original "foo(x)" at (1, 20).
      val bodyMapping = checkNotNull(consumer.getMappingForLine(1, 20))
      assertThat(bodyMapping.originalFile).isEqualTo("Sample.kt")
      assertThat(bodyMapping.lineNumber).isEqualTo(1)
      assertThat(bodyMapping.columnPosition).isEqualTo(20)
    }
  }

  @Test
  fun replace_noOpLeavesIsModifiedFalse() {
    parse("fun test(x: Int) = foo(x + 1)").use { library ->
      val unit = library.compilationUnits.single()
      val call = checkNotNull(unit.ktFile.findDescendantOfType<KtCallExpression>())

      unit.replace(call, call)

      assertThat(unit.isModified).isFalse()
    }
  }

  @Test
  fun replace_rejectsInvalidTargets() {
    parse("fun test(x: Int) = foo(x + 1)", "A.kt").use { library ->
      val unit = library.compilationUnits.single()
      val call = checkNotNull(unit.ktFile.findDescendantOfType<KtCallExpression>())
      val binary = checkNotNull(call.findDescendantOfType<KtBinaryExpression>())
      val factory = KtPsiFactory(library.environment.project)
      val detached = factory.createExpression("a + b") as KtBinaryExpression
      val detachedLeft = checkNotNull(detached.left)

      assertThrows(IllegalArgumentException::class.java) { unit.replace(binary, call) }
      assertThrows(IllegalArgumentException::class.java) {
        unit.replace(detachedLeft, factory.createExpression("c"))
      }
      assertThrows(IllegalArgumentException::class.java) {
        unit.replace(detachedLeft, detachedLeft)
      }

      parse("fun other(y: Int) = bar(y)", "B.kt").use { otherLibrary ->
        val otherCall =
          checkNotNull(
            otherLibrary.compilationUnits.single().ktFile.findDescendantOfType<KtCallExpression>()
          )
        assertThrows(IllegalArgumentException::class.java) {
          unit.replace(otherCall, factory.createExpression("0"))
        }
      }

      assertThat(unit.isModified).isFalse()

      unit.replace(call, binary)
      assertThrows(IllegalArgumentException::class.java) { unit.replace(call, binary) }
    }
  }

  @Test
  fun replace_rejectsLiveNonDescendantReplacement() {
    parse("fun test(x: Int) { val a = foo(x); val b = bar(x) }").use { library ->
      val unit = library.compilationUnits.single()
      val calls = unit.ktFile.collectDescendantsOfType<KtCallExpression>()
      val fooCall = calls[0]
      val barCall = calls[1]

      assertThrows(IllegalArgumentException::class.java) { unit.replace(fooCall, barCall) }
      assertThat(unit.isModified).isFalse()
      assertThat(unit.ktFile.text).isEqualTo("fun test(x: Int) { val a = foo(x); val b = bar(x) }")

      val factory = KtPsiFactory(library.environment.project)
      unit.replace(fooCall, factory.createExpression(barCall.text))
      assertThat(unit.isModified).isTrue()
      assertThat(unit.ktFile.text).isEqualTo("fun test(x: Int) { val a = bar(x); val b = bar(x) }")
      assertThat(barCall.isValid).isTrue()
    }
  }

  @Test
  fun generateSourceMap_updatesOffsetsAfterInPlaceEdits() {
    val source =
      """
      fun test(b: Boolean, x: String): String {
        val y =
          foo(
            x
          )
        if (b) return foo(y) else return y
      }
      """
        .trimIndent()
    parse(source, "Sample.kt", captureOriginalText = true).use { library ->
      val unit = library.compilationUnits.single()
      val calls = unit.ktFile.collectDescendantsOfType<KtCallExpression>()
      val multilineCall = calls[0]
      val inlineCall = calls[1]
      // Collapse multi-line `foo(\n x\n )` to `x` (shifts line 6 up to line 4).
      unit.replace(
        multilineCall,
        checkNotNull(multilineCall.valueArguments.single().getArgumentExpression()),
      )
      // Shorten `foo(y)` to `y` on the same line (shifts `else return y` left by 5 columns).
      unit.replace(
        inlineCall,
        checkNotNull(inlineCall.valueArguments.single().getArgumentExpression()),
      )

      assertThat(unit.generateReadableSourceMap()).contains("[return foo(y)] => [return y]")

      val consumer = SourceMapConsumerV3()
      consumer.parse(unit.generateSourceMap())
      // Line 4 (1-based), col 3 -> `if (b) ...` shifted up from line 6.
      val ifMapping = checkNotNull(consumer.getMappingForLine(4, 3))
      assertThat(ifMapping.originalFile).isEqualTo("Sample.kt")
      assertThat(ifMapping.lineNumber).isEqualTo(6)
      assertThat(ifMapping.columnPosition).isEqualTo(3)
      // Line 4 (1-based), col 24 -> `return y` in `else` shifted from (line 6, col 29).
      val elseReturnMapping = checkNotNull(consumer.getMappingForLine(4, 24))
      assertThat(elseReturnMapping.originalFile).isEqualTo("Sample.kt")
      assertThat(elseReturnMapping.lineNumber).isEqualTo(6)
      assertThat(elseReturnMapping.columnPosition).isEqualTo(29)
    }
  }

  private fun parse(
    source: String,
    fileName: String = "Test.kt",
    captureOriginalText: Boolean = false,
  ): Library {
    val file = tempFolder.newFile(fileName).apply { writeText(source) }
    return Frontend.parseLibrary(
      sources = listOf(file),
      classpath = emptyList(),
      kotlincOptions = emptyList(),
      captureOriginalText = captureOriginalText,
    )
  }
}
