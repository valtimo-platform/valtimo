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

package com.ritense.valtimo.contract.json

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.JsonNodeFactory
import java.math.BigDecimal
import java.math.BigInteger
import com.fasterxml.jackson.databind.JsonNode as Jackson2Node
import com.fasterxml.jackson.databind.ObjectMapper as Jackson2Mapper
import com.fasterxml.jackson.databind.node.BigIntegerNode as Jackson2BigIntegerNode
import com.fasterxml.jackson.databind.node.BinaryNode as Jackson2BinaryNode
import com.fasterxml.jackson.databind.node.DecimalNode as Jackson2DecimalNode
import com.fasterxml.jackson.databind.node.DoubleNode as Jackson2DoubleNode
import com.fasterxml.jackson.databind.node.FloatNode as Jackson2FloatNode
import com.fasterxml.jackson.databind.node.IntNode as Jackson2IntNode
import com.fasterxml.jackson.databind.node.LongNode as Jackson2LongNode
import com.fasterxml.jackson.databind.node.MissingNode as Jackson2MissingNode
import com.fasterxml.jackson.databind.node.NullNode as Jackson2NullNode
import com.fasterxml.jackson.databind.node.POJONode as Jackson2POJONode
import com.fasterxml.jackson.databind.node.ShortNode as Jackson2ShortNode

class LegacyJsonNodesTest {

    private val nodes = JsonNodeFactory.instance

    @Test
    fun `converts a document to the Jackson 2 node Jackson 2 would parse`() {
        val json = """{"text":"é €","int":3,"double":12.5,"bool":true,"null":null,"list":[{"a":[]},{}],"empty":{}}"""

        val converted = LegacyJsonNodes.toJackson2(MapperSingleton.get().readTree(json))

        assertThat(converted).isEqualTo(Jackson2Mapper().readTree(json))
        assertThat(LegacyJsonNodes.toJackson3(converted)).isEqualTo(MapperSingleton.get().readTree(json))
    }

    @Test
    fun `keeps number types and values exact`() {
        assertThat(jackson2(nodes.numberNode(7.toShort()))).isEqualTo(Jackson2ShortNode(7.toShort()))
        assertThat(jackson2(nodes.numberNode(7))).isEqualTo(Jackson2IntNode(7))
        assertThat(jackson2(nodes.numberNode(7L))).isEqualTo(Jackson2LongNode(7L))
        assertThat(jackson2(nodes.numberNode(BigInteger("123456789012345678901234567890"))))
            .isEqualTo(Jackson2BigIntegerNode(BigInteger("123456789012345678901234567890")))
        assertThat(jackson2(nodes.numberNode(1.5f))).isEqualTo(Jackson2FloatNode(1.5f))
        assertThat(jackson2(nodes.numberNode(1.5))).isEqualTo(Jackson2DoubleNode(1.5))
        assertThat(jackson2(nodes.numberNode(BigDecimal("12.50")))).isEqualTo(Jackson2DecimalNode(BigDecimal("12.50")))
    }

    @Test
    fun `keeps number types and values exact when converted back`() {
        assertThat(LegacyJsonNodes.toJackson3(Jackson2ShortNode(7.toShort()))).isEqualTo(nodes.numberNode(7.toShort()))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2IntNode(7))).isEqualTo(nodes.numberNode(7))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2LongNode(7L))).isEqualTo(nodes.numberNode(7L))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2BigIntegerNode(BigInteger("123456789012345678901234567890"))))
            .isEqualTo(nodes.numberNode(BigInteger("123456789012345678901234567890")))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2FloatNode(1.5f))).isEqualTo(nodes.numberNode(1.5f))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2DoubleNode(1.5))).isEqualTo(nodes.numberNode(1.5))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2DecimalNode(BigDecimal("12.50")))).isEqualTo(nodes.numberNode(BigDecimal("12.50")))
    }

    @Test
    fun `converts binary, POJO, null and missing nodes back`() {
        val pojo = listOf("a")

        assertThat(LegacyJsonNodes.toJackson3(Jackson2BinaryNode(byteArrayOf(1, 2)))).isEqualTo(nodes.binaryNode(byteArrayOf(1, 2)))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2POJONode(pojo))).isEqualTo(nodes.pojoNode(pojo))
        assertThat(LegacyJsonNodes.toJackson3(Jackson2NullNode.instance)).isEqualTo(nodes.nullNode())
        assertThat(LegacyJsonNodes.toJackson3(Jackson2MissingNode.getInstance())).isEqualTo(nodes.nullNode())
    }

    @Test
    fun `converts binary, POJO, null and missing nodes`() {
        val pojo = listOf("a")

        assertThat(jackson2(nodes.binaryNode(byteArrayOf(1, 2)))).isEqualTo(Jackson2BinaryNode(byteArrayOf(1, 2)))
        assertThat(jackson2(nodes.pojoNode(pojo))).isEqualTo(Jackson2POJONode(pojo))
        assertThat(jackson2(nodes.nullNode())).isEqualTo(Jackson2NullNode.instance)
        assertThat(jackson2(nodes.missingNode())).isEqualTo(Jackson2NullNode.instance)
    }

    @Test
    fun `writes a Jackson 2 node as the JSON it holds`() {
        val json = """{"a":[1,"b",null]}"""

        val written = MapperSingleton.get().writeValueAsString(mapOf("value" to Jackson2Mapper().readTree(json)))

        assertThat(written).isEqualTo("""{"value":$json}""")
        assertThat(LegacyJsonNodes.isJackson2Node(Jackson2Mapper().readTree(json))).isTrue()
        assertThat(LegacyJsonNodes.isJackson2Node(MapperSingleton.get().readTree(json))).isFalse()
    }

    @Test
    fun `keeps the exact decimal of a Jackson 2 node when written`() {
        val node = Jackson2Mapper().createObjectNode().apply { set<Jackson2Node>("amount", Jackson2DecimalNode(BigDecimal("10.50"))) }

        val written = MapperSingleton.get().writeValueAsString(node)

        assertThat(written).isEqualTo("""{"amount":10.50}""")
        assertThat(LegacyJsonNodes.toJackson3(node)).isInstanceOf(JsonNode::class.java)
        assertThat((LegacyJsonNodes.toJackson3(node) as JsonNode).get("amount").decimalValue()).isEqualTo(BigDecimal("10.50"))
    }

    @Test
    fun `writes a Jackson 2 node nested deeper than the Jackson 3 limit`() {
        val depth = 600
        val json = "[".repeat(depth) + "]".repeat(depth)
        val node = Jackson2Mapper().apply {
            factory.setStreamReadConstraints(
                com.fasterxml.jackson.core.StreamReadConstraints.builder().maxNestingDepth(1000).build()
            )
        }.readTree(json)

        var current = LegacyJsonNodes.toJackson3(node) as JsonNode
        var levels = 1
        while (current.size() > 0) {
            current = current.get(0)
            levels++
        }
        assertThat(levels).isEqualTo(depth)
    }

    private fun jackson2(node: JsonNode): Jackson2Node = LegacyJsonNodes.toJackson2(node) as Jackson2Node
}
