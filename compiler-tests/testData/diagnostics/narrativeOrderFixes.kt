// KOTRAIL_CONFIG: rules.narrativeOrder=on, rules.narrativeOrder.maxCallerDistance=10, rules.narrativeOrder.maxHelperNoise=50
// DUMP_KOTRAIL_FIXES
// A fix that moves a helper takes along the private functions that only the moved ones call, transitively, when
// the move would leave them apart from their caller or above it, and puts each after a caller. A function that
// something else calls too stays where it is.

// checkNewerRelease is reported far below. Its fix moves it here with fetchVerifyAndInstall, downloadJar and
// isRateLimited, which only it reaches; describe stays, since audit calls it too.
fun update(): String = checkNewerRelease()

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

private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>checkNewerRelease<!>(): String =
    if (isRateLimited()) describe("later") else describe(fetchVerifyAndInstall())

private fun fetchVerifyAndInstall(): String = downloadJar() + " installed"

private fun downloadJar(): String = "jar"

private fun isRateLimited(): Boolean = false

private fun describe(state: String): String = "update: $state"

fun audit(): String = describe("audited")

private fun <!KOTRAIL_HELPER_BEFORE_FIRST_USE!>parseHeader<!>(bytes: ByteArray): Int = readMagic(bytes) + checksum(bytes)

private fun readMagic(bytes: ByteArray): Int = bytes.first().toInt()

// parseHeader is reported above. Its fix moves it here with readMagic, which only it calls and which would
// otherwise sit above it; checksum stays, since verify calls it too.
fun load(bytes: ByteArray): Int = parseHeader(bytes)

fun verify(bytes: ByteArray): Boolean = checksum(bytes) == 0

private fun checksum(bytes: ByteArray): Int = bytes.sum()

// One round applies two fixes here: findNewerRelease moves up to check, and downloadAndInstall up to download,
// which then sits between the two. The fix of findNewerRelease takes checkNewerRelease along: the move leaves
// download and cancel between the two, with versionAwaitingRestart, which check calls too.
class UpdateService {
    fun check(): String {
        val status = findNewerRelease()
        return status.ifEmpty { versionAwaitingRestart() }
    }

    fun download(): String = downloadAndInstall()

    fun cancel(): String {
        val first = 1
        val second = 2
        val third = 3
        return "$first $second $third"
    }

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>findNewerRelease<!>(): String {
        val restart = versionAwaitingRestart()
        return if (restart.isEmpty()) checkNewerRelease() else restart
    }

    private fun versionAwaitingRestart(): String = "restart"

    private fun checkNewerRelease(): String {
        val metadata = "metadata"
        val signature = "signature"
        val platform = "platform"
        val size = metadata.length + signature.length
        val trusted = size > platform.length
        val version = if (trusted) "2.0" else "1.0"
        return "$version $platform"
    }

    private fun <!KOTRAIL_HELPER_FAR_FROM_CALLER!>downloadAndInstall<!>(): String {
        return "installed"
    }

    fun describe(): String = "update service"
}

// leaves is reported far below countLeaves, its only caller, and its fix moves it there. It reads itself, and the
// children of its receiver: neither is another top-level property whose initialization the move would reorder.
class PermissionNode(val children: List<PermissionNode>)

fun countLeaves(root: PermissionNode): Int = root.leaves.size

fun pruneAll(value: Int): String {
    val first = value + 1
    val second = value + 2
    val third = value + 3
    return "$first $second $third"
}

fun flattenAll(value: Int): String {
    val first = value * 1
    val second = value * 2
    val third = value * 3
    return "$first $second $third"
}

private val PermissionNode.<!KOTRAIL_HELPER_FAR_FROM_CALLER!>leaves<!>: List<PermissionNode>
    get() = if (children.isEmpty()) listOf(this) else children.flatMap { it.leaves }

/* GENERATED_FIR_TAGS: additiveExpression, classDeclaration, comparisonExpression, equalityExpression,
functionDeclaration, getter, ifExpression, integerLiteral, lambdaLiteral, localProperty, multiplicativeExpression,
primaryConstructor, propertyDeclaration, propertyWithExtensionReceiver, stringLiteral, thisExpression */
