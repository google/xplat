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
import com.google.j2kt.k2k.passes.FirTransformer.Context
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.FirAnonymousFunction
import org.jetbrains.kotlin.fir.declarations.FirAnonymousInitializer
import org.jetbrains.kotlin.fir.declarations.FirFunction
import org.jetbrains.kotlin.fir.declarations.FirVariable
import org.jetbrains.kotlin.fir.declarations.hasAnnotation
import org.jetbrains.kotlin.fir.expressions.FirAnonymousFunctionExpression
import org.jetbrains.kotlin.fir.expressions.FirBlock
import org.jetbrains.kotlin.fir.expressions.FirCall
import org.jetbrains.kotlin.fir.expressions.FirCatch
import org.jetbrains.kotlin.fir.expressions.FirCheckNotNullCall
import org.jetbrains.kotlin.fir.expressions.FirCheckedSafeCallSubject
import org.jetbrains.kotlin.fir.expressions.FirElvisExpression
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirIntegerLiteralOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirLoop
import org.jetbrains.kotlin.fir.expressions.FirNamedArgumentExpression
import org.jetbrains.kotlin.fir.expressions.FirOperation
import org.jetbrains.kotlin.fir.expressions.FirPropertyAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirReturnExpression
import org.jetbrains.kotlin.fir.expressions.FirSmartCastExpression
import org.jetbrains.kotlin.fir.expressions.FirSpreadArgumentExpression
import org.jetbrains.kotlin.fir.expressions.FirThisReceiverExpression
import org.jetbrains.kotlin.fir.expressions.FirTryExpression
import org.jetbrains.kotlin.fir.expressions.FirTypeOperatorCall
import org.jetbrains.kotlin.fir.expressions.FirVarargArgumentsExpression
import org.jetbrains.kotlin.fir.expressions.FirWhenBranch
import org.jetbrains.kotlin.fir.expressions.FirWhenExpression
import org.jetbrains.kotlin.fir.expressions.argument
import org.jetbrains.kotlin.fir.expressions.arguments
import org.jetbrains.kotlin.fir.expressions.isExhaustive
import org.jetbrains.kotlin.fir.expressions.resolvedArgumentMapping
import org.jetbrains.kotlin.fir.expressions.unwrapArgument
import org.jetbrains.kotlin.fir.psi
import org.jetbrains.kotlin.fir.references.symbol
import org.jetbrains.kotlin.fir.references.toResolvedCallableSymbol
import org.jetbrains.kotlin.fir.references.toResolvedNamedFunctionSymbol
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.symbols.SymbolInternals
import org.jetbrains.kotlin.fir.symbols.impl.FirLocalPropertySymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirReceiverParameterSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirValueParameterSymbol
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeDefinitelyNotNullType
import org.jetbrains.kotlin.fir.types.ConeFlexibleType
import org.jetbrains.kotlin.fir.types.ConeIntegerLiteralType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.ConeTypeParameterType
import org.jetbrains.kotlin.fir.types.canBeNull
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.fir.unwrapFakeOverridesOrDelegated
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/**
 * Removes redundant identity primitive conversion calls (such as `i!!.toInt()` or `d.toDouble()`
 * when the receiver already has the exact non-null primitive type) without altering runtime null
 * checks or overload resolution.
 */
object RedundantPrimitiveConversionRemover : FirTransformer {
  private val KOTLIN_RUN = CallableId(StandardClassIds.BASE_KOTLIN_PACKAGE, Name.identifier("run"))

  private val DO_NOT_AUTOBOX =
    ClassId(FqName("javaemul.internal.annotations"), Name.identifier("DoNotAutobox"))

  private val IDENTITY_CONVERSIONS: Map<ClassId, CallableId> =
    mapOf(
      StandardClassIds.Byte to CallableId(StandardClassIds.Byte, Name.identifier("toByte")),
      StandardClassIds.Short to CallableId(StandardClassIds.Short, Name.identifier("toShort")),
      StandardClassIds.Int to CallableId(StandardClassIds.Int, Name.identifier("toInt")),
      StandardClassIds.Long to CallableId(StandardClassIds.Long, Name.identifier("toLong")),
      StandardClassIds.Float to CallableId(StandardClassIds.Float, Name.identifier("toFloat")),
      StandardClassIds.Double to CallableId(StandardClassIds.Double, Name.identifier("toDouble")),
      StandardClassIds.Char to CallableId(StandardClassIds.Char, Name.identifier("toChar")),
    )

