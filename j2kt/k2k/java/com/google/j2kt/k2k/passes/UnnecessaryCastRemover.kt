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

import com.google.j2kt.k2k.passes.FirTransformer.Context
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.expressions.FirAnonymousFunctionExpression
import org.jetbrains.kotlin.fir.expressions.FirBlock
import org.jetbrains.kotlin.fir.expressions.FirCallableReferenceAccess
import org.jetbrains.kotlin.fir.expressions.FirCheckNotNullCall
import org.jetbrains.kotlin.fir.expressions.FirElvisExpression
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirIntegerLiteralOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirOperation
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirSafeCallExpression
import org.jetbrains.kotlin.fir.expressions.FirSmartCastExpression
import org.jetbrains.kotlin.fir.expressions.FirTryExpression
import org.jetbrains.kotlin.fir.expressions.FirTypeOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirWhenExpression
import org.jetbrains.kotlin.fir.expressions.argument
import org.jetbrains.kotlin.fir.psi
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.types.ConeErrorType
import org.jetbrains.kotlin.fir.types.ConeFlexibleType
import org.jetbrains.kotlin.fir.types.ConeIntegerLiteralType
import org.jetbrains.kotlin.fir.types.ConeIntersectionType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.ConeKotlinTypeProjection
import org.jetbrains.kotlin.fir.types.coneType
import org.jetbrains.kotlin.fir.types.contains
import org.jetbrains.kotlin.fir.types.contextParameterNumberForFunctionType
import org.jetbrains.kotlin.fir.types.equalTypes
import org.jetbrains.kotlin.fir.types.isExtensionFunctionType
import org.jetbrains.kotlin.fir.types.isInt
import org.jetbrains.kotlin.fir.types.isSubtypeOf
import org.jetbrains.kotlin.fir.types.isUInt
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.psiUtil.getOutermostParenthesizerOrThis

/**
 * Removes redundant `as T` casts when K2 FIR proves the cast is an exact-type no-op or a strict
 * upcast inside a context with an explicit target type.
 */
object UnnecessaryCastRemover : FirTransformer {
  override fun transform(context: Context, element: FirElement) {
    if (element !is FirTypeOperatorCall || element.operation != FirOperation.AS) return
    val psi = element.psi as? KtBinaryExpressionWithTypeRHS ?: return

    val session = context.session
    val argument = element.argument
    val sourceType = argument.resolvedType.fullyExpandedType(session)
    val targetType = element.conversionTypeRef.coneType.fullyExpandedType(session)
    if (sourceType.containsErrorOrFlexibleType() || targetType.containsErrorOrFlexibleType()) return
    if (argument.mayDependOnExpectedType()) return
    if (!sourceType.isSubtypeOf(targetType, session)) return

    val isExactType =
      !sourceType.contains { it is ConeIntersectionType } &&
        !argument.hasIntegerLiteralType() &&
        sourceType.equalTypes(targetType, session) &&
        sourceType.hasMatchingFunctionAttributes(targetType, session)
    if (!isExactType && !psi.hasExplicitTargetType()) return

    context.unit.replace(psi, psi.left)
  }

  private fun ConeKotlinType.containsErrorOrFlexibleType(): Boolean = contains {
    it is ConeErrorType || it is ConeFlexibleType
  }

  private fun ConeKotlinType.containsFunctionAttributes(session: FirSession): Boolean {
    val expanded = fullyExpandedType(session)
    return expanded.isExtensionFunctionType ||
      expanded.contextParameterNumberForFunctionType > 0 ||
      expanded.typeArguments.any {
        (it as? ConeKotlinTypeProjection)?.type?.containsFunctionAttributes(session) == true
      }
  }

  /**
   * Returns `true` when [this] and [other] agree on receiver/context function-type attributes at
   * every matching position (expanding nested `typealias`es); `equalTypes` ignores those attributes
   * because they have `implementsEquality = false`.
   */
  private fun ConeKotlinType.hasMatchingFunctionAttributes(
    other: ConeKotlinType,
    session: FirSession,
  ): Boolean {
    val aExpanded = fullyExpandedType(session)
    val bExpanded = other.fullyExpandedType(session)
    if (
      aExpanded.isExtensionFunctionType != bExpanded.isExtensionFunctionType ||
        aExpanded.contextParameterNumberForFunctionType !=
          bExpanded.contextParameterNumberForFunctionType
    ) {
      return false
    }
    if (aExpanded.typeArguments.size != bExpanded.typeArguments.size) {
      return !aExpanded.containsFunctionAttributes(session) &&
        !bExpanded.containsFunctionAttributes(session)
    }
    return aExpanded.typeArguments.zip(bExpanded.typeArguments).all { (a, b) ->
      val aType = (a as? ConeKotlinTypeProjection)?.type
      val bType = (b as? ConeKotlinTypeProjection)?.type
      when {
        aType != null && bType != null -> aType.hasMatchingFunctionAttributes(bType, session)
        aType != null -> !aType.containsFunctionAttributes(session)
        bType != null -> !bType.containsFunctionAttributes(session)
        else -> true
      }
    }
  }

