# Suppress reason

**Diagnostics:** `KOTRAIL_SUPPRESS_WITHOUT_REASON` (error, on the annotation), `KOTRAIL_SUPPRESS_UNKNOWN_ID` (error, on the id), `KOTRAIL_SUPPRESS_RENAMED_ID` and `KOTRAIL_SUPPRESS_REMOVED_ID` (warning, on the id)
**Key:** `rules.suppressReason` (on by default); `suppressRetiredId` carries the severity of the renamed- and removed-id warnings
**Settings:** `annotations` (default: `kotlin.Suppress`, `android.annotation.SuppressLint`), `ids` (default: `*`), `exemptIds` (default: `unused`, `UNUSED`, `UNUSED_*`)
**Fix:** automatic for a renamed id and for an unknown id with exactly one close match (`kotrailFix` writes the current id), and for a removed id where deleting it leaves clean code

## What it rejects

A suppression annotation that carries no written reason, whatever check it silences:

```kotlin
@Suppress("KOTRAIL_CATCH_TOO_BROAD")      // reported: why is the broad catch fine here?
fun poll() {
    try { device.read() } catch (e: Exception) { log(e) }
}

@Suppress("UNCHECKED_CAST")               // reported: why is the cast safe?
fun <T> decode(raw: Any): T = raw as T
```

## What it asks for

```kotlin
// The SDK throws its own base type; anything else here is a bug in the SDK.
@Suppress("KOTRAIL_CATCH_TOO_BROAD")
fun poll() {
    try { device.read() } catch (e: Exception) { log(e) }
}
```

or the same on the annotation's line: `@Suppress("KOTRAIL_CATCH_TOO_BROAD") // the SDK throws
its own base type`. A suppression on a parameter can also take its reason from the parameter's
tag in the KDoc, which keeps comments out of the parameter list:

```kotlin
/**
 * Polls the device.
 *
 * @param timeoutMillis the SDK takes milliseconds
 */
fun poll(
    host: String,
    @Suppress("KOTRAIL_PREFER_DURATION") timeoutMillis: Long,
)
```

A suppression silences a check for every later reader, who then has to
guess why; the reason belongs next to the annotation, not in a commit message or a review
thread that the reader will not find. An assistant that runs into a Kotrail error reaches for
`@Suppress` first; asked for a reason, it either writes the real one down or finds out that
there is none and fixes the code.

## When it fires

- A declaration, the file (`@file:Suppress(...)`), or a statement or an expression carries an
  annotation from `annotations` (`kotlin.Suppress` and `android.annotation.SuppressLint` by
  default), and one of the annotation's string arguments matches a glob in `ids` (`*` by
  default: every suppression owes a reason) and no glob in `exemptIds`. A Kotrail check, an
  `UNCHECKED_CAST` (why the cast is safe) and a `DEPRECATION` (why the old API is still used)
  are all worth a line.
- A suppression written on a statement is checked like one on a declaration: a call
  (`@Suppress("DEPRECATION") legacy()`), a cast and what is done with it
  (`@Suppress("UNCHECKED_CAST")` on the line above `(raw as List<T>).forEach { ... }`), an
  assignment (`count = legacy()`, `holder.total += legacy()`, `count++`), a block
  (`if (ready) @Suppress("DEPRECATION") { ... }`), a lambda
  (`run @Suppress("DEPRECATION") { ... }`), an expression inside an initializer
  (`val names = @Suppress("UNCHECKED_CAST") (raw as List<String>)`). Each annotation is
  reported once: on a local `val`, the annotation is the property's, and an assignment the
  compiler rewrites into several steps is reported on the statement as written.
- An annotation that mixes an exempt id with another, `@Suppress("unused", "DEPRECATION")`, is
  checked: the message quotes the annotation as written, so it names the id that owes the
  reason.
- No comment is on the annotation's line (before or after it, `//` or a block), on the line
  above, or a comment block that ends within two blank lines above the annotation (or the
  first member of a group of suppressed declarations, below); the line above may be a `//`
  line, or the line a block comment or KDoc ends on.
- A file annotation (`@file:Suppress(...)`) takes only a comment on its own line or on the
  line directly above: a license or file header followed by a blank line is not its reason,
  and a file annotation is never part of a group.
