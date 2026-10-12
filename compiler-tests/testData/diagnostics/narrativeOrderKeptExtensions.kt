// KOTRAIL_CONFIG: rules.narrativeOrder=on, rules.narrativeOrder.maxCallerDistance=10, rules.narrativeOrder.maxHelperNoise=50, rules.narrativeOrder.keepExtensionsWithReceiver=true
// With keepExtensionsWithReceiver, an extension declared right after the class of its receiver, with only other
// extensions of that class between, keeps its place next to the type: neither check reports it.

class PermissionNode(val children: List<PermissionNode>)

// Not reported: kept with PermissionNode, though far above countLeaves, its only caller.
private val PermissionNode.leaves: List<PermissionNode>
    get() = if (children.isEmpty()) listOf(this) else children.flatMap { it.leaves }

// Not reported: kept with PermissionNode, though declared before countLeaves, its first user.
private fun PermissionNode.depth(): Int = if (children.isEmpty()) 0 else 1 + children.maxOf { it.depth() }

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

fun countLeaves(root: PermissionNode): Int = root.leaves.size + root.depth()

class Route(val path: String)

fun describe(value: Int): String {
    val low = value - 1
    val high = value + 1
    return "$low..$high"
}

// Reported: describe stands between Route and this extension, so the type does not place it.
private fun Route.<!KOTRAIL_HELPER_BEFORE_FIRST_USE!>segments<!>(): List<String> = path.split("/")

fun route(route: Route): Int = route.segments().size

/* GENERATED_FIR_TAGS: additiveExpression, classDeclaration, funWithExtensionReceiver, functionDeclaration, getter,
ifExpression, integerLiteral, lambdaLiteral, localProperty, multiplicativeExpression, primaryConstructor,
propertyDeclaration, propertyWithExtensionReceiver, stringLiteral, thisExpression */
