package com.kitakkun.kotrail.fir.fix

import com.kitakkun.kotrail.fir.FixEdit
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.expressions.FirExpression
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.expressions.FirLiteralExpression
import org.jetbrains.kotlin.fir.expressions.FirQualifiedAccessExpression
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.text

/**
 * Builds the [FixEdit]s of a diagnostic. A checker says what to replace, insert, delete or move;
 * the builder does the offset arithmetic, the line scanning and the text extraction.
 *
 * The edits that need no source text (replace or delete an element, insert before or after one)
 * are on the companion, so a checker that has no container text still produces them. The edits
 * that read the surrounding source (moving a line, scanning for the previous character) are on
 * an instance built with [over] from a container element whose text holds every offset the
 * checker will pass: the block, the call, the class body or the file. Offsets are always
 * absolute file offsets, as [KtSourceElement] reports them; the builder translates to and from
 * the container's text.
 */
class FixBuilder private constructor(
    /** The text of the container. */
    val text: String,
    /** The file offset of the first character of [text]. */
    private val base: Int,
) {
    /** The file offset of [index] into [text]. */
    fun offsetOf(index: Int): Int = base + index

    /** The character at file offset [offset], or `null` outside the container. */
    fun charAt(offset: Int): Char? = text.getOrNull(offset - base)

    /**
     * The file offset where the whitespace before [offset] on its line begins. For an element
     * that opens its line this is the start of the line, and [indentAt] is its indentation; for
     * one that follows other text on the line the scan stops at that text.
     */
    fun indentStart(offset: Int): Int {
        var index = offset - base
        while (index > 0 && text[index - 1] != '\n' && text[index - 1].isWhitespace()) index--
        return base + index
    }

    /** The whitespace between [indentStart] and [offset]: the indentation of an element that opens its line. */
    fun indentAt(offset: Int): String = text.substring(indentStart(offset) - base, offset - base)

    /**
     * The file offset right after the last non-whitespace character before [offset]: [offset]
     * itself when no whitespace precedes it, the container's start when only whitespace does.
     */
    fun previousSignificantEnd(offset: Int): Int {
        var index = offset - base
        while (index > 0 && text[index - 1].isWhitespace()) index--
        return base + index
    }

    /** The last non-whitespace character before [offset], or `null` when the container has none there. */
    fun previousSignificantChar(offset: Int): Char? = charAt(previousSignificantEnd(offset) - 1)

    /**
     * The file offset where the line of [offset] ends (its newline, or the end of the
     * container) when nothing but blanks and a line comment follow [offset] on it, else `null`.
     */
    private fun lineEndAfter(offset: Int): Int? {
        var index = offset - base
        while (index < text.length && (text[index] == ' ' || text[index] == '\t')) index++
        if (text.startsWith("//", index)) index = text.indexOf('\n', index).takeIf { it >= 0 } ?: text.length
        return if (index == text.length || text[index] == '\n') base + index else null
    }

    /** Whether [offset] is the start of a line. */
    private fun startsLine(offset: Int): Boolean = offset == base || charAt(offset - 1) == '\n'

    /** Replaces the characters from [startOffset] (inclusive) to [endOffset] (exclusive). */
    fun replaceRange(startOffset: Int, endOffset: Int, replacement: String): FixEdit = FixEdit(startOffset, endOffset, replacement)

    /** Replaces the first match of [regex] in the container's text, or `null` when it does not match. */
    fun replaceFirst(regex: Regex, replacement: String): FixEdit? =
        regex.find(text)?.let { match -> replaceRange(offsetOf(match.range.first), offsetOf(match.range.last + 1), replacement) }

    /**
     * Deletes the line of [source]: from the start of the indentation before it (see
     * [indentStart]) through the newline that ends it, when one follows directly.
     */
    fun deleteLines(source: KtSourceElement): FixEdit {
        val (start, end) = linesOf(source)
        return FixEdit(base + start, base + end, "")
    }

    /**
     * Deletes the lines of the declarations [sources] (see [deleteLines]) with the blank lines
     * that set them apart, so that their container reads as it would have without them.
     * Declarations with nothing but whitespace between them go as one run, one edit.
     *
     * A run that ends its container, with nothing but whitespace after it up to the closing
     * brace or the end of the file, takes every blank line above it and below it: no blank line
     * is left before the brace. Any other run takes one blank line: the one right above it when
     * there are blank lines on both sides, else the one right below it, if any. Taking the one
     * above makes the deletions of two neighbors, by two fixes of one round, touch rather than
     * overlap, so that both apply; they still overlap for the first two members of a class body,
     * where nothing but the opening brace is above the first.
     */
    private fun deleteDeclarations(sources: List<KtSourceElement>): List<FixEdit> {
        val runs = mutableListOf<Pair<Int, Int>>()
        for ((start, end) in sources.map(::linesOf).sortedBy { it.first }) {
            val last = runs.lastOrNull()
            if (last != null && text.substring(last.second, maxOf(last.second, start)).isBlank()) {
                runs[runs.lastIndex] = last.first to maxOf(last.second, end)
            } else {
                runs += start to end
            }
        }
        return runs.map { (start, end) -> deleteRun(start, end) }
    }

    /** Deletes the lines from [start] to [end] in [text], a run of [deleteDeclarations], with the blank lines it takes. */
    private fun deleteRun(start: Int, end: Int): FixEdit {
        val above = blankLinesAbove(start)
        val below = blankLineBelow(end)
        val next = (end until text.length).firstOrNull { !text[it].isWhitespace() }
        val (from, to) = when {
            next == null -> (above.firstOrNull() ?: start) to text.length
            text[next] == '}' -> (above.firstOrNull() ?: start) to maxOf(end, text.lastIndexOf('\n', next) + 1)
            above.isNotEmpty() && below != null -> above.last() to end
            else -> start to (below ?: end)
        }
        return FixEdit(base + from, base + to, "")
    }

    /** The indices in [text] where the lines of [source] start and end, past its newline (see [deleteLines]). */
    private fun linesOf(source: KtSourceElement): Pair<Int, Int> {
        val start = indentStart(source.startOffset) - base
        val end = source.endOffset - base
        return start to if (text.getOrNull(end) == '\n') end + 1 else end
    }

    /** The starts in [text] of the blank lines right above the line that starts at [lineStart], topmost first. */
    private fun blankLinesAbove(lineStart: Int): List<Int> {
        val starts = ArrayDeque<Int>()
        var end = lineStart
        while (end > 0 && text[end - 1] == '\n') {
            val start = text.lastIndexOf('\n', end - 2) + 1
            if (!text.substring(start, end - 1).isBlank()) break
            starts.addFirst(start)
            end = start
        }
        return starts
    }

    /** The end, past its newline, of the blank line that starts at [lineStart], or `null` when that line is not blank. */
    private fun blankLineBelow(lineStart: Int): Int? {
        var index = lineStart
        while (index < text.length && text[index] != '\n' && text[index].isWhitespace()) index++
        return if (text.getOrNull(index) == '\n') index + 1 else null
    }

    /**
     * Moves the statement [source] onto its own line right before [anchor], with the anchor's
     * indentation: the statement's line is deleted and its text inserted before the anchor.
     * Empty when the statement has no text.
     */
    fun moveBefore(source: KtSourceElement, anchor: KtSourceElement): List<FixEdit> {
        val moved = textOf(source) ?: return emptyList()
        return listOf(deleteLines(source), insertBefore(anchor, "$moved\n${indentAt(anchor.startOffset)}"))
    }

    /**
     * Moves the declaration [source] before [anchor], separated from it by a blank line and
     * indented like it: the declaration's lines are deleted with a blank line next to them (see
     * [deleteDeclarations]), and its text inserted before the anchor. Empty when the declaration
     * has no text.
     */
    fun moveDeclarationBefore(source: KtSourceElement, anchor: KtSourceElement): List<FixEdit> = moveDeclarationsBefore(listOf(source), anchor)

    /**
     * Moves the declarations [sources], in their order, before [anchor] as one block, like
     * [moveDeclarationBefore] does one: their lines are deleted with the blank lines that set
     * them apart (see [deleteDeclarations]), and their texts inserted before the anchor, each
     * followed by a blank line and the anchor's indentation, and re-indented to it
     * ([reindented]). Empty when one of them has no text or cannot be re-indented.
     */
    fun moveDeclarationsBefore(sources: List<KtSourceElement>, anchor: KtSourceElement): List<FixEdit> {
        val indent = indentAt(anchor.startOffset)
        val moved = sources.map { reindented(it, indent) ?: return emptyList() }
        return deleteDeclarations(sources) + insertBefore(anchor, moved.joinToString("") { "$it\n\n$indent" })
    }

    /**
     * Moves the declaration [source] after [anchor], separated from it by a blank line and
     * indented like it: the declaration's lines are deleted with a blank line next to them (see
     * [deleteDeclarations]), and its text inserted after the anchor. Empty when the declaration
     * has no text.
     */
    fun moveAfter(source: KtSourceElement, anchor: KtSourceElement): List<FixEdit> = moveDeclarationsAfter(listOf(source), anchor)

    /**
     * Moves the declarations [sources], in their order, after [anchor] as one block, like
     * [moveAfter] does one: their lines are deleted with the blank lines that set them apart
     * (see [deleteDeclarations]), and their texts inserted after the anchor, each preceded by a
     * blank line and the anchor's indentation, and re-indented to it ([reindented]). Empty when
     * one of them has no text or cannot be re-indented.
     */
    fun moveDeclarationsAfter(sources: List<KtSourceElement>, anchor: KtSourceElement): List<FixEdit> {
        val indent = indentAt(anchor.startOffset)
        val moved = sources.map { reindented(it, indent) ?: return emptyList() }
        return deleteDeclarations(sources) + insertAfter(anchor, moved.joinToString("") { "\n\n$indent$it" })
    }

    /**
     * Moves the declarations [sources], in their order, into a new block `[header] { }` at the end
     * of the class body [klass] spans: their lines are deleted with the blank lines that set them
     * apart (see [deleteDeclarations]), and the block goes on lines of its own before the closing
     * brace, a blank line after the last member, at the members' indentation [memberIndent], with
     * the declarations one step deeper ([reindented]) and a blank line between two. Empty when the
     * closing brace does not open its line, [memberIndent] is not deeper than it, or a declaration
     * cannot be re-indented.
     */
    fun moveDeclarationsIntoNewBlock(sources: List<KtSourceElement>, klass: KtSourceElement, memberIndent: String, header: String): List<FixEdit> {
        val brace = klass.endOffset - 1
        if (charAt(brace) != '}') return emptyList()
        val braceLine = indentStart(brace)
        if (!startsLine(braceLine)) return emptyList()
        val classIndent = indentAt(brace)
        if (!memberIndent.startsWith(classIndent) || memberIndent == classIndent) return emptyList()
        val inner = memberIndent + memberIndent.removePrefix(classIndent)
        val moved = sources.map { reindented(it, inner) ?: return emptyList() }
        val blankAbove = text.substring(previousSignificantEnd(braceLine) - base, braceLine - base).count { it == '\n' } > 1
        val block = "${if (blankAbove) "" else "\n"}$memberIndent$header {\n${moved.joinToString("\n\n") { "$inner$it" }}\n$memberIndent}\n"
        return deleteDeclarations(sources) + FixEdit(braceLine, braceLine, block)
    }

    /**
     * The text of the declaration [source], its lines after the first re-indented from the
     * declaration's own indentation to [indent]; as written when the two are the same. `null` when
     * the declaration has no text, or when re-indenting could change what the code says: a line
     * that does not start with the declaration's indentation, or a line inside a raw string, whose
     * indentation belongs to its value.
     */
    private fun reindented(source: KtSourceElement, indent: String): String? {
        val text = textOf(source) ?: return null
        val own = indentAt(source.startOffset)
        if (own == indent) return text
        val pieces = text.split("\"\"\"")
        if (pieces.size % 2 == 0 || pieces.filterIndexed { index, _ -> index % 2 == 1 }.any { '\n' in it }) return null
        val lines = text.split('\n')
        return lines.drop(1).fold(lines.first()) { result, line ->
            val moved = when {
                line.isBlank() -> ""
                line.startsWith(own) -> indent + line.removePrefix(own)
                else -> return null
            }
            "$result\n$moved"
        }
    }

    /**
     * Inserts `import [fqName]` on a line of its own into [file], the container of this builder:
     * among the imports, before the first one that sorts after it by name, else after the last;
     * with no imports, after the package directive and a blank line; with neither, at the start
     * of the file. `null` when the place is not certain: file annotations come first, or the
     * import or directive it would go next to shares its line with other code.
     */
    fun addImport(file: FirFile, fqName: FqName): FixEdit? {
        val line = "import ${fqName.asString()}"
        val imports = file.imports.mapNotNull { import ->
            val name = import.importedFqName ?: return@mapNotNull null
            val source = import.source ?: return@mapNotNull null
            (if (import.isAllUnder) "${name.asString()}.*" else name.asString()) to source
        }
        if (imports.isNotEmpty()) {
            val next = imports.firstOrNull { (name, _) -> name > fqName.asString() }?.second
            if (next != null) return if (startsLine(next.startOffset)) insertBefore(next, "$line\n") else null
            val end = lineEndAfter(imports.last().second.endOffset) ?: return null
            return FixEdit(end, end, "\n$line")
        }
        if (!file.packageDirective.packageFqName.isRoot) {
            val end = file.packageDirective.source?.let { lineEndAfter(it.endOffset) } ?: return null
            return FixEdit(end, end, "\n\n$line")
        }
        if (file.annotations.isNotEmpty()) return null
        return FixEdit(base, base, "$line\n\n")
    }

    companion object {
        /** A builder over the text of [container], or `null` when there is no container or it has no text. */
        fun over(container: KtSourceElement?): FixBuilder? {
            val source = container ?: return null
            val text = source.text?.toString() ?: return null
            return FixBuilder(text, source.startOffset)
        }

        /** The text of [source] as written, or `null` when the element has none. */
        fun textOf(source: KtSourceElement?): String? = source?.text?.toString()

        /** Replaces the whole of [source]. */
        fun replace(source: KtSourceElement, replacement: String): FixEdit = FixEdit(source.startOffset, source.endOffset, replacement)

        /** Deletes the whole of [source], and nothing around it. */
        fun delete(source: KtSourceElement): FixEdit = FixEdit(source.startOffset, source.endOffset, "")

        /** Inserts [text] right before [source]. */
        fun insertBefore(source: KtSourceElement, text: String): FixEdit = FixEdit(source.startOffset, source.startOffset, text)

        /** Inserts [text] right after [source]. */
        fun insertAfter(source: KtSourceElement, text: String): FixEdit = FixEdit(source.endOffset, source.endOffset, text)

        /**
         * [text], the written form of [expression], wrapped in parentheses unless the expression
         * cannot rebind when placed as an operand: a qualified access, a literal or a call.
         */
        fun parenthesizeIfNeeded(text: String, expression: FirExpression): String =
            if (expression is FirQualifiedAccessExpression || expression is FirLiteralExpression || expression is FirFunctionCall) text else "($text)"
    }
}