- Any comment text counts; the rule does not judge it. Three or more blank lines between a
  comment and the annotation break the link, and so does any other line: the comment is about
  something else.

## When it stays quiet

- A comment above a group of suppressed declarations counts for the whole group: walking up
  from the annotation, a declaration that carries a checked suppression is a member, and a
  single blank line between members is crossed; the walk stops at a declaration without one.
  A section comment set off from the first member by one or two blank lines still counts. The
  walk reads lines, not declarations, so consecutive suppressed statements form a group too.

  ```kotlin
  // Legacy entry points kept for the old callers until they migrate.
  @Suppress("KOTRAIL_CATCH_TOO_BROAD") fun pollV1() { ... }

  @Suppress("KOTRAIL_CATCH_TOO_BROAD") fun pollV2() { ... }    // fine: the comment covers the group

  fun pollV3() { ... }

  @Suppress("KOTRAIL_CATCH_TOO_BROAD") fun pollV4() { ... }    // reported: pollV3 ended the group
  ```
- An annotation not on `annotations` (`@OptIn` is a contract, not a suppression), or a
  suppression none of whose ids matches `ids`.
- A suppression whose ids all match `exemptIds` (`unused`, `UNUSED` and `UNUSED_*` by default): a member
  invoked through a framework (a serializer, a reflection-bound callback) carries
  `@Suppress("unused")` for a reason that is always the same, so writing it down every time
  says nothing. A project that wants only Kotrail's suppressions explained, or more ids
  exempted, sets the lists:

  ```yaml
  rules:
    suppressReason:
      ids: ["KOTRAIL_*"]
      exemptIds: ["unused", "UNUSED", "UNUSED_*", "NAME_SHADOWING"]
      annotations: [kotlin.Suppress, android.annotation.SuppressLint, com.acme.lint.Ignore]
  ```
- The annotation is one of several on the declaration: a comment above the stack, or on the
  annotation's own line, is what counts; the other annotations' lines are walked through.
- The annotation is on a value parameter, and the KDoc of the declaration around it has text
  under the parameter's tag: `@param <name>` in the KDoc of the function or constructor, or in
  the KDoc of the class for a parameter of the primary constructor, where a `val` or `var` may
  have `@property <name>` instead (an annotation targeted at the property,
  `@property:Suppress(...)`, takes the same). The tag's text runs to the next tag, and any text
  counts; a tag without text, the tag of another parameter, or `@property` on a parameter that
  declares no property does not.
- A comment inside a parameter list that this rule takes as the reason of a suppression on one
  of its parameters is left alone by [No parameter comments](no-parameter-comments.md), so the
  two rules agree on either form.
- Generated code, by the project's `generated` settings, like every rule.

## Ids that name no diagnostic

A `@Suppress` id that starts with `KOTRAIL_` and names no current Kotrail diagnostic is reported
on the id, whatever `annotations`, `ids` and `exemptIds` say:

```kotlin
@Suppress("KOTRAIL_STATE_WRITTEN_OUTSIDE_OWNER")   // warning: renamed to KOTRAIL_MUTATED_OUTSIDE_OWNER
fun stop(scene: Scene) { ... }

@Suppress("KOTRAIL_FIRE_AND_FORGET_LAUNCH")        // warning: removed; delete it
fun start(scope: CoroutineScope) { ... }

@Suppress("KOTRAIL_MUTATED_OUTSIDE_OWNR")          // error: did you mean KOTRAIL_MUTATED_OUTSIDE_OWNER?
fun resume(scene: Scene) { ... }
```

- An id the diagnostic had before it was renamed is `KOTRAIL_SUPPRESS_RENAMED_ID`, a warning: the
  old id still suppresses the diagnostic as if it named the new id, so a rename breaks no build,
  and `kotrailFix` writes the new id. An old id with a severity suffix (`_WARNING`, `_ERROR`)
  becomes the new id with the same suffix. The renames are listed in `KotrailDiagnostics.RENAMED`.
- An id of a diagnostic that was removed with its rule is `KOTRAIL_SUPPRESS_REMOVED_ID`, a warning
  too: it suppresses nothing, but dropping a rule breaks no build. `kotrailFix` deletes the id with
  the comma next to it, or the whole annotation when the id is its only argument: its line when
  nothing else is on it, or up to a comment after it, which stays as it was. It leaves the
  annotation alone when a comment stands between the id and its neighbor, or when code precedes
  the annotation on its line and a comment follows it. The removed ids are listed in
  `KotrailDiagnostics.REMOVED`, starting with `KOTRAIL_FIRE_AND_FORGET_LAUNCH`.
  `kotrailFix --rules suppressRetiredId` after an upgrade applies only the renamed- and
  removed-id fixes.
