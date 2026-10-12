@file:OptIn(DirectDeclarationsAccess::class, SymbolInternals::class)

package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.fir.FixEdit
import com.kitakkun.kotrail.fir.HelperDistance
import com.kitakkun.kotrail.fir.fix.FixBuilder
import com.kitakkun.kotrail.fir.recordNameProbe
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.Visibilities
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.declarations.DirectDeclarationsAccess
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.FirConstructor
import org.jetbrains.kotlin.fir.declarations.FirDeclaration
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirProperty
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.declarations.FirTypeParameter
import org.jetbrains.kotlin.fir.declarations.utils.isActual
import org.jetbrains.kotlin.fir.declarations.utils.isExpect
import org.jetbrains.kotlin.fir.declarations.utils.isExternal
import org.jetbrains.kotlin.fir.declarations.utils.isInner
import org.jetbrains.kotlin.fir.declarations.utils.visibility
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.fir.expressions.FirResolvedQualifier
import org.jetbrains.kotlin.fir.expressions.FirSuperReceiverExpression
import org.jetbrains.kotlin.fir.expressions.FirThisReceiverExpression
import org.jetbrains.kotlin.fir.references.toResolvedCallableSymbol
import org.jetbrains.kotlin.fir.resolve.lookupSuperTypes
import org.jetbrains.kotlin.fir.resolve.toRegularClassSymbol
import org.jetbrains.kotlin.fir.scopes.FirTypeScope
import org.jetbrains.kotlin.fir.scopes.getFunctions
import org.jetbrains.kotlin.fir.scopes.getProperties
import org.jetbrains.kotlin.fir.scopes.unsubstitutedScope
import org.jetbrains.kotlin.fir.symbols.FirBasedSymbol
import org.jetbrains.kotlin.fir.symbols.SymbolInternals
import org.jetbrains.kotlin.fir.symbols.impl.FirBackingFieldSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirConstructorSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirPropertySymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirReceiverParameterSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirValueParameterSymbol
import org.jetbrains.kotlin.fir.types.FirResolvedTypeRef
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.text

/**
 * The fix of `KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS`: moves a run of helpers into the class of their
 * only caller, with the private functions of their container that only they call, transitively
 * ([HelperDistance.movedInto]). Functions go right after the caller, private members of its class;
 * properties into the class's companion object, after its last property, into the class itself
 * when it is an `object`, or into a new `private companion object` at the end of a plain class's
 * body.
 *
 * Inside the class body more names are in scope than where the helpers sit now: the members of the
 * class and of the classes around it, those they inherit, their companion objects' and their
 * supertypes' companion objects', their nested classes and their type parameters. The move is
 * offered only when it keeps what every name of the moved code resolves to, so there is no fix
 * when:
 *
 * - a name the moved code calls, reads or references without a receiver is a member of one of
 *   those classes, or, with a receiver, a member extension of one; or a name it writes in a type,
 *   a qualifier or a constructor call is one of their nested classes or type parameters;
 * - the moved code says `this` or `super`, or takes an implicit extension receiver from outside
 *   it; or, moved into a class that is nested but not inner, reads the instance or the type
 *   parameters of a class it leaves, which do not reach there;
 * - one of those classes already has a member named like a moved declaration, or its container
 *   another declaration of that name, an overload the move would split;
 * - something other than the moved declarations and the members of the destination uses one of
 *   them (a secondary constructor, an enum entry), or a call reaches one through an explicit
 *   receiver;
 * - a moved declaration is not private, is `expect`, `actual` or `external`, carries an annotation
 *   or context parameters, or is an extension; or, for a property, its initializer or delegate
 *   reads another top-level property of the file, whose initialization order the move changes;
 * - a moved declaration cannot be re-indented without changing a raw string.
 *
 * A function only the group calls that one of these keeps out stays where it is, and so do the
 * functions only it calls. With no fix for the helpers themselves, the finding comes without one.
 */
