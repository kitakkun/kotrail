// RENDER_DIAGNOSTICS_FULL_TEXT
// KOTRAIL_CONFIG: rules.distinctTypeArguments=on, rules.distinctTypeArguments.boundaryTypes=com.acme.HttpHeaders,com.acme.Table, rules.distinctTypeArguments.boundaryAnnotations=com.acme.HeaderMap,com.acme.Endpoint
// FILE: types.kt
package com.acme

@JvmInline
value class UserId(val raw: String)

@JvmInline
value class DisplayName(val raw: String)

typealias HttpHeaders = Map<String, String>
typealias Names = Map<String, String>

class Table<A, B>

annotation class HeaderMap
annotation class Endpoint

// FILE: reported.kt
package com.acme

// Reported: a property, a parameter and a return type.
val names: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!> = emptyMap()

fun size(): <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Pair<Int, Int><!> = 1 to 2

fun tag(tags: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, List<String>><!>) {}

fun ranges(): <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>List<Pair<Long, Long>><!> = emptyList()

// Reported: internal and protected declarations are visible to others too.
internal val cache: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>HashMap<String, String><!> = HashMap()

open class Registry {
    protected val flags: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<Boolean, Boolean><!> = emptyMap()
}

// Reported: nullable types, projections and arguments at any depth count.
fun update(changes: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>MutableMap<in String, out String?>?<!>) {}

var deep: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Triple<Int, UserId, List<Pair<DisplayName, Int>>>?<!> = null

// Reported: a typealias does not stop a swap.
val aliased: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Names<!> = emptyMap()

// Reported: each element of a vararg.
fun put(vararg entries: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Pair<String, String><!>) {}

// Reported: constructor parameters, once when they declare a property.
class Labels(val byKey: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!>, initial: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Pair<String, String><!>)

// Reported: the constructor's callers write the type of a private property.
class Catalog(private val titles: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!>)

// Reported: the property is visible although the constructor is not.
class Index private constructor(val entries: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!>)

// FILE: quiet.kt
package com.acme

// Not reported: the arguments differ, or the built-in type appears once.
val ids: Map<UserId, String> = emptyMap()
val typed: Map<UserId, DisplayName> = emptyMap()
val lines: List<String> = emptyList()
val users: Map<UserId, UserId> = emptyMap()

// Not reported: the arguments are type parameters.
fun <K, V> invert(source: Map<K, V>): Map<V, K> = TODO()
fun <T> twice(pair: Pair<T, T>) {}

// Not reported: an override takes its type from the supertype, which is reported.
interface Source {
    val entries: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!>
    fun load(defaults: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!>): <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Pair<Int, Int><!>
}

class FileSource(override val entries: Map<String, String>) : Source {
    override fun load(defaults: Map<String, String>): Pair<Int, Int> = 0 to 0
}

// Not reported: a boundary type, by alias or by class, also inside another type.
val headers: HttpHeaders = emptyMap()
val table: Table<String, String> = Table()
val responses: List<HttpHeaders> = emptyList()
val attempts: Pair<HttpHeaders, HttpHeaders> = TODO()

// Not reported: the type is fixed by an annotation or by foreign code.
fun get(@HeaderMap extra: Map<String, String>) {}

@Endpoint
fun post(form: Map<String, String>): Pair<Int, Int> = 0 to 0

external fun environment(): Map<String, String>

// Not reported: a function type has parameters, not type arguments.
val add: (Int, Int) -> Int = { a, b -> a + b }

// Not reported: inferred types.
val inferred = mapOf("a" to "b")
fun inferredResult() = 1 to 2

// Not reported: private and local declarations.
private val secret: Map<String, String> = emptyMap()

private fun hidden(values: Map<String, String>): Pair<Int, Int> = 0 to 0

class Vault private constructor(private val entries: Map<String, String>) {
    private class Box(val content: Map<String, String>) {
        fun sizes(): Pair<Int, Int> = 0 to 0
    }
}

fun locals() {
    val local: Map<String, String> = emptyMap()
    fun nested(values: Map<String, String>): Pair<Int, Int> = 0 to 0
    val lambda = { values: Map<String, String> -> values.size }
    val anonymous = object {
        val inner: Map<String, String> = emptyMap()
    }
    class Local(val inner: Map<String, String>)
}

// Not reported: suppressed on the parameter.
fun suppressed(@Suppress("KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT") values: Map<String, String>) {}

/* GENERATED_FIR_TAGS: additiveExpression, annotationDeclaration, anonymousObjectExpression, classDeclaration, external,
functionDeclaration, functionalType, inProjection, integerLiteral, interfaceDeclaration, lambdaLiteral, localClass,
localFunction, localProperty, nestedClass, nullableType, outProjection, override, primaryConstructor,
propertyDeclaration, stringLiteral, typeAliasDeclaration, typeParameter, value, vararg */
