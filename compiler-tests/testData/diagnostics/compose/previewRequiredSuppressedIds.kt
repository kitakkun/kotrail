// KOTRAIL_CONFIG: rules.compose.previewRequired=warning
// A @Suppress on a composable, or on a class around it, names the diagnostic by the ids a
// suppression anywhere else takes: its name at the severity in effect included.
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Not reported: the name the diagnostic has at the severity in effect.
@Suppress("KOTRAIL_COMPOSABLE_WITHOUT_PREVIEW_WARNING")
@Composable
fun Demoted(modifier: Modifier = Modifier) {
    Box(modifier) { Text("demoted") }
}

// Not reported: the same on the class around it.
@Suppress("KOTRAIL_COMPOSABLE_WITHOUT_PREVIEW_WARNING")
object Widgets {
    @Composable
    fun Inner(modifier: Modifier = Modifier) {
        Box(modifier) { Text("inner") }
    }
}

// Not reported: the base name, at either severity.
@Suppress("KOTRAIL_COMPOSABLE_WITHOUT_PREVIEW")
@Composable
fun Base(modifier: Modifier = Modifier) {
    Box(modifier) { Text("base") }
}

// Reported: no suppression.
@Composable
fun <!KOTRAIL_COMPOSABLE_WITHOUT_PREVIEW_WARNING!>Plain<!>(modifier: Modifier = Modifier) {
    Box(modifier) { Text("plain") }
}

/* GENERATED_FIR_TAGS: functionDeclaration, lambdaLiteral, objectDeclaration, stringLiteral */
