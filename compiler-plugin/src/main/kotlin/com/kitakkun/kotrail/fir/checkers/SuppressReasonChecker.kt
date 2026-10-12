package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.KotrailRule
import com.kitakkun.kotrail.comments.SuppressedIds
import com.kitakkun.kotrail.comments.SuppressionReason
import com.kitakkun.kotrail.fir.DiagnosticIds
import com.kitakkun.kotrail.fir.FixEdit
import com.kitakkun.kotrail.fir.KotrailDiagnostics
import com.kitakkun.kotrail.fir.fix.FixBuilder
import com.kitakkun.kotrail.fir.kotrailConfig
import com.kitakkun.kotrail.fir.reportKotrail
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.descriptors.annotations.AnnotationUseSiteTarget
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirBasicDeclarationChecker
import org.jetbrains.kotlin.fir.analysis.checkers.expression.FirBasicExpressionChecker
import org.jetbrains.kotlin.fir.correspondingProperty
import org.jetbrains.kotlin.fir.declarations.FirDeclaration
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirProperty
import org.jetbrains.kotlin.fir.declarations.FirValueParameter
import org.jetbrains.kotlin.fir.declarations.toAnnotationClassIdSafe
import org.jetbrains.kotlin.fir.expressions.FirAnnotation
import org.jetbrains.kotlin.fir.expressions.FirAnnotationCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirStatement
import org.jetbrains.kotlin.fir.symbols.impl.FirClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirConstructorSymbol
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.text
import org.jetbrains.kotlin.types.ConstantValueKind

/**
 * Reports a suppression annotation that carries no written reason:
 *
 * ```kotlin
 * @Suppress("KOTRAIL_CATCH_TOO_BROAD")                       // reported
 * fun poll() { ... }
 *
 * // The SDK throws its own base type; anything else here is a bug in the SDK.
 * @Suppress("KOTRAIL_CATCH_TOO_BROAD")                       // fine
 * fun poll() { ... }
 *
 * @Suppress("UNCHECKED_CAST") // the map is built above with String keys   // fine
 *
 * @Suppress("DEPRECATION") legacy()                         // reported: a statement owes one too
 *
 * @Suppress("unused")                                       // fine: exempt
 * ```
 *
 * A suppression silences a check for every later reader, who then has to guess why; the reason
 * belongs next to the annotation. The annotations checked are `suppressReason.annotations`
 * (`kotlin.Suppress` and `android.annotation.SuppressLint`), on any declaration and on the file
 * ([Declarations]), and on a statement or an expression ([Statements]). Every suppression owes a
 * reason (`suppressReason.ids` is `*`) except those whose ids all match `suppressReason.exemptIds`
 * (`unused`, `UNUSED`, `UNUSED_*`: a member invoked through a framework carries
 * `@Suppress("unused")` for a reason that is always the same); an annotation that mixes an exempt
 * id with another is checked, as decided by [SuppressedIds]. Whether a reason is there is decided
 * from the file's text by [SuppressionReason]: a comment on the annotation's line or the line
 * above, or a comment above the group of annotated declarations it belongs to.
 *
 * A suppression on a value parameter, or on a property declared in a primary constructor, also
 * takes the text of the parameter's tag in the KDoc of the declaration around it, which keeps the
 * reason out of the parameter list: `@param timeoutMillis the SDK takes milliseconds` in the KDoc
 * of the function or constructor, and in the KDoc of the class for a parameter of the primary
 * constructor, where `@property <name>` documents a property as well. A comment inside the
 * parameter list that this rule takes as the reason is not reported by [ParameterCommentChecker]
 * ([reasonLines]).
 *
 * A `@Suppress` id that starts with `KOTRAIL_` and names no current diagnostic is reported as
 * well ([reportNonCurrentIds]), wherever the annotation is and whatever the settings above say:
 *
 * ```kotlin
 * @Suppress("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER")   // renamed: still suppresses; a warning, fixed to the new id
 * @Suppress("KOTRAIL_FIRE_AND_FORGET_LAUNCH")        // removed: suppresses nothing; a warning, fixed by deleting it
 * @Suppress("KOTRAIL_MUTATED_OUTSIDE_OWNR")          // unknown: suppresses nothing; did you mean 'KOTRAIL_MUTATED_OUTSIDE_OWNER'?
 * @Suppress("UNCHECKED_CAST")                        // fine: not Kotrail's
 * ```
 */
object SuppressReasonChecker {
    private val STRING_LITERAL = Regex("\"([^\"\\\\]*)\"")

