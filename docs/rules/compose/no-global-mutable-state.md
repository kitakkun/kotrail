# No global mutable state (Compose)

**Diagnostics:** `KOTRAIL_GLOBAL_VAR_READ_IN_COMPOSITION` (error, on the read), `KOTRAIL_GLOBAL_VAR_WRITTEN_IN_COMPOSABLE` (error, on the assignment)
**Key:** `rules.compose.noGlobalMutableState` (on by default)
**Settings:** `handlerWrites` (default `true`)

## What it rejects

A composable that reads or assigns a plain global `var`: a top-level one, or a member of an
`object` (a companion object included):

```kotlin
var isDarkTheme = false
object Session { var user: User? = null }

@Composable
fun Header() {
    if (isDarkTheme) DarkLogo() else Logo()        // reported: never recomposes when it changes
    Text(Session.user?.name ?: "guest")            // reported
    Session.user = null                            // reported: assigned during composition
}
```

## What it asks for

State Compose can observe, handed in as a parameter:

```kotlin
class AppState { var isDarkTheme by mutableStateOf(false) }

@Composable
fun Header(isDarkTheme: Boolean, user: User?, onSignOut: () -> Unit) {
    if (isDarkTheme) DarkLogo() else Logo()
    Text(user?.name ?: "guest")
}
```

Compose recomposes a composable when the snapshot state it read changes, and a `var` is not
snapshot state. A composable that reads one shows the value it read first and is never told when
the value changes; the screen goes stale in a way no test of the composable alone reveals. A
composable that assigns one does so on every recomposition, at times nobody chose, and the rest
of the app has no way to see the change. Both are what an assistant writes when it needs a value
"from somewhere" and the nearest thing is a top-level `var` or a singleton.

## When it fires

- The function is `@Composable`.
- A property it reads or assigns is a `var` declared at the top level or in an `object`
  (companion objects included), and is not `lateinit`, delegated, or of a `State` type.
- A read counts when it runs during composition: in the body, in the lambda of an inline
  non-composable function (`let`, `forEach`), in a `remember { }`, or in a content slot (a
  `@Composable` lambda). An assignment counts in those places always, and in an event handler or
  an effect while `handlerWrites` is on (the default): a var one composable's handler writes is
  what another composable's handler reads, and neither side is observed.
- One report per variable and kind of use in a function.

## When it stays quiet

- The property is a `val`, a `const`, a `lateinit var` (set once, before any composition), a
  delegated `var` (`by mutableStateOf(...)`, `by Delegates.observable(...)`), a `var` whose
  type is a `State` (an object expression that implements `State` included), or an extension
  `var` (`var SemanticsPropertyReceiver.selected`), whose setter writes into its receiver:
  `Modifier.semantics { selected = true }` is not shared state.
- The read and the write are the lazy-init idiom, which writes once and reads what it wrote:
  `default ?: Locale.getDefault().also { default = it }`, or `if (default == null) default = ...`.
  That is a memo, not state that changes under the composable.
- The property is a member of a class instance (`holder.value`): that is the parameter's
  stability, covered by [No unstable parameter](no-unstable-parameter.md).
- A read sits in a lambda that runs after composition: an event handler, `LaunchedEffect`,
  `DisposableEffect`, a `Modifier.semantics { }` or `drawBehind { }` block, a callback stored in a
  local. Such code sees the current value when it runs.
- An assignment in such a lambda, once `handlerWrites` is switched off:

  ```yaml
  rules:
    compose.noGlobalMutableState:
      handlerWrites: false   # only assignments during composition are reported
  ```

## Related rules

[No side effect in composition](no-side-effect-in-composition.md) covers work started during
composition; [Remember keys](remember-keys.md) covers a value captured once by an effect. This
rule covers the value that is never observed at all.

## Fixtures

`compiler-tests/testData/diagnostics/compose/globalMutableState.kt`,
`compiler-tests/testData/diagnostics/compose/globalMutableStateHandlers.kt`

## Implementation notes

`fir/compose/checkers/ComposableGlobalMutableStateChecker.kt`, a function checker that walks the
body with a flag saying whether the current lambda runs during composition: inline
non-composable callees, `@Composable` parameter types and `remember*` keep the flag, every other
lambda clears it. A global `var` is a `FirPropertySymbol` that is `isVar`, not local, not
`lateinit`, without a delegate, and whose `callableId` has no class or an `object` class. Whether
its type is a `State` is read from the type's own class symbol, which a private `var` holding an
object expression has as well: asked for that object's ClassId, the symbol provider would fail
the compilation.