  /**
   * Returns `true` when [this] is an unsuffixed integer literal or constant integer-literal
   * expression (including through control-flow or `!!` wrappers) whose type was approximated to
   * `Int`/`UInt` inside `as`. Without the cast outside an explicit-target-type context, Kotlin
   * gives it a `ConeIntegerLiteralType` that can adapt to another integer type (such as `Long`) in
   * overload resolution, `if`/`when`, or generic type inference.
   */
  private fun FirExpression.hasIntegerLiteralType(): Boolean = anyResultExpression { expr ->
    when (expr) {
      is FirLiteralExpression ->
        expr.resolvedType.isInt ||
          expr.resolvedType.isUInt ||
          expr.resolvedType is ConeIntegerLiteralType
      is FirIntegerLiteralOperatorCall -> true
      else -> false
    }
  }

  /**
   * Returns `true` when [this] may have inferred type arguments or parameter types from the
   * enclosing `as` cast's target type (such as `fun <T> foo(): T` called as `foo() as String`).
   */
  private fun FirExpression.mayDependOnExpectedType(): Boolean = anyResultExpression { expr ->
    when (expr) {
      is FirAnonymousFunctionExpression,
      is FirCallableReferenceAccess -> true
      is FirQualifiedAccessExpression ->
        expr.typeArguments.any {
          it.source == null || it.source?.kind is KtFakeSourceElementKind.ImplicitTypeArgument
        }
      else -> false
    }
  }

  private fun FirExpression.anyResultExpression(predicate: (FirExpression) -> Boolean): Boolean =
    predicate(this) ||
      when (this) {
        is FirSmartCastExpression -> originalExpression.anyResultExpression(predicate)
        is FirSafeCallExpression ->
          (selector as? FirExpression)?.anyResultExpression(predicate) == true
        is FirCheckNotNullCall -> argument.anyResultExpression(predicate)
        is FirElvisExpression ->
          lhs.anyResultExpression(predicate) || rhs.anyResultExpression(predicate)
        is FirWhenExpression -> branches.any { it.result.anyResultExpression(predicate) }
        is FirTryExpression ->
          tryBlock.anyResultExpression(predicate) ||
            catches.any { it.block.anyResultExpression(predicate) }
        is FirBlock ->
          (statements.lastOrNull() as? FirExpression)?.anyResultExpression(predicate) == true
        else -> false
      }

  /**
   * Returns `true` when [this] (modulo enclosing parentheses) is directly consumed by a context
   * whose declared type is already explicit and does not introduce smart-casts from the RHS type,
   * so removing a strict upcast cannot change inferred types, overload resolution, or public API
   * signatures.
   */
  private fun KtBinaryExpressionWithTypeRHS.hasExplicitTargetType(): Boolean {
    val parent = getOutermostParenthesizerOrThis().parent ?: return false
    return when (parent) {
      // Exclude local `var` initializers (and all `=` assignments): K2 DFA smart-casts local
      // variables on assignment and smart-cast initialization, and indexed `a[i] = x` can change
      // `operator fun set` overload resolution.
      is KtProperty -> parent.typeReference != null && !(parent.isLocal && parent.isVar)
      is KtDeclarationWithBody -> parent.hasExplicitReturnType()
      is KtReturnExpression ->
        parent.getLabelName() == null && parent.enclosingDeclarationHasExplicitType()
      else -> false
    }
  }

  private fun KtDeclarationWithBody.hasExplicitReturnType(): Boolean =
    when (this) {
      is KtNamedFunction -> typeReference != null
      is KtPropertyAccessor -> isGetter && property.typeReference != null
      else -> false // lambdas, constructors
    }

  private fun KtReturnExpression.enclosingDeclarationHasExplicitType(): Boolean {
    var current: PsiElement? = parent
    while (current != null) {
      when (current) {
        is KtDeclarationWithBody -> return current.hasExplicitReturnType()
        is KtClassOrObject -> return false
      }
      current = current.parent
    }
    return false
  }
}