    /** Suppressions on a declaration, a local one and a lambda included, and on the file. */
    object Declarations : FirBasicDeclarationChecker(MppCheckerKind.Common) {
        context(context: CheckerContext, reporter: DiagnosticReporter)
        override fun check(declaration: FirDeclaration) {
            if (declaration.annotations.isEmpty()) return
            if (!context.session.kotrailConfig.isEnabled(KotrailRule.SUPPRESS_REASON)) return
            val source = declaration.source ?: return
            val kind = source.kind
            // A property made from a constructor parameter shares the parameter's annotations, and
            // a default accessor holds the `@get:` / `@set:` annotations written on its property:
            // on those, only the targeted annotations are their own.
            val onlyTargeted = kind is KtFakeSourceElementKind.PropertyFromParameter || kind is KtFakeSourceElementKind.DefaultAccessor
            if (kind is KtFakeSourceElementKind && !onlyTargeted) return
            val file = (declaration as? FirFile)?.source ?: context.containingFileSymbol?.source ?: return
            val text = file.text ?: return
            val own = declaration.annotations.filter { annotation ->
                val target = annotation.useSiteTarget
                !onlyTargeted || (target != null && target != AnnotationUseSiteTarget.CONSTRUCTOR_PARAMETER)
            }
            reportNonCurrentIds(own, file)
            reportWithoutReason(own, text) { isDocumentedByTag(declaration, text) }
        }

        /**
         * Whether [declaration], a value parameter or a property declared in a primary
         * constructor, has text under its tag in the KDoc of the declaration around it:
         * `@param <name>` in the KDoc of its function or constructor, of the class for a primary
         * constructor, where `@property <name>` documents a property as well.
         */
        context(context: CheckerContext)
        private fun isDocumentedByTag(declaration: FirDeclaration, text: CharSequence): Boolean {
            val parameter = declaration.source ?: return false
            val (name, owner, tags) = when (declaration) {
                is FirValueParameter -> {
                    val function = declaration.containingDeclarationSymbol
                    if ((function as? FirConstructorSymbol)?.isPrimary == true) {
                        val tags = if (declaration.correspondingProperty != null) PROPERTY_TAGS else PARAMETER_TAGS
                        Triple(declaration.name, context.containingDeclarations.lastOrNull { it is FirClassSymbol<*> }, tags)
                    } else {
                        Triple(declaration.name, function, PARAMETER_TAGS)
                    }
                }
                is FirProperty -> {
                    if (parameter.kind != KtFakeSourceElementKind.PropertyFromParameter) return false
                    Triple(declaration.name, context.containingDeclarations.lastOrNull { it is FirClassSymbol<*> }, PROPERTY_TAGS)
                }
                else -> return false
            }
            val start = owner?.source?.startOffset?.takeIf { it < parameter.startOffset } ?: return false
            return SuppressionReason.hasTagReason(text, start, parameter.startOffset, tags, name.asString())
        }
    }

    private val PARAMETER_TAGS = setOf("param")
    private val PROPERTY_TAGS = setOf("param", "property")

    /**
     * Suppressions written on a statement or an expression: `@Suppress("DEPRECATION") legacy()`,
     * `@Suppress("UNCHECKED_CAST") (raw as List<T>).first()`, an annotated assignment, an
     * annotated block (`if (ready) @Suppress("DEPRECATION") { ... }`). The raw FIR builder puts
     * the annotations of an annotated expression on the expression itself. An annotated lambda's
     * annotations are its anonymous function's, and a local property's are the property's, not
     * its initializer's: both are declarations, which [Declarations] checks.
     */
    object Statements : FirBasicExpressionChecker(MppCheckerKind.Common) {
        context(context: CheckerContext, reporter: DiagnosticReporter)
        override fun check(expression: FirStatement) {
            if (expression.annotations.isEmpty()) return
            if (!context.session.kotrailConfig.isEnabled(KotrailRule.SUPPRESS_REASON)) return
            val file = context.containingFileSymbol?.source ?: return
            val text = file.text ?: return
            // An augmented assignment desugars into an assignment around its operator call (`count
            // += x`), inside a block when it has a receiver (`holder.total += x`), and each of them
            // carries the annotations written on the statement: the outermost reports them.
            val enclosing = context.annotationContainers.filter { it !== expression }
            val own = expression.annotations.filter { annotation ->
                val start = annotation.source?.startOffset
                enclosing.none { container -> container.annotations.any { it.source?.startOffset == start } }
            }
            reportNonCurrentIds(own, file)
            reportWithoutReason(own, text) { false }
        }
    }

