package com.kitakkun.kotrail.config

import com.kitakkun.kotrail.KotrailRule

/**
 * The shape of a Kotrail configuration, in one place: what the top-level keys are, which
 * settings each rule has and of what kind, and what the reserved per-rule keys mean. The file
 * loader validates against it, the command-line processor declares its options from it, and
 * the JSON Schema for editor completion is generated from it.
 */
object ConfigSchema {
    enum class Kind { BOOLEAN, INT, STRING, PREDICATE, CALL_PREDICATE, ENUM, LIST, ENTRIES }

    /** One setting of a rule. [values] are the choices of an [Kind.ENUM]; [entryHint] describes the value of an [Kind.ENTRIES] map. */
    class Setting(
        val name: String,
        val kind: Kind,
        val description: String,
        val default: String? = null,
        val values: List<String> = emptyList(),
        val entryHint: String? = null,
    )

    /** The keys every rule mapping accepts before its own settings. */
    val RESERVED = listOf(
        Setting("enabled", Kind.BOOLEAN, "Whether the rule runs.", default = "true"),
        Setting("severity", Kind.ENUM, "How a violation is reported.", values = listOf("error", "warning")),
        Setting("note", Kind.STRING, "Text appended to this rule's messages; overrides the top-level note."),
        Setting("exclude", Kind.PREDICATE, "Locations this rule skips, as a predicate over where a diagnostic would be reported."),
        Setting("fix", Kind.BOOLEAN, "Whether this rule's fixes are recorded for kotrailFix; false keeps the diagnostic and leaves the edit to the author. Overrides the top-level fix.", default = "true"),
    )

    /** The values a rule accepts as a scalar instead of a mapping. */
    val RULE_SHORTHANDS = listOf("on", "off", "error", "warning")

    /** Keys outside `rules`. */
    val TOP_LEVEL = listOf(
        Setting("enabled", Kind.BOOLEAN, "Turns the whole plugin off when false.", default = "true"),
        Setting("severity", Kind.ENUM, "The severity of every rule that does not set its own; error unless set.", values = listOf("error", "warning")),
        Setting("note", Kind.STRING, "Text appended to every Kotrail message."),
        Setting("exclude", Kind.PREDICATE, "Locations every rule skips, as a predicate over where a diagnostic would be reported."),
        Setting("fix", Kind.BOOLEAN, "Whether fixes are recorded for kotrailFix at all; false turns the task into a no-op until a rule says fix: true.", default = "true"),
    )

    /** The top-level `predicates` mapping: names for predicates that policies and exclusions then use by name. */
    const val PREDICATES_DESCRIPTION = "Named predicates: each entry names a predicate (composable && name(*Screen), fqn(kotlinx.coroutines.runBlocking)) that exclude, the policy rules and forbiddenCall then use by its name. A name is letters only, may not be a built-in predicate, and is declared once for the whole build."

    /** What counts as generated code, which every rule skips; under a `generated` mapping. */
    val GENERATED = listOf(
        Setting("paths", Kind.LIST, "Globs over source file paths (with / separators) of generated code, which every rule skips; replaces the default, which covers Gradle plugins' output and the Kotlin bridges of Swift export.", default = "*/build/generated/*, */build/SwiftExport/*"),
        Setting("annotations", Kind.LIST, "Fully qualified annotations that mark a file or declaration as generated, which every rule skips; replaces the default list.",
            default = "javax.annotation.processing.Generated, javax.annotation.Generated, jakarta.annotation.Generated"),
    )

    /** `test.annotations`, shared by the test rules and the `test` predicate, lives under a `test` mapping. */
    val TEST = listOf(
        Setting("annotations", Kind.LIST, "Fully qualified annotations that mark a function as a test; replaces the default list.",
            default = "kotlin.test.Test, org.junit.Test, org.junit.jupiter.api.Test, ..."),
    )

    private val SCOPE_EXPLICIT = listOf("explicitApi", "all")

