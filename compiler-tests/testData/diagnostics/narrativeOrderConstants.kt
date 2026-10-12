// KOTRAIL_CONFIG: rules.narrativeOrder=on, rules.narrativeOrder.maxCallerDistance=10, rules.narrativeOrder.maxHelperNoise=50
// A constant is looked up by name wherever it sits, so the distance check leaves it alone: a `const val`, and a
// `val` built only from constants, a table among them.
import kotlin.time.Duration.Companion.milliseconds

// Not reported: constants, each read only by tables, far below. Literals and `const` references, enum entries,
// `to` pairs of them, the stdlib's collection factories over them, and Duration literals.
private const val RETRIES = 3

private val PRIORITIES = listOf(1, 2, RETRIES)

private val NAMES = mapOf("low" to Level.LOW, "high" to Level.HIGH)

private val LEVELS = setOf(Level.LOW, Level.HIGH)

private val DEFAULT_LEVEL = Level.LOW

private val OPTIONAL = listOfNotNull("a", null)

private val CODES = arrayOf("x", "y")

private val FLAGS = intArrayOf(1, 2)

private val NOTHING = emptyList<String>()

private val NESTED = listOf(listOf(1), emptyList())

private val TIMEOUT = 500.milliseconds

// Reported: a call on a table, a mutable collection, and a table with an element that is not a constant.
private val <!KOTRAIL_HELPER_FAR_FROM_CALLER!>SHUFFLED<!> = listOf(1, 2).shuffled()

private val <!KOTRAIL_HELPER_FAR_FROM_CALLER!>MUTABLE<!> = mutableListOf(1, 2)

private val <!KOTRAIL_HELPER_FAR_FROM_CALLER!>COMPUTED<!> = listOf(1, System.nanoTime().toInt())

fun render(value: Int): String {
    val doubled = value * 2
    val tripled = value * 3
    val quadrupled = value * 4
    return "$doubled $tripled $quadrupled"
}

fun export(value: Int): String {
    val first = value + 1
    val second = value + 2
    val third = value + 3
    return "$first $second $third"
}

fun describe(value: Int): String {
    val low = value - 1
    val high = value + 1
    return "$low..$high"
}

fun tables(): Int =
    RETRIES + PRIORITIES.size + NAMES.size + LEVELS.size + DEFAULT_LEVEL.ordinal + OPTIONAL.size + CODES.size +
        FLAGS.size + NOTHING.size + NESTED.size + TIMEOUT.inWholeSeconds.toInt()

fun shuffled(): Int = SHUFFLED.first()

fun mutable(): Int = MUTABLE.first()

fun computed(): Int = COMPUTED.first()

enum class Level { LOW, HIGH }

/* GENERATED_FIR_TAGS: additiveExpression, const, enumDeclaration, enumEntry, functionDeclaration, integerLiteral,
javaFunction, localProperty, multiplicativeExpression, propertyDeclaration, stringLiteral */