    /**
     * The lines of [text], 0-based, that hold the written reason of each annotation among
     * [annotations] that owes one, as this rule finds it ([SuppressionReason.reasonLines]); none
     * while the rule is off. The comments on them are what the rule asks for, so a rule that
     * reports comments leaves them alone.
     */
    context(context: CheckerContext)
    internal fun reasonLines(annotations: List<FirAnnotation>, text: CharSequence): List<IntRange> {
        if (annotations.isEmpty() || !context.session.kotrailConfig.isEnabled(KotrailRule.SUPPRESS_REASON)) return emptyList()
        val checked = checked(context.session)
        return annotations.mapNotNull { annotation ->
            val at = annotation.source?.takeIf { checked.matches(annotation, context.session) } ?: return@mapNotNull null
            SuppressionReason.reasonLines(text, at.startOffset, at.endOffset, checked::lineCarriesOne)
        }
    }

    /**
     * Reports each `KOTRAIL_` id among the arguments of a `@Suppress` in [annotations] that names
     * no current diagnostic ([DiagnosticIds]): one that was renamed, with a fix that writes the
     * new id; one that was removed, with a fix that deletes it from [file] where the edit is clean
     * ([removal]); and one that names nothing, with the current ids close to it, and a fix when
     * exactly one is. The compiler reads the ids in upper case, and so does this check. Ids
     * without the prefix belong to the compiler and to other tools.
     */
    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun reportNonCurrentIds(annotations: List<FirAnnotation>, file: KtSourceElement) {
        val builder by lazy(LazyThreadSafetyMode.NONE) { FixBuilder.over(file) }
        for (annotation in annotations) {
            val at = annotation.source ?: continue
            if (at.kind is KtFakeSourceElementKind && at.kind !is KtFakeSourceElementKind.FromUseSiteTarget) continue
            if (annotation.toAnnotationClassIdSafe(context.session) != StandardClassIds.Annotations.Suppress) continue
            for (literal in stringLiterals(annotation)) {
                val written = literal.value as? String ?: continue
                val id = written.uppercase()
                if (!id.startsWith(KotrailDiagnostics.PREFIX) || id in DiagnosticIds.current) continue
                val source = literal.source ?: continue
                val renamed = DiagnosticIds.renamedTo(id)
                if (renamed != null) {
                    reportKotrail(source, KotrailDiagnostics.SUPPRESS_RENAMED_ID, written, renamed, listOf(FixBuilder.replace(source, "\"$renamed\"")))
                    continue
                }
                if (DiagnosticIds.isRemoved(id)) {
                    reportKotrail(source, KotrailDiagnostics.SUPPRESS_REMOVED_ID, written, listOfNotNull(builder?.removal(source, at)))
                    continue
                }
                val close = DiagnosticIds.closeTo(id)
                val rest = if (close.isEmpty()) "." else close.joinToString(" or ", prefix = "; did you mean ", postfix = "?") { "'$it'" }
                val fix = close.singleOrNull()?.let { listOf(FixBuilder.replace(source, "\"$it\"")) }.orEmpty()
                reportKotrail(source, KotrailDiagnostics.SUPPRESS_UNKNOWN_ID, written, rest, fix)
            }
        }
    }

    /**
     * The edit that takes the id [literal] out of [annotation], or `null` when it would not leave
     * clean code: the string with the comma after it and the blanks up to the next argument, else
     * with the comma before it; the whole annotation when the string is all there is between its
     * parentheses ([annotationRemoval]). Only blanks may stand between the string and that comma
     * or parenthesis, so an argument list with a comment there gets no fix.
     */
    private fun FixBuilder.removal(literal: KtSourceElement, annotation: KtSourceElement): FixEdit? {
        val before = previousSignificantEnd(literal.startOffset)
        val after = nextSignificantStart(literal.endOffset)
        val next = if (charAt(after) == ',') nextSignificantStart(after + 1) else after
        val lastArgument = charAt(next) == ')'
        return when {
            charAt(after) == ',' && !lastArgument -> replaceRange(literal.startOffset, next, "")
            charAt(before - 1) == ',' -> replaceRange(before - 1, literal.endOffset, "")
            charAt(before - 1) == '(' && lastArgument && next == annotation.endOffset - 1 -> annotationRemoval(annotation)
            else -> null
        }
    }

