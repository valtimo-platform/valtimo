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

import com.fasterxml.jackson.databind.node.BooleanNode
import com.fasterxml.jackson.databind.node.IntNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.TextNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType.BOOLEAN
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType.JSON
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType.NUMBER
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType.TEXT
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows

class CaseConfigurationValueTypeTest {

    @Test
    fun `should resolve each type to its own value`() {
        assertThat(TEXT.parse("true")).isEqualTo("true")
        assertThat(NUMBER.parse("3")).isEqualTo(3)
        assertThat(NUMBER.parse("2.5")).isEqualTo(2.5)
        assertThat(NUMBER.parse("10000000000")).isEqualTo(10000000000L)
        assertThat(BOOLEAN.parse("false")).isEqualTo(false)
        assertThat(JSON.parse("""[{"na": "dienst-in-socrates-opgevoerd", "wachten": true}]"""))
            .isEqualTo(listOf(mapOf("na" to "dienst-in-socrates-opgevoerd", "wachten" to true)))
        assertThat(JSON.parse("""{"a": 1}""")).isEqualTo(mapOf("a" to 1))
    }

    @Test
    fun `should accept any text and no default`() {
        listOf("", " ", "[", "true", "ja").forEach { assertDoesNotThrow { TEXT.validate(it) } }
        CaseConfigurationValueType.entries.forEach { assertDoesNotThrow { it.validate(null) } }
    }

    @Test
    fun `should refuse a value that does not match its type`() {
        listOf("", "abc", "1,5", "007", "1 2", "\"3\"", "true", "NaN", "1e400", "-1e400").forEach {
            assertThrows<IllegalArgumentException>("number: $it") { NUMBER.validate(it) }
        }
        listOf("", "ja", "1", "TRUE", "\"true\"", "true false").forEach {
            assertThrows<IllegalArgumentException>("boolean: $it") { BOOLEAN.validate(it) }
        }
        listOf("", "[", "{\"a\": }", "[] []", "abc").forEach {
            assertThrows<IllegalArgumentException>("json: $it") { JSON.validate(it) }
        }
    }

    @Test
    fun `should write a value as native JSON and read it back`() {
        assertThat(TEXT.toNode("ja")).isEqualTo(TextNode("ja"))
        assertThat(NUMBER.toNode("3")).isEqualTo(IntNode(3))
        assertThat(BOOLEAN.toNode("true")).isEqualTo(BooleanNode.TRUE)
        assertThat(JSON.toNode("[]")).isEqualTo(JsonNodeFactory.instance.arrayNode())

        val mapper = jacksonObjectMapper()
        assertThat(TEXT.fromNode(TextNode("ja"))).isEqualTo("ja")
        assertThat(NUMBER.fromNode(IntNode(3))).isEqualTo("3")
        assertThat(BOOLEAN.fromNode(BooleanNode.TRUE)).isEqualTo("true")
        assertThat(JSON.fromNode(mapper.readTree("""[{"a": 1}]"""))).isEqualTo("""[{"a":1}]""")
        assertThat(JSON.fromNode(TextNode("[]"))).isEqualTo("\"[]\"")
    }

    @Test
    fun `should store JSON compact and leave other values as they are`() {
        assertThat(JSON.normalize("[\n  {\"a\": 1}\n]")).isEqualTo("""[{"a":1}]""")
        assertThat(NUMBER.normalize("1.50")).isEqualTo("1.50")
        assertThat(TEXT.normalize(" a ")).isEqualTo(" a ")
    }

    @Test
    fun `should read a quoted number or boolean so a property placeholder can fill it`() {
        assertThat(NUMBER.fromNode(TextNode("3"))).isEqualTo("3")
        assertThat(BOOLEAN.fromNode(TextNode("false"))).isEqualTo("false")
        assertThrows<IllegalArgumentException> { NUMBER.fromNode(TextNode("drie")) }
    }

    @Test
    fun `should refuse an object or array as text`() {
        assertThrows<IllegalArgumentException> { TEXT.fromNode(JsonNodeFactory.instance.arrayNode()) }
        assertThat(TEXT.fromNode(IntNode(3))).isEqualTo("3")
    }

    @Test
    fun `should refuse a value of another type in a file`() {
        assertThrows<IllegalArgumentException> { NUMBER.fromNode(BooleanNode.TRUE) }
        assertThrows<IllegalArgumentException> { BOOLEAN.fromNode(IntNode(1)) }
    }
}
