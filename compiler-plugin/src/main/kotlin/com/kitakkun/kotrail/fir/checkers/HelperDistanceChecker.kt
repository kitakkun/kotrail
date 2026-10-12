@file:OptIn(DirectDeclarationsAccess::class)

package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.KotrailNarrativeOrder
import com.kitakkun.kotrail.fir.FixEdit
import com.kitakkun.kotrail.fir.HelperDistance
import com.kitakkun.kotrail.fir.KotrailDiagnostics
import com.kitakkun.kotrail.fir.TunableDiagnostic3
import com.kitakkun.kotrail.fir.fix.FixBuilder
import com.kitakkun.kotrail.fir.reportKotrail
import com.kitakkun.kotrail.fir.reportingAt
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.Visibilities
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.declarations.DirectDeclarationsAccess
import org.jetbrains.kotlin.fir.declarations.FirAnonymousInitializer
import org.jetbrains.kotlin.fir.declarations.FirCallableDeclaration
import org.jetbrains.kotlin.fir.declarations.FirConstructor
import org.jetbrains.kotlin.fir.declarations.FirDeclaration
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.declarations.FirProperty
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.declarations.utils.isCompanion
import org.jetbrains.kotlin.fir.declarations.utils.isOverride
import org.jetbrains.kotlin.fir.declarations.utils.visibility
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.coneTypeOrNull
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.text

/**
 * The distance check of narrativeOrder: reports a private helper that sits far from its only
 * caller, with mostly unrelated code between the two (`KOTRAIL_HELPER_FAR_FROM_CALLER`, see
 * [HelperDistance.farFromCaller]). Run by [NarrativeOrderChecker] over its walk of the file.
 *
 * The helper is reported only when its caller reads as code a reader follows: a function, or a
 * property with an accessor body; a class header, an `init` block or a property initializer is
 * left alone. When the two are siblings (both top-level, or both members of one class body), the
 * fix moves a helper below its caller right after it, the way the order check's fix does, and a
 * private top-level property above its caller right before it; a helper property whose
 * initializer or delegate reads another top-level property of the file keeps its place, since
 * moving it would change the order in which the two are initialized. A far run of helpers with
 * the same caller, written one after another, is reported once, on its first member, and its fix
 * moves the whole run as a block. Either fix takes along the private functions that only the
 * moved helpers call, when the move would leave them above their caller or apart from it, with
 * unrelated code between ([HelperDistance.movedTogether]).
 *
 * A top-level helper whose only caller is a member of a class is reported instead as
 * `KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS`: top-level declarations sit only above or below the class,
 * so a long class makes it far whatever its place, and it belongs inside the class, a function as
 * a private member right after its caller, a property in the class or its companion object. The
 * fix moves it there when that keeps the meaning of every name the moved code uses
 * ([ClassMove]). A private function of a class whose only caller is a member of a class nested in
 * it, at any depth, is reported the same way, as belonging in that nested class. A top-level
 * extension, a function or a property, with a caller in a class is not reported at all: it means
 * something for its receiver alone and belongs at the top level, where the class's length keeps it
 * far.
 *
 * The declarations measured are functions and properties, at the top level and in classes and
 * objects at any nesting, and every class of the file, whose "body" is its header (through the
 * primary constructor) and its `init` blocks: a constructor call leads there. Every one also
 * carries the class that declares it, whether it is a companion object or any `object`, and
 * whether it is private. A property also carries whether it is a constant ([ConstantValues]: a
 * `const val`, or a `val` built only from constants, `16.dp` or a table of enum entries), and a
 * function the lines of the same-file class it returns, if any: both exempt the helper.
 */
internal object HelperDistanceChecker {
    /**
     * The model of [file] with the sites of its members, the placements [settings] keep on purpose
     * marked, or `null` when the file's text is not at hand.
     */
    fun collect(file: FirFile, uses: DeclarationUses, settings: KotrailNarrativeOrder): Collector? =
        file.source?.text?.toString()?.let { Collector(uses, it, settings) }

