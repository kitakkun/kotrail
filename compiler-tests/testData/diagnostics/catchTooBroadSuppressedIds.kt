// KOTRAIL_CONFIG: rules.catchTooBroad=on
// A @Suppress on a catch parameter names the clause by the ids a suppression anywhere else takes:
// in any case, as the compiler reads them, and with a severity suffix only at that severity.
fun save(item: String) {}
fun showError() {}

fun clauses(item: String) {
    // Not reported: the id in lower case.
    try {
        save(item)
    } catch (@Suppress("kotrail_catch_too_broad") e: Exception) {
        showError()
    }

    // Reported: the name the diagnostic has as a warning, while the rule reports errors.
    try {
        save(item)
    } catch (<!KOTRAIL_CATCH_TOO_BROAD!>@Suppress("KOTRAIL_CATCH_TOO_BROAD_WARNING") e: Exception<!>) {
        showError()
    }
}

/* GENERATED_FIR_TAGS: functionDeclaration, localProperty, propertyDeclaration, stringLiteral, tryExpression */
