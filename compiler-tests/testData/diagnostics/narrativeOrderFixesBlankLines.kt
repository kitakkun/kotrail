// KOTRAIL_CONFIG: rules.narrativeOrder=on, rules.narrativeOrder.maxCallerDistance=10, rules.narrativeOrder.maxHelperNoise=50
// DUMP_KOTRAIL_FIXES
// A fix that moves a declaration away deletes one blank line with it, so that the container reads as it would
// have without it.

// format moves up from the end of Last, with the blank line above it: none is left before the closing brace.
class Last {
    fun render(): String = format()

    fun export(value: Int): String {
        val first = value + 1
        val second = value + 2
        return "$first $second"
    }

    fun summarize(value: Int): String {
        val half = value / 2
        val twice = value * 2
        return "$half $twice"
    }

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>format<!>(): String = "last"
}

// format moves up from the middle of Middle, with one of the two blank lines around it.
class Middle {
    fun render(): String = format()

    fun export(value: Int): String {
        val first = value + 1
        val second = value + 2
        return "$first $second"
    }

    fun summarize(value: Int): String {
        val half = value / 2
        val twice = value * 2
        return "$half $twice"
    }

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>format<!>(): String = "middle"

    fun describe(): String = "middle"
}

// format moves down from the start of First, with the blank line below it: none is left after the opening brace.
class First {
    private fun <!KOTRAIL_HELPER_BEFORE_FIRST_USE!>format<!>(): String = "first"

    fun render(): String = format()
}

// icon and badge, a run that ends Run, move up as one block, with the blank line above it.
class Run {
    fun render(): String = icon() + badge()

    fun export(value: Int): String {
        val first = value + 1
        val second = value + 2
        return "$first $second"
    }

    fun summarize(value: Int): String {
        val half = value / 2
        val twice = value * 2
        return "$half $twice"
    }

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>icon<!>(): String = "icon"

    private fun badge(): String = "badge"
}

// icon and badge, the last two members of Pair, move up to two callers, each with the blank line above it, so
// that the two fixes do not overlap.
class Pair {
    fun render(): String = icon()

    fun export(): String = badge()

    fun summarize(value: Int): String {
        val half = value / 2
        val twice = value * 2
        val third = value / 3
        return "$half $twice $third"
    }

    fun describe(value: Int): String {
        val low = value - 1
        val high = value + 1
        return "$low..$high"
    }

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>icon<!>(): String = "icon"

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>badge<!>(): String = "badge"
}

/* GENERATED_FIR_TAGS: additiveExpression, classDeclaration, functionDeclaration, integerLiteral, localProperty,
multiplicativeExpression, propertyDeclaration, stringLiteral */