    /**
     * The sources a fix moves when it moves the declarations [keys] next to [anchor], right after
     * it or, with [before], right before it: theirs, then those of the functions that move along
     * ([HelperDistance.movedTogether]), every member of a family among them. `null` when one of
     * [keys] is not in [collected], as a member of a local class is not.
     */
    fun movedSources(
        collected: Collector,
        keys: List<Any>,
        anchor: KtSourceElement,
        before: Boolean,
        maxCallerDistance: Int,
        maxHelperNoise: Int,
    ): List<KtSourceElement>? {
        val moved = keys.map { collected.byKey[it] ?: return null }
        val group = HelperDistance.movedTogether(moved, collected.linesOf(anchor), before, collected.byKey, maxCallerDistance, maxHelperNoise)
        return group.flatMap { member -> collected.unitSites(member.key).ifEmpty { return null }.map { it.declaration.source ?: return null } }
    }

    context(context: CheckerContext, reporter: DiagnosticReporter)
    fun check(file: FirFile, collected: Collector, settings: KotrailNarrativeOrder) {
        val members = collected.byKey
        val found = members.mapNotNull { (key, member) ->
            val unit = collected.unitSites(key).ifEmpty { return@mapNotNull null }
            if (unit.any { it.declaration.isOverride }) return@mapNotNull null
            val far = HelperDistance.farFromCaller(member, members, settings.maxCallerDistance, settings.maxHelperNoise) ?: return@mapNotNull null
            val caller = collected.sites[far.caller.key]?.takeIf { it.readsAsCode } ?: return@mapNotNull null
            if (unit.all { it.isTopLevelExtension() } && caller.enclosing.isNotEmpty()) return@mapNotNull null
            FarSite(unit.first(), member, far, caller)
        }
        for (run in runsOf(found, members)) reportRun(file, run, collected, settings)
    }

    /**
     * Reports [run], far helpers of one caller written one after another, once, on its first
     * member: `'homeIcon'`, `the run of 'homeIcon' and the 3 helpers after it`, or a family,
     * `the family 'as*' of 'asTrimmed' and the helper after it`, at the distance of the member
     * nearest the caller. The fix moves the whole run, in its order, and the functions that move
     * along with it.
     */
    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun reportRun(file: FirFile, run: List<FarSite>, collected: Collector, settings: KotrailNarrativeOrder) {
        val first = run.first()
        val helper = first.site
        val caller = first.caller
        val helperSources = run.flatMap { far -> collected.unitSites(far.member.key).map { it.declaration.source ?: return } }
        val callerSource = caller.declaration.source ?: return
        val name = "'${helper.declaration.symbol.name.asString()}'"
        val family = collected.familyOf(first.member.key)
        val others = helperSources.size - 1
        val helpers = when {
            run.size == 1 && family != null -> family.describe()
            others == 0 -> name
            others == 1 -> "the run of $name and the helper after it"
            else -> "the run of $name and the $others helpers after it"
        }
        val site = helper.enclosing + helper.declaration
        val callerName = caller.declaration.symbol.name.asString()
        val callerClass = caller.enclosing.lastOrNull()
        if (callerClass != null && run.all { it.site.enclosing.encloses(caller.enclosing) }) {
            val className = callerClass.symbol.classId.relativeClassName.asString()
            val owner = helper.enclosing.lastOrNull()?.let { klass ->
                ", ${if (helperSources.size == 1) "a member" else "members"} of '${klass.symbol.classId.relativeClassName.asString()}'"
            }
            val destination = when {
                first.member.kind == HelperDistance.Kind.FUNCTION ->
                    "a private member of '$className' right after '$callerName', where the reader who follows the call finds it"
                callerClass.classKind == ClassKind.OBJECT ->
                    "a private property of '$className', where the reader of '$callerName' finds it with the object"
                else -> "a private property of '$className' or of its companion object, where the reader of '$callerName' finds it with the class"
            }
            val fix = ClassMove.edits(file, collected, run.map { it.member.key }, caller)
            report(site, helperSources.first(), KotrailDiagnostics.HELPER_OUTSIDE_CALLER_CLASS, helpers + owner.orEmpty(), "'$callerName' of '$className'", destination, fix)
            return
        }
        val container = helper.enclosing.lastOrNull()?.source ?: file.source
        fun moved(): List<KtSourceElement> =
            movedSources(collected, run.map { it.member.key }, callerSource, first.far.above, settings.maxCallerDistance, settings.maxHelperNoise)
                ?: helperSources
        val fix = when {
            run.any { !it.site.isSiblingOf(caller) || (it.site.declaration as? FirProperty)?.let(collected::keepsInitializationOrder) == false } -> emptyList()
            first.far.above -> FixBuilder.over(container)?.moveDeclarationsBefore(moved(), callerSource) ?: emptyList()
            else -> FixBuilder.over(container)?.moveDeclarationsAfter(moved(), callerSource) ?: emptyList()
        }
        val distance = run.minOf { it.far.distance }
        report(site, helperSources.first(), KotrailDiagnostics.HELPER_FAR_FROM_CALLER, helpers, callerName, distance.toString(), fix)
    }