    val SETTINGS: Map<KotrailRule, List<Setting>> = mapOf(
        KotrailRule.NARROW_MODEL_PARAMETERS to listOf(
            Setting("maxUnusedProperties", Kind.INT, "How many properties of a data-class parameter may stay unread.", default = "3"),
            Setting("scope", Kind.ENUM, "Which functions are inspected.", values = listOf("composables", "all"), default = "composables"),
        ),
        KotrailRule.PREFER_FUNCTION_REFERENCES to listOf(
            Setting("forms", Kind.LIST, "Which reference shapes the rule asks for: topLevel, bound, typeQualified.", default = "topLevel, bound, typeQualified"),
            Setting("ignoredFunctions", Kind.LIST, "Globs over the fully qualified name of the function or property a lambda forwards to (com.acme.Repository.save, com.acme.transform*) whose lambdas are left alone, every overload of a matching name; a Java getter read as a property is matched by the getter's name (java.io.File.getAbsolutePath)."),
        ),
        KotrailRule.COMMENT_LENGTH to listOf(
            Setting("maxLines", Kind.INT, "Longest allowed block comment or run of consecutive // lines; 0 for unlimited.", default = "5"),
            Setting("maxKDocLines", Kind.INT, "Longest allowed KDoc; 0 for unlimited.", default = "0"),
        ),
        KotrailRule.NO_FQN_REFERENCES to listOf(
            Setting("allow", Kind.LIST, "Package prefixes whose members may be referenced fully qualified."),
        ),
        KotrailRule.FORBIDDEN_CALL to listOf(
            Setting("functions", Kind.LIST, "Fully qualified callables that must not be called."),
            Setting("calls", Kind.ENTRIES, "Named call predicates; matching calls are reported under the entry's name.",
                entryHint = "a call predicate, e.g. fqn(kotlinx.coroutines.launch) && receiver(kotlinx.coroutines.GlobalScope)"),
        ),
        KotrailRule.NAMED_ARGUMENTS_FOR_REPEATED_TYPES to listOf(
            Setting("minArguments", Kind.INT, "How many positional arguments of one type require names.", default = "3"),
            Setting("ignoredFunctions", Kind.LIST, "Globs over the callee's fully qualified name (kotlin.comparisons.maxOf, a member as com.acme.Vec.Companion.of) whose calls are left alone, every overload of a matching name: functions whose arguments can come in any order. Replaces the default list.",
                default = "kotlin.comparisons.maxOf, kotlin.comparisons.minOf"),
        ),
        KotrailRule.MUST_BE_SERIALIZABLE to listOf(
            Setting("requiredFor", Kind.LIST, "Callables whose type arguments must be serializable; replaces the default list.",
                default = "androidx.compose.runtime.saveable.rememberSerializable"),
        ),
        KotrailRule.NAMED_CONDITION to listOf(
            Setting("minOperators", Kind.INT, "Fewest && / || operators a condition needs before a second copy of its text elsewhere in the module is reported.", default = "2"),
            Setting("maxOperators", Kind.INT, "Operators at which a lone inline condition in an if, when or while is reported; an && whose left side is a null comparison does not count. 0 for unlimited.", default = "3"),
        ),
        KotrailRule.NO_LITERAL_LOOP to listOf(
            Setting("maxElements", Kind.INT, "Most elements a literal collection may have and still be reported when looped over with a body that branches on the element; a longer literal list is a table. Booleans are reported at any size.", default = "3"),
        ),
        KotrailRule.FILE_LENGTH to listOf(
            Setting("maxLines", Kind.INT, "Most lines of code a file may have; blank, brace-only, comment, package and import lines do not count. 0 for unlimited.", default = "500"),
            Setting("maxTopLevelDeclarations", Kind.INT, "Most distinct top-level names a file may declare: classes, functions, public properties and type aliases, overloads once; previews, private properties, actual declarations and private implementations of a same-file interface do not count. 0 for unlimited.", default = "15"),
        ),
        KotrailRule.NARRATIVE_ORDER to listOf(
            Setting("maxCallerDistance", Kind.INT, "Lines a private helper may sit from its only caller, first line to first line, before it is reported; lines of the caller's other helpers between the two do not count. 0 switches the distance check off; the order check remains.", default = "100"),
            Setting("maxHelperNoise", Kind.INT, "Percent of the lines from the caller to the helper that belong neither to the pair nor to the declarations the caller uses, from which a helper past maxCallerDistance is reported.", default = "60"),
            Setting("keepExtensionsWithReceiver", Kind.BOOLEAN, "Whether an extension declared right after the class of its receiver in the same file, with only other extensions of that class between, keeps its place next to the type: neither the order nor the distance is reported for it, and no fix moves it.", default = "false"),
            Setting("families", Kind.LIST, "Globs over function names (as*, to*). Private functions of one container written one after another whose names match the same glob are one unit: placed after the first use of any of them, judged as one helper, and moved as one by fixes."),
        ),
        KotrailRule.FUNCTION_LENGTH to listOf(
            Setting("maxLines", Kind.INT, "Most lines of code a function body may have; 0 for unlimited.", default = "50"),
            Setting("maxComposableLines", Kind.INT, "The same limit for @Composable functions.", default = "80"),
        ),
        KotrailRule.NO_DATA_CLASS_IN_PUBLIC_API to listOf(
            Setting("scope", Kind.ENUM, "explicitApi applies the rule only to modules compiled with explicit API mode; all everywhere.", values = SCOPE_EXPLICIT, default = "explicitApi"),
        ),
        KotrailRule.VISIBILITY_POLICY to listOf(
            Setting("private", Kind.PREDICATE, "Declarations that must be private."),
            Setting("internal", Kind.PREDICATE, "Declarations that must be internal or private."),
        ),
        KotrailRule.REQUIRED_ANNOTATION to listOf(
            Setting("policies", Kind.ENTRIES, "Named policies; matching declarations must carry the annotation.",
                entryHint = "a mapping with where (a predicate) and annotation (a fully qualified name)"),
        ),
        KotrailRule.COMPOSE_WINDOW_INSETS to listOf(
            Setting("known", Kind.ENTRIES, "What a library composable handles, keyed by its fully qualified name.",
                entryHint = "Type or Type:Side+Side entries, or none"),
        ),
        KotrailRule.COMPOSE_COMPOSITION_LOCALS to listOf(
            Setting("platform", Kind.LIST, "Locals the platform provides at every root; reads of these are never reported."),
            Setting("required", Kind.LIST, "Locals to treat as required although their default does not throw."),
            Setting("roots", Kind.LIST, "Functions whose composable lambda is a root of composition; replaces the default list.",
                default = "androidx.activity.compose.setContent, androidx.compose.ui.window.Window, ..."),
            Setting("known", Kind.ENTRIES, "What a library composable reads and provides, keyed by its fully qualified name.",
                entryHint = "a mapping with reads (a list of locals) and provides (parameter name to a list of locals), or none"),
        ),
        KotrailRule.NULL_CHAIN_LENGTH to listOf(
            Setting("maxElvis", Kind.INT, "Maximum ?: fallbacks in one expression, a trailing ?: return or ?: throw not counted; 0 disables.", default = "2"),
            Setting("maxSafeCalls", Kind.INT, "Maximum ?. along one receiver chain; 0 disables.", default = "0"),
        ),
        KotrailRule.LIVE_VARIABLE_BUDGET to listOf(
            Setting("max", Kind.INT, "Variables (locals and parameters) that may be live at one statement of a function; 0 disables.", default = "7"),
        ),
        KotrailRule.UNLOADABLE_CODE to listOf(
            Setting("registrations", Kind.LIST, "Globs over fully qualified functions that register something with the platform for the rest of its life; a call without a disposable argument is reported. Replaces the default list of JVM, AWT and IntelliJ registrations.", default = "java.lang.Runtime.addShutdownHook, java.lang.Thread.setDefaultUncaughtExceptionHandler, java.awt.Toolkit.addAWTEventListener, java.awt.KeyboardFocusManager.addPropertyChangeListener, java.awt.KeyboardFocusManager.addKeyEventDispatcher, com.intellij.util.messages.MessageBus.connect, com.intellij.openapi.application.Application.addApplicationListener, com.intellij.openapi.extensions.ExtensionPointName.addExtensionPointListener, com.intellij.openapi.extensions.ExtensionPointName.addChangeListener, com.intellij.openapi.editor.EditorFactory.addEditorFactoryListener, com.intellij.openapi.vfs.VirtualFileManager.addVirtualFileListener, com.intellij.openapi.project.ProjectManager.addProjectManagerListener"),
            Setting("disposableTypes", Kind.LIST, "Fully qualified types an argument of which scopes a registration to a lifetime. Replaces the default list.", default = "com.intellij.openapi.Disposable"),
        ),
        KotrailRule.NATIVE_OBJC_THROWS to listOf(
            Setting("packages", Kind.LIST, "Package globs of the API the framework exports to Swift (com.acme.sdk.*); when set, only public functions in these packages are checked. Empty: every public function of an Apple compilation."),
        ),
        KotrailRule.MUST_CLOSE to listOf(
            Setting("factories", Kind.LIST, "Fully qualified functions whose result is a resource the caller must close, besides constructors of AutoCloseable classes; replaces the default list.", default = "kotlin.io.inputStream, kotlin.io.bufferedReader, kotlin.io.bufferedWriter, java.nio.file.Files.newBufferedReader, java.nio.file.Files.lines, ..."),
            Setting("ignoredTypes", Kind.LIST, "AutoCloseable types (subtypes included) that hold nothing worth closing, such as in-memory buffers or a project's registration handles; replaces the default list.", default = "java.io.ByteArrayInputStream, java.io.ByteArrayOutputStream, java.io.StringReader, java.io.StringWriter, java.io.CharArrayReader, java.io.CharArrayWriter, okio.Buffer"),
            Setting("streamOwners", Kind.LIST, "Fully qualified types (subtypes included) that close the streams they hand out (inputStream, outputStream, errorStream, getInputStream(entry)); a stream of one is not the function's to close when the function closes the source with close() or use, or creates it as a local. A Process always owns its streams, an HttpURLConnection when the function disconnects it. Replaces the default list.", default = "java.net.Socket, java.net.HttpURLConnection, java.lang.Process, java.util.zip.ZipFile, java.util.jar.JarFile"),
        ),
        KotrailRule.NO_AMBIGUOUS_STRING_NAME to listOf(
            Setting("kinds", Kind.ENTRIES, "The kinds of text a String may hold, each with the words, matched case-insensitively on camelCase and _ boundaries, one of which a name that holds it must carry; the first word is the suffix the message suggests. Replaces the default table of path, file, directory, executable, url, regex, json, id, date, format, host, keyName, className and sql; a default API whose kind is left out is dropped.",
                entryHint = "the list of words for that kind (url: [url, uri, endpoint, link, href])"),
            Setting("extraKinds", Kind.ENTRIES, "Kinds added to kinds; an entry named like an existing kind adds its words to that kind, after its own.",
                entryHint = "the list of words for that kind (dao: [dao, table])"),
            Setting("apis", Kind.LIST, "The callables a String flows into, each <kind>:<fully qualified name>, a constructor named by its class, optionally followed by the argument that takes the text: #receiver, #<index> of the value parameter (from 0), or #<parameter name>; without it, the extension receiver when it is a String or CharSequence, else the first argument. Replaces the default list.", default = "file:java.io.File, file:java.nio.file.Path.of, executable:java.lang.ProcessBuilder, url:java.net.URI, url:io.ktor.client.request.get#urlString, regex:kotlin.text.Regex, json:kotlinx.serialization.json.Json.decodeFromString#string, id:java.util.UUID.fromString, sql:java.sql.Statement.executeQuery, ..."),
            Setting("extraApis", Kind.LIST, "Entries added to apis, in the same form (url:com.acme.net.open); each must name a kind of kinds or extraKinds."),
        ),
        KotrailRule.NO_EXTERNAL_MUTATION to listOf(
            Setting("types", Kind.LIST, "Fully qualified types (subtypes included) whose instances hold mutable state, written through value, update or emit; replaces the default list.", default = "androidx.compose.runtime.MutableState, kotlinx.coroutines.flow.MutableStateFlow, kotlinx.coroutines.flow.MutableSharedFlow"),
            Setting("plainVars", Kind.BOOLEAN, "Whether a write to a plain var member of another class is reported too.", default = "false"),
        ),
        KotrailRule.SUPPRESS_REASON to listOf(
            Setting("annotations", Kind.LIST, "Fully qualified suppression annotations whose use must carry a reason in a comment on the same line or the line above; replaces the default list.", default = "kotlin.Suppress, android.annotation.SuppressLint"),
            Setting("ids", Kind.LIST, "Globs over the suppressed ids (the annotation's string arguments); an annotation is checked when one of its ids matches and is not exempt. Replaces the default list.", default = "*"),
            Setting("exemptIds", Kind.LIST, "Globs over ids that owe no reason; an annotation whose ids all match one is skipped, while one that mixes in another id is checked. Replaces the default list.", default = "unused, UNUSED, UNUSED_*"),
        ),
        KotrailRule.NAME_SAYS_TYPE to listOf(
            Setting("scope", Kind.ENUM, "members: member properties and the value parameters of constructors and member or top-level functions; all: also top-level properties, locals, local functions' parameters and lambda parameters.", values = listOf("members", "all"), default = "members"),
            Setting("publicParameters", Kind.BOOLEAN, "Whether the value parameters of public and protected functions and constructors are checked, a public constructor's val and var parameters included. false leaves them alone, for a published library whose callers may pass arguments by name.", default = "true"),
            Setting("exempt", Kind.LIST, "Globs over names that need not say their type; replaces the default list.", default = "it, this, self, value, result, item, element, key, index, i, j, k, x, y, z, e, t, other, on*"),
            Setting("valueTypes", Kind.LIST, "Globs over fully qualified types any name may hold: primitives, text, function types, units of measure, files and paths, jobs and threads, JSON trees, the Objective-C root class and protocol and opaque pointers. A container of them is exempt too, and so is any function type and any object. Replaces the default list.", default = "kotlin.Int and the other primitives and primitive arrays, kotlin.String, kotlin.CharSequence, kotlin.Unit, kotlin.Any, kotlin.Nothing, kotlin.Function*, kotlin.coroutines.SuspendFunction*, kotlin.reflect.KFunction*, androidx.compose.runtime.internal.ComposableFunction*, kotlin.Pair, kotlin.Triple, kotlin.ranges.*, kotlin.time.Duration, kotlin.time.Instant, kotlinx.datetime.*, java.time.*, java.io.File, java.nio.file.Path, okio.Path, java.util.concurrent.atomic.*, kotlinx.coroutines.Job, java.lang.Thread, kotlinx.serialization.json.*, androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.TextUnit, androidx.compose.ui.geometry.*, androidx.compose.ui.graphics.Color, platform.darwin.NSObject, kotlinx.cinterop.CPointer, ..."),
            Setting("valueSupertypes", Kind.LIST, "Globs over fully qualified types whose subtypes, and themselves, any name may hold (error: IOException, text: AnnotatedString, started: TimeMark); replaces the default list.", default = "kotlin.Throwable, kotlin.CharSequence, kotlin.time.TimeMark"),
            Setting("containers", Kind.LIST, "Globs over fully qualified generic containers, whose name may end with the head noun of the container (requestChannel) or of an element (requests); a generic subtype of one is a container too (CompletableDeferred). Replaces the default list.", default = "kotlin.collections.*, kotlin.sequences.Sequence, kotlin.Array, kotlin.Result, kotlin.Lazy, kotlinx.collections.immutable.*, kotlinx.coroutines.flow.*, kotlinx.coroutines.channels.*, kotlinx.coroutines.Deferred, androidx.compose.runtime.State, androidx.compose.runtime.MutableState, androidx.compose.runtime.snapshots.*, java.util.*, java.lang.ThreadLocal, java.lang.ref.*, kotlin.reflect.KClass, java.lang.Class"),
            Setting("typeSuffixes", Kind.LIST, "Words at the end of a type's simple name that say nothing of what it is, dropped before its head noun is taken: contentPadding passes for a PaddingValues, repository for a UserRepositoryImpl, saveMutation for a MutationObject, swrClient for a SwrClientPlus. A name may still end with the dropped word. Replaces the default list.", default = "Values, Impl, Object, Plus, Ex, Compat"),
            Setting("nameSuffixes", Kind.LIST, "Qualifiers at the end of a name, dropped before its last word is compared with the type: selectedItemOrNull passes for an Item?. Replaces the default list.", default = "OrNull, OrDefault, OrEmpty"),
        ),
        KotrailRule.NO_SWAP_THROUGH_ALSO to listOf(
            Setting("functions", Kind.LIST, "Fully qualified scope functions whose receiver is reported when it is a variable that the block assigns; replaces the default list.", default = "kotlin.also, kotlin.apply, kotlin.let, kotlin.run"),
        ),
        KotrailRule.DISTINCT_TYPE_ARGUMENTS to listOf(
            Setting("boundaryTypes", Kind.LIST, "Fully qualified classes and type aliases that really map one built-in type to itself (a typealias HttpHeaders = Map<String, String>); left alone wherever they stand in a type."),
            Setting("boundaryAnnotations", Kind.LIST, "Fully qualified annotations that fix the type of what they are on; a function carrying one is left alone with its parameters, as is a parameter or a property carrying one. Replaces the default list.", default = "retrofit2.http.HeaderMap, retrofit2.http.QueryMap, retrofit2.http.FieldMap"),
            Setting("primitives", Kind.LIST, "The built-in types that count when they repeat, by simple name; a subset of the default list, which it replaces.", default = "String, Int, Long, Double, Float, Short, Byte, Char, Boolean"),
        ),
        KotrailRule.NESTED_TYPE_ARGUMENTS to listOf(
            Setting("minTypeArguments", Kind.INT, "How many type arguments, counted at every depth, a type with a nested type argument needs before it is reported.", default = "3"),
        ),
        KotrailRule.NATIVE_ALLOCATION_IN_LOOP to listOf(
            Setting("types", Kind.LIST, "Fully qualified types (subtypes included) whose instances hold native memory that only a cleaner frees; replaces the default list.", default = "org.jetbrains.skia.impl.Managed, java.awt.image.VolatileImage"),
            Setting("factories", Kind.LIST, "Fully qualified factory functions that return such an instance; replaces the default list.", default = "java.nio.ByteBuffer.allocateDirect, org.jetbrains.skia.Image.Companion.makeFromEncoded, org.jetbrains.skia.Image.Companion.makeRaster, org.jetbrains.skia.Surface.Companion.makeRaster, ..."),
            Setting("callbacks", Kind.LIST, "Fully qualified functions whose lambda runs once per item or frame, counted like a loop body; replaces the default list.", default = "kotlinx.coroutines.flow.collect, kotlinx.coroutines.flow.onEach, androidx.compose.runtime.withFrameNanos, kotlin.repeat, kotlin.collections.forEach, ..."),
        ),
        KotrailRule.WEAK_ONLY_REFERENCE to listOf(
            Setting("types", Kind.LIST, "Fully qualified weak or soft reference types (subtypes included); replaces the default list.", default = "java.lang.ref.WeakReference, java.lang.ref.SoftReference, kotlin.native.ref.WeakReference"),
        ),
        KotrailRule.CATCH_TOO_BROAD to listOf(
            Setting("types", Kind.LIST, "Fully qualified exception types a catch clause must not name; replaces the default list.", default = "kotlin.Throwable, kotlin.Exception, kotlin.RuntimeException, java.lang.Throwable, java.lang.Exception, java.lang.RuntimeException, java.lang.Error"),
            Setting("report", Kind.ENUM, "swallowed: only clauses that let the failure go no further than a log line (the exception is unused, or handed to a logger alone); all: every broad clause. Either way, a clause at a failure boundary (the top of a launched coroutine, a library listener, a thread) is reported only when it never reads the exception.", values = listOf("swallowed", "all"), default = "swallowed"),
            Setting("loggers", Kind.LIST, "Globs over fully qualified functions that only log; a failure handed to them alone is swallowed. Replaces the default list.", default = "kotlin.io.println, printStackTrace, android.util.Log.*, java.util.logging.Logger.*, org.slf4j.Logger.*, io.github.oshai.kotlinlogging.*, co.touchlab.kermit.*, timber.log.Timber.*, com.intellij.openapi.diagnostic.Logger.*"),
        ),
        KotrailRule.UNGUARDED_BOUNDARY to listOf(
            Setting("functions", Kind.LIST, "Globs over fully qualified functions whose lambda is a failure boundary (a root of work nothing above catches for); for a flow terminal such as launchIn, the flow chain it is called on. Shared with catchTooBroad. Replaces the default list.", default = "kotlinx.coroutines.launch, kotlinx.coroutines.flow.launchIn, kotlinx.coroutines.flow.stateIn, kotlinx.coroutines.flow.shareIn, androidx.compose.runtime.LaunchedEffect, androidx.compose.runtime.DisposableEffect, kotlin.concurrent.thread, java.lang.Thread.<init>, java.util.concurrent.Executor.execute, java.util.concurrent.ExecutorService.submit, android.os.Handler.post, android.os.Handler.postDelayed, javax.swing.SwingUtilities.invokeLater, java.awt.EventQueue.invokeLater, java.util.Timer.schedule"),
            Setting("annotations", Kind.LIST, "Globs over fully qualified annotations that make the annotated function, or every member function of the annotated class, a failure boundary. Shared with catchTooBroad."),
            Setting("names", Kind.LIST, "Globs over fully qualified function names (com.acme.Dispatcher.dispatch) that are failure boundaries. Shared with catchTooBroad."),
            Setting("guardedScopes", Kind.LIST, "Globs over fully qualified properties and functions (com.acme.HostPlugin.pluginScope, com.acme.*.safeScope) whose value is a CoroutineScope with a CoroutineExceptionHandler installed elsewhere; a launcher in such a scope (its receiver or a scope argument reads the property or calls the function, directly or through a local val) is not reported."),
        ),
        KotrailRule.UNRETAINED to listOf(
            Setting("annotations", Kind.LIST, "Fully qualified annotations that mark a parameter as not to be retained; replaces the default list.", default = "com.kitakkun.kotrail.lifetime.Unretained"),
            Setting("weakTypes", Kind.LIST, "Fully qualified weak reference types (subtypes included) through which such a parameter may be kept; replaces the default list.", default = "java.lang.ref.WeakReference, java.lang.ref.SoftReference, kotlin.native.ref.WeakReference"),
        ),
        KotrailRule.DELAY_FOR_COMPLETION to listOf(
            Setting("delays", Kind.LIST, "Fully qualified functions that wait a fixed time; replaces the default list.", default = "kotlinx.coroutines.delay, java.lang.Thread.sleep, android.os.SystemClock.sleep"),
            Setting("starters", Kind.LIST, "Fully qualified functions that start work that outlives the call (coroutines, threads, posted runnables); replaces the default list.", default = "kotlinx.coroutines.launch, kotlinx.coroutines.async, kotlinx.coroutines.flow.launchIn, java.lang.Thread.start, kotlin.concurrent.thread, android.os.Handler.post, android.os.Handler.postDelayed, java.util.concurrent.Executor.execute, java.util.concurrent.ExecutorService.submit, java.util.Timer.schedule"),
        ),
        KotrailRule.NO_ASYNC_WORK_IN_INITIALIZER to listOf(
            Setting("functions", Kind.LIST, "Globs over fully qualified functions that start asynchronous work (a coroutine, a thread, a posted task); a call to one inside a property initializer is reported unless it is the property's value. Replaces the default list.", default = "kotlinx.coroutines.launch, kotlinx.coroutines.async, kotlinx.coroutines.flow.launchIn, kotlin.concurrent.thread, java.lang.Thread.start, java.util.concurrent.Executor.execute, java.util.concurrent.ExecutorService.submit, android.os.Handler.post, android.os.Handler.postDelayed, java.util.Timer.schedule, java.util.Timer.scheduleAtFixedRate, kotlin.concurrent.schedule, kotlin.concurrent.scheduleAtFixedRate, kotlin.concurrent.timer, kotlin.concurrent.fixedRateTimer, javax.swing.SwingUtilities.invokeLater, java.awt.EventQueue.invokeLater"),
        ),
        KotrailRule.REQUIRED_SUPERTYPE to listOf(
            Setting("policies", Kind.ENTRIES, "Named policies; matching classes must extend or implement the supertype.",
                entryHint = "a mapping with where (a predicate) and supertype (a fully qualified name), or '<predicate> -> <fqn>'"),
        ),
        KotrailRule.DEPENDENCY_RULES to listOf(
            Setting("policies", Kind.ENTRIES, "Named policies; code in packages matching from must not refer to packages matching deny, unless they match allow.",
                entryHint = "a mapping with from (a package glob), deny (package globs) and optionally allow (package globs)"),
        ),
        KotrailRule.NARROW_LOCAL_SCOPE to listOf(
            Setting("maxDistance", Kind.INT, "Lines of code allowed between a local's declaration and the statement that first uses it (blank and comment-only lines not counted); 0 switches the distance check off.", default = "5"),
        ),
        KotrailRule.PREFER_IDIOM to listOf(
            Setting("disabled", Kind.LIST, "Idioms not asked for: emptiness (size == 0), negation (!isEmpty()), nullOrEmpty (x == null || x.isEmpty()), chain (filter { }.first()), elvis (if (x != null) x else y)."),
            Setting("chains", Kind.LIST, "The project's own chain idioms, each '<inner fqn> then <outer fqn> -> <replacement fqn>': inner(arg).outer() is written as the replacement with arg."),
            Setting("calls", Kind.LIST, "The project's own call idioms, each '<fqn>(<literal>) -> <replacement fqn>': a call with that one literal argument is written as the replacement with none."),
        ),
        KotrailRule.SEALED_WHEN_BRANCH_STYLE to listOf(
            Setting("style", Kind.ENUM, "How an object case of a sealed type is written in a when branch: is (`is Cancel ->`) or object (`Cancel ->`).", values = listOf("is", "object"), default = "is"),
        ),
        KotrailRule.IMPLICIT_RECEIVERS to listOf(
            Setting("qualifyAmbiguous", Kind.BOOLEAN, "Whether a bare name that two implicit receivers in scope could supply is reported.", default = "true"),
            Setting("maxDepth", Kind.INT, "Maximum implicit receivers in scope at once; 0 disables.", default = "0"),
        ),
        KotrailRule.COMPOSE_NESTING to listOf(
            Setting("maxDepth", Kind.INT, "Nesting limit for composable calls; 0 disables the rule.", default = "5"),
        ),
        KotrailRule.COMPOSE_NO_TRAILING_CALLBACK to listOf(
            Setting("allowedPackages", Kind.LIST, "Packages whose composables may still take a callback as a trailing lambda.", default = "androidx.compose.runtime"),
        ),
        KotrailRule.COMPOSE_PREVIEW_REQUIRED to listOf(
            Setting("scope", Kind.ENUM, "Which UI composables need a @Preview in their file.", values = listOf("public", "internal", "all"), default = "internal"),
            Setting("nonUiPackages", Kind.LIST, "Packages whose composables emit nothing themselves (effects, providers), so that calling them does not make a composable a UI one; shared with previewCoverage. Replaces the default list.", default = "androidx.compose.runtime"),
        ),
        KotrailRule.COMPOSE_PREVIEW_PARAMETER to listOf(
            Setting("minPreviews", Kind.INT, "How many @Preview functions of one file must build the same model inline before they are reported; 1 reports every one.", default = "2"),
        ),
        KotrailRule.COMPOSE_REMEMBER_KEYS to listOf(
            Setting("functions", Kind.LIST, "Fully qualified functions whose trailing lambda is keyed by their other arguments; replaces the default list. Both the missing keys and the constant keys are checked on these calls.", default = "androidx.compose.runtime.remember, androidx.compose.runtime.saveable.rememberSaveable, androidx.compose.runtime.LaunchedEffect, androidx.compose.runtime.DisposableEffect, androidx.compose.runtime.produceState"),
        ),
        KotrailRule.COMPOSE_COMPLEXITY to listOf(
            Setting("maxScore", Kind.INT, "Most points a composable may score (state sources, effects, branches, coupling); 0 switches the limit off while the records for kotrailComplexity are still written.", default = "15"),
            Setting("hotspotShare", Kind.INT, "Percent of a composable's points a block (a lambda handed to a composable, a branch) must carry to be named as the place to extract.", default = "40"),
            Setting("hotspotMin", Kind.INT, "Points one block must carry on its own to be reported as a hotspot in a composable that is within maxScore; 0 switches standalone hotspots off.", default = "10"),
            Setting("stateFactories", Kind.LIST, "Fully qualified functions that produce a source of state, besides every call whose result is a State: a project's own remember wrapper. Adds to the type-based detection."),
        ),
        KotrailRule.COMPOSE_NO_CALLBACK_IN_MODEL to listOf(
            Setting("allowComposableSlots", Kind.BOOLEAN, "Whether a @Composable function-typed property (a content slot such as a table column's cell renderer) in a model handed to a UI composable is allowed; other function types are always reported.", default = "true"),
        ),
        KotrailRule.COMPOSE_COMPOSABLES_PER_FILE to listOf(
            Setting("max", Kind.INT, "Maximum non-private UI composables in one file, previews excluded; 0 disables.", default = "3"),
            Setting("countOverloadsSeparately", Kind.BOOLEAN, "Whether overloads of one composable name count one each; by default they count as one component.", default = "false"),
        ),
        KotrailRule.COMPOSE_RETAIN_LEAK to listOf(
            Setting("functions", Kind.LIST, "Fully qualified functions that keep their result and their keys (arguments of parameters named key1, key2, ..., keys or inputs) beyond the composable; the result is the function-typed argument whose return type is the call's own. Replaces the default list.",
                default = "androidx.compose.runtime.retain.retain, androidx.compose.runtime.retain.RetainedEffect, androidx.compose.runtime.retain.RetainedValuesStoreRegistry.LocalRetainedValuesStoreProvider"),
            Setting("leakTypes", Kind.LIST, "Fully qualified classes (subclasses included) that a retained value or key must never be or hold; classes annotated @DoNotRetain always count. Replaces the default list.",
                default = "android.content.Context, android.view.View"),
            Setting("nonRetainingTypes", Kind.LIST, "Fully qualified library classes (subclasses included) that do not hold their type arguments, such as weak and soft references, classes, comparators and reflection handles; every other library class with type arguments (MutableState<View>, StateFlow<View>, Lazy<Context>) holds what they are. Replaces the default list.",
                default = "java.lang.ref.Reference, kotlin.native.ref.WeakReference, kotlin.reflect.KClass, java.lang.Class, kotlin.Comparator, java.util.Comparator, kotlin.reflect.KProperty, kotlin.reflect.KFunction"),
        ),
        KotrailRule.COMPOSE_NO_GLOBAL_MUTABLE_STATE to listOf(
            Setting("handlerWrites", Kind.BOOLEAN, "Whether an assignment to a global var from a composable's event handler or effect (onClick = { Session.user = null }) is reported; assignments during composition always are. Off, only writes during composition count.", default = "true"),
        ),
        KotrailRule.COMPOSE_NO_SIDE_EFFECT_IN_COMPOSITION to listOf(
            Setting("types", Kind.LIST, "Fully qualified return types whose producers start work when called in a composable body; replaces the default list.", default = "kotlinx.coroutines.Job, kotlinx.coroutines.Deferred"),
            Setting("functions", Kind.LIST, "Fully qualified functions that start work when called in a composable body, in addition to those recognized by type."),
        ),
        KotrailRule.COMPOSE_NO_UNSTABLE_PARAMETER to listOf(
            Setting("stableTypes", Kind.LIST, "Types the project declares stable, as fully qualified names with * and ** wildcards and an optional <*,_> mask of the type arguments that count, like a Compose stability configuration file."),
        ),
        KotrailRule.COMPOSE_PREVIEW_COVERAGE to listOf(
            Setting("packages", Kind.LIST, "Exact package names whose top-level UI composables must be called by a @Preview function somewhere in this compilation."),
            Setting("visibility", Kind.ENUM, "Which composables of those packages count.", values = listOf("public", "internal"), default = "public"),
            Setting("excludeNames", Kind.LIST, "Globs over fully qualified composable names to leave out."),
        ),
        KotrailRule.COMPOSE_NO_HARDCODED_STRING to listOf(
            Setting("parameters", Kind.LIST, "Names of composable parameters that must not receive a string literal; replaces the default list.", default = "text, label, title, placeholder, contentDescription, message"),
        ),
        KotrailRule.TEST_NAMING to listOf(
            Setting("style", Kind.ENUM, "backticked for a sentence name, identifier for targets that reject spaces.", values = listOf("backticked", "identifier"), default = "backticked"),
            Setting("minWords", Kind.INT, "Words a backticked test name must have; 1 accepts any name.", default = "3"),
        ),
        KotrailRule.TEST_MUST_ASSERT to listOf(
            Setting("assertions", Kind.LIST, "Globs over fully qualified functions that assert or verify; a test that calls none of them, directly or through its helpers, is reported. Replaces the default list.", default = "kotlin.test.*, org.junit.Assert.*, org.junit.jupiter.api.Assertions.*, assertk.*, io.kotest.*, com.google.common.truth.*, dev.mokkery.verify*, io.mockk.verify*, org.mockito.*verify*, *.assert*, *.verify*, *.expect*, *.should*, *.waitUntil*, *.captureRoboImage*, kotlinx.coroutines.withTimeout"),
        ),
        KotrailRule.TEST_NO_SLEEP to listOf(
            Setting("functions", Kind.LIST, "Fully qualified functions that wait real time; replaces the default list.", default = "java.lang.Thread.sleep, android.os.SystemClock.sleep, java.util.concurrent.TimeUnit.sleep"),
            Setting("virtualTime", Kind.LIST, "Fully qualified functions whose lambda runs on virtual time, where delay is free; replaces the default list.", default = "kotlinx.coroutines.test.runTest"),
        ),
    )

