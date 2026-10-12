@file:OptIn(ExperimentalCompilerApi::class)

package com.kitakkun.kotrail

import com.kitakkun.kotrail.config.ConfigSchema
import org.jetbrains.kotlin.compiler.plugin.AbstractCliOption
import org.jetbrains.kotlin.compiler.plugin.CliOption
import org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException
import org.jetbrains.kotlin.compiler.plugin.CommandLineProcessor
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.diagnostics.Severity

/**
 * The plugin's command line: `configFile` (repeatable) and one option per path in the
 * configuration tree, named as the YAML key path with the rule's own dots kept
 * (`rules.compose.nesting.maxDepth`). Every option is passed through as `name=value` and read
 * by [KotrailConfig] the way the file would read it, so the two never disagree.
 */
class KotrailCommandLineProcessor : CommandLineProcessor {
    private val configFileOption = CliOption(
        optionName = "configFile",
        valueDescription = "<path>",
        description = "Path to a kotrail.yaml with rule settings. May be given more than once: a later file " +
            "overrides the entries of an earlier one, and explicit options take precedence over them all",
        required = false,
        allowMultipleOccurrences = true,
    )

    private val fixesDirOption = CliOption(
        optionName = "fixesDir",
        valueDescription = "<directory>",
        description = "Directory to record the fixes of the reported diagnostics in, one JSON-lines file per " +
            "source file, for the Gradle plugin's kotrailFix task or another tool to apply",
        required = false,
    )

    private val fixesTaskOutputDirOption = CliOption(
        optionName = "fixesTaskOutputDir",
        valueDescription = "<directory>",
        description = "A second directory to record the same fixes in, for a build tool to declare as an output of the " +
            "compile task, so that a compilation restored from the build cache brings its records along. fixesDir then " +
            "stays out of the task's outputs, which a failed incremental compilation rolls back",
        required = false,
    )

    private val composablesDirOption = CliOption(
        optionName = "composablesDir",
        valueDescription = "<directory>",
        description = "Directory to record the UI composables this compilation declares in, one JSON-lines file per " +
            "source file, for the compose.previewCoverage rule of an associated compilation",
        required = false,
    )

    private val complexityDirOption = CliOption(
        optionName = "complexityDir",
        valueDescription = "<directory>",
        description = "Directory to record every composable's complexity score in, one JSON-lines file per source file, " +
            "for the Gradle plugin's kotrailComplexity report",
        required = false,
    )

    private val associatedComposablesDirOption = CliOption(
        optionName = "associatedComposablesDir",
        valueDescription = "<directory>",
        description = "A composablesDir of a compilation this one is associated with (its main, for a preview or test " +
            "compilation), whose composables compose.previewCoverage checks here. May be given more than once",
        required = false,
        allowMultipleOccurrences = true,
    )

    private val unloadableDirOption = CliOption(
        optionName = "unloadableDir",
        valueDescription = "<directory>",
        description = "Directory to record the outbound references the unloadableCode rule looks for (ThreadLocals, unscoped " +
            "registrations), one JSON-lines file per source file, for a compilation that bundles this one to report",
        required = false,
    )

    private val bundledUnloadableDirOption = CliOption(
        optionName = "bundledUnloadableDir",
        valueDescription = "<directory>",
        description = "An unloadableDir of a module on this compilation's runtime class path (its main compilation's " +
            "record directory); with unloadableCode on, what it recorded is reported here. May be given more than once",
        required = false,
        allowMultipleOccurrences = true,
    )

    private val rootDirOption = CliOption(
        optionName = "rootDir",
        valueDescription = "<directory>",
        description = "The build's root directory; a message that names a file of another module gives its path relative to it",
        required = false,
    )

    private val inferredMetadataOption = CliOption(
        optionName = "inferredMetadata",
        valueDescription = "<true|false>",
        description = "Whether the inferred facts are written for the modules that compile against this one: the facts file " +
            "at factsOut on the JVM, annotations (@InferredStartsAsyncWork and the rest) in a klib. Default true; false writes " +
            "neither, as for a published library whose consumers do not use Kotrail",
        required = false,
    )

    private val icMetadataOption = CliOption(
        optionName = "icMetadata",
        valueDescription = "<true|false>",
        description = "Whether a JVM compilation also writes the inferred facts, and the digests of the classes the model " +
            "rules walk, into the Kotlin metadata of its class files, as plugin data that incremental compilation compares, " +
            "so that a changed fact compiles the files that depend on it again. Default true; false keeps the class files " +
            "free of it, as for a build that publishes them. inferredMetadata=false turns it off too",
        required = false,
    )

    private val factsOutOption = CliOption(
        optionName = "factsOut",
        valueDescription = "<path>",
        description = "Where a JVM compilation writes its facts file (<module>.facts), outside its output directory. " +
            "Without it a JVM compilation writes no facts",
        required = false,
    )

    private val factsOption = CliOption(
        optionName = "facts",
        valueDescription = "<path1>,<path2>,...",
        description = "Facts files of this compilation's dependencies to read, comma separated. May be given more than once; " +
            "where two files describe the same declaration, the one named first wins",
        required = false,
        allowMultipleOccurrences = true,
    )

    private val ownFactsOption = CliOption(
        optionName = "ownFacts",
        valueDescription = "<path>",
        description = "The facts file this compilation wrote last time, usually its own factsOut. Read for the declarations " +
            "an incremental compilation loads from the output directory instead of compiling them, whose bodies it does not " +
            "see; the facts of the dependencies stay with facts",
        required = false,
    )