    /** Reports [diagnostic] on [source] at [site], the helper last: what it names, its caller, and the distance or where the helper belongs. */
    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun report(
        site: List<FirDeclaration>,
        source: KtSourceElement,
        diagnostic: TunableDiagnostic3<String, String, String>,
        helpers: String,
        caller: String,
        detail: String,
        fix: List<FixEdit>,
    ) {
        if (isSuppressedOn(site, diagnostic.baseName, diagnostic.rule)) return
        reportingAt(site) { reportKotrail(source, diagnostic, helpers, caller, detail, fix) }
    }

    /** A helper at [site], far from its only caller at [caller], with its member of the file's model. */
    private class FarSite(val site: Site, val member: HelperDistance.Member<Any>, val far: HelperDistance.FarHelper<Any>, val caller: Site)

    /**
     * [found] grouped in runs, each in source order: a helper joins the run of the declaration
     * right before it in the same container when that one is a far helper of the same caller,
     * and, unless the caller is in the same container, of the same kind: outside their caller's
     * class, functions and properties belong in different places in it.
     */
    private fun runsOf(found: List<FarSite>, members: Map<Any, HelperDistance.Member<Any>>): List<List<FarSite>> {
        val byKey = found.associateBy { it.member.key }
        val runOf = HashMap<Any, MutableList<FarSite>>()
        val runs = mutableListOf<MutableList<FarSite>>()
        for (helper in found.sortedBy { it.member.start }) {
            val previous = members.values
                .filter { it.owner == helper.member.owner && it.start < helper.member.start }
                .maxByOrNull { it.start }
                ?.let { byKey[it.key] }
                ?.takeIf { it.far.caller.key == helper.far.caller.key && (it.member.kind == helper.member.kind || helper.site.isSiblingOf(helper.caller)) }
            val run = previous?.let { runOf.getValue(it.member.key) } ?: mutableListOf<FarSite>().also(runs::add)
            run += helper
            runOf[helper.member.key] = run
        }
        return runs
    }

    /** Whether this is a top-level extension, a function or a property, which means something for its receiver alone. */
    private fun Site.isTopLevelExtension(): Boolean = enclosing.isEmpty() && declaration.receiverParameter != null

    /**
     * Whether a declaration these classes enclose, outermost first, sits around one [other]
     * encloses: in the file or in a class that holds the innermost class of [other].
     */
    private fun List<FirRegularClass>.encloses(other: List<FirRegularClass>): Boolean =
        size < other.size && indices.all { this[it] === other[it] }

    /** Whether both are top-level, or both members of the same class body: the only case the move keeps the meaning of. */
    private fun Site.isSiblingOf(other: Site): Boolean = enclosing.lastOrNull() === other.enclosing.lastOrNull()

    /**
     * A function or property of the file as a diagnostic needs it: the declaration, the classes
     * that enclose it (outermost first), and whether its body is code a reader follows into a
     * call, a function body or a property accessor, rather than an initializer.
     */
    class Site(val declaration: FirCallableDeclaration, val enclosing: List<FirRegularClass>, val readsAsCode: Boolean)

