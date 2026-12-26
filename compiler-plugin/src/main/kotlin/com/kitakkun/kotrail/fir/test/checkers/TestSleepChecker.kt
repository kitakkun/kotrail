package com.kitakkun.kotrail.fir.test.checkers

import com.kitakkun.kotrail.KotrailRule
import com.kitakkun.kotrail.compat.NamedFunctionChecker
import com.kitakkun.kotrail.fir.KotrailDiagnostics
import com.kitakkun.kotrail.fir.checkers.isSuppressedOn
import com.kitakkun.kotrail.fir.kotrailConfig
import com.kitakkun.kotrail.fir.reportKotrail
import com.kitakkun.kotrail.fir.test.isTestFunction
import org.jetbrains.kotlin.KtFakeSourceElementKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.declarations.FirAnonymousObject
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.expressions.FirFunctionCall
import org.jetbrains.kotlin.fir.references.toResolvedNamedFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.SymbolInternals
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.unwrapFakeOverrides
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid

/**
 * Reports a wait on real time inside a test:
 *
 * ```kotlin
 * @Test fun `emits after a tick`() {
 *     Thread.sleep(500)                      // reported
 *     runBlocking { delay(500) }             // reported: real time
 *     awaitSize(3)                           // reported when awaitSize, a helper of this test, sleeps
 * }
 *
 * @Test fun `emits after a tick`() = runTest {
 *     delay(500)                             // fine: virtual time, returns at once
 * }
 * ```
 *
 * A fixed wait is either too long (the suite is slow) or too short (the test is flaky), and it
 * is both on different machines. The functions that wait real time are
 * `test.noSleep.functions`; `kotlinx.coroutines.delay` is reported as well, except inside the
 * lambda of a `test.noSleep.virtualTime` function (`runTest` by default), where it is a
 * virtual-time skip. A wait does not escape by moving into a helper: calls into functions
 * compiled together with the test (its own, those of a base class, shared test utilities) are
 * followed, and the call in the test is what gets reported. A helper that suppresses the
 * diagnostic is not followed. Which annotations mark a test is `test.annotations`.
 */
object TestSleepChecker : NamedFunctionChecker(MppCheckerKind.Common) {
    private const val DELAY = "kotlinx.coroutines.delay"

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirNamedFunction) {
        val config = context.session.kotrailConfig
        if (!config.isEnabled(KotrailRule.TEST_NO_SLEEP)) return
        val source = declaration.source ?: return
        if (source.kind is KtFakeSourceElementKind) return
        if (!declaration.symbol.isTestFunction(context.session, config.test.annotations)) return
        val body = declaration.body ?: return

        val walker = WaitWalker(
            realTime = config.test.sleepFunctions.toSet(),
            virtualTime = config.test.virtualTimeFunctions.toSet(),
            isExempt = { helper -> isSuppressedOn(listOf(helper), KotrailDiagnostics.TEST_REAL_TIME_WAIT.baseName, KotrailRule.TEST_NO_SLEEP) },
        ) { call, description ->
            val target = call.calleeReference.source ?: call.source ?: return@WaitWalker
            reportKotrail(target, KotrailDiagnostics.TEST_REAL_TIME_WAIT, description)
        }
        body.accept(walker)
    }

    /**
     * Walks a test body. A call to a helper is followed into the helper's body, with the
     * virtual-time state of the call site; the first real wait found there is reported on the
     * call in the test, naming the calls that lead to it.
     */
    private class WaitWalker(
        private val realTime: Set<String>,
        private val virtualTime: Set<String>,
        private val isExempt: (FirNamedFunction) -> Boolean,
        private val report: (FirFunctionCall, String) -> Unit,
    ) : FirVisitorVoid() {
        private var onVirtualTime = false

        // Null in the body of the test, where every call starts a search of its own.
        private var searched: MutableSet<Pair<FirNamedFunctionSymbol, Boolean>>? = null

        override fun visitElement(element: FirElement) {
            element.acceptChildren(this)
        }

        // A helper that builds an object does not run the object's functions.
        override fun visitAnonymousObject(anonymousObject: FirAnonymousObject) {
            if (searched == null) visitElement(anonymousObject)
        }

        override fun visitRegularClass(regularClass: FirRegularClass) {
            if (searched == null) visitElement(regularClass)
        }

        override fun visitFunctionCall(functionCall: FirFunctionCall) {
            val callee = functionCall.calleeReference.toResolvedNamedFunctionSymbol()
            val fqn = callee?.callableId?.asSingleFqName()?.asString()
            when {
                callee == null || fqn == null -> {}
                fqn in realTime -> report(functionCall, callee.name.asString())
                fqn == DELAY && !onVirtualTime -> report(functionCall, callee.name.asString())
                else -> firstWaitIn(callee.unwrapFakeOverrides())?.let { wait ->
                    report(functionCall, "${callee.name.asString()}, which calls $wait")
                }
            }
            if (fqn != null && fqn in virtualTime) {
                val outer = onVirtualTime
                onVirtualTime = true
                functionCall.acceptChildren(this)
                onVirtualTime = outer
            } else {
                functionCall.acceptChildren(this)
            }
        }

        /**
         * The name of the first real wait in the body of a helper compiled together with the test, in
         * the caller's virtual-time state, or `null`. Production code reaches a test compilation as a
         * dependency, without bodies, so it is not looked into.
         */
        @OptIn(SymbolInternals::class)
        private fun firstWaitIn(helper: FirNamedFunctionSymbol): String? {
            if (!helper.origin.fromSource) return null
            // A helper already searched without a find, or still being searched further up, adds nothing.
            val searched = searched ?: mutableSetOf()
            if (!searched.add(helper to onVirtualTime)) return null
            if (isExempt(helper.fir)) return null
            var found: String? = null
            val inner = WaitWalker(realTime, virtualTime, isExempt) { _, description -> if (found == null) found = description }
            inner.onVirtualTime = onVirtualTime
            inner.searched = searched
            helper.fir.body?.accept(inner)
            return found
        }
    }
}
