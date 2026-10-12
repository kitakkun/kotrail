# Narrative order

**Diagnostics:** `KOTRAIL_HELPER_BEFORE_FIRST_USE` (error, on the function name),
`KOTRAIL_HELPER_FAR_FROM_CALLER` (error, on the helper's name; on the first member's name for a
run), `KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS` (error, on the helper's name)
**Key:** `rules.narrativeOrder` (on by default)
**Settings:** `maxCallerDistance` (default `100` lines; `0` switches the distance check off),
`maxHelperNoise` (default `60` percent), `keepExtensionsWithReceiver` (default `false`),
`families` (default empty)
**Fix:** automatic for the order (`kotrailFix` moves the function to just after its first
caller) and for the distance when the helper and its caller share a container (it moves the
helper, or the whole run, to just after its caller, or a property above it to just before),
either with the private functions only the moved ones call that the move would leave out of
place; and for a helper outside its caller's class when the move keeps the meaning of every name
it uses (a function moves after its caller, a property into the companion object)

## The story

Read from the top, a file should tell the story first and the details after, the way a newspaper
article does. A private helper exists for the code that calls it, so it has one right place:
after that code, and close to it. A helper placed above its caller makes the reader hold a detail
before learning what it is for; a helper placed far below makes the reader who follows the call
scroll past code they did not come for, and back again. A helper below its caller lets the
reader stop once the story is clear, and find the detail right there when they do follow the
call.

The rule checks both halves. The order check asks that a private function come after the first
declaration that uses it; the distance check asks that a private helper, once in that order, not
sit far from its only caller.

## The order check

### What it rejects

A private function declared before the first declaration that uses it:

```kotlin
private fun parseHeader(bytes: ByteArray): Header { ... }     // reported

fun load(bytes: ByteArray): Document {
    val header = parseHeader(bytes)
    ...
}
```

### What it asks for

```kotlin
fun load(bytes: ByteArray): Document {
    val header = parseHeader(bytes)
    ...
}

private fun parseHeader(bytes: ByteArray): Header { ... }
```

A private function's callers are all in the same class or file, so the order is decidable.

### When it fires

- The function is `private` and has a body.
- Some other declaration of the same container (a function, a property initializer or accessor,
  an `init` block) calls it or takes a reference to it, and the earliest such declaration comes
  after the function.

### When it stays quiet

- Nothing in the container uses the function, or the function is not private (a public
  function may be called from anywhere, and its order is a different question).
- The function and its first user use each other (mutual recursion): neither order tells the
  story.
- Nested classes are containers of their own; a helper used only from a nested class is ordered
  within that class. A top-level helper used only by members of a class comes after the class.

## The distance check

### What it rejects

A private helper used by one declaration only, placed far below it with unrelated code between
the two (or, for a private top-level property, far above it):

```kotlin
fun load(bytes: ByteArray): Document {            // line 1
    val header = parseHeader(bytes)
    ...
}

fun render(document: Document): String { ... }     // lines 12-50: nothing load needs
fun export(document: Document): File { ... }       // lines 52-90: nothing load needs

private fun parseHeader(bytes: ByteArray): Header { ... } // line 120: reported
```

### What it asks for

```kotlin
fun load(bytes: ByteArray): Document {
    val header = parseHeader(bytes)
    ...
}

private fun parseHeader(bytes: ByteArray): Header { ... }

fun render(document: Document): String { ... }
fun export(document: Document): File { ... }
```

The order is right, `parseHeader` comes after `load`, but a reader who follows the call has to
scroll past `render` and `export` to reach it. A private helper with one caller belongs right
after that caller, where the reader who follows the call finds it.

### The caller's other helpers

The caller's other helpers are not unrelated code. When `load` calls `parseHeader`, `parseBody`
and `parseFooter`, written below it in that order, `parseFooter` is many lines from `load` only
because the other two sit between; that is the right layout, and only one of them can come
first. Those lines count neither toward the distance nor toward the noise. The same goes for
anything they use in turn: the caller's closure, the declarations of the file it references,
transitively. The properties of the caller's own class and of its companion object are not part
of it: a reader takes a field or a constant as vocabulary, the way they take a parameter, rather
than as a place they go to.

### Runs

A run of helpers is one unit. When a screen draws six icons, each a private composable it alone
calls, written one after another, they cannot all sit next to it: the blank lines between them
push the later ones past the distance even when the first is right where it belongs. The run is
measured from its member nearest the caller, and when that one is placed, so are the rest. When
that one is far, the whole run is, and the rule reports the run once, on its first member, rather
than once per icon:

```text
Only 'icon' uses the run of 'homeIcon' and the 5 helpers after it, 140 lines away: put it right
next to 'icon' so the reader who follows the call finds it without scrolling past unrelated code.
```

### Direction

A private function above its first caller is the order check's finding, so the distance check
looks for functions below their caller only. A private top-level property, which the order check
leaves alone, is measured in both directions: below its only caller, as for a function, and above
it, with the same thresholds. A private top-level `val` read by a single caller a hundred lines
further down, with unrelated code between, is as far from its reader as a helper function would
be.

### When it fires

- The declaration is a helper: a private function, at the top level or in a class, or a private
  top-level property.
- Exactly one declaration of the file references it, and that caller is a function or a
  property with an accessor body.
- The caller starts above the helper; or the helper is a private top-level property and starts
  above its caller.
- The first lines of the two are more than `maxCallerDistance` lines apart once the lines of the
  caller's closure between them are left out.
- At least `maxHelperNoise` percent of the lines from the caller to the helper belong neither to
  the pair nor to the caller's closure: the reader scrolls past more unrelated code than the
  code they came for.
- The helper does not continue a placed run: walking from it toward the caller, the
  declarations of the same container are other helpers with the same only caller, all of them
  far as well, until a declaration that is not one of them (the caller, an unrelated declaration,
  another caller's helper).

A far run, helpers with the same only caller written one after another with no other
declaration of the container between, all of them far, is one finding, reported on its first
member in source order at the distance of its member nearest the caller.

### When it stays quiet

- The helper has no caller in the file, or several: there is no single place it belongs.
- The helper is a member of an `object` or a companion object, or a property of a class: those
  are constants and entry points a reader looks up by name, and fields laid out at the top by
  convention, not helpers whose place is a choice.
- The helper is a constant: a `const val`, or a `val` without accessors or a delegate built only
  from constants. Those are literals and `const` references, enum entries, `to` pairs of them, the
  stdlib's read-only collection and array factories over them (`listOf`, `setOf`, `mapOf`,
  `listOfNotNull`, `arrayOf`, the primitive `*ArrayOf`, `emptyList` and their kin), and a call
  or property access on a constant that is not a table (`16.dp`, `30 * 1000`,
  `500.milliseconds`). A reader looks a constant, a table of them included, up by name wherever
  it sits; a call on a table (`listOf(1, 2).shuffled()`) or a mutable collection is not one.
- The helper is a factory: a function returning a class of the same file declared within 30
  lines of it, before or after. It is placed by the type it builds, not by its caller.
- The caller is a class header or `init` block, or a property initializer: those are not code a
  reader follows into a call.
- The helper is an override.
- The helper is close to its caller once the caller's closure between them is left out, or most
  lines between the two belong to the pair and the caller's closure (a long caller with its
  helper right after it, or the last of several helpers written in call order).