  override fun transform(context: Context, element: FirElement) {
    if (element !is FirFunctionCall) return
    if (element.source?.kind is KtFakeSourceElementKind) return
    if (element.arguments.isNotEmpty() || element.typeArguments.isNotEmpty()) return
    val psi = element.psi as? KtDotQualifiedExpression ?: return

    val receiver = element.explicitReceiver ?: return
    if (receiver is FirCheckedSafeCallSubject) return

    val session = context.session
    val rawReceiverType = receiver.resolvedType
    if (rawReceiverType is ConeFlexibleType) return
    val receiverType = rawReceiverType.fullyExpandedType(session) as? ConeClassLikeType ?: return
    if (receiverType.canBeNull(session)) return

    val expectedCallableId = IDENTITY_CONVERSIONS[receiverType.lookupTag.classId] ?: return
    val calleeSymbol = element.calleeReference.toResolvedNamedFunctionSymbol() ?: return
    if (calleeSymbol.callableId != expectedCallableId) return

    if (receiver.hasNumericLiteralType(context.unit)) return
    if (receiver.isDirectlyFromErasedTypeParameter(context.unit, session)) return
    if (isDoNotAutoboxArgument(context, element)) return
    if (isValueUnused(context, element) && receiver.hasSideEffectFreeResult(context.unit)) return

    context.unit.replace(psi, psi.receiverExpression)
  }

  /**
   * Returns `true` when [element] flows into a parameter annotated with
   * `@javaemul.internal.annotations.DoNotAutobox`. On J2KT-Web, J2CL keeps `x!!` and smart-cast
   * nullable primitives as boxed wrappers whereas `.toX()` forces unboxing to a primitive; removing
   * `.toX()` would change the runtime JS representation passed to `@DoNotAutobox`.
   */
  private fun isDoNotAutoboxArgument(context: Context, element: FirExpression): Boolean =
    context.ancestors.filterIsInstance<FirCall>().any { call ->
      call.resolvedArgumentMapping.orEmpty().any { (arg, param) ->
        param.symbol.hasAnnotation(DO_NOT_AUTOBOX, context.session) &&
          arg.isDoNotAutoboxArgumentExpression(context.unit, element)
      }
    }

  private fun FirExpression.isDoNotAutoboxArgumentExpression(
    unit: CompilationUnit,
    target: FirExpression,
  ): Boolean =
    when (this) {
      is FirVarargArgumentsExpression ->
        arguments.any { it.isDoNotAutoboxArgumentExpression(unit, target) }
      is FirNamedArgumentExpression -> expression.isDoNotAutoboxArgumentExpression(unit, target)
      is FirSpreadArgumentExpression -> false
      else -> anyResultExpression(unit, unwrapLiveAsCasts = true) { it === target }
    }

  /**
   * Returns `true` when [this] resolves from a numeric or char literal expression (such as
   * `1.toInt()` or `(1 + 2).toInt()`), where removing `.toX()` could change literal type inference
   * or overload resolution.
   */
  private fun FirExpression.hasNumericLiteralType(unit: CompilationUnit): Boolean =
    anyResultExpression(unit) { expr ->
      expr is FirLiteralExpression ||
        expr is FirIntegerLiteralOperatorCall ||
        expr.resolvedType is ConeIntegerLiteralType
    }