internal object ClassMove {
    /**
     * The edits that move the members of the model [keys], far helpers of one kind declared
     * outside [caller]'s class, into it, every function of a family among them, or none when the
     * move could change what the code means.
     */
    context(context: CheckerContext)
    fun edits(file: FirFile, collected: HelperDistanceChecker.Collector, keys: List<Any>, caller: HelperDistanceChecker.Site): List<FixEdit> {
        val target = caller.enclosing.lastOrNull() ?: return emptyList()
        val callerSource = caller.declaration.source ?: return emptyList()
        val builder = FixBuilder.over(file.source) ?: return emptyList()
        val run = keys.flatMap { collected.unitSites(it) }.ifEmpty { return emptyList() }
        val isProperty = run.first().declaration is FirProperty
        val holder = if (isProperty) holderOf(target) else null
        if (isProperty && holder == null && !canHoldNewCompanion(target)) return emptyList()
        val source = run.first().enclosing
        val entered = caller.enclosing.drop(source.size) + listOfNotNull(holder?.takeIf { it !== target })
        val scope = Destination.of(entered, source.flatMap { klass -> klass.typeParameters.map { it.symbol.name } }.toSet())
        val members = collected.byKey
        val verdicts = HashMap<HelperDistanceChecker.Site, Boolean>()
        fun movable(site: HelperDistanceChecker.Site): Boolean = verdicts.getOrPut(site) { canMove(site, scope, collected) }
        if (!run.all(::movable)) return emptyList()
        val moved = keys.map { members[it] ?: return emptyList() }
        val group = HelperDistance.movedInto(moved, members) { member -> collected.unitSites(member.key).let { it.isNotEmpty() && it.all(::movable) } }
        val sources = group.flatMap { member -> collected.unitSites(member.key).map { it.declaration.source ?: return emptyList() } }
        if (!isProperty) return builder.moveDeclarationsAfter(sources, callerSource)
        if (holder == null) {
            val klass = target.source ?: return emptyList()
            return builder.moveDeclarationsIntoNewBlock(sources, klass, builder.indentAt(callerSource.startOffset), "private companion object")
        }
        val declarations = holder.declarations.mapNotNull { declaration -> declaration.source?.takeIf { it.kind !is KtFakeSourceElementKind && declaration !is FirConstructor } }
        val lastProperty = holder.declarations.filterIsInstance<FirProperty>().mapNotNull { it.source?.takeIf { source -> source.kind !is KtFakeSourceElementKind } }.maxByOrNull { it.startOffset }
        return when {
            lastProperty != null -> builder.moveDeclarationsAfter(sources, lastProperty)
            else -> declarations.minByOrNull { it.startOffset }?.let { builder.moveDeclarationsBefore(sources, it) } ?: emptyList()
        }
    }

    /** Where a property moved into [target] goes: [target] itself when it is an object, else its companion object, if any. */
    private fun holderOf(target: FirRegularClass): FirRegularClass? = when (target.classKind) {
        ClassKind.OBJECT -> target
        else -> target.companionObjectSymbol?.fir?.takeIf { it.source?.kind !is KtFakeSourceElementKind }
    }

    /** Whether a `private companion object` can be added to [target] as is: a plain class, not inner and not `expect`. */
    private fun canHoldNewCompanion(target: FirRegularClass): Boolean =
        target.classKind == ClassKind.CLASS && !target.isInner && !target.isExpect

    /** Whether the declaration at [site] moves into the destination [scope] without changing what any of its names means. */
    context(context: CheckerContext)
    private fun canMove(site: HelperDistanceChecker.Site, scope: Destination, collected: HelperDistanceChecker.Collector): Boolean {
        val declaration = site.declaration
        if (declaration.visibility != Visibilities.Private || declaration.isExpect || declaration.isActual || declaration.isExternal) return false
        if (declaration.receiverParameter != null || declaration.contextParameters.isNotEmpty() || declaration.isAnnotated()) return false
        if (declaration is FirProperty && !collected.keepsInitializationOrder(declaration)) return false
        val symbol = declaration.symbol
        if (collected.uses.isUsedThroughReceiver(symbol) || collected.isUsedOutsideModel(symbol)) return false
        val overloaded = collected.sites.values.any { other ->
            other !== site && other.enclosing.lastOrNull() === site.enclosing.lastOrNull() && other.declaration.symbol.name == symbol.name
        }
        val source = declaration.source
        if (overloaded || scope.hasMember(symbol.name, source)) return false
        return scope.keepsMeaningOf(NamesUsed.of(declaration), source)
    }

