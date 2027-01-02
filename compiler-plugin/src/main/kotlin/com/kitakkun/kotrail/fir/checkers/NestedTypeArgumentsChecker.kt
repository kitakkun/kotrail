package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.KotrailRule
import com.kitakkun.kotrail.fir.KotrailDiagnostics
import com.kitakkun.kotrail.fir.kotrailConfig
import com.kitakkun.kotrail.fir.reportKotrail
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirCallableDeclarationChecker
import org.jetbrains.kotlin.fir.correspondingProperty
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.FirValueParameter
import org.jetbrains.kotlin.fir.symbols.impl.FirConstructorSymbol
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.abbreviatedTypeOrSelf
import org.jetbrains.kotlin.fir.types.isSomeFunctionType
import org.jetbrains.kotlin.fir.types.type
import org.jetbrains.kotlin.text

/**
 * Reports a declared type with a type argument that has type arguments of its own, once the type
 * has `minTypeArguments` of them in total, counted at every depth:
 *
 * ```kotlin
 * val orders: Map<UserId, List<Order>>   // -> typealias OrdersByUser = Map<UserId, List<Order>>
 * ```
 *
 * A reader unpacks such a shape at every place it is written; a name says what it is once. The
 * type is taken as written: an alias counts with the arguments it is given, not with those it
 * stands for, a star projection does not count, and a function type has parameters rather than
 * type arguments and counts as none.
 *
 * Which declarations are judged is in [DeclaredType]. A property that is the only parameter of its
 * class's primary constructor is left alone, because that class is the name the message asks for.
 * A type that [DistinctTypeArgumentsChecker] reports at the same place is left to it: the value
 * classes it asks for come first, and what is still nested then is reported on the next build.
 * There is no fix: whether the name is an alias or a class, and which, is the author's call.
 */
object NestedTypeArgumentsChecker : FirCallableDeclarationChecker(MppCheckerKind.Common) {
    private val WHITESPACE = Regex("\\s+")
    private val CLOSING_BRACKET = Regex(",? >")

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirCallableDeclaration) {
        val session = context.session
        val config = session.kotrailConfig
        if (!config.isEnabled(KotrailRule.NESTED_TYPE_ARGUMENTS)) return
        val declared = DeclaredType.of(declaration) ?: return
        val arguments = writtenArguments(declared.type, session)
        if (arguments.none { writtenArguments(it, session).isNotEmpty() }) return
        if (countArguments(declared.type, session) < config.nestedTypeArguments.minTypeArguments) return
        if (isWrappedByItsClass(declaration) || DistinctTypeArgumentsChecker.reports(declared)) return

        val written = declared.source.text?.toString() ?: return
        reportKotrail(declared.source, KotrailDiagnostics.NESTED_TYPE_ARGUMENTS, declared.name, onOneLine(written))
    }

    /** [typeText] without its line breaks, and without the spaces and the trailing comma that go with them. */
    private fun onOneLine(typeText: String): String =
        typeText.trim().replace(WHITESPACE, " ").replace("< ", "<").replace(CLOSING_BRACKET, ">")

    /** The types written as arguments of [type]; a star projection writes none. */
    private fun writtenArguments(type: ConeKotlinType, session: FirSession): List<ConeKotlinType> {
        val writtenType = type.abbreviatedTypeOrSelf
        return if (writtenType.isSomeFunctionType(session)) emptyList() else writtenType.typeArguments.mapNotNull { it.type }
    }

    private fun countArguments(type: ConeKotlinType, session: FirSession): Int =
        writtenArguments(type, session).sumOf { 1 + countArguments(it, session) }

    private fun isWrappedByItsClass(declaration: FirCallableDeclaration): Boolean {
        if (declaration !is FirValueParameter || declaration.correspondingProperty == null) return false
        val constructor = declaration.containingDeclarationSymbol as? FirConstructorSymbol ?: return false
        return constructor.valueParameterSymbols.size == 1
    }
}
