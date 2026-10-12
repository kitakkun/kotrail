// KOTRAIL_CONFIG: rules.suppressReason=on
// RENDER_DIAGNOSTICS_FULL_TEXT
// DUMP_KOTRAIL_FIXES
// A @Suppress that names a diagnostic Kotrail no longer has. The fix takes the id out, or the
// whole annotation when the id is its only argument, wherever that leaves clean code.
// FILE: Retired.kt
// Reported, with a fix that deletes the line: the file annotation names only the removed id.
@file:Suppress(<!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>)

fun launchAll() {}

// Reported, with a fix that deletes the line: the annotation is alone on it.
@Suppress(<!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>)
fun alone() {}

@Suppress(<!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>) // the caller joins the job; the fix keeps this comment
fun withComment() {}

// Reported, with a fix that deletes the annotation in front of the declaration.
@Suppress(<!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>) fun sameLine() {}

// Reported, with a fix that deletes the id and the comma after it.
@Suppress(<!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>, "DEPRECATION")
fun first() {}

// Reported, with a fix that deletes the comma before the id and the id: a suffixed id is removed too.
@Suppress("DEPRECATION", <!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH_WARNING"<!>)
fun last() {}

// Reported, with fixes that keep a list written one id per line in shape.
@Suppress(
    <!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>,
    "DEPRECATION",
)
fun listedFirst() {}

// The removed id last, after a trailing comma.
@Suppress(
    "DEPRECATION",
    <!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>,
)
fun listedLast() {}

// Reported without a fix: a comment sits between the id and its neighbor.
@Suppress("DEPRECATION", /* legacy */ <!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>)
fun commented() {}

fun statements() {
    // Reported, with a fix that deletes the annotation in front of the call.
    @Suppress(<!KOTRAIL_SUPPRESS_REMOVED_ID!>"KOTRAIL_FIRE_AND_FORGET_LAUNCH"<!>) launchAll()
}

/* GENERATED_FIR_TAGS: annotationUseSiteTargetFile, functionDeclaration, stringLiteral */