    /**
     * The edit that deletes [annotation]: with its line when it stands alone on it; with the blanks
     * after it when a comment or code follows on its line, so a comment takes its place; with the
     * blanks before it when code precedes it and nothing follows. `null` when code precedes it and
     * a comment follows, which would end up describing that code.
     */
    private fun FixBuilder.annotationRemoval(annotation: KtSourceElement): FixEdit? {
        val lineStart = indentStart(annotation.startOffset)
        val opensLine = charAt(lineStart - 1).let { it == null || it == '\n' }
        var end = annotation.endOffset
        while (charAt(end) == ' ' || charAt(end) == '\t') end++
        val endsLine = charAt(end).let { it == null || it == '\n' }
        val comment = charAt(end) == '/' && (charAt(end + 1) == '/' || charAt(end + 1) == '*')
        return when {
            opensLine && endsLine -> replaceRange(lineStart, if (charAt(end) == '\n') end + 1 else end, "")
            endsLine -> replaceRange(lineStart, annotation.endOffset, "")
            opensLine || !comment -> replaceRange(annotation.startOffset, end, "")
            else -> null
        }
    }

    /** The file offset of the first character at or after [offset] that is not whitespace. */
    private fun FixBuilder.nextSignificantStart(offset: Int): Int {
        var index = offset
        while (charAt(index)?.isWhitespace() == true) index++
        return index
    }

    /**
     * Reports each of [annotations] that owes a reason and has none. [documented] says whether a
     * KDoc tag gives the declaration's suppressions their reason; it is asked only when one lacks
     * a comment.
     */
    context(context: CheckerContext, reporter: DiagnosticReporter)
    private fun reportWithoutReason(annotations: List<FirAnnotation>, text: CharSequence, documented: () -> Boolean) {
        if (annotations.isEmpty()) return
        val checked = checked(context.session)
        val byTag by lazy(documented)
        for (annotation in annotations) {
            val at = annotation.source ?: continue
            // A `@get:` annotation reaches the accessor as a copy with a fake source that keeps the
            // written offsets.
            if (at.kind is KtFakeSourceElementKind && at.kind !is KtFakeSourceElementKind.FromUseSiteTarget) continue
            if (!checked.matches(annotation, context.session)) continue
            if (SuppressionReason.hasReason(text, at.startOffset, at.endOffset, checked::lineCarriesOne) || byTag) continue
            val written = at.text?.toString()?.replace(Regex("\\s+"), " ") ?: continue
            reportKotrail(at, KotrailDiagnostics.SUPPRESS_WITHOUT_REASON, written)
        }
    }

    private fun checked(session: FirSession): Checked {
        val settings = session.kotrailConfig.suppressReason
        return Checked(settings.annotations, SuppressedIds(settings.ids, settings.exemptIds))
    }

    /** The configured annotations and ids, with the two ways of recognizing them: on a FIR annotation and on a line of text. */
    private class Checked(annotations: List<String>, private val ids: SuppressedIds) {
        private val classIds = annotations.map { ClassId.topLevel(FqName(it)) }.toSet()
        private val shortNames = annotations.map { it.substringAfterLast('.') }.toSet()
        private val onLine = Regex("@(?:\\w+:)?(?:[\\w.]+\\.)?(?:" + shortNames.joinToString("|") { Regex.escape(it) } + ")\\b")

        fun matches(annotation: FirAnnotation, session: FirSession): Boolean {
            val classId = annotation.toAnnotationClassIdSafe(session)
            val named = if (classId != null) classId in classIds else annotation.shortName() in shortNames
            return named && ids.owesReason(stringArguments(annotation))
        }

        fun lineCarriesOne(line: String): Boolean =
            onLine.containsMatchIn(line) && ids.owesReason(STRING_LITERAL.findAll(line).map { it.groupValues[1] }.toList())

        /** An annotation the compiler could not resolve (a platform annotation missing from the classpath) is known by its written name. */
        private fun FirAnnotation.shortName(): String? =
            annotationTypeRef.source?.text?.toString()?.substringAfterLast('.')?.substringBefore('<')?.trim()

        private fun stringArguments(annotation: FirAnnotation): List<String> = stringLiterals(annotation).map { it.value.toString() }
    }

    /** The string literals among the arguments of [annotation], a vararg's and an array's elements included. */
    private fun stringLiterals(annotation: FirAnnotation): List<FirLiteralExpression> {
        val found = mutableListOf<FirLiteralExpression>()
        val collector = object : FirVisitorVoid() {
            override fun visitElement(element: FirElement) {
                if (element is FirLiteralExpression && element.kind == ConstantValueKind.String) found += element
                element.acceptChildren(this)
            }
        }
        for (argument in annotation.argumentMapping.mapping.values) argument.accept(collector)
        if (found.isEmpty() && annotation is FirAnnotationCall) for (argument in annotation.argumentList.arguments) argument.accept(collector)
        return found
    }
}
