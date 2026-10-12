# Must close

**Diagnostic:** `KOTRAIL_RESOURCE_NOT_CLOSED` (error, on the creation)
**Key:** `rules.mustClose` (on by default)
**Settings:** `factories` (default: the `kotlin.io` and `kotlin.io.path` stream, reader and writer factories, `java.nio.file.Files.new*`, `Files.lines`, `Files.walk`, `Files.list`, `FileChannel.open`, `ServerSocket.accept`), `ignoredTypes` (default: the in-memory `ByteArray*`, `String*` and `CharArray*` streams and `okio.Buffer`), `streamOwners` (default: `java.net.Socket`, `java.net.HttpURLConnection`, `java.lang.Process`, `java.util.zip.ZipFile`, `java.util.jar.JarFile`)

## What it rejects

A resource created in a function and neither closed nor handed on:

```kotlin
fun firstLine(path: String): String {
    val reader = File(path).bufferedReader()      // reported: nothing closes it
    return reader.readLine()
}
```

## What it asks for

```kotlin
fun firstLine(path: String): String = File(path).bufferedReader().use { it.readLine() }
```

or a `close()` in a `finally`, or handing the resource to whoever will close it. A stream, a
reader, a socket or a channel holds a file handle or a buffer the runtime frees only when a
finalizer runs, if ever; on a server or in a loop, that is a handle leak with a delay. An
assistant that needs a line from a file writes the reader and the read, and forgets the close,
because nothing in the code it is looking at says the object is a resource.

## When it fires

- A call in a function body creates a resource: a constructor of a class that is an
  `AutoCloseable` (`java.io.Closeable` included), or a call to one of `factories`.
- Nothing settles it: it is not the receiver of `use { }` or of a consuming helper that closes
  (`useLines`, `forEachLine`, `readLines`; `readText` is not one), directly, through `apply` /
  `also` / `let` / `run`, through a `?.` chain, through a wrapper whose closing closes it
  (`sink.buffer().use { }`, `stream.bufferedReader().readLines()`), or through a channel that
  closes it (below); it is not a local that the body later closes with `close()` or `use`; and
  it does not leave the function.

## When it stays quiet

- The resource leaves the function: returned (`fun open() = File(p).bufferedReader()`),
  assigned to a property (also through `also { installed = it }`, or through a local:
  `val reader = ...; registry.current = reader`), passed as an argument (also from the lambda of
  `also`, `apply`, `let`, `run`, `takeIf` or `takeUnless` called on it or on a local holding it:
  `Surface().also { surfaces += it }`, `Surface().apply { registry.add(this) }`), or the receiver
  of a bound callable reference (`thread(block = surface::close)`, `onDispose(surface::close)`).
  Whoever receives it is the owner; the rule does not follow it. A Java setter counts in both
  forms: a class loader handed to a thread, `Thread.currentThread().contextClassLoader = loader`
  or `thread.setContextClassLoader(loader)`, lives as long as the thread and is not the
  function's to close. Every call that takes the resource as an argument takes it over, so there
  is no list of ownership-taking functions to configure; only a creation that takes it in a
  scope function's lambda (`let { Wrapper(it) }`) wraps it instead, and leaves it the
  function's to close.