    private fun FirCallableDeclaration.isAnnotated(): Boolean {
        if (annotations.isNotEmpty()) return true
        val property = this as? FirProperty ?: return false
        return listOfNotNull(property.getter, property.setter, property.backingField).any { it.annotations.isNotEmpty() }
    }

    /**
     * Where moved code lands: the classes it enters, outermost first, whose members and nested
     * classes come into scope there through [scopes] (theirs, their companion objects', and the
     * companion objects of their supertypes), the fully qualified names [lookedUp] a member of a
     * name could come from, and the names of the type parameters [outerTypeParameters] of the
     * classes the code leaves, which it can only keep reading when it [reachesOuterInstances].
     */
    private class Destination(
        val entered: List<FirRegularClass>,
        val outerTypeParameters: Set<Name>,
        private val scopes: List<FirTypeScope>,
        private val lookedUp: List<FqName>,
    ) {
        /** Whether every class the code enters is inner, so that the instances of the classes around them stay in reach. */
        val reachesOuterInstances: Boolean = entered.all { it.isInner }

        /** Whether one of the classes in scope has a function or property [name], or a Java getter a synthetic property [name] reads. */
        context(context: CheckerContext)
        fun hasMember(name: Name, source: KtSourceElement?): Boolean {
            probe(name, source)
            val getter = Name.identifier("get" + name.asString().replaceFirstChar { it.uppercaseChar() })
            return scopes.any { scope -> scope.getFunctions(name).isNotEmpty() || scope.getProperties(name).isNotEmpty() || scope.getFunctions(getter).isNotEmpty() }
        }

        /** Whether one of the classes in scope has a member extension, a function or a property, named [name]. */
        context(context: CheckerContext)
        private fun hasMemberExtension(name: Name, source: KtSourceElement?): Boolean {
            probe(name, source)
            return scopes.any { scope ->
                scope.getFunctions(name).any { it.receiverParameterSymbol != null } ||
                    scope.getProperties(name).any { (it as? FirPropertySymbol)?.receiverParameterSymbol != null }
            }
        }

        /** Whether code that uses [names] still means the same inside the innermost class it enters. */
        context(context: CheckerContext)
        fun keepsMeaningOf(names: NamesUsed, source: KtSourceElement?): Boolean {
            if (names.rebinds) return false
            if (!reachesOuterInstances && (names.outerInstances.isNotEmpty() || names.written.any { it in outerTypeParameters })) return false
            if (names.outerInstances.any { owner -> entered.any { klass -> klass.isSubclassOf(owner) } }) return false
            val classifiers = scopes.flatMapTo(HashSet()) { it.getClassifierNames() } + entered.flatMap { klass -> klass.typeParameters.map { it.symbol.name } }
            if (names.written.any { it in classifiers && it !in names.ownTypeParameters }) return false
            return names.bare.none { hasMember(it, source) } && names.qualified.none { hasMemberExtension(it, source) }
        }

        context(context: CheckerContext)
        private fun FirRegularClass.isSubclassOf(owner: FirClassSymbol<*>): Boolean =
            lookupSuperTypes(symbol, lookupInterfaces = true, deep = true, useSiteSession = context.session).any { it.lookupTag.classId == owner.classId }

        /** Records that the file asked for [name] where a member of it may come from, so that one added in another file compiles the file again. */
        context(context: CheckerContext)
        private fun probe(name: Name, source: KtSourceElement?) {
            for (scope in lookedUp) recordNameProbe(name, scope, source)
        }

        companion object {
            /** The destination for code that enters the classes [entered] from a place with the type parameters [outerTypeParameters]. */
            context(context: CheckerContext)
            fun of(entered: List<FirRegularClass>, outerTypeParameters: Set<Name>): Destination {
                val session = context.session
                val classes = buildSet {
                    for (klass in entered) {
                        add(klass.symbol)
                        klass.companionObjectSymbol?.let(::add)
                        for (supertype in lookupSuperTypes(klass.symbol, lookupInterfaces = true, deep = true, useSiteSession = session)) {
                            supertype.toRegularClassSymbol(session)?.companionObjectSymbol?.let(::add)
                        }
                    }
                }
                val lookedUp = classes.flatMap { klass ->
                    listOf(klass.classId.asSingleFqName()) +
                        lookupSuperTypes(klass, lookupInterfaces = true, deep = true, useSiteSession = session).map { it.lookupTag.classId.asSingleFqName() }
                }.distinct()
                val scopes = classes.map { it.unsubstitutedScope(session, context.scopeSession, withForcedTypeCalculator = false, memberRequiredPhase = null) }
                return Destination(entered, outerTypeParameters, scopes, lookedUp)
            }
        }
    }