- The helper is part of a run whose member nearest the caller is neither past the distance nor
  mostly noise away.
- `maxCallerDistance` is `0`, or the file is in a test source set (`src/test`, `src/*Test`): the
  order check still runs there.

## A helper outside its caller's class

A top-level private function or property whose only caller is a member of a class has no good
place outside that class. Top-level declarations sit only above or below the class, and the order
check keeps a function after it, whose member is its first user; the distance check measures from
the member, so a long class puts it far wherever it sits:

```kotlin
class Parser {
    fun parse(s: String): Int = tokenize(s).size

    // ... 150 lines of other members ...
}

private fun tokenize(s: String): List<String> = s.split(" ")   // reported
```

When the distance check would report such a helper (or a run of them), it reports
`KOTRAIL_HELPER_OUTSIDE_CALLER_CLASS` instead, asking for a function to become a private member
right after the caller:

```kotlin
class Parser {
    fun parse(s: String): Int = tokenize(s).size

    private fun tokenize(s: String): List<String> = s.split(" ")

    // ... the other members ...
}
```

and for a property to move into the class or its companion object, where the reader of the
class finds it with the class rather than past it (into the object itself when the caller's class
is an `object`):

```text
Only 'capture' of 'Screen' uses 'screenshotFallback': make it a private property of 'Screen' or of
its companion object, where the reader of 'capture' finds it with the class.
```

The fix moves it there, with the private functions of its container that only the moved ones
call, transitively, wherever they sit: once their callers are in the class, they belong there
too. A function goes right after its caller; a property into the companion object, after its last
property, into the class itself when it is an `object`, or into a new `private companion object`
at the end of a plain class's body:

```kotlin
class Queue {
    fun drain(): Int = pending.size

    // ... the other members ...

    private companion object {
        private val pending = mutableListOf("a")
    }
}
```