  /**
   * Returns `true` when [this] directly evaluates an erased-generic member (such as
   * `Supplier<Int>.get()`) without an intervening runtime null check or primitive storage slot, so
   * the explicit conversion call must stay to force unboxing.
   */
  @OptIn(SymbolInternals::class)
  private fun FirExpression.isDirectlyFromErasedTypeParameter(
    unit: CompilationUnit,
    session: FirSession,
  ): Boolean =
    when (this) {
      is FirCheckNotNullCall ->
        !isLive(unit) && argument.isDirectlyFromErasedTypeParameter(unit, session)
      is FirTypeOperatorCall ->
        !isLive(unit) && argument.isDirectlyFromErasedTypeParameter(unit, session)
      is FirSmartCastExpression ->
        !originalExpression.resolvedType.canBeNull(session) &&
          originalExpression.isDirectlyFromErasedTypeParameter(unit, session)
      is FirFunctionCall -> {
        if (!isLive(unit)) {
          explicitReceiver?.isDirectlyFromErasedTypeParameter(unit, session) == true
        } else if (isUnqualifiedRunCall()) {
          val lambda = runLambda() ?: return true
          lambda.body == null ||
            lambda.anyReturnedResult { it.isDirectlyFromErasedTypeParameter(unit, session) }
        } else {
          val symbol = calleeReference.toResolvedCallableSymbol()?.unwrapFakeOverridesOrDelegated()
          symbol?.resolvedReturnType?.isErasedTypeParameter(session) == true
        }
      }
      is FirQualifiedAccessExpression -> {
        val unwrappedReturnType =
          calleeReference
            .toResolvedCallableSymbol()
            ?.unwrapFakeOverridesOrDelegated()
            ?.resolvedReturnType
        unwrappedReturnType?.isErasedTypeParameter(session) == true
      }
      is FirElvisExpression -> rhs.isDirectlyFromErasedTypeParameter(unit, session)
      is FirWhenExpression ->
        branches.any { it.result.isDirectlyFromErasedTypeParameter(unit, session) }
      is FirTryExpression ->
        tryBlock.isDirectlyFromErasedTypeParameter(unit, session) ||
          catches.any { it.block.isDirectlyFromErasedTypeParameter(unit, session) }
      is FirBlock ->
        (statements.lastOrNull() as? FirExpression)?.isDirectlyFromErasedTypeParameter(
          unit,
          session,
        ) == true
      else -> false
    }

  private fun FirFunctionCall.isKotlinRunCall(): Boolean =
    calleeReference.toResolvedNamedFunctionSymbol()?.unwrapFakeOverridesOrDelegated()?.callableId ==
      KOTLIN_RUN

  /**
   * Matches unqualified `run { ... }` calls (whether resolved to top-level `kotlin.run` or, inside
   * a class/object, to `T.run` with an implicit `this` receiver), while excluding explicit-receiver
   * `x.run { ... }` calls whose lambda may return `this` from `x`.
   */
  private fun FirFunctionCall.isUnqualifiedRunCall(): Boolean =
    explicitReceiver == null && isKotlinRunCall()

  private fun FirFunctionCall.runLambda(): FirAnonymousFunction? =
    (arguments.singleOrNull()?.unwrapArgument() as? FirAnonymousFunctionExpression)
      ?.anonymousFunction

  private fun FirAnonymousFunction.anyReturnedResult(
    predicate: (FirExpression) -> Boolean
  ): Boolean {
    val body = body ?: return false
    var matched = false
    body.accept(
      object : FirVisitorVoid() {
        override fun visitElement(element: FirElement) {
          if (matched) return
          if (
            element is FirReturnExpression &&
              element.target.labeledElement === this@anyReturnedResult
          ) {
            if (predicate(element.result)) {
              matched = true
            }
            return
          }
          element.acceptChildren(this)
        }
      }
    )
    return matched
  }

  private fun ConeKotlinType.isErasedTypeParameter(session: FirSession): Boolean =
    when (val expanded = fullyExpandedType(session)) {
      is ConeTypeParameterType,
      is ConeDefinitelyNotNullType -> true
      is ConeFlexibleType ->
        expanded.lowerBound.isErasedTypeParameter(session) ||
          expanded.upperBound.isErasedTypeParameter(session)
      else -> false
    }

  private fun FirExpression.anyResultExpression(
    unit: CompilationUnit,
    unwrapLiveAsCasts: Boolean = false,
    predicate: (FirExpression) -> Boolean,
  ): Boolean =
    predicate(this) ||
      when (this) {
        is FirSmartCastExpression ->
          originalExpression.anyResultExpression(unit, unwrapLiveAsCasts, predicate)
        is FirCheckNotNullCall -> argument.anyResultExpression(unit, unwrapLiveAsCasts, predicate)
        is FirTypeOperatorCall ->
          (!isLive(unit) || (unwrapLiveAsCasts && operation == FirOperation.AS)) &&
            argument.anyResultExpression(unit, unwrapLiveAsCasts, predicate)
        is FirFunctionCall ->
          when {
            !isLive(unit) ->
              explicitReceiver?.anyResultExpression(unit, unwrapLiveAsCasts, predicate) == true
            isKotlinRunCall() ->
              runLambda()?.anyReturnedResult {
                it.anyResultExpression(unit, unwrapLiveAsCasts, predicate)
              } == true
            else -> false
          }
        is FirElvisExpression ->
          lhs.anyResultExpression(unit, unwrapLiveAsCasts, predicate) ||
            rhs.anyResultExpression(unit, unwrapLiveAsCasts, predicate)
        is FirWhenExpression ->
          branches.any { it.result.anyResultExpression(unit, unwrapLiveAsCasts, predicate) }
        is FirTryExpression ->
          tryBlock.anyResultExpression(unit, unwrapLiveAsCasts, predicate) ||
            catches.any { it.block.anyResultExpression(unit, unwrapLiveAsCasts, predicate) }
        is FirBlock ->
          (statements.lastOrNull() as? FirExpression)?.anyResultExpression(
            unit,
            unwrapLiveAsCasts,
            predicate,
          ) == true
        else -> false
      }