    /**
     * The members of the file's model, built from the containers that are not local, and their
     * sites. With [KotrailNarrativeOrder.keepExtensionsWithReceiver], an extension kept next to the
     * class of its receiver ([Placements.keptWithReceiver]) is placed by it. A family of
     * [KotrailNarrativeOrder.families] ([Placements.familiesOf]) is one member, keyed by its first
     * function: the lines of all of them, what any of them references, and every reference to one
     * of them a reference to it.
     */
    class Collector(val uses: DeclarationUses, text: String, settings: KotrailNarrativeOrder) {
        private val lines = LineIndex(text)
        private val members = mutableListOf<HelperDistance.Member<Any>>()
        val sites = LinkedHashMap<Any, Site>()

        /** The family of each function in one, by the key of its first member. */
        private val families = HashMap<Any, Placements.Family>()

        /** The key of the family each function in one belongs to, by the function's own. */
        private val unitKeys = HashMap<Any, Any>()

        private val containers = uses.containers.filter { !it.isLocal }

        /** The lines every class of the file spans, header to closing brace, by class. */
        private val classLines: Map<ClassId, IntRange> = containers
            .mapNotNull { container -> container.owner?.let { klass -> klass.source?.takeIf { it.isReal() }?.let { klass.symbol.classId to lines.of(it) } } }
            .toMap()

        init {
            for (container in containers) {
                val enclosing = container.enclosing.filterIsInstance<FirRegularClass>()
                container.owner?.let(::addClass)
                val ordered = Placements.ordered(container.declarations)
                val kept = if (settings.keepExtensionsWithReceiver) Placements.keptWithReceiver(ordered) else emptySet()
                for (family in Placements.familiesOf(ordered, settings.families, kept)) {
                    val key = family.members.first().symbol
                    families[key] = family
                    for (member in family.members) unitKeys[member.symbol] = key
                }
                for (declaration in container.declarations) {
                    when (declaration) {
                        is FirNamedFunction -> addFunction(declaration, enclosing, placedByReceiver = declaration in kept)
                        is FirProperty -> addProperty(declaration, enclosing, placedByReceiver = declaration in kept)
                        else -> Unit
                    }
                }
            }
        }

        val byKey: Map<Any, HelperDistance.Member<Any>> = units()

        /** The lines [source] spans in the file, 1-based. */
        fun linesOf(source: KtSourceElement): IntRange = lines.of(source)

        /** The family whose member of the model [key] is, or `null` for a declaration in none. */
        fun familyOf(key: Any): Placements.Family? = families[key]

        /** The sites of the member of the model [key]: every function of a family, in source order; none for a class. */
        fun unitSites(key: Any): List<Site> =
            families[key]?.members?.mapNotNull { sites[it.symbol] } ?: listOfNotNull(sites[key])

        /** [members] with each family as one member, and the references to a function of a family turned into references to the family. */
        private fun units(): Map<Any, HelperDistance.Member<Any>> {
            val units = LinkedHashMap<Any, HelperDistance.Member<Any>>()
            for (member in members) {
                val key = unitKeys[member.key] ?: member.key
                val references = member.references.mapTo(HashSet()) { unitKeys[it] ?: it }
                val joined = units[key]
                units[key] = HelperDistance.Member(
                    key, joined?.ranges.orEmpty() + member.ranges, joined?.references.orEmpty() + references, member.kind, member.owner,
                    member.companionOf, member.isObject, member.isPrivate, member.isConstant, joined?.builds ?: member.builds,
                    member.placedByReceiver,
                )
            }
            return units
        }

        /**
         * Whether [property] can move without changing the order in which the file's top-level
         * properties are initialized: it has neither an initializer nor a delegate, so nothing to
         * initialize, or it reads no other top-level property of the file. Its own name, read in
         * its getter as a recursive extension does, and the properties of classes are no such
         * property.
         */
        fun keepsInitializationOrder(property: FirProperty): Boolean {
            if (property.initializer == null && property.delegate == null) return true
            val member = byKey[property.symbol] ?: return false
            return member.references.none { key -> key != member.key && byKey[key]?.let { it.kind == HelperDistance.Kind.PROPERTY && it.owner == null } == true }
        }

