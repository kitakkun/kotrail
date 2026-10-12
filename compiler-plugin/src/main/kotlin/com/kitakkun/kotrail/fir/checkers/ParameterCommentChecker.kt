package com.kitakkun.kotrail.fir.checkers

import com.kitakkun.kotrail.KotrailRule
import com.kitakkun.kotrail.comments.Comment
import com.kitakkun.kotrail.comments.CommentKind
import com.kitakkun.kotrail.comments.CommentScanner
import com.kitakkun.kotrail.fir.KotrailDiagnostics
import com.kitakkun.kotrail.fir.kotrailConfig
import com.kitakkun.kotrail.fir.reportKotrail
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirFileChecker
import org.jetbrains.kotlin.fir.correspondingProperty
import org.jetbrains.kotlin.fir.declarations.FirAnonymousFunction
import org.jetbrains.kotlin.fir.declarations.FirConstructor
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirFunction
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.expressions.FirAnnotation
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.text

/**
 * Reports a comment written inside a function's or constructor's parameter list:
 *
 * ```kotlin
 * fun connect(
 *     host: String,
 *     retries: Int, // how many times to retry before giving up
 * )
 * ```
 *
 * A comment between parameters is invisible where the parameter is used: the IDE's signature
 * help and the generated documentation show KDoc, not this. It is also loosely attached, so a
 * reordering or a removed parameter leaves it describing the wrong one. `@param retries` in
 * the function's KDoc says the same thing where it is read and stays bound to the name.
 *
 * KDoc right before a `val` or `var` of a primary constructor is the exception: it is the
 * property's KDoc, which the IDE and the generated documentation show, and it moves with the
 * property. Right before means that only whitespace lies between the comment and the
 * parameter, whose annotations and modifiers belong to it. Any other comment on such a
 * parameter, and KDoc on any other parameter, is reported.
 *
 * The reason of a suppression on a parameter is the other exception: a comment that suppressReason
 * takes as the written reason of a `@Suppress` on one of the list's parameters, on the
 * annotation's line or right above it ([SuppressReasonChecker.reasonLines]), while that rule is
 * on. Otherwise the two rules could not both be satisfied short of moving the suppression to the
 * whole function. The tag of the parameter in the KDoc, which suppressReason takes as well, keeps
 * the reason out of the list altogether.
 *
 * Comments are not part of FIR, so the file text is scanned for them and each is matched
 * against the parameter lists of the file's declared functions, constructors (the primary one
 * included), and anonymous functions written with `fun`. Lambda parameters are left alone, and
 * so is an empty list: its parentheses are found from the parameters' own source ranges, since
 * the plugin keeps clear of the platform's syntax tree classes.
 */
