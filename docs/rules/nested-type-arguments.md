# Nested type arguments

**Diagnostic:** `KOTRAIL_NESTED_TYPE_ARGUMENTS` (error, on the type reference)
**Key:** `rules.nestedTypeArguments` (on by default)
**Settings:** `minTypeArguments` (default `3`)

## What it rejects

```kotlin
val orders: Map<UserId, List<Order>>
fun track(pending: Map<UserId, Set<OrderId>>)
fun pairs(): List<Pair<UserId, OrderId>>
```

## What it asks for

```kotlin
typealias OrdersByUser = Map<UserId, List<Order>>

val orders: OrdersByUser
```

or, when operations or invariants belong with it, a class:

```kotlin
class Orders(private val byUser: Map<UserId, List<Order>>) {
    fun of(user: UserId): List<Order> = byUser[user].orEmpty()
}
```

A type argument with type arguments of its own makes the reader unpack the shape at every place
the type is written. A name says what it is once.

There is no fix: choosing between a typealias and a class, and naming it, is the author's call.

## When it fires

At least one of the type's arguments has type arguments of its own, and the type has
`minTypeArguments` or more in total, counted at every depth: `Map<UserId, List<Order>>` has three,
the two of `Map` and the one of `List`. A star projection does not count.

The declarations are those of [Distinct type arguments](distinct-type-arguments.md): a property, a
return type or a parameter with a written type, visible beyond its file or class.

The type is taken as written. An alias counts with the arguments it is given, not with those it
stands for: with `typealias ById<T> = Map<UserId, T>`, `ById<List<Order>>` has two.

## When it stays quiet

- Fewer arguments: `Flow<List<Item>>`, `StateFlow<List<Item>>` and `Result<List<T>>` have two.
- No nesting: `Map<UserId, Order>`, `Triple<A, B, C>`, `Map<KClass<*>, Order>`.
- The type is inferred, or is fixed elsewhere: an `override`, an `actual`, `external`.
- The property is the only parameter of its class's primary constructor, as in
  `class Orders(val byUser: Map<UserId, List<Order>>)`: that class is the name.
- A function type has parameters rather than type arguments and counts as none:
  `Map<UserId, (Order) -> Unit>` has two.
- Distinct type arguments reports the same type. Its value classes come first; a type that is
  still nested afterwards is reported on the next build. Where that rule is off, suppressed or
  excluded, this one reports.

## Settings

```yaml
rules:
  nestedTypeArguments:
    minTypeArguments: 4
```

## Related rules

[Distinct type arguments](distinct-type-arguments.md) asks for value classes where a built-in type
repeats.

## Fixtures

`compiler-tests/testData/diagnostics/nestedTypeArguments.kt`, and `nestedTypeArgumentsMinimum.kt`
for `minTypeArguments`.

## Implementation notes

`fir/checkers/NestedTypeArgumentsChecker.kt`, a `FirCallableDeclarationChecker` over the
declarations `fir/checkers/DeclaredType.kt` selects. Arguments are counted on the abbreviated type
the compiler keeps for an alias, else on the type itself. The message quotes the source of the
type reference on one line.
