package com.kitakkun.kotrail

import org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.diagnostics.Severity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** The `severityOverride` option: the last word on every rule's severity, which leaves the switches alone. */
@OptIn(ExperimentalCompilerApi::class)
class SeverityOverrideTest {
    @TempDir
    lateinit var dir: File

    private val processor = KotrailCommandLineProcessor()

    @Test
    fun `warning lowers every rule, those the file and the options set to error included`() {
        val options = listOf("rules.noNotNullAssertion" to "error", "rules.compose.windowInsetsHandledTwice.severity" to "error")
        val config = load(PINNED_AT_ERROR, options + ("severityOverride" to "warning"))

        assertEquals(Severity.ERROR, load(PINNED_AT_ERROR, options).severity(KotrailRule.NO_PASS_THROUGH_RETURN))
        for (rule in KotrailRule.entries) {
            assertEquals(Severity.WARNING, config.severity(rule), rule.key)
        }
    }

    @Test
    fun `error raises the rules that default to warning or are set to it`() {
        val config = load("rules:\n  commentLength: warning\n", listOf("severityOverride" to "error"))

        assertEquals(Severity.ERROR, config.severity(KotrailRule.COMMENT_LENGTH))
        assertEquals(Severity.ERROR, config.severity(KotrailRule.COMPOSE_WINDOW_INSETS_HANDLED_TWICE))
        assertEquals(Severity.ERROR, config.severity(KotrailRule.COMPOSE_WINDOW_INSETS_UNVERIFIABLE))
    }

    @Test
    fun `a rule that is off stays off, and one off by default stays off too`() {
        val own = load(PINNED_AT_ERROR, emptyList())
        val overridden = load(PINNED_AT_ERROR, listOf("severityOverride" to "warning"))

        assertFalse(overridden.isEnabled(KotrailRule.PREFER_VALUE_CLASS))
        assertFalse(overridden.isEnabled(KotrailRule.NAME_SAYS_TYPE))
        for (rule in KotrailRule.entries) {
            assertEquals(own.isEnabled(rule), overridden.isEnabled(rule), rule.key)
        }
    }

    @Test
    fun `it takes warning or error and nothing else`() {
        val option = processor.pluginOptions.single { it.optionName == "severityOverride" }
        for (value in listOf("Warning", "info", "off", "")) {
            val failure = assertThrows<CliOptionProcessingException> {
                processor.processOption(option, value, CompilerConfiguration())
            }
            assertEquals("severityOverride must be warning or error, got '$value'", failure.message)
        }
    }

    private fun load(yaml: String, options: List<Pair<String, String>>): KotrailConfig {
        val file = File(dir, "kotrail.yaml").apply { writeText(yaml) }
        val configuration = CompilerConfiguration()
        for ((name, value) in listOf("configFile" to file.path) + options) {
            processor.processOption(processor.pluginOptions.single { it.optionName == name }, value, configuration)
        }
        return KotrailConfig.from(configuration)
    }

    private companion object {
        /** A project that pins its rules at error, by default and one by one, and switches one off. */
        val PINNED_AT_ERROR = """
            severity: error
            rules:
              noPassThroughReturn:
                severity: error
              compose.windowInsetsUnverifiable: error
              preferValueClass: off
        """.trimIndent()
    }
}
