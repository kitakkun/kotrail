// LANGUAGE: +ExplicitBackingFields
// KOTRAIL_CONFIG: configFile=compiler-tests/testData/diagnostics/config/severityOverride.yaml, rules.noPassThroughReturn=on, rules.preferExplicitBackingField=error, rules.noNotNullAssertion=off, severityOverride=warning
// severityOverride has the last word on severity: noPassThroughReturn, at error in severityOverride.yaml,
// and preferExplicitBackingField, at error by an option, both report as warnings. It switches nothing
// on: noNotNullAssertion stays off.

fun <!KOTRAIL_PASS_THROUGH_RETURN_WARNING!>identity<!>(x: Int) = x

class Cases {
    private val _a = mutableListOf<String>()
    val <!KOTRAIL_PREFER_EXPLICIT_BACKING_FIELD_WARNING!>a<!>: List<String> get() = _a

    fun length(name: String?): Int = name!!.length
}

/* GENERATED_FIR_TAGS: checkNotNullCall, classDeclaration, functionDeclaration, getter, nullableType,
propertyDeclaration */