        /**
         * Whether a declaration the model leaves out uses [use]: a secondary constructor or an
         * enum entry of a class that is not local, code a move of [use] has to keep in reach.
         */
        fun isUsedOutsideModel(use: Any): Boolean = containers.any { container ->
            container.declarations.any { declaration ->
                declaration !is FirNamedFunction && declaration !is FirProperty && declaration !is FirRegularClass &&
                    declaration !is FirAnonymousInitializer && !(declaration is FirConstructor && declaration.isPrimary) &&
                    use in uses.of(declaration)
            }
        }

        private fun addFunction(function: FirNamedFunction, enclosing: List<FirRegularClass>, placedByReceiver: Boolean) {
            val source = function.source?.takeIf { it.isReal() } ?: return
            members += HelperDistance.Member(
                function.symbol, listOf(lines.of(source)), uses.of(function),
                HelperDistance.Kind.FUNCTION, enclosing.lastOrNull()?.symbol?.classId, companionOf = null, isObject = false,
                isPrivate = function.visibility == Visibilities.Private, isConstant = false,
                builds = function.returnTypeRef.coneTypeOrNull?.classId?.let(classLines::get), placedByReceiver = placedByReceiver,
            )
            sites[function.symbol] = Site(function, enclosing, readsAsCode = function.body != null)
        }

        private fun addProperty(property: FirProperty, enclosing: List<FirRegularClass>, placedByReceiver: Boolean) {
            val source = property.source ?: return
            val fromParameter = source.kind == KtFakeSourceElementKind.PropertyFromParameter
            if (source.kind is KtFakeSourceElementKind && !fromParameter) return
            members += HelperDistance.Member(
                property.symbol, listOf(lines.of(source)), if (fromParameter) emptySet() else uses.of(property),
                HelperDistance.Kind.PROPERTY, enclosing.lastOrNull()?.symbol?.classId, companionOf = null, isObject = false,
                isPrivate = property.visibility == Visibilities.Private, isConstant = !fromParameter && ConstantValues.isConstant(property), builds = null,
                placedByReceiver = placedByReceiver,
            )
            if (!fromParameter) sites[property.symbol] = Site(property, enclosing, readsAsCode = property.hasAccessorBody())
        }

        /** A class, whose lines are its header (through the primary constructor) and its `init` blocks. */
        private fun addClass(klass: FirRegularClass) {
            val source = klass.source?.takeIf { it.isReal() } ?: return
            val primary = klass.declarations.filterIsInstance<FirConstructor>().firstOrNull { it.isPrimary }
            val inits = klass.declarations.filterIsInstance<FirAnonymousInitializer>().filter { it.source.isReal() }
            val classStart = lines.of(source).first
            val headerEnd = primary?.source?.takeIf { it.isReal() }?.let { lines.of(it).last } ?: classStart
            val ranges = listOf(classStart..maxOf(classStart, headerEnd)) + inits.mapNotNull { init -> init.source?.let(lines::of) }
            val owner = klass.symbol.classId.outerClassId
            members += HelperDistance.Member(
                klass.symbol.classId, ranges, uses.headerOf(klass), HelperDistance.Kind.CLASS, owner,
                companionOf = owner.takeIf { klass.isCompanion },
                isObject = klass.classKind == ClassKind.OBJECT,
                isPrivate = klass.visibility == Visibilities.Private,
                isConstant = false, builds = null, placedByReceiver = false,
            )
        }

        private fun FirProperty.hasAccessorBody(): Boolean =
            getter?.takeIf { it.source.isReal() }?.body != null || setter?.takeIf { it.source.isReal() }?.body != null
    }

    private fun KtSourceElement?.isReal(): Boolean = this != null && kind !is KtFakeSourceElementKind

    /** 1-based line numbers of offsets in the file's text. */
    private class LineIndex(text: String) {
        private val starts: IntArray = buildList {
            add(0)
            text.forEachIndexed { index, c -> if (c == '\n') add(index + 1) }
        }.toIntArray()

        fun of(source: KtSourceElement): IntRange = line(source.startOffset)..line(maxOf(source.startOffset, source.endOffset - 1))

        private fun line(offset: Int): Int {
            val found = starts.binarySearch(offset)
            return if (found >= 0) found + 1 else -found - 1
        }
    }
}
