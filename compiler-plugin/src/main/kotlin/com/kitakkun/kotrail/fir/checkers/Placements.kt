package com.kitakkun.kotrail.fir.checkers

import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.FirDeclaration
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.coneTypeOrNull
import org.jetbrains.kotlin.name.ClassId

/**
 * The placements of narrativeOrder a project keeps on purpose and names in its settings, read from
 * the declarations of one container in source order ([ordered]).
 *
 * With `keepExtensionsWithReceiver`, an extension declared right after the class of its receiver,
 * with only other extensions of that class between, is placed by that class ([keptWithReceiver]):
 * neither check reports it, and no fix moves it.
 */
internal object Placements {
    /** The declarations of [declarations] written in the source, in source order. */
    fun ordered(declarations: List<FirDeclaration>): List<FirDeclaration> =
        declarations.filter { it.source != null && it.source?.kind !is KtFakeSourceElementKind }.sortedBy { it.source!!.startOffset }

    /**
     * The extensions of [ordered], the declarations of one container in source order, that follow
     * the class of their receiver's type with nothing but other extensions of that class between.
     */
    fun keptWithReceiver(ordered: List<FirDeclaration>): Set<FirDeclaration> {
        val kept = HashSet<FirDeclaration>()
        var receiverClass: ClassId? = null
        for (declaration in ordered) {
            when {
                declaration is FirRegularClass -> receiverClass = declaration.symbol.classId
                receiverClass != null && declaration.receiverClass() == receiverClass -> kept += declaration
                else -> receiverClass = null
            }
        }
        return kept
    }

    private fun FirDeclaration.receiverClass(): ClassId? = (this as? FirCallableDeclaration)?.receiverParameter?.typeRef?.coneTypeOrNull?.classId
}