Inside the class body more names are in scope than at the top level: the members of the class and
of the classes around it, those they inherit, their companion objects' and their supertypes'
companion objects', their nested classes and their type parameters. Any of them can capture a name
the moved code resolves to something else today, so the fix is offered only when none can, and
the finding comes without one when:

- a name the moved code calls, reads or references without a receiver is a member of one of those
  classes (or a Java getter a synthetic property of that name reads), or, on a receiver, a member
  extension of one; or a name it writes in a type, a qualifier or a constructor call is one of
  their nested classes or type parameters;
- the moved code says `this` or `super`, or takes an implicit extension receiver from outside it;
- one of those classes already has a member named like a moved declaration, or its container
  another declaration of that name, an overload the move would split;
- something other than the moved declarations and the members of the class uses one of them, a
  secondary constructor or an enum entry, or a call reaches one through an explicit receiver;
- a moved declaration is not private, is `expect`, `actual` or `external`, carries an annotation
  or context parameters, or is an extension; or, for a property, its initializer or delegate reads
  another top-level property of the file, whose initialization order the move changes;
- a moved line would have to be re-indented inside a raw string, which changes its value;
- for a property, the class has no companion object and cannot take a new one cleanly: an
  interface, an enum class, an inner class, an `expect` class.

A function only the moved ones call that one of these keeps out stays where it is, and so do the
functions only it calls. A constant stays out of all of it: the distance check does not measure
one.

The same holds a level down. A private function of a class whose only caller is a member of a
class nested in it has no good place in the outer class either, and the finding says where it sits:

```text
Only 'read' of 'Decoder.Reader' uses 'decode', a member of 'Decoder': make it a private member of
'Decoder.Reader' right after 'read', where the reader who follows the call finds it.
```

The fix moves it into the nested class under the same conditions, with one more: an inner class
reaches the instance of the outer class and its type parameters, and a nested class that is not
inner reaches neither, so a function that reads the outer class's state does not move into one,
and neither does one the nested class calls through an outer instance (`codec.checksum(bytes)`).

A top-level extension, a function or a property, whose only caller is a member of a class is not
reported at all:

```kotlin
class Requester {
    fun send(request: Request): Int = request.headersWithBodyDefaults().size

    // ... 150 lines of other members ...
}

private fun Request.headersWithBodyDefaults(): Map<String, String> = headers + defaults   // not reported
```

An extension means something for its receiver alone, so it stays at the top level; there the
class's length keeps it far from its caller, and neither the class nor the distance can change
without making it something else (a member extension, callable only where the class is a
receiver). A far extension whose caller is top-level too is still reported as far, with the fix.

## Settings