    fun settingsOf(rule: KotrailRule): List<Setting> = SETTINGS[rule].orEmpty()

    /** The rule whose key is [key], or `null`. */
    fun ruleByKey(key: String): KotrailRule? = KotrailRule.entries.firstOrNull { it.key == key }

    /** The JSON Schema (draft 7) of a configuration file, for editor completion and validation. */
    fun jsonSchema(): String {
        val sb = StringBuilder()
        fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        fun setting(s: Setting): String {
            val desc = q(s.description + (s.default?.let { " Default: $it." } ?: ""))
            return when (s.kind) {
                Kind.BOOLEAN -> "{\"type\": \"boolean\", \"description\": $desc}"
                Kind.INT -> "{\"type\": \"integer\", \"minimum\": 0, \"description\": $desc}"
                Kind.STRING, Kind.PREDICATE, Kind.CALL_PREDICATE -> "{\"type\": \"string\", \"description\": $desc}"
                Kind.ENUM -> "{\"type\": \"string\", \"enum\": [${s.values.joinToString { q(it) }}], \"description\": $desc}"
                Kind.LIST -> "{\"type\": \"array\", \"items\": {\"type\": \"string\"}, \"description\": $desc}"
                Kind.ENTRIES -> "{\"type\": \"object\", \"additionalProperties\": true, \"description\": ${q(s.description + " Each value: " + s.entryHint + ".")}}"
            }
        }
        val rules = KotrailRule.entries.joinToString(",\n") { rule ->
            val reserved = RESERVED.mapNotNull {
                when {
                    it.name != "enabled" -> it
                    !rule.hasSwitch -> null
                    else -> Setting(it.name, it.kind, it.description, default = rule.defaultEnabled.toString())
                }
            }
            val props = reserved + settingsOf(rule)
            val shorthands = if (rule.hasSwitch) RULE_SHORTHANDS else listOf("error", "warning")
            "    ${q(rule.key)}: {\"oneOf\": [{\"type\": \"string\", \"enum\": [${shorthands.joinToString { q(it) }}]}, " +
                "{\"type\": \"object\", \"additionalProperties\": false, \"properties\": {" +
                props.joinToString(", ") { "${q(it.name)}: ${setting(it)}" } + "}}]}"
        }
        sb.append("{\n")
        sb.append("  \"\$schema\": \"http://json-schema.org/draft-07/schema#\",\n")
        sb.append("  \"\$id\": \"https://kitakkun.github.io/kotrail/kotrail.schema.json\",\n")
        sb.append("  \"title\": \"Kotrail configuration\",\n")
        sb.append("  \"type\": \"object\",\n  \"additionalProperties\": false,\n  \"properties\": {\n")
        sb.append(TOP_LEVEL.joinToString(",\n") { "    ${q(it.name)}: ${setting(it)}" })
        sb.append(",\n    \"predicates\": {\"type\": \"object\", \"additionalProperties\": {\"type\": \"string\"}, \"description\": ${q(PREDICATES_DESCRIPTION)}}")
        sb.append(",\n    \"generated\": {\"type\": \"object\", \"additionalProperties\": false, \"properties\": {")
        sb.append(GENERATED.joinToString(", ") { "${q(it.name)}: ${setting(it)}" })
        sb.append("}},\n    \"test\": {\"type\": \"object\", \"additionalProperties\": false, \"properties\": {")
        sb.append(TEST.joinToString(", ") { "${q(it.name)}: ${setting(it)}" })
        sb.append("}},\n    \"rules\": {\"type\": \"object\", \"additionalProperties\": false, \"properties\": {\n")
        sb.append(rules.prependIndent("  "))
        sb.append("\n    }}\n  }\n}\n")
        return sb.toString()
    }
}
