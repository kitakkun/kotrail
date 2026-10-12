// KOTRAIL_CONFIG: rules.suppressReason=on, rules.noExternalMutation=on
// RENDER_DIAGNOSTICS_FULL_TEXT
// DUMP_KOTRAIL_FIXES
// A @Suppress that names a Kotrail diagnostic by an id that is no longer, or never was, one.
// FILE: Scene.kt
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

class Scene {
    val capturing: MutableState<Boolean> = mutableStateOf(false)
}

// FILE: Controls.kt
// The file's own suppression is checked like any other.
@file:Suppress(<!KOTRAIL_SUPPRESS_RENAMED_ID!>"KOTRAIL_IMPLICIT_RECEIVER_FROM_OUTER_SCOPE"<!>, <!KOTRAIL_SUPPRESS_UNKNOWN_ID!>"KOTRAIL_FILE_TOO_LOGN"<!>)

// Scene is declared in another file, so every write below is outside its owner.

// Reported, with a fix: the old id still suppresses the diagnostic, but names it by a name it no longer has.
@Suppress(<!KOTRAIL_SUPPRESS_RENAMED_ID!>"KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER"<!>) // stopping is the controller's job
fun stop(scene: Scene) {
    scene.capturing.value = false
}

// Reported, with a fix: the old id with a severity suffix becomes the new id with the same suffix,
// which suppresses only at that severity.
@Suppress(<!KOTRAIL_SUPPRESS_RENAMED_ID!>"KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER_WARNING"<!>) // a warning while the rule is adopted
fun pause(scene: Scene) {
    <!KOTRAIL_MUTATED_OUTSIDE_OWNER!>scene.capturing.value = false<!>
}

// Reported, with a fix: a misspelling with one close id; the finding it meant to suppress is reported too.
@Suppress(<!KOTRAIL_SUPPRESS_UNKNOWN_ID!>"KOTRAIL_MUTATED_OUTSIDE_OWNR"<!>) // resuming is the controller's job
fun resume(scene: Scene) {
    <!KOTRAIL_MUTATED_OUTSIDE_OWNER!>scene.capturing.value = true<!>
}

// Reported without a fix: two ids are as close as each other.
@Suppress(<!KOTRAIL_SUPPRESS_UNKNOWN_ID!>"KOTRAIL_FILE_TOO_LOT"<!>) // the fixture is long on purpose
fun ambiguous() {}

// Reported without a suggestion: nothing is close.
@Suppress(<!KOTRAIL_SUPPRESS_UNKNOWN_ID!>"KOTRAIL_NO_SUCH_CHECK"<!>) // made up
fun madeUp() {}

// Reported on a statement, next to an id of the compiler that is left alone.
fun reset(scene: Scene) {
    @Suppress("DEPRECATION", <!KOTRAIL_SUPPRESS_UNKNOWN_ID!>"KOTRAIL_MUTATED_OUTSIDE_OWNR"<!>) // resetting is the controller's job
    <!KOTRAIL_MUTATED_OUTSIDE_OWNER!>scene.capturing.value = false<!>
}

// Not reported: current ids, at either severity and in any case, as the compiler reads them.
@Suppress("KOTRAIL_MUTATED_OUTSIDE_OWNER") // closing is the controller's job
fun close(scene: Scene) {
    scene.capturing.value = false
}

@Suppress("KOTRAIL_MUTATED_OUTSIDE_OWNER_WARNING", "kotrail_prefer_val") // the same, demoted
fun open(scene: Scene) {}

// Not reported: ids of the compiler and of other tools.
@Suppress("UNCHECKED_CAST", "KotrailStyle", "unused") // the list is built above with String keys
fun <T> cast(raw: Any): T = raw as T

/* GENERATED_FIR_TAGS: annotationUseSiteTargetFile, asExpression, assignment, classDeclaration, functionDeclaration,
nullableType, propertyDeclaration, stringLiteral, typeParameter */
