# No sleep in tests

**Diagnostic:** `KOTRAIL_TEST_REAL_TIME_WAIT` (error, on the callee name)
**Key:** `rules.test.noSleep` (on by default)
**Settings:** `test.annotations`, `functions` (default `[java.lang.Thread.sleep, android.os.SystemClock.sleep, java.util.concurrent.TimeUnit.sleep]`), `virtualTime` (default `[kotlinx.coroutines.test.runTest]`)

## What it rejects

A wait on real time inside a test:

```kotlin
@Test fun `emits after a tick`() {
    ticker.start()
    Thread.sleep(500)                      // reported
    assertEquals(1, ticker.count)
}

@Test fun `emits after a tick`() = runBlocking {
    ticker.start()
    delay(500)                             // reported: real time
    assertEquals(1, ticker.count)
}
```

## What it asks for

```kotlin
@Test fun `emits after a tick`() = runTest {
    ticker.start()
    delay(500)                             // virtual time: returns at once
    assertEquals(1, ticker.count)
}
```

or, when the code under test is not a coroutine, awaiting the condition (a latch, a `Channel`,
Turbine's `awaitItem()`). A fixed wait is either too long, and the suite pays for it on every
run, or too short, and the test is flaky; on a slower machine it is both. Under `runTest`,
`delay` skips virtual time and returns immediately, so the same test runs in milliseconds and
deterministically.

## How a wait is recognized

- `functions` lists the fully qualified functions that always wait real time; these are reported
  anywhere in a test, including inside `runTest`, where `Thread.sleep` still blocks the thread.
- `kotlinx.coroutines.delay` is reported as well, except inside the lambda of a `virtualTime`
  function, where it is a virtual-time skip. A project with its own test-scope helper adds it:

```yaml
rules:
  test.noSleep:
    virtualTime:
      - kotlinx.coroutines.test.runTest
      - com.acme.test.runAppTest
```

Which functions are tests is `test.annotations`, shared with [test naming](naming.md).

## Waits hidden in helpers

Moving the loop into a helper does not make it a different test. Calls from a test are followed
into every function compiled together with it: the test's own helpers, those of a base class, and
test utilities shared between classes, through any number of calls. When a helper waits, the call
in the test is reported, naming the way to the wait (`awaitSize, which calls sleep`), and the
helper's `delay` counts as virtual time only when the call sits inside a `virtualTime` lambda.

```kotlin
@Test fun `emits after a tick`() {
    awaitSize(3)                                    // reported: awaitSize, which calls sleep
}
private fun awaitSize(n: Int) { while (size < n) Thread.sleep(10) }
```

```kotlin
abstract class ServerTest {
    protected fun awaitReady() { while (!server.ready) Thread.sleep(10) }
}

class LoginTest : ServerTest() {
    @Test fun `logs in`() {
        awaitReady()                                // reported: awaitReady, which calls sleep
    }
}
```

## Legitimate real-time waits

Some tests have to wait: production code that reads `TimeSource.Monotonic`, a listener whose only
observable signal is a real handshake, an assertion that something does *not* happen within a
window. Suppress those on the test with `@Suppress("KOTRAIL_TEST_REAL_TIME_WAIT")`, and keep the
wait as the test's only one, since the suppression covers the whole function.

When many tests share such a wait, suppress it on the helper instead: a helper that carries the
suppression is not followed, so the tests that call it are not reported for it.

## When it stays quiet

- The function carries none of the configured test annotations, whatever it calls.
- `delay` inside a `virtualTime` lambda, at any depth, including inside a followed helper.
- A wait in production code called from the test. Production code reaches a test compilation as a
  dependency, without bodies.
- A wait in a helper compiled elsewhere, such as test fixtures or a test utility module, for the
  same reason. Under incremental compilation this also goes for a helper whose file is not
  compiled again; a full compilation finds it.
- A call to an interface or abstract member, whose implementation is not known, and a helper that
  only builds an object whose functions wait.

## Fixtures

`compiler-tests/testData/diagnostics/testNoSleep.kt`

## Implementation notes

`fir/test/checkers/TestSleepChecker.kt`, a `FirNamedFunctionChecker` over functions that
`isTestFunction` accepts. A `FirVisitorVoid` walks the body, reports calls whose `callableId` is in
`functions`, and reports `kotlinx.coroutines.delay` unless a `virtualTime` call is on the visitor's
stack. A call to a function that has its source in this compilation is followed with a nested
walker that inherits the virtual-time state and the set of helpers already searched for that call,
so recursion ends and each helper is read once. The `runTest` stub for the fixture lives in
`compiler-tests/compose-stubs`.