- Any other id is `KOTRAIL_SUPPRESS_UNKNOWN_ID`, at the rule's severity: it suppresses nothing,
  so a misspelling would otherwise leave the finding it was written for reported, or the
  suppression dead, without a word. The message names the current ids close to it, nearest first
  (at most a fifth as many edits as the id has characters after `KOTRAIL_`, and between one and
  three), and `kotrailFix` writes the id when exactly one is that close.
- A current id is fine at either severity (`KOTRAIL_PREFER_VAL`, `KOTRAIL_PREFER_VAL_WARNING`) and
  in any case, since the compiler reads suppressed ids in upper case.
- Ids without the `KOTRAIL_` prefix belong to the compiler and to other tools, and are left
  alone. Only `kotlin.Suppress` is read: it is the annotation the compiler suppresses by.
- A file annotation (`@file:Suppress(...)`) and a suppression on a statement or an expression are
  checked like one on a declaration.

## Related rules

Every other rule: this one keeps their suppressions honest. The `@Suppress` names a rule's
diagnostic; the comment says why the rule does not apply here.

## Fixtures

`compiler-tests/testData/diagnostics/suppressReason.kt`, KDoc tags of parameters included; the
reason of a suppression inside a parameter list, as No parameter comments sees it, in
`compiler-tests/testData/diagnostics/noParameterComments.kt`. Renamed and unknown ids, on a file
annotation and on a statement, with their fixes, in `suppressReasonIds.kt`; an old id that keeps
suppressing the renamed diagnostic in `suppressRenamedIds.kt`; removed ids and the shapes their
fix leaves clean, or does not touch, in `suppressRemovedIds.kt`.

## Implementation notes

`fir/checkers/SuppressReasonChecker.kt`: `Declarations`, a basic declaration checker that sees
every annotated declaration (a local one and a lambda's anonymous function included) and the
file, and `Statements`, a basic expression checker that sees every annotated statement and
expression. The raw FIR builder puts the annotations of an annotated expression on the
expression itself, and those of an annotated lambda on its anonymous function, a declaration.
For each annotation from `annotations` with a string argument that matches `ids` and not
`exemptIds` (`comments/SuppressedIds.kt`), the checker asks `comments/SuppressionReason.kt`
whether the file's text has a comment on the annotation's line, above it, or above its group;
FIR keeps no comment nodes, so the decision is made on the source text around the annotation's
offsets. For a value parameter, and a property made from a primary-constructor parameter, it then
reads the KDoc that the source of the declaration around it starts with (the function, the
constructor, or the class for a primary constructor, found through the parameter's
`containingDeclarationSymbol` and the checker context) for the parameter's tag. The lines that
hold a comment's reason are handed to No parameter comments as well
(`SuppressReasonChecker.reasonLines`), which leaves the comments on them alone. A property made
from a constructor parameter and a default accessor share the
annotations written on the parameter or the property; only the targeted ones (`@property:`,
`@get:`) are checked there. An augmented assignment is desugared into an assignment around its
operator call (`count += 1`), inside a block when it has a receiver (`holder.total += 1`), and
each of them carries the statement's annotations; `Statements` skips an annotation that an
enclosing annotation container in the checker context already carries, so each annotation is
reported once.

Both checkers hand the same annotations to `reportNonCurrentIds`, which reads the string literals
of each `kotlin.Suppress` and looks every `KOTRAIL_` id up in `fir/DiagnosticIds.kt`: the current
ids are the names of the factories in the renderer map, at either severity; a renamed id is
followed through `KotrailDiagnostics.RENAMED`, and a removed one found in
`KotrailDiagnostics.REMOVED`; the close ids are found by edit distance. The report is on the
string literal; the fix of a removed id reads the file's text around it to take a comma or the
whole annotation along. Whether a renamed id still suppresses is decided in
`reportKotrail` (`fir/KotrailReporting.kt`), which counts an old id among the suppressed names as
the current one.
