// KOTRAIL_CONFIG: rules.distinctTypeArguments=on, rules.distinctTypeArguments.primitives=String,Long
// Reported: a listed type.
val names: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Map<String, String><!> = emptyMap()
val range: <!KOTRAIL_TYPE_ARGUMENTS_NOT_DISTINCT!>Pair<Long, Long><!> = 1L to 2L

// Not reported: a type the setting leaves out.
val point: Pair<Int, Int> = 1 to 2

/* GENERATED_FIR_TAGS: integerLiteral, propertyDeclaration */
