package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.KotrailDistinctTypeArguments
import com.kitakkun.kotrail.KotrailRule
import com.kitakkun.kotrail.fir.KotrailDiagnostics
import com.kitakkun.kotrail.fir.isSuppressedOrExcluded
import com.kitakkun.kotrail.fir.kotrailConfig
import com.kitakkun.kotrail.fir.reportKotrail
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirCallableDeclarationChecker
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.toAnnotationClassId
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.resolve.lookupSuperTypes
import org.jetbrains.kotlin.fir.resolve.toRegularClassSymbol
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.abbreviatedType
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.isSomeFunctionType
import org.jetbrains.kotlin.fir.types.type
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds

/**
 * Reports a declared type that holds the same built-in value type twice or more in its arguments:
 *
 * ```kotlin
 * val names: Map<String, String>            // -> Map<UserId, DisplayName>
 * fun size(): Pair<Int, Int>                // -> Pair<Width, Height>
 * fun tag(tags: Map<String, List<String>>)  // -> Map<PostId, List<Tag>>
 * ```
 *
 * Such a type does not say what its parts are, and code that swaps them compiles. With a
 * `@JvmInline value class` for each, the type says it and the swap is a compile error. Arguments
 * count at every depth, nullable or not, and type aliases are looked through, since an alias does
 * not stop a swap. A function type has parameters rather than type arguments and is not looked
 * into.
 *
 * Which declarations are judged is in [DeclaredType]. Left alone are types listed in
 * `boundaryTypes`, by class or by alias, wherever they stand in the type, and declarations that
 * carry one of `boundaryAnnotations`, themselves or through the function they are a parameter of.
 * There is no fix: the names of the new types are the author's to choose.
 */
object DistinctTypeArgumentsChecker : FirCallableDeclarationChecker(MppCheckerKind.Common) {
    private val PAIR = StandardClassIds.BASE_KOTLIN_PACKAGE.child(Name.identifier("Pair"))

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirCallableDeclaration) {
        if (!context.session.kotrailConfig.isEnabled(KotrailRule.DISTINCT_TYPE_ARGUMENTS)) return
        val declared = DeclaredType.of(declaration) ?: return
        if (!isFinding(declared)) return
        reportKotrail(
            declared.source,
            KotrailDiagnostics.TYPE_ARGUMENTS_NOT_DISTINCT,
            declared.name,
            describeParts(declared.type, context.session),
        )
    }

    /** Whether this rule reports [declared], the declaration under check: it is on, finds a repeated type, and is neither suppressed nor excluded here. */
    context(context: CheckerContext)
    internal fun reports(declared: DeclaredType): Boolean =
        context.session.kotrailConfig.isEnabled(KotrailRule.DISTINCT_TYPE_ARGUMENTS) &&
            isFinding(declared) &&
            !isSuppressedOrExcluded(listOf(KotrailDiagnostics.TYPE_ARGUMENTS_NOT_DISTINCT.baseName), KotrailRule.DISTINCT_TYPE_ARGUMENTS)

    context(context: CheckerContext)
    private fun isFinding(declared: DeclaredType): Boolean {
        val session = context.session
        val settings = session.kotrailConfig.distinctTypeArguments
        val primitives = primitivesIn(declared.type, settings, session)
        if (primitives.size == primitives.distinct().size) return false
        return declared.symbols.none { symbol ->
            symbol.resolvedAnnotationsWithClassIds.any { it.toAnnotationClassId(session)?.asSingleFqName()?.asString() in settings.boundaryAnnotations }
        }
    }

    /** The `primitives` among the arguments of [type], at every depth, once per occurrence. */
    private fun primitivesIn(type: ConeKotlinType, settings: KotrailDistinctTypeArguments, session: FirSession): List<FqName> {
        val expanded = type.fullyExpandedType(session)
        val names = listOfNotNull(type.abbreviatedType?.classId, expanded.classId).map { it.asSingleFqName() }
        if (names.any { it.asString() in settings.boundaryTypes }) return emptyList()
        if (expanded.isSomeFunctionType(session)) return emptyList()
        return expanded.typeArguments.mapNotNull { it.type }.flatMap { argument ->
            val name = argument.fullyExpandedType(session).classId?.asSingleFqName()
            val isPrimitive = name != null && name.parent() == StandardClassIds.BASE_KOTLIN_PACKAGE && name.shortName().asString() in settings.primitives
            if (isPrimitive) listOf(name) else primitivesIn(argument, settings, session)
        }
    }

    private fun describeParts(type: ConeKotlinType, session: FirSession): String {
        val expanded = type.fullyExpandedType(session)
        return when {
            expanded.classId?.asSingleFqName() == PAIR -> "two components"
            isMap(expanded, session) -> "keys and values"
            else -> "elements"
        }
    }

    private fun isMap(type: ConeKotlinType, session: FirSession): Boolean {
        if (type.classId == StandardClassIds.Map) return true
        val symbol = type.toRegularClassSymbol(session) ?: return false
        return lookupSuperTypes(symbol, lookupInterfaces = true, deep = true, useSiteSession = session)
            .any { it.lookupTag.classId == StandardClassIds.Map }
    }
}
