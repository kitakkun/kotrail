// RENDER_DIAGNOSTICS_FULL_TEXT
// KOTRAIL_CONFIG: rules.nestedTypeArguments=on, rules.distinctTypeArguments=on
@JvmInline
value class UserId(val raw: String)

@JvmInline
value class OrderId(val raw: Long)

class Order

typealias OrdersByUser = Map<UserId, List<Order>>
typealias ById<T> = Map<UserId, T>

// Reported: a property, a parameter and a return type.
val lines: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<String, List<Order>><!> = emptyMap()

fun track(orders: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<UserId, Set<OrderId>><!>) {}

fun pairs(): <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>List<Pair<UserId, OrderId>><!> = emptyList()

// Reported: written over several lines, shown on one.
fun history(): <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<
    UserId,
    List<Order>,
><!> = emptyMap()

// Reported: an alias counts with the arguments it is given.
val pages: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>ById<Map<OrderId, Order>><!> = emptyMap()

// Reported: each element of a vararg.
fun put(vararg entries: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Pair<UserId, List<Order>><!>) {}

// Reported: one of several constructor parameters.
class Report(val title: String, val orders: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<UserId, List<Order>><!>)

// Not reported: two type arguments.
val items: List<List<Order>> = emptyList()
val result: Result<List<Order>>? = null
fun <T> first(source: Sequence<Lazy<T>>) {}

// Not reported: no nesting.
val byUser: Map<UserId, Order> = emptyMap()
val triple: Triple<UserId, OrderId, Order>? = null

// Not reported: two arguments and a vararg of them.
fun all(vararg entries: Pair<UserId, Order>) {}

// Not reported: the shape has a name.
val named: OrdersByUser = emptyMap()
val namedGeneric: ById<List<Order>> = emptyMap()
val archive: List<OrdersByUser> = emptyList()

// Not reported: the class is the name.
class Orders(val byUser: Map<UserId, List<Order>>)

// Not reported: function types have parameters, not type arguments.
val handlers: Map<UserId, (Order) -> Unit> = emptyMap()

// Not reported: an override takes its type from the supertype, which is reported.
interface Source {
    fun load(): <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<UserId, List<Order>><!>
}

class FileSource : Source {
    override fun load(): Map<UserId, List<Order>> = emptyMap()
}

// Not reported: inferred types.
val inferred = mapOf(UserId("a") to listOf(Order()))

// Not reported: private and local declarations.
private val secret: Map<UserId, List<Order>> = emptyMap()

private fun hidden(values: Map<UserId, List<Order>>): Map<UserId, List<Order>> = values

fun locals() {
    val local: Map<UserId, List<Order>> = emptyMap()
    fun nested(values: Map<UserId, List<Order>>) {}
}

// Left to distinctTypeArguments, which reports the same type.
val tags: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, List<String>><!> = emptyMap()
val ranges: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>List<Pair<Long, Long>><!> = emptyList()

// Reported: distinctTypeArguments is suppressed here.
@Suppress("KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT")
val labels: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<String, List<String>><!> = emptyMap()

// Not reported: a star projection is no written argument.
val byClass: Map<Class<*>, Order> = emptyMap()

/* GENERATED_FIR_TAGS: classDeclaration, functionDeclaration, interfaceDeclaration, localFunction, localProperty,
nullableType, override, primaryConstructor, propertyDeclaration, starProjection, stringLiteral, typeAliasDeclaration,
typeAliasDeclarationWithTypeParameter, typeParameter, value, vararg */