object ParameterCommentChecker : FirFileChecker(MppCheckerKind.Common) {
    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirFile) {
        if (!context.session.kotrailConfig.isEnabled(KotrailRule.NO_PARAMETER_COMMENTS)) return
        val source = declaration.source ?: return
        val text = source.text ?: return
        val comments = CommentScanner.scan(text)
        if (comments.isEmpty()) return

        val collector = ParameterListCollector(text, comments).also { declaration.accept(it) }
        val lists = collector.ranges
        if (lists.isEmpty()) return
        val anchor = CommentRangeAnchor(source, text, comments)
        val newlines by lazy { text.indices.filter { text[it] == '\n' } }
        fun lineOf(offset: Int): Int = newlines.binarySearch(offset).let { if (it >= 0) it else -it - 1 }
        val reasons = HashMap<ParameterList, List<IntRange>>()
        for (comment in comments) {
            val list = lists.firstOrNull { comment.startOffset >= it.first && comment.endOffset <= it.last } ?: continue
            if (comment.kind == CommentKind.KDOC && collector.documentsProperty(comment)) continue
            val lines = lineOf(comment.startOffset)..lineOf(comment.endOffset - 1)
            val reasonLines = reasons.getOrPut(list) { SuppressReasonChecker.reasonLines(list.annotations, text) }
            if (reasonLines.any { it.first <= lines.last && lines.first <= it.last }) continue
            val range = anchor.elementFor(comment.startOffset, comment.endOffset) ?: continue
            reportKotrail(range, KotrailDiagnostics.COMMENT_IN_PARAMETER_LIST, list.name)
        }
    }

    /** A parameter list from its `(` at [first] to past its `)` at [last], with the annotations written on its parameters. */
    private class ParameterList(val name: String, val first: Int, val last: Int, val annotations: List<FirAnnotation>)

    /**
     * The character ranges of every declared function's parameter list, with the function's name
     * for the message. A list runs from the `(` before its first parameter to the `)` after its
     * last, found by stepping over whitespace, commas, and comments from the parameters' sources.
     */
    private class ParameterListCollector(private val text: CharSequence, private val comments: List<Comment>) : FirVisitorVoid() {
        val ranges = mutableListOf<ParameterList>()
        private val commentEnds = comments.associateBy { it.endOffset }
        private val commentStarts = comments.associateBy { it.startOffset }

        /**
         * Where each `val` / `var` of a primary constructor begins: its first annotation, modifier
         * or keyword. The parameter's source can start earlier, at the KDoc the parser binds to it.
         */
        private val propertyStarts = HashSet<Int>()

        /** Whether [kdoc] is followed by nothing but whitespace up to a property declared in a primary constructor. */
        fun documentsProperty(kdoc: Comment): Boolean {
            var p = kdoc.endOffset
            while (p < text.length && text[p].isWhitespace()) p++
            return p in propertyStarts
        }

        override fun visitElement(element: FirElement) {
            element.acceptChildren(this)
        }

        override fun visitNamedFunction(namedFunction: FirNamedFunction) {
            collect(namedFunction, namedFunction.name.asString())
            namedFunction.acceptChildren(this)
        }

        override fun visitConstructor(constructor: FirConstructor) {
            collect(constructor, "the constructor")
            constructor.acceptChildren(this)
        }

        override fun visitAnonymousFunction(anonymousFunction: FirAnonymousFunction) {
            if (!anonymousFunction.isLambda) collect(anonymousFunction, "the anonymous function")
            anonymousFunction.acceptChildren(this)
        }

        private fun collect(function: FirFunction, name: String) {
            val source = function.source ?: return
            if (source.kind is KtFakeSourceElementKind) return
            val parameters = function.valueParameters.mapNotNull { it.source?.takeUnless { s -> s.kind is KtFakeSourceElementKind } }
            if (parameters.isEmpty()) return
            val open = openingParenthesisBefore(parameters.first().startOffset) ?: return
            val close = closingParenthesisAfter(parameters.last().endOffset) ?: return
            val annotations = function.valueParameters
                .flatMap { parameter -> parameter.annotations + parameter.correspondingProperty?.annotations.orEmpty() }
                .distinctBy { it.source?.startOffset }
            ranges += ParameterList(name, open, close + 1, annotations)
            for (parameter in function.valueParameters) {
                if (parameter.correspondingProperty == null) continue
                val parameterSource = parameter.source?.takeUnless { it.kind is KtFakeSourceElementKind } ?: continue
                propertyStarts += startAfterComments(parameterSource.startOffset)
            }
        }

        private fun startAfterComments(offset: Int): Int {
            var p = offset
            while (p < text.length) {
                p = when {
                    text[p].isWhitespace() -> p + 1
                    commentStarts[p] != null -> commentStarts.getValue(p).endOffset
                    else -> return p
                }
            }
            return p
        }

        private fun openingParenthesisBefore(offset: Int): Int? {
            var p = offset
            while (p > 0) {
                val c = text[p - 1]
                when {
                    c.isWhitespace() -> p--
                    commentEnds[p] != null -> p = commentEnds.getValue(p).startOffset
                    c == '(' -> return p - 1
                    else -> return null
                }
            }
            return null
        }

        private fun closingParenthesisAfter(offset: Int): Int? {
            var p = offset
            while (p < text.length) {
                val c = text[p]
                when {
                    c.isWhitespace() || c == ',' -> p++
                    commentStarts[p] != null -> p = commentStarts.getValue(p).endOffset
                    c == ')' -> return p
                    else -> return null
                }
            }
            return null
        }
    }
}
