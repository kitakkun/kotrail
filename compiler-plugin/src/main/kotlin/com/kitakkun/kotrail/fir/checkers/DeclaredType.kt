package com.kitakkun.kotrail.fir.checkers

import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.KtRealSourceElementKind
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.descriptors.EffectiveVisibility
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.correspondingProperty
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.declarations.FirProperty
import org.jetbrains.kotlin.fir.declarations.FirValueParameter
import org.jetbrains.kotlin.fir.declarations.utils.effectiveVisibility
import org.jetbrains.kotlin.fir.declarations.utils.isActual
import org.jetbrains.kotlin.fir.declarations.utils.isExternal
import org.jetbrains.kotlin.fir.declarations.utils.isOverride
import org.jetbrains.kotlin.fir.symbols.impl.FirCallableSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirConstructorSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.FirResolvedTypeRef
import org.jetbrains.kotlin.fir.types.arrayElementType

/**
 * The type a declaration writes for others to read, as `distinctTypeArguments` and
 * `nestedTypeArguments` judge it: that of a property, of a named function's result, or of a
 * parameter of a named function or a constructor.
 *
 * [name] is the declaration's name and [source] the type reference. [type] is the type at that
 * reference: the element type for a `vararg`. [symbols] are the declarations the type belongs to:
 * the property or function; for a parameter, the parameter, its function or constructor, and the
 * property it declares.
 */
internal class DeclaredType(
    val name: String,
    val source: KtSourceElement,
    val type: ConeKotlinType,
    val symbols: List<FirCallableSymbol<*>>,
) {
    companion object {
        /**
         * The declared type of [declaration], or `null` when there is none to judge: the type is
         * inferred, the declaration is visible in its file or class only, or the type is fixed
         * elsewhere (an `override`, an `actual`, an `external` declaration or a member of an
         * `external` class). A property declared in a primary constructor is judged once, as the
         * parameter, and is visible when either the constructor or the property is.
         */
        context(context: CheckerContext)
        fun of(declaration: FirCallableDeclaration): DeclaredType? {
            if (declaration.source?.kind is KtFakeSourceElementKind) return null
            val owners = ownersOf(declaration)
            if (owners.none { it.isVisibleBeyondItsFile() }) return null
            if (owners.any { it.isOverride || it.isActual || it.isExternal }) return null
            if (context.containingDeclarations.any { it is FirClassSymbol<*> && it.isExternal }) return null

            val typeRef = declaration.returnTypeRef as? FirResolvedTypeRef ?: return null
            val source = typeRef.source?.takeIf { it.kind is KtRealSourceElementKind } ?: return null
            val isVararg = declaration is FirValueParameter && declaration.isVararg
            val type = if (isVararg) typeRef.coneType.arrayElementType() ?: return null else typeRef.coneType
            return DeclaredType(declaration.symbol.name.asString(), source, type, (owners + declaration.symbol).distinct())
        }

        /** The declarations whose visibility and modifiers decide for [declaration]; none for a kind that is not judged. */
        private fun ownersOf(declaration: FirCallableDeclaration): List<FirCallableSymbol<*>> = when (declaration) {
            is FirNamedFunction, is FirProperty -> listOf(declaration.symbol)
            is FirValueParameter -> when (val owner = declaration.containingDeclarationSymbol) {
                is FirNamedFunctionSymbol -> listOf(owner)
                is FirConstructorSymbol -> listOfNotNull(owner, declaration.correspondingProperty?.symbol)
                else -> emptyList()
            }
            else -> emptyList()
        }

        private fun FirCallableSymbol<*>.isVisibleBeyondItsFile(): Boolean =
            !isLocal && !effectiveVisibility.privateApi && effectiveVisibility != EffectiveVisibility.Local
    }
}
