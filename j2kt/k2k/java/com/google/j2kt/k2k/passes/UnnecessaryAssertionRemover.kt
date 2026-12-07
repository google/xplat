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

import com.google.j2kt.k2k.model.CompilationUnit
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.expressions.FirCheckNotNullCall
import org.jetbrains.kotlin.fir.expressions.argument
import org.jetbrains.kotlin.fir.psi
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeErrorType
import org.jetbrains.kotlin.fir.types.canBeNull
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtPostfixExpression

/** Removes redundant `!!` non-null assertions when FIR proves the operand is non-null. */
object UnnecessaryAssertionRemover {
  fun run(unit: CompilationUnit) {
    val firFile = unit.firFile ?: return
    val session = firFile.moduleData.session
    firFile.accept(
      object : FirVisitorVoid() {
        override fun visitElement(element: FirElement) {
          element.acceptChildren(this)
          if (element !is FirCheckNotNullCall) return
          val argumentType = element.argument.resolvedType.fullyExpandedType(session)
          if (argumentType is ConeErrorType || argumentType.canBeNull(session)) return
          val postfix = element.psi?.takeIf { it.isValid } as? KtPostfixExpression ?: return
          if (postfix.operationToken != KtTokens.EXCLEXCL) return
          val base = postfix.baseExpression ?: return
          unit.replace(postfix, base)
        }
      }
    )
  }
}