    private val factsHashOption = CliOption(
        optionName = "factsHash",
        valueDescription = "<hex>",
        description = "A digest of the contents of the facts files, computed by the build tool. The compiler ignores it; it is " +
            "there so that a changed fact changes the compiler arguments and the compilation is not skipped",
        required = false,
    )

    private val severityOverrideOption = CliOption(
        optionName = "severityOverride",
        valueDescription = "<warning|error>",
        description = "The severity of every rule, over the configuration files and the other options, rules that set " +
            "their own included; a rule that is off stays off. At warning, a project being moved onto Kotrail compiles " +
            "every module and sees every finding",
        required = false,
    )

    private val treeOptions: List<CliOption> = KotrailConfig.OPTION_NAMES.map { (name, kind) ->
        val isRuleShorthand = name.startsWith("rules.") && ConfigSchema.ruleByKey(name.removePrefix("rules.")) != null
        val value = when {
            isRuleShorthand -> "<off|on|error|warning>"
            kind == ConfigSchema.Kind.BOOLEAN -> "<true|false>"
            kind == ConfigSchema.Kind.INT -> "<int>"
            kind == ConfigSchema.Kind.ENUM -> "<value>"
            kind == ConfigSchema.Kind.LIST -> "<a,b,...>"
            kind == ConfigSchema.Kind.ENTRIES -> "<name>=<value>"
            kind == ConfigSchema.Kind.PREDICATE || kind == ConfigSchema.Kind.CALL_PREDICATE -> "<predicate>"
            else -> "<text>"
        }
        CliOption(
            optionName = name,
            valueDescription = value,
            description = "The $name entry of kotrail.yaml; an empty value unsets it",
            required = false,
            allowMultipleOccurrences = kind == ConfigSchema.Kind.ENTRIES,
        )
    }

    override val pluginId: String = KotrailNames.PLUGIN_ID
    override val pluginOptions: Collection<CliOption> = listOf(configFileOption, fixesDirOption, fixesTaskOutputDirOption, composablesDirOption, complexityDirOption, associatedComposablesDirOption, unloadableDirOption, bundledUnloadableDirOption, rootDirOption, inferredMetadataOption, icMetadataOption, factsOutOption, factsOption, ownFactsOption, factsHashOption, severityOverrideOption) + treeOptions

    override fun processOption(option: AbstractCliOption, value: String, configuration: CompilerConfiguration) {
        val name = option.optionName
        when {
            name == configFileOption.optionName -> configuration.add(KotrailConfigurationKeys.CONFIG_FILE, value)
            name == fixesDirOption.optionName -> configuration.put(KotrailConfigurationKeys.FIXES_DIR, value)
            name == fixesTaskOutputDirOption.optionName -> configuration.put(KotrailConfigurationKeys.FIXES_TASK_OUTPUT_DIR, value)
            name == composablesDirOption.optionName -> configuration.put(KotrailConfigurationKeys.COMPOSABLES_DIR, value)
            name == complexityDirOption.optionName -> configuration.put(KotrailConfigurationKeys.COMPLEXITY_DIR, value)
            name == associatedComposablesDirOption.optionName -> configuration.add(KotrailConfigurationKeys.ASSOCIATED_COMPOSABLES_DIRS, value)
            name == unloadableDirOption.optionName -> configuration.put(KotrailConfigurationKeys.UNLOADABLE_DIR, value)
            name == bundledUnloadableDirOption.optionName -> configuration.add(KotrailConfigurationKeys.BUNDLED_UNLOADABLE_DIRS, value)
            name == rootDirOption.optionName -> configuration.put(KotrailConfigurationKeys.ROOT_DIR, value)
            name == inferredMetadataOption.optionName -> configuration.put(
                KotrailConfigurationKeys.INFERRED_METADATA,
                value.toBooleanStrictOrNull() ?: throw CliOptionProcessingException("inferredMetadata must be true or false, got '$value'"),
            )
            name == icMetadataOption.optionName -> configuration.put(
                KotrailConfigurationKeys.IC_METADATA,
                value.toBooleanStrictOrNull() ?: throw CliOptionProcessingException("icMetadata must be true or false, got '$value'"),
            )
            name == factsOutOption.optionName -> configuration.put(KotrailConfigurationKeys.FACTS_OUT, value)
            name == factsOption.optionName -> value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .forEach { configuration.add(KotrailConfigurationKeys.FACTS, it) }
            name == ownFactsOption.optionName -> configuration.put(KotrailConfigurationKeys.OWN_FACTS, value)
            name == severityOverrideOption.optionName -> configuration.put(
                KotrailConfigurationKeys.SEVERITY_OVERRIDE,
                when (value) {
                    "warning" -> Severity.WARNING
                    "error" -> Severity.ERROR
                    else -> throw CliOptionProcessingException("severityOverride must be warning or error, got '$value'")
                },
            )
            // Ignored on purpose: a changed digest changes the compiler arguments, so the build
            // tool does not skip the compilation.
            name == factsHashOption.optionName -> Unit
            KotrailConfig.optionPath(name) != null -> configuration.add(KotrailConfigurationKeys.OPTIONS, "$name=$value")
            else -> throw CliOptionProcessingException("Unknown option: $name")
        }
    }
}
