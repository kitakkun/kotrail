// KOTRAIL_CONFIG: rules.narrativeOrder=on, rules.narrativeOrder.maxCallerDistance=10, rules.narrativeOrder.maxHelperNoise=50, rules.narrativeOrder.families=as*, to*
// DUMP_KOTRAIL_FIXES
// Private functions written one after another whose names match the same glob of families are one unit: placed by
// the first use of any of them, judged as one, and moved as one.

// Not reported: the as* readers are placed after readInt, the first to use any of them, though readFlag and
// readRatio, which use the other two, come later.
fun readInt(value: String): Int = value.asInt()

private fun String.asBoolean(): Boolean = this == "true"

private fun String.asFloat(): Float = toFloat()

private fun String.asInt(): Int = toInt()

fun readFlag(value: String): Boolean = value.asBoolean()

fun readRatio(value: String): Float = value.asFloat()

// Reported once, on toLabel: render, the first to use any of the to* converters, comes after them. The fix moves
// both after render, in their order.

private fun Int.<!KOTRAIL_HELPER_BEFORE_FIRST_USE!>toLabel<!>(): String = "#$this"

private fun Int.toCode(): String = "c$this"

fun render(value: Int): String = value.toCode()

fun label(value: Int): String = value.toLabel()

// Reported once, on asTrimmed: normalize is the only caller of the unit, far above it; asUpper calling asTrimmed
// is the unit's own business. The fix moves both after normalize, in their order.
fun normalize(text: String): String = text.asUpper()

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

private fun String.<!KOTRAIL_HELPER_FAR_FROM_CALLER!>asTrimmed<!>(): String = trim()

private fun String.asUpper(): String = asTrimmed().uppercase()

/* GENERATED_FIR_TAGS: additiveExpression, equalityExpression, funWithExtensionReceiver, functionDeclaration,
integerLiteral, localProperty, propertyDeclaration, stringLiteral, thisExpression */