    /**
     * The names a declaration's code relies on, as written: [bare] for what it calls, reads or
     * references without a receiver, [qualified] for what it calls on one, [written] for the names
     * in its types, qualifiers and constructor calls, [ownTypeParameters] for the type parameters
     * it declares itself. [outerInstances] are the classes whose instance it takes as an implicit
     * dispatch receiver from outside itself, and [rebinds] says it uses `this`, `super`, or an
     * implicit extension receiver from outside itself.
     */
    private class NamesUsed private constructor(private val inside: Set<FirBasedSymbol<*>>) : FirVisitorVoid() {
        val bare = HashSet<Name>()
        val qualified = HashSet<Name>()
        val written = HashSet<Name>()
        val ownTypeParameters = HashSet<Name>()
        val outerInstances = HashSet<FirClassSymbol<*>>()
        var rebinds = false

        override fun visitElement(element: FirElement) {
            when (element) {
                is FirTypeParameter -> ownTypeParameters += element.symbol.name
                is FirThisReceiverExpression -> if (!element.isImplicit) rebinds = true
                is FirSuperReceiverExpression -> rebinds = true
                is FirQualifiedAccessExpression -> access(element)
                is FirResolvedQualifier -> writtenIn(element.source)
                is FirResolvedTypeRef -> writtenIn(element.source)
                else -> Unit
            }
            element.acceptChildren(this)
        }

        private fun access(access: FirQualifiedAccessExpression) {
            (access.dispatchReceiver as? FirThisReceiverExpression)?.takeIf { it.isImplicit }?.let { receiver ->
                when (val bound = receiver.boundSymbol()) {
                    null -> rebinds = true
                    is FirClassSymbol<*> -> if (bound !in inside && bound.classKind != ClassKind.OBJECT) outerInstances += bound
                    else -> if (!bound.isInside()) rebinds = true
                }
            }
            (access.extensionReceiver as? FirThisReceiverExpression)?.takeIf { it.isImplicit }?.let { receiver ->
                if (receiver.boundSymbol()?.isInside() != true) rebinds = true
            }
            val symbol = access.calleeReference.toResolvedCallableSymbol() ?: return
            if (symbol is FirConstructorSymbol) {
                writtenIn(access.calleeReference.source)
                return
            }
            if (symbol is FirValueParameterSymbol || symbol is FirBackingFieldSymbol || symbol.visibility == Visibilities.Local || symbol in inside) return
            if (symbol.name.isSpecial) return
            if (access.explicitReceiver == null) {
                bare += symbol.name
                identifiersIn(access.calleeReference.source).forEach(bare::add)
            } else {
                qualified += symbol.name
            }
        }

        private fun FirThisReceiverExpression.boundSymbol(): FirBasedSymbol<*>? = calleeReference.boundSymbol

        private fun FirBasedSymbol<*>.isInside(): Boolean =
            this in inside || (this as? FirReceiverParameterSymbol)?.containingDeclarationSymbol in inside

        private fun writtenIn(source: KtSourceElement?) {
            if (source == null || source.kind is KtFakeSourceElementKind) return
            identifiersIn(source).forEach(written::add)
        }

        private fun identifiersIn(source: KtSourceElement?): List<Name> {
            val text = source?.takeIf { it.kind !is KtFakeSourceElementKind }?.text ?: return emptyList()
            return IDENTIFIER.findAll(text).map { Name.identifier(it.value.removeSurrounding("`")) }.toList()
        }

        companion object {
            private val IDENTIFIER = Regex("""`[^`]+`|[\p{L}_][\p{L}\p{N}_]*""")

            fun of(declaration: FirDeclaration): NamesUsed {
                val inside = HashSet<FirBasedSymbol<*>>()
                declaration.accept(object : FirVisitorVoid() {
                    override fun visitElement(element: FirElement) {
                        if (element is FirDeclaration) inside += element.symbol
                        element.acceptChildren(this)
                    }
                })
                return NamesUsed(inside).also { declaration.accept(it) }
            }
        }
    }
}
