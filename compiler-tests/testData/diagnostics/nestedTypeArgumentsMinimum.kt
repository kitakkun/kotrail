// KOTRAIL_CONFIG: rules.nestedTypeArguments=on, rules.nestedTypeArguments.minTypeArguments=4
class Order

// Reported: four type arguments, distinctTypeArguments being off.
val sections: <!KOTRAIL_NESTED_TYPE_ARGUMENTS!>Map<String, Map<String, Order>><!> = emptyMap()

// Not reported: three.
val lines: Map<String, List<Order>> = emptyMap()

/* GENERATED_FIR_TAGS: classDeclaration, propertyDeclaration */
