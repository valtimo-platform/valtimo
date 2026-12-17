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

package com.ritense.case_.caseconfiguration.domain

import com.fasterxml.jackson.annotation.JsonValue
import com.ritense.valtimo.contract.json.asTextLenient
import tools.jackson.core.JacksonException
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.StringNode

// Values are stored as text; the type decides what a stored value may be and what it resolves to
enum class CaseConfigurationValueType {
    TEXT,
    NUMBER,
    BOOLEAN,
    JSON;

    val value: String
        @JsonValue get() = name.lowercase()

    fun validate(value: String?) {
        if (value != null) {
            toNode(value)
        }
    }

    // JSON is stored compact, so editor formatting does not count against the length limit
    fun normalize(value: String): String = when (this) {
        JSON -> OBJECT_MAPPER.writeValueAsString(toNode(value))
        else -> value
    }

    // Number, boolean and JSON resolve like the doc: prefix: Integer/Long/Double, Boolean, Map/List
    fun parse(value: String): Any? = when (this) {
        TEXT -> value
        else -> OBJECT_MAPPER.treeToValue(toNode(value), Any::class.java)
    }

    fun toNode(value: String): JsonNode {
        if (this == TEXT) {
            return StringNode(value)
        }
        val node = try {
            OBJECT_MAPPER.readTree(value)
        } catch (e: JacksonException) {
            throw IllegalArgumentException("Value is not a valid ${this.value}: ${e.originalMessage}", e)
        }
        require(accepts(node)) { "Value is not a valid ${this.value}" }
        return node
    }

    // Text node is accepted for number and boolean, so a quoted ${property} placeholder still works
    fun fromNode(node: JsonNode): String {
        val value = when {
            this == TEXT -> {
                require(node.isValueNode) { "Value is not a valid ${this.value}" }
                node.asTextLenient()
            }
            this != JSON && node.isString -> node.stringValue()
            else -> OBJECT_MAPPER.writeValueAsString(node)
        }
        validate(value)
        return value
    }

    private fun accepts(node: JsonNode?) = node != null && when (this) {
        TEXT -> true
        NUMBER -> node.isNumber && (!node.isFloatingPointNumber || node.asDouble().isFinite())
        BOOLEAN -> node.isBoolean
        JSON -> !node.isMissingNode
    }

    private companion object {
        val OBJECT_MAPPER: ObjectMapper = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build()
    }
}
