package com.kitakkun.kotrail.fir.checkers

import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.fir.declarations.FirProperty
import org.jetbrains.kotlin.fir.declarations.utils.isConst
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirNamedArgumentExpression
import org.jetbrains.kotlin.fir.expressions.FirPropertyAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirStringConcatenationCall
import org.jetbrains.kotlin.fir.expressions.FirVarargArgumentsExpression
import org.jetbrains.kotlin.fir.references.toResolvedCallableSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirEnumEntrySymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirPropertySymbol

/**
 * What narrativeOrder takes for a constant, a value a reader looks up by name wherever it sits
 * rather than a helper placed by its caller: a `const val`, or a `val` without accessors or a
 * delegate whose initializer is built only from constants. Those are:
 *
 * - literals, string templates over constants, and references to `const` properties;
 * - enum entries;
 * - `to` pairs of constants;
 * - the stdlib's read-only collection and array factories over constants: `listOf`, `setOf`,
 *   `mapOf`, `listOfNotNull`, `setOfNotNull`, `arrayOf`, the primitive `*ArrayOf`, and
 *   `emptyList`, `emptySet`, `emptyMap`, `emptyArray`;
 * - a call or property access on a constant that is not a table, with constant arguments:
 *   `30 * 1000`, `"a" + "b"`, `16.dp`, `500.milliseconds`.
 *
 * A call on a table (`listOf(1, 2).shuffled()`) and a mutable collection are not constants.
 */
internal object ConstantValues {
    fun isConstant(property: FirProperty): Boolean {
        if (property.isConst) return true
        if (property.isVar || property.delegate != null) return false
        if (property.getter?.source?.let { it.kind !is KtFakeSourceElementKind } == true) return false
        return property.initializer?.let(::isConstant) == true
    }

    private fun isConstant(expression: FirExpression): Boolean = when (expression) {
        is FirLiteralExpression -> true
        is FirStringConcatenationCall -> expression.argumentList.arguments.all(::isConstant)
        is FirNamedArgumentExpression -> isConstant(expression.expression)
        is FirVarargArgumentsExpression -> expression.arguments.all(::isConstant)
        is FirPropertyAccessExpression -> when (val symbol = expression.calleeReference.toResolvedCallableSymbol()) {
            is FirEnumEntrySymbol -> true
            is FirPropertySymbol -> symbol.isConst || expression.explicitReceiver?.let(::isScalar) == true
            else -> false
        }
        is FirFunctionCall -> {
            val arguments = expression.argumentList.arguments
            when (expression.calleeReference.toResolvedCallableSymbol()?.callableId?.asSingleFqName()?.asString()) {
                in TABLE_FACTORIES -> expression.explicitReceiver == null && arguments.all(::isConstant)
                PAIR -> expression.explicitReceiver?.let(::isConstant) == true && arguments.all(::isConstant)
                else -> expression.explicitReceiver?.let(::isScalar) == true && arguments.all(::isConstant)
            }
        }
        else -> false
    }

    /** A constant that is not a table or a pair, so that a call on it computes another constant rather than reshaping data. */
    private fun isScalar(expression: FirExpression): Boolean =
        isConstant(expression) && (expression as? FirFunctionCall)?.calleeReference?.toResolvedCallableSymbol()?.callableId
            ?.asSingleFqName()?.asString()?.let { it in TABLE_FACTORIES || it == PAIR } != true

    private const val PAIR = "kotlin.to"

    private val TABLE_FACTORIES = setOf(
        "kotlin.collections.listOf", "kotlin.collections.setOf", "kotlin.collections.mapOf",
        "kotlin.collections.listOfNotNull", "kotlin.collections.setOfNotNull",
        "kotlin.collections.emptyList", "kotlin.collections.emptySet", "kotlin.collections.emptyMap",
        "kotlin.arrayOf", "kotlin.emptyArray",
        "kotlin.intArrayOf", "kotlin.longArrayOf", "kotlin.shortArrayOf", "kotlin.byteArrayOf",
        "kotlin.charArrayOf", "kotlin.floatArrayOf", "kotlin.doubleArrayOf", "kotlin.booleanArrayOf",
    )
}
