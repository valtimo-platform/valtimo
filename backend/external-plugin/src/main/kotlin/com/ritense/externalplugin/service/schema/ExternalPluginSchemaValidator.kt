/*
 * Copyright 2015-2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ritense.externalplugin.service.schema

import com.networknt.schema.Schema
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SchemaRegistryConfig
import com.networknt.schema.SpecificationVersion
import tools.jackson.databind.JsonNode
import com.ritense.externalplugin.domain.ExternalPluginManifestContracts
import java.time.Duration

/**
 * The only way GZAC compiles or runs a JSON Schema that a plugin manifest supplied (contract
 * `input`/`output`, `configurationSchema`). Remote `$ref`s are refused; patterns run under a time budget.
 */
class ExternalPluginSchemaValidator(
    private val budget: Duration = DEFAULT_BUDGET,
    private val maxSchemaBytes: Int = DEFAULT_MAX_SCHEMA_BYTES,
    private val maxCachedSchemas: Int = DEFAULT_MAX_CACHED_SCHEMAS,
) {
    sealed interface Compiled {
        data class Ok(val schema: Schema) : Compiled
        data class Invalid(val reason: String) : Compiled
    }

    sealed interface Outcome {
        data object Valid : Outcome
        data class Violations(val messages: List<String>) : Outcome
        data class SchemaInvalid(val reason: String) : Outcome
        data class Unverifiable(val reason: String) : Outcome
    }

    private val cache = object : LinkedHashMap<String, Compiled>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Compiled>) = size > maxCachedSchemas
    }

    fun compile(schema: JsonNode): Compiled {
        if (!schema.isObject) return Compiled.Invalid("the schema must be a JSON object")
        val key = schema.toString()
        val bytes = key.toByteArray(Charsets.UTF_8).size
        if (bytes > maxSchemaBytes) return Compiled.Invalid("the schema is $bytes bytes; the maximum is $maxSchemaBytes")
        return synchronized(cache) { cache.getOrPut(key) { compileUncached(schema) } }
    }

    fun validate(schema: JsonNode, value: JsonNode): Outcome {
        val compiled = when (val c = compile(schema)) {
            is Compiled.Invalid -> return Outcome.SchemaInvalid(c.reason)
            is Compiled.Ok -> c.schema
        }
        return try {
            val messages = BoundedRegularExpressionFactory.within(budget) { compiled.validate(value) }.map { it.toString() }
            if (messages.isEmpty()) Outcome.Valid else Outcome.Violations(messages)
        } catch (e: SchemaBudgetExceededException) {
            Outcome.Unverifiable("checking it took longer than ${budget.toMillis()} ms")
        } catch (e: StackOverflowError) {
            Outcome.Unverifiable("a pattern or the value is nested too deeply to check")
        } catch (e: Exception) {
            Outcome.SchemaInvalid(e.message ?: e.javaClass.simpleName)
        }
    }

    /** One entry per provided operation whose `input`/`output` schema GZAC cannot use; empty when all compile. */
    fun contractSchemaErrors(manifest: JsonNode?): List<String> =
        ExternalPluginManifestContracts.providedContracts(manifest).flatMap { contract ->
            contract.operations.flatMap { op ->
                listOfNotNull(
                    op.input?.let { schemaError(contract.contract, op.key, "input", it) },
                    op.output?.let { schemaError(contract.contract, op.key, "output", it) },
                )
            }
        }

    private fun schemaError(contract: String, key: String, kind: String, schema: JsonNode): String? =
        (compile(schema) as? Compiled.Invalid)?.let {
            "Operation '$key' of contract '$contract' declares an invalid $kind schema: ${it.reason}"
        }

    private fun compileUncached(schema: JsonNode): Compiled = try {
        Compiled.Ok(REGISTRY.getSchema(schema).also { it.initializeValidators() })
    } catch (e: Exception) {
        Compiled.Invalid(e.message ?: e.javaClass.simpleName)
    }

    companion object {
        val DEFAULT_BUDGET: Duration = Duration.ofMillis(200)
        const val DEFAULT_MAX_SCHEMA_BYTES = 65_536
        const val DEFAULT_MAX_CACHED_SCHEMAS = 512

        // A provider manifest must not make GZAC load anything: only the bundled meta-schemas resolve.
        private val REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12) { builder ->
            builder
                .schemaLoader { it.block { iri -> !isBundledMetaSchema(iri.toString()) } }
                .schemaRegistryConfig(
                    SchemaRegistryConfig.builder().regularExpressionFactory(BoundedRegularExpressionFactory).build()
                )
        }

        // The library maps any json-schema.org address to the classpath, so allow only the files it bundles
        private val BUNDLED_META_SCHEMAS = listOf(
            "draft-04/schema",
            "draft-06/schema",
            "draft-07/schema",
            "draft/2019-09/schema",
            "draft/2019-09/meta/applicator",
            "draft/2019-09/meta/content",
            "draft/2019-09/meta/core",
            "draft/2019-09/meta/format",
            "draft/2019-09/meta/meta-data",
            "draft/2019-09/meta/validation",
            "draft/2020-12/schema",
            "draft/2020-12/meta/applicator",
            "draft/2020-12/meta/content",
            "draft/2020-12/meta/core",
            "draft/2020-12/meta/format-annotation",
            "draft/2020-12/meta/format-assertion",
            "draft/2020-12/meta/meta-data",
            "draft/2020-12/meta/unevaluated",
            "draft/2020-12/meta/validation",
        ).flatMap { listOf("https://json-schema.org/$it", "http://json-schema.org/$it") }.toSet()

        private fun isBundledMetaSchema(iri: String) = iri.removeSuffix("#") in BUNDLED_META_SCHEMAS
    }
}
