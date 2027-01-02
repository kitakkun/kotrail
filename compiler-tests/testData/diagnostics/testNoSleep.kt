// KOTRAIL_CONFIG: rules.test.noSleep=on
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TickerTest {
    // Reported: a fixed wait on real time.
    @Test
    fun `emits after a tick`() {
        Thread.<!KOTRAIL_TEST_REAL_TIME_WAIT!>sleep<!>(500)
    }

    // Reported: delay outside virtual time is a real wait too.
    @Test
    fun `emits after a tick with delay`() = runBlocking {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>delay<!>(500)
    }

    // Not reported: inside runTest, delay skips virtual time and returns at once.
    @Test
    fun `emits after a tick on virtual time`() = runTest {
        delay(500)
    }

    // Reported: Thread.sleep still waits real time, even inside runTest.
    @Test
    fun `sleeps on virtual time`() = runTest {
        Thread.<!KOTRAIL_TEST_REAL_TIME_WAIT!>sleep<!>(500)
    }

    // Reported: a wait hidden in a helper lambda of the test.
    @Test
    fun `waits inside a helper`() {
        repeat(3) {
            Thread.<!KOTRAIL_TEST_REAL_TIME_WAIT!>sleep<!>(10)
        }
    }

    // Reported: the wait moved into a helper of this test class; the call in the test is reported.
    @Test
    fun `waits through a member helper`() {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>awaitSize<!>(3)
    }

    // Reported: a private top-level helper counts too, and delay in it is real time here.
    @Test
    fun `waits through a private helper`() = runBlocking {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>awaitUntil<!> { true }
    }

    // Not reported: the same helper under runTest runs its delay on virtual time.
    @Test
    fun `waits through a private helper on virtual time`() = runTest {
        awaitUntil { true }
    }

    // Not reported: no test annotation.
    fun warmUp() {
        Thread.sleep(500)
    }

    fun awaitSize(n: Int) {
        while (n > 0) {
            Thread.sleep(10)
        }
    }
}

abstract class ServerTest {
    protected fun awaitReady() {
        Await.until { true }
    }

    protected fun ready(): Boolean = true
}

class LoginTest : ServerTest() {
    // Reported: the wait is behind a helper of the base class and a shared utility.
    @Test
    fun `waits through an inherited helper`() {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>awaitReady<!>()
    }

    // Reported: a utility shared between test classes.
    @Test
    fun `waits through a shared utility`() {
        Await.<!KOTRAIL_TEST_REAL_TIME_WAIT!>until<!> { true }
    }

    // Reported at each call: the search of one call does not hide the next.
    @Test
    fun `waits twice`() {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>awaitReady<!>()
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>awaitReady<!>()
    }

    // Reported: helpers that call each other are searched once and still found out.
    @Test
    fun `waits through helpers that call each other`() {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>ping<!>(3)
    }

    // Not reported: an inherited helper that does not wait.
    @Test
    fun `asks an inherited helper`() {
        ready()
    }

    // Not reported: the helper says why it has to wait real time.
    @Test
    fun `waits for a real socket`() {
        awaitHandshake()
    }

    // Not reported: the helper only builds the object, and the call names no implementation.
    @Test
    fun `asks an interface`() {
        clock().tick()
    }
}

abstract class RepositoryTest<T> {
    protected fun awaitValue(value: T): T {
        Thread.sleep(10)
        return value
    }
}

class UserRepositoryTest : RepositoryTest<String>() {
    // Reported: the inherited helper seen with the type argument of this class.
    @Test
    fun `waits through a generic base class`() {
        <!KOTRAIL_TEST_REAL_TIME_WAIT!>awaitValue<!>("user")
    }
}

object Await {
    fun until(condition: () -> Boolean) {
        while (!condition()) Thread.sleep(5)
    }
}

interface Clock {
    fun tick()
}

fun clock(): Clock = object : Clock {
    override fun tick() {
        Thread.sleep(1)
    }
}

fun ping(n: Int) {
    if (n > 0) pong(n - 1)
}

fun pong(n: Int) {
    ping(n)
    Thread.sleep(1)
}

// The handshake is what is tested, and nothing else tells when it is over.
@Suppress("KOTRAIL_TEST_REAL_TIME_WAIT")
fun awaitHandshake() {
    Thread.sleep(50)
}

private suspend fun awaitUntil(condition: () -> Boolean) {
    while (!condition()) {
        delay(10)
    }
}

// Not reported: not a test.
suspend fun pace() {
    delay(100)
}

/* GENERATED_FIR_TAGS: classDeclaration, functionDeclaration, integerLiteral, javaFunction, lambdaLiteral, suspend */
