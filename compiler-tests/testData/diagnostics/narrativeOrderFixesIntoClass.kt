// KOTRAIL_CONFIG: rules.narrativeOrder=on, rules.narrativeOrder.maxCallerDistance=10, rules.narrativeOrder.maxHelperNoise=50
// DUMP_KOTRAIL_FIXES
// The fix of a helper outside its caller's class moves it into the class: a function right after its caller, with
// the private functions only it calls; a property into the companion object, a new one if need be, or into the
// object itself. It is offered only when every name the moved code uses keeps its meaning in the class.

// tokenize moves after parse with splitWords, which only it calls; trimAll stays, since reset calls it too.
class Parser {
    fun parse(s: String): Int = tokenize(s).size

    fun reset(s: String): String = trimAll(s)

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>tokenize<!>(s: String): List<String> {
    val words = splitWords(trimAll(s))
    return words.filter { it.isNotEmpty() }
}

private fun splitWords(s: String): List<String> = s.split(" ")

private fun trimAll(s: String): String = s.trim()

// cacheSize moves into the companion object, after its last property.
class Cache {
    fun size(): Int = cacheSize.size

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }

    companion object {
        private const val LIMIT = 10

        fun create(): Cache = Cache()
    }
}

private val <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>cacheSize<!> = mutableListOf(1, 2)

// pending moves into a new private companion object at the end of Queue.
class Queue {
    fun drain(): Int = pending.size

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private val <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>pending<!> = mutableListOf("a")

// registry moves into Registry itself, an object.
object Registry {
    fun lookup(name: String): Int? = registry[name]

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private val <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>registry<!> = mutableMapOf<String, Int>()

// No fix: inside Formatter, format() would call its member rather than the top-level function.
class Formatter {
    fun render(value: Int): String = describe(value)

    fun format(value: Int): String = "#$value"

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>describe<!>(value: Int): String = format(value)

private fun format(value: Int): String = value.toString()

// No fix: Logger inherits a member log, which would capture the call.
open class Base {
    fun log(message: String): String = message
}

class Logger : Base() {
    fun write(message: String): String = record(message)

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>record<!>(message: String): String = log(message)

private fun log(message: String): String = message.uppercase()

// No fix: Shelf has a nested class Item, which would capture the type.
class Shelf {
    fun count(): Int = items().size

    class Item

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>items<!>(): List<Item> = listOf(Item())

class Item

// No fix: a secondary constructor of Account calls fee too, where no instance exists yet.
class Account(val balance: Int) {
    constructor(text: String) : this(fee(text.length))

    fun charge(amount: Int): Int = fee(amount)

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>fee<!>(amount: Int): Int = amount / 100

// No fix: the moved code says this, an annotation, and a raw string whose lines the move would indent.
class Report {
    fun title(): String = heading()

    fun note(): String = footnote()

    fun body(): String = bodyText()

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>heading<!>(): String = buildString { this.append("title") }

@Suppress("SameReturnValue")
private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>footnote<!>(): String = "note"

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>bodyText<!>(): String = """
    body
"""

// No fix: Tally has a member named like the helper already.
class Tally {
    fun total(): Int = sum(1, 2)

    fun sum(values: List<Int>): Int = values.size

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>sum<!>(a: Int, b: Int): Int = a + b

// No fix: limits reads another top-level property, whose initialization order the move would change.
private val baseLimit = mutableListOf(1)

class Limiter {
    fun limit(): Int = limits.size

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private val <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>limits<!> = baseLimit + 2

// shout moves after greet, and whisper, which only it calls, stays: whisper carries an annotation.
class Greeter {
    fun greet(name: String): String = shout(name)

    fun first(value: Int): Int {
        val a = value + 1
        val b = value + 2
        return a + b
    }

    fun second(value: Int): Int {
        val a = value * 1
        val b = value * 2
        return a + b
    }
}

private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>shout<!>(name: String): String = whisper(name).uppercase()

@Suppress("SameParameterValue")
private fun whisper(name: String): String = name.lowercase()

// decode, a member of Decoder that only Reader calls, moves into Reader, an inner class, which still reaches the
// scale of its Decoder.
class Decoder(val scale: Int) {
    inner class Reader {
        fun read(bytes: ByteArray): Int = decode(bytes)

        fun first(value: Int): Int {
            val a = value + 1
            val b = value + 2
            return a + b
        }

        fun second(value: Int): Int {
            val a = value * 1
            val b = value * 2
            return a + b
        }
    }

    private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>decode<!>(bytes: ByteArray): Int =
        bytes.size * scale
}

// No fix: Packet is nested, not inner, and reaches checksum only through a Codec it is handed.
class Codec(val level: Int) {
    class Packet(val codec: Codec) {
        fun verify(bytes: ByteArray): Int = codec.checksum(bytes)

        fun first(value: Int): Int {
            val a = value + 1
            val b = value + 2
            return a + b
        }

        fun second(value: Int): Int {
            val a = value * 1
            val b = value * 2
            return a + b
        }
    }

    private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>checksum<!>(bytes: ByteArray): Int = bytes.sum() * level
}

// No fix: Writer has a member scale of its own, which would capture the read of the scale of Encoder.
class Encoder(val scale: Int) {
    inner class Writer(val scale: Int) {
        fun write(bytes: ByteArray): Int = encode(bytes)

        fun first(value: Int): Int {
            val a = value + 1
            val b = value + 2
            return a + b
        }

        fun second(value: Int): Int {
            val a = value * 1
            val b = value * 2
            return a + b
        }
    }

    private fun <!KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS!>encode<!>(bytes: ByteArray): Int = bytes.size * scale
}

/* GENERATED_FIR_TAGS: additiveExpression, classDeclaration, companionObject, const, flexibleType, functionDeclaration,
inner, integerLiteral, javaFunction, lambdaLiteral, localProperty, multilineStringLiteral, multiplicativeExpression,
nestedClass, nullableType, objectDeclaration, primaryConstructor, propertyDeclaration, secondaryConstructor,
stringLiteral, thisExpression */
