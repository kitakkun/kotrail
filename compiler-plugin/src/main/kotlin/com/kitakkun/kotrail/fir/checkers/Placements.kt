package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.exclude.Glob
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.descriptors.Visibilities
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.FirDeclaration
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.declarations.utils.visibility
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.coneTypeOrNull
import org.jetbrains.kotlin.name.ClassId

/**
 * The placements of narrativeOrder a project keeps on purpose and names in its settings, read from
 * the declarations of one container in source order ([ordered]).
 *
 * With `keepExtensionsWithReceiver`, an extension declared right after the class of its receiver,
 * with only other extensions of that class between, is placed by that class ([keptWithReceiver]):
 * neither check reports it, and no fix moves it. With `families`, private functions written one
 * after another whose names match the same glob are one unit ([familiesOf]): placed after the first
 * use of any of them, judged as one helper, and moved as one.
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

    /** Two or more private functions written one after another whose names match [glob], in source order. */
    class Family(val glob: Glob, val members: List<FirNamedFunction>) {
        /** The family as a message names it: `the family 'as*' of 'asBoolean' and the 2 helpers after it`. */
        fun describe(): String {
            val after = if (members.size == 2) "the helper after it" else "the ${members.size - 1} helpers after it"
            return "the family '${glob.pattern}' of '${members.first().name.asString()}' and $after"
        }
    }

    /**
     * The families of [ordered], the declarations of one container in source order: runs of two or
     * more private functions with a body, with no other declaration between, whose names match the
     * same glob of [globs], the first that matches each. A declaration of [excluded] belongs to none.
     */
    fun familiesOf(ordered: List<FirDeclaration>, globs: List<Glob>, excluded: Set<FirDeclaration>): List<Family> {
        if (globs.isEmpty()) return emptyList()
        val families = mutableListOf<Family>()
        var run = mutableListOf<FirNamedFunction>()
        var runGlob: Glob? = null
        for (declaration in ordered) {
            val function = (declaration as? FirNamedFunction)?.takeIf { it.visibility == Visibilities.Private && it.body != null && it !in excluded }
            val glob = function?.let { globs.firstOrNull { glob -> glob.matches(it.name.asString()) } }
            if (glob == null || glob != runGlob) {
                runGlob?.let { if (run.size > 1) families += Family(it, run) }
                run = mutableListOf()
                runGlob = glob
            }
            if (function != null && glob != null) run += function
        }
        runGlob?.let { if (run.size > 1) families += Family(it, run) }
        return families
    }
}