| Setting | Default | Meaning |
|---|---|---|
| `maxCallerDistance` | `100` | Lines a private helper may sit from its only caller, first line to first line, before it is reported; lines of the caller's closure between the two do not count. `0` switches the distance check off; the order check remains. |
| `maxHelperNoise` | `60` | Percent of the lines from the caller to the helper that belong neither to the pair nor to the caller's closure, from which a helper past `maxCallerDistance` is reported. |
| `keepExtensionsWithReceiver` | `false` | Whether an extension declared right after the class of its receiver, with only other extensions of that class between, keeps its place next to the type (see [Placements kept on purpose](#placements-kept-on-purpose)). |
| `families` | `[]` | Globs over function names (`as*`, `to*`); private functions of one container written one after another whose names match the same glob are one unit (see [Placements kept on purpose](#placements-kept-on-purpose)). |

```yaml
rules:
  narrativeOrder:
    maxCallerDistance: 100
    maxHelperNoise: 60
    keepExtensionsWithReceiver: false
    families: []
```

Both thresholds have to hold: a long caller with its helper right after it is far by distance
but has no noise. Measured on a real codebase, the distance of a helper from its only caller had
a median of 27 lines and a 90th percentile of 117, and the share of unrelated lines between them
a median of 24 percent and a 90th percentile of 75; the defaults sit near the 90th percentile of
both, so only the tail is reported.

## Placements kept on purpose

A project can keep a placement the rule would otherwise report and name it in the settings.

With `keepExtensionsWithReceiver: true`, an extension, a function or a property, declared in the
same file as the class of its receiver, after that class with only other extensions of that class
between, keeps its place next to the type. A derivation such as `leaves` belongs with
`PermissionNode`, wherever its callers are:

```kotlin
class PermissionNode(val children: List<PermissionNode>)

private val PermissionNode.leaves: List<PermissionNode>   // not reported
    get() = if (children.isEmpty()) listOf(this) else children.flatMap { it.leaves }

private fun PermissionNode.depth(): Int = ...              // not reported, though declared before its first user
```

Neither check reports such an extension, and no fix takes it along. One with any other
declaration between it and the class is not kept.

With `families`, a list of globs over function names, private functions of one container written
one after another, with no other declaration between, whose names match the same glob are one
unit, a family; a function takes the first glob it matches. The readers of a JSON value, kept
together on purpose, are one family with `families: [as*]`:

```kotlin
fun readInt(value: String): Int = value.asInt()

private fun String.asBoolean(): Boolean = this == "true"   // not reported: the family's first use is readInt
private fun String.asFloat(): Float = toFloat()
private fun String.asInt(): Int = toInt()

fun readFlag(value: String): Boolean = value.asBoolean()
```

The family is placed by the earliest use of any of its members: the order check reports it once,
on its first member, when that one is above the first declaration that uses any of them, and its
fix moves the family after that declaration, in its order. The distance check judges it as one
helper, whose callers are those of all its members, uses between them aside: far from its only
caller, it is one finding, on its first member, and the fix moves it as one; with several callers
it has no single place and is not reported. A fix of another helper takes a family along only
whole, when the family's callers are all in what moves.

## Fix

- **Order:** the function's lines are deleted and inserted after its first user, separated by a
  blank line and indented like it.
- **Distance:** when the helper and its caller are siblings, both top-level or both members of
  the same class body, the helper moves right after its caller, a run as one block in its order,
  and a private top-level property above its caller right before it. A helper property whose
  initializer or delegate reads another top-level property of the file keeps its place, since
  moving it would change the order in which the two are initialized, and so does a run with such
  a member: the diagnostic comes without a fix. A property without either, only a getter, has
  nothing to initialize and moves, a recursive extension that reads itself
  (`val Node.leaves get() = children.flatMap { it.leaves }`) included. A pair that is not
  siblings has no fix either.
- **Outside the caller's class:** the helper moves into the class, a function right after its
  caller and a property into the companion object, with the private functions only the moved
  ones call, when that keeps the meaning of every name they use (see above).
- **Blank lines:** a moved declaration leaves no gap behind. Its lines go with one of the blank
  lines that set it apart, so that two members around it keep a single blank line between them:
  the one above it when there are blank lines on both sides, else the one below it. A
  declaration that ended its class or file goes with every blank line around it, so that none is
  left before the closing brace, and declarations that sat one after another go as one block.
  Two fixes of one round that move two neighbors away then delete touching ranges, and both
  apply; only the first two members of a class body, with the opening brace above the first,
  share the blank line between them, and the second fix waits for the next round.
- **What goes along:** a fix of either check also moves the private functions of the same
  container that only the moved declarations call, transitively, when the move would otherwise
  leave them out of place: above their first caller, or, where the distance check runs, apart
  from it, with a declaration between the two that is neither moved nor called by what moves,
  however short. They follow the moved declarations, each after one of its callers and
  otherwise in source order. A function that something else calls too stays where it is, and so
  does one that the move leaves in place, right below its caller or past only what the moved
  declarations call, with the functions only it calls. Without this, a helper moved next to its
  caller would leave its own helpers behind, each a finding for the next round. Apart is not
  the distance check's far on purpose: the other fixes of the same round can move more code
  into the gap, as one that brings another helper up to a caller in between does, and push a
  helper left near its thresholds past them.

`kotrailFix --rules narrativeOrder` applies the fixes of this rule alone.

## Related rules

- [Narrow local scope](narrow-local-scope.md) asks the same of locals inside a function: declared
  where they are used, no earlier.
- [Parameter order](parameter-order.md) gives a signature the same shape: the data it works on
  first, the functions that act on it after.

## Fixtures

- `compiler-tests/testData/diagnostics/narrativeOrder.kt`: the order check.
- `compiler-tests/testData/diagnostics/narrativeOrderDistance.kt`, with its messages in
  `narrativeOrderDistance.diag.txt`: the distance check, the class-member case and the
  extension left alone.
- `compiler-tests/testData/diagnostics/narrativeOrderConstants.kt`: the constants the distance
  check leaves alone, tables among them, and values that are not constants.
- `compiler-tests/testData/diagnostics/narrativeOrderKeptExtensions.kt`: extensions kept next to the
  class of their receiver, and one that is not.
- `compiler-tests/testData/diagnostics/narrativeOrderFamilies.kt`, with its fixes in
  `narrativeOrderFamilies.fixes.txt`: families placed by the first use of any member, and
  reported and moved as one by both checks.
- `compiler-tests/testData/diagnostics/narrativeOrderSuppressed.kt`: suppressions by the base name
  at a moved severity.
- `compiler-tests/testData/diagnostics/narrativeOrderFixes.kt`, with the fixes it records in
  `narrativeOrderFixes.fixes.txt`: the functions each fix takes along, and those it leaves,
  among them one that another fix of the same round would leave far behind, and the move of a
  recursive extension property.
- `compiler-tests/testData/diagnostics/narrativeOrderFixesBlankLines.kt`, with its fixes in
  `narrativeOrderFixesBlankLines.fixes.txt`: the blank lines a moved declaration takes along,
  from the end, the middle and the start of a class, a run, and two neighbors moved by two
  fixes.
- `compiler-tests/testData/diagnostics/narrativeOrderFixesIntoClass.kt`, with its fixes in
  `narrativeOrderFixesIntoClass.fixes.txt`: helpers moved into their caller's class, an inner
  class among them, the functions that go along and stay, and the cases that get no fix.
- The `kotrailFix` functional tests of the Gradle plugin: the block move of a far run, and
  rounds of fixes after which a compilation reports nothing of this rule, one of them moving a
  chain of top-level helpers into a class.

## Implementation notes

`fir/checkers/NarrativeOrderChecker.kt`, a `FirFileChecker`. One walk over the file
(`DeclarationUses`) records, for every container (the file and every class, local ones included),
its direct declarations and what each of them uses anywhere inside it, a use being the resolved
callee of a call, a callable reference or a property access; for a class that is not local, it
also records what its header (the primary constructor) and its `init` blocks use, the code a
constructor call leads to. The order check reads it per container: a private function is
reported when the earliest declaration using it starts after it, and the fix is
`FixBuilder.moveAfter`.

The distance check, `fir/checkers/HelperDistanceChecker.kt`, builds from the same walk a model
of the file (every function, property and class outside local classes, with its line ranges,
what it references, the class that declares it, whether a class is an `object`, whether it is
private, whether a property is a constant, and for a function the lines of the same-file class it
returns) and hands it to `fir/HelperDistance.kt`, a pure function over that model that the unit
tests exercise with hand-made layouts. `HelperDistance.farFromCaller` decides a finding, walking
a far helper's same-container neighbors toward its caller for a placed member of its run; the
checker then keeps only callers that are functions or properties with an accessor body, groups
the far helpers into runs (a helper joins the run of the declaration right before it in the same
container when that one is a far helper of the same caller), and reports each run once, with
`FixBuilder.moveDeclarationsAfter` (or `moveDeclarationsBefore` for properties above their
caller) when every member and the caller are siblings. A run of helpers whose caller is a member
of a class nested in their container (any class, for top-level helpers) is reported as outside
the caller's class instead, and a top-level extension,
a function or a property, with such a caller (one with a receiver parameter) is dropped before
the runs are grouped. Outside the caller's container a run holds one kind, functions or
properties, since the two belong in different places in the class.

The fix of a helper outside its caller's class is `ClassMove`. It finds what goes along with
`HelperDistance.movedInto`, every private function of the helper's container whose callers are
all in the group, transitively, that the move may take, and judges each moved declaration with
its FIR: what it is, who uses it (`DeclarationUses`, which also records the uses through an
explicit receiver), and the names its code writes and resolves against the scopes of the
classes it enters. It moves them with `FixBuilder.moveDeclarationsAfter`,
`moveDeclarationsBefore` or `moveDeclarationsIntoNewBlock`, which re-indent the moved lines to
their new place.

The fixes within a container find what goes along with `HelperDistance.movedTogether`, over the distance check's
model, which the order check builds as well once it has a finding to fix; members of local
classes are not in the model, and an order fix there moves the function alone. It lays the file
out as the move would leave it, the moved declarations cut and inserted next to the anchor (blank
lines aside), and adds every private function of the same container whose callers are all in the
group and that the order check would report in that layout, or, while the distance check runs,
that the distance check would report or that has a declaration of the container starting between
its first caller and itself that is neither in the group nor in the closure of one of its
members. That layout is the move's alone: kotrailFix applies every fix of a round together, and
another one can widen the gap, so the thresholds are not what decides here. It repeats
with the larger group until nothing is added, and puts each function added after a caller
already placed, the first in source order that has one.

As a file checker, the rule reads a `@Suppress` on the reported helper and on the declarations
around it from the declarations themselves, since the file's context holds only the file's own:
so a suppression by the base name holds at a severity the project moved, and a suppressed finding
records no fix. `narrativeOrderSuppressed.kt` pins the first.