  /**
   * Returns `true` when [this] (or any control-flow branch/block result it evaluates to) is
   * considered side-effect-free by `FirUnusedExpressionChecker`, so stripping `.toX()` in an
   * unused-value position would introduce an `UNUSED_EXPRESSION` warning (breaking `-Werror`
   * builds).
   */
  private fun FirExpression.hasSideEffectFreeResult(unit: CompilationUnit): Boolean =
    when (this) {
      is FirCheckNotNullCall -> !isLive(unit) && argument.hasSideEffectFreeResult(unit)
      is FirTypeOperatorCall -> !isLive(unit) && argument.hasSideEffectFreeResult(unit)
      is FirFunctionCall ->
        !isLive(unit) && explicitReceiver?.hasSideEffectFreeResult(unit) != false
      is FirLiteralExpression,
      is FirThisReceiverExpression -> true
      is FirSmartCastExpression -> originalExpression.hasSideEffectFreeResult(unit)
      is FirWhenExpression -> branches.any { it.result.hasSideEffectFreeResult(unit) }
      is FirTryExpression ->
        tryBlock.hasSideEffectFreeResult(unit) ||
          catches.any { it.block.hasSideEffectFreeResult(unit) }
      is FirBlock ->
        (statements.lastOrNull() as? FirExpression)?.hasSideEffectFreeResult(unit) == true
      is FirPropertyAccessExpression ->
        when (val symbol = calleeReference.symbol) {
          is FirValueParameterSymbol,
          is FirReceiverParameterSymbol -> true
          is FirLocalPropertySymbol -> !symbol.hasDelegate
          else -> false
        }
      else -> false
    }

  private fun FirElement.isLive(unit: CompilationUnit): Boolean = psi?.let(unit::isLive) == true

  /**
   * Returns `true` when the value of [element] is discarded, i.e., when K2 would report
   * `UNUSED_EXPRESSION` for a side-effect-free expression in its place.
   *
   * Bottom-up mirror of the top-down rules in K2's `FirUnusedCheckerBase.UsageVisitorBase`; keep in
   * sync with it and with [hasSideEffectFreeResult] on kotlinc upgrades.
   */
  private fun isValueUnused(context: Context, element: FirExpression): Boolean {
    var child: FirElement = element
    for (parent in context.ancestors.asReversed()) {
      when (parent) {
        is FirBlock -> {
          // `i++` / `i--` blocks are never reported.
          if (parent.source?.kind is KtFakeSourceElementKind.DesugaredIncrementOrDecrement) {
            return false
          }
          // Non-last statements and statements of Unit-coerced blocks are unused; the last
          // statement inherits the block's own usage.
          if (parent.isUnitCoerced || parent.statements.lastOrNull() !== child) return true
        }
        is FirWhenBranch -> if (parent.result !== child) return false // a condition is used
        is FirWhenExpression -> {
          if (child !is FirWhenBranch) return false
          if (!parent.usedAsExpression && !parent.isExhaustive) return true
        }
        is FirTryExpression -> {
          if (parent.finallyBlock === child) return true
          if (parent.tryBlock !== child && child !is FirCatch) return false
        }
        is FirCatch -> if (parent.block !== child) return false
        is FirLoop -> return parent.block === child // loop body unused, condition used
        is FirAnonymousFunction -> return !parent.isLambda // must precede FirFunction
        is FirFunction,
        is FirAnonymousInitializer -> return true // bodies, including setters
        is FirVariable -> return false // initializer or delegate is used
        else -> return false // arguments, receivers, return values, conditions: used
      }
      child = parent
    }
    return false
  }
}