- The resource is chosen by an `if` or a `when` that is handed on, returned, closed or stored:
  every branch's value goes where the `if` goes. `val source = if (buffered) Wrapper(raw) else
  raw` followed by `VideoStream(source)`, the same `if` written in the argument, and
  `fun open() = if (primary) FileInputStream(a) else FileInputStream(b)` settle what each
  branch yields. A branch that jumps away (`throw`, `return`, `error(...)`) yields nothing, and a
  local initialized from another (`val copy = raw`) holds what that one holds. The wrapper that
  takes the chosen streams (`VideoStream(...)`) carries them from there, and is reported if
  nothing settles it.
- The resource is a wrapper over a borrowed stream: a stream the function received rather than
  created (a parameter, `this`, a property, the result of a call that is not a creation).
  Closing the wrapper would close the lender's stream, so the wrapper is not the function's to
  close. [Wrappers over borrowed streams](#wrappers-over-borrowed-streams) lists the forms.
- The resource wraps a stream its source owns. A source is an instance of a type on
  `streamOwners`, and its streams are `inputStream`, `outputStream` and `errorStream` (or their
  getters), directly or through a local, and an archive's `getInputStream(entry)`:
  - a stream of a `Process`: the process closes its pipes as it ends, so
    `process.inputStream.bufferedReader().readText()` needs no `close()`;
  - a stream of an `HttpURLConnection` when the function calls `connection.disconnect()`, in a
    `finally` or anywhere else in the body: the connection closes what it handed out. Without
    the `disconnect()`, a reader over `connection.inputStream` is still the function's to close;
  - a stream of any other source, a `Socket`, a `ZipFile` or a `JarFile`, when the function
    closes the source: the source is the receiver of a `use { }` around the read
    (`Socket(host, port).use { socket -> socket.getInputStream().bufferedReader().readLine() }`,
    through `it` too), or the body calls `close()` or `use` on the same local, parameter or
    property anywhere, a `finally` included. Closing a socket or an archive closes every stream
    it handed out;
  - a stream of a source that is a local holding a creation of this function
    (`val socket = Socket(host, port)`): the source carries the obligation, so when nothing
    closes it, the rule reports the socket, once, and not each reader over its streams.

  A source the function neither closes nor creates, such as a `Socket` parameter, leaves the
  reader over its stream the function's to close, and that reader is reported. A project's own
  sources go on the list, which replaces the default:

  ```yaml
  rules:
    mustClose:
      streamOwners: [java.net.Socket, java.lang.Process, com.acme.net.Channel]
  ```
- The resource is a `RandomAccessFile`, a `FileInputStream` or a `FileOutputStream` whose
  channel is settled: `RandomAccessFile(file, "rw").channel.use { }`,
  `stream.getChannel().close()`, a channel held by a local, returned or handed on. The
  `FileChannel` these hand out keeps the file as its parent and closes it from its own `close()`
  (OpenJDK, `sun.nio.ch.FileChannelImpl.implCloseChannel`), so the channel carries the file's
  obligation, and a channel nothing closes leaves the file reported.
- The type is on `ignoredTypes`: an in-memory buffer holds nothing a close would free, and a
  project's `AutoCloseable` registration handles (an uninstall token) go there too:

  ```yaml
  rules:
    mustClose:
      ignoredTypes: [java.io.ByteArrayOutputStream, okio.Buffer, com.acme.probe.Installation]
  ```
- The result comes from a function that is not a constructor and not on the list: an
  `inputStream` property, a pooled connection, a cached client. The rule cannot tell whether the
  caller owns those, so it says nothing. Add a project's own factories to `factories`:

  ```yaml
  rules:
    mustClose:
      factories: [com.acme.db.Database.openConnection, kotlin.io.bufferedReader]
  ```

- A local closed anywhere in the body counts as closed, whatever the paths; the rule does not
  reason about paths, so a `close()` reachable on one branch settles the resource.

## Wrappers over borrowed streams

The rule does not track a resource created over a borrowed stream:

- A constructor or factory that takes, as an argument, a resource that is not a creation in the
  same function: `BufferedReader(parameterReader)`, or `BoundedReader(this, length)` inside the
  wrapped reader's own class.
- A wrapper chained on such a wrapper, or on a stream reached from a parameter or `this`:
  `Wrapper(parameterStream).bufferedReader()`, `parameterStream.bufferedReader()`,
  `this.stream.buffered()`.
- A constructor or factory around either of the above, nested to any depth, directly or
  through a local: `BufferedReader(InputStreamReader(parameterStream))`, or
  `val reader = InputStreamReader(parameterStream)` followed by `BufferedReader(reader)`.

Two forms stay tracked. A wrapper whose innermost stream is a fresh creation,
`BufferedReader(FileReader(path))` or `BufferedReader(InputStreamReader(FileInputStream(path)))`,
carries the obligation of what it wraps. A wrapper chained on a stream pulled out of an object,
`request.body.bufferedReader()`, is the function's to close, unless the object is a source that
owns the stream (see [When it stays quiet](#when-it-stays-quiet)).

## Pointers without a deallocator

A type that is only a pointer into memory owned elsewhere, with no deallocator of its own (a
native pointer into a buffer another object frees), is `AutoCloseable` in name only: its
`close()` frees nothing, and closing it early can be wrong. List it in `ignoredTypes`:

```yaml
rules:
  mustClose:
    ignoredTypes: [java.io.ByteArrayOutputStream, okio.Buffer, com.acme.gfx.PixelView]
```

## Related rules

[Native allocation in loop](native-allocation-in-loop.md) covers the objects whose memory is
off the heap, in a loop, following the helpers a loop calls; this rule covers any
`AutoCloseable`, once, in the function that creates it.

## Fixtures

`compiler-tests/testData/diagnostics/mustClose.kt`

## Implementation notes

`fir/checkers/MustCloseChecker.kt`, a function checker: one walk of the body collects the
creations, what the elements above each one do with it (`use`, return, assignment, argument),
the locals initialized from a creation (through scope functions, safe calls, `?:`, the result
of a `use` / `let` / `run` lambda and the `channel` of a `RandomAccessFile`, `FileInputStream` or
`FileOutputStream`, read as a property or through `getChannel()`, which stands for its file;
each local with the value of every branch of an `if` or `when` initializer, a read of another
such local standing for that local's values),
the `close()` / `use` calls on those locals and the bound callable references whose receiver is
one of them; a scope function whose lambda passes its parameter or receiver to a call that is not
a creation hands its receiver on. An argument, an assigned value and a value the elements above
a creation pass upward are followed into the branches of an `if` or `when` the same way (the last
statement of each branch's block). An assignment whose target resolves
to a non-local property symbol (a Java synthetic property, whose setter is the Java method,
included) settles the local its right side reads. A creation with a closeable argument
that is not itself a creation (directly or through a local holding one), or that is a creation
wrapping a borrowed stream itself, wraps a borrowed stream and is not collected, and so is a
creation whose closeable receiver is itself a wrapper over a borrowed stream, a parameter, or
rooted at `this` through property accesses. The question recurses through nested creations,
with a visited set so a creation met again answers no.
A creation whose closeable receiver is a stream its source owns is not collected either. A
stream is its source's when it is `inputStream`, `errorStream` or `outputStream` (or the
getter, with any arguments) of an expression whose type is a subtype of a `streamOwners` entry,
and that source is a `java.lang.Process`, or reads a local, parameter or property the body calls
`disconnect()` (an `HttpURLConnection`), `close()` or `use` on, or is the parameter of a
`use { }` lambda, or is a local whose initializer is a tracked creation. A pass before the walk
collects the `disconnect()`, `close()` and `use` receivers and the `use` lambda parameters, so a
release in a `finally` below the read counts.
