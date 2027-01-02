# Distinct type arguments

**Diagnostic:** `KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT` (error, on the type reference)
**Key:** `rules.distinctTypeArguments` (on by default)
**Settings:** `boundaryTypes`, `boundaryAnnotations`, `primitives`

## What it rejects

```kotlin
val names: Map<String, String>
fun size(): Pair<Int, Int>
fun tag(tags: Map<String, List<String>>)
fun ranges(): List<Pair<Long, Long>>
```

## What it asks for

```kotlin
@JvmInline
value class UserId(val raw: String)

@JvmInline
value class DisplayName(val raw: String)

val names: Map<UserId, DisplayName>
```

`Map<String, String>` does not say what its keys or its values are, and code that swaps them
compiles. With a value class for each, the type says what the map holds and the swap is a
compile error. A typealias says it too, but does not stop the swap.

There is no fix: the names of the new types are the author's to choose.

## When it fires

The same built-in type (`primitives`) stands twice or more among the type's arguments, at any
depth, nullable or not, in the written type of:

- a property;
- the return type of a function;
- a parameter of a function or a constructor, the element type for a `vararg`.

The declaration is visible beyond its file or class: it is not `private`, not local, and not a
member of a private or local class. A property declared in a primary constructor is reported
once, and counts as visible when either the constructor or the property is: the callers of
`class Catalog(private val titles: Map<String, String>)` write the type too.

Type aliases are looked through: a property of type `Names` is reported when `Names` stands for
`Map<String, String>`.

## When it stays quiet

- The arguments differ (`Map<UserId, String>`), or the built-in type stands there once
  (`List<String>`).
- The arguments are type parameters (`Map<K, V>`).
- The type is inferred.
- The type is fixed elsewhere: the declaration is an `override`, an `actual`, `external` or a
  member of an `external` class, or it carries one of `boundaryAnnotations`, itself or through
  the function it is a parameter of.
- The type, or the part of it that repeats, is one of `boundaryTypes`.
- A function type (`(Int, Int) -> Int`): it has parameters, not type arguments, and is not looked
  into.

## Settings

```yaml
rules:
  distinctTypeArguments:
    boundaryTypes: [com.acme.net.HttpHeaders]
    boundaryAnnotations: [retrofit2.http.HeaderMap, retrofit2.http.QueryMap, com.acme.rpc.Endpoint]
    primitives: [String, Int, Long]
```

- `boundaryTypes` (default empty) names the types that really map text to text: HTTP headers,
  environment variables. An entry is the fully qualified name of a class or of a typealias, so
  `typealias HttpHeaders = Map<String, String>` can be allowed where it is used by that name while
  a plain `Map<String, String>` stays reported. It holds inside another type too
  (`List<HttpHeaders>`).
- `boundaryAnnotations` replaces the default list, Retrofit's `@HeaderMap`, `@QueryMap` and
  `@FieldMap`.
- `primitives` replaces the default list, of which it must be a subset: `String`, `Int`, `Long`,
  `Double`, `Float`, `Short`, `Byte`, `Char` and `Boolean`.

## Related rules

[Nested type arguments](nested-type-arguments.md) asks for a name for the whole shape, and leaves
a type to this rule while this rule reports it. [Prefer value class](prefer-value-class.md)
turns a one-field data class into the kind of type this rule asks for.

## Fixtures

`compiler-tests/testData/diagnostics/distinctTypeArguments.kt`, and
`distinctTypeArgumentsPrimitives.kt` for `primitives`.

## Implementation notes

`fir/checkers/DistinctTypeArgumentsChecker.kt`, a `FirCallableDeclarationChecker`, which also runs
for value parameters, so that a `@Suppress` on a parameter applies. `fir/checkers/DeclaredType.kt`
decides which declarations are judged, for this rule and for nested type arguments. An inferred
type is told by its type reference, whose source is missing or fake. An alias in `boundaryTypes`
is matched through the abbreviated type the compiler keeps next to the expanded one.
