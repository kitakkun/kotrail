// KOTRAIL_CONFIG: rules.noExternalMutation=warning, rules.implicitReceivers=on
// A @Suppress written before a diagnostic was renamed keeps suppressing it: the old id counts as
// the new one, with its severity suffix carried over.
// FILE: Scene.kt
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

class Scene {
    val capturing: MutableState<Boolean> = mutableStateOf(false)
}

// FILE: Controls.kt
// Scene is declared in another file, so every write below is outside its owner.

// Not reported: the id MUTATED_OUTSIDE_OWNER had before it was renamed.
@Suppress("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER")
fun stop(scene: Scene) {
    scene.capturing.value = false
}

// Not reported: the old id with the suffix of the severity in effect.
@Suppress("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER_WARNING")
fun pause(scene: Scene) {
    scene.capturing.value = false
}

// Not reported: the old id on the statement itself.
fun resume(scene: Scene) {
    @Suppress("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER")
    scene.capturing.value = true
}

// Reported: an old id of another diagnostic suppresses nothing here.
@Suppress("KOTRAIL_IMPLICIT_RECEIVER_FROM_OUTER_SCOPE")
fun reset(scene: Scene) {
    <!KOTRAIL_MUTATED_OUTSIDE_OWNER_WARNING!>scene.capturing.value = false<!>
}

class View {
    var text: String = ""
}

class Screen(val view: View) {
    var text: String = ""

    // Not reported: the id IMPLICIT_RECEIVER_AMBIGUOUS had before it was renamed.
    @Suppress("KOTRAIL_IMPLICIT_RECEIVER_FROM_OUTER_SCOPE")
    fun bind() {
        view.apply {
            text = "a"
        }
    }

    // Reported: no suppression.
    fun rebind() {
        view.apply {
            <!KOTRAIL_IMPLICIT_RECEIVER_AMBIGUOUS!>text<!> = "b"
        }
    }
}

/* GENERATED_FIR_TAGS: assignment, classDeclaration, functionDeclaration, lambdaLiteral, primaryConstructor,
propertyDeclaration, stringLiteral */
