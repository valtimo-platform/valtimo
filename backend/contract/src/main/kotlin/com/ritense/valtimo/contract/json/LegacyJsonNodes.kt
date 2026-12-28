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

import tools.jackson.core.JsonGenerator
import tools.jackson.databind.JacksonModule
import tools.jackson.databind.JsonNode
import tools.jackson.databind.SerializationContext
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.node.BigIntegerNode
import tools.jackson.databind.node.DecimalNode
import tools.jackson.databind.node.DoubleNode
import tools.jackson.databind.node.FloatNode
import tools.jackson.databind.node.IntNode
import tools.jackson.databind.node.JsonNodeFactory
import tools.jackson.databind.node.JsonNodeType
import tools.jackson.databind.node.LongNode
import tools.jackson.databind.node.POJONode
import tools.jackson.databind.node.ShortNode
import tools.jackson.databind.ser.std.StdSerializer
import com.fasterxml.jackson.databind.JsonNode as Jackson2Node
import com.fasterxml.jackson.databind.node.BigIntegerNode as Jackson2BigIntegerNode
import com.fasterxml.jackson.databind.node.DecimalNode as Jackson2DecimalNode
import com.fasterxml.jackson.databind.node.DoubleNode as Jackson2DoubleNode
import com.fasterxml.jackson.databind.node.FloatNode as Jackson2FloatNode
import com.fasterxml.jackson.databind.node.IntNode as Jackson2IntNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory as Jackson2NodeFactory
import com.fasterxml.jackson.databind.node.JsonNodeType as Jackson2NodeType
import com.fasterxml.jackson.databind.node.LongNode as Jackson2LongNode
import com.fasterxml.jackson.databind.node.POJONode as Jackson2POJONode
import com.fasterxml.jackson.databind.node.ShortNode as Jackson2ShortNode

/**
 * Operaton Java-serializes a JSON node process variable, so the stored bytes name the node's class. Valtimo 13 stored
 * Jackson 2 nodes, and new ones stay Jackson 2 too:
 * - variables of old and new process instances have the same type, so BPMN expressions on them behave the same;
 * - after a rollback to Valtimo 13, which has no Jackson 3, the variables still load.
 * Valtimo's own mapper writes these nodes as the JSON they hold.
 */
object LegacyJsonNodes {

    private val jackson3Nodes = JsonNodeFactory.instance
    private val jackson2Nodes = Jackson2NodeFactory.withExactBigDecimals(true)

    @JvmStatic
    fun isJackson2Node(value: Any?): Boolean = value is Jackson2Node

    /** [value] as a Jackson 3 node when it is a Jackson 2 node, otherwise [value] itself. */
    @JvmStatic
    fun toJackson3(value: Any?): Any? = if (value is Jackson2Node) jackson3(value) else value

    /** [node] as a Jackson 2 node, to store as a process variable. */
    @JvmStatic
    fun toJackson2(node: JsonNode): Any = jackson2(node)

    /** Writes Jackson 2 nodes as the JSON they hold, so `valueToTree` and REST responses see the same data. */
    @JvmStatic
    fun module(): JacksonModule = SimpleModule("LegacyJsonNodes").addSerializer(Jackson2Node::class.java, Jackson2NodeSerializer)

    private fun jackson2(node: JsonNode): Jackson2Node = when (node.nodeType) {
        JsonNodeType.OBJECT -> jackson2Nodes.objectNode().also { target ->
            node.properties().forEach { (name, value) -> target.replace(name, jackson2(value)) }
        }
        JsonNodeType.ARRAY -> jackson2Nodes.arrayNode().also { target -> node.values().forEach { target.add(jackson2(it)) } }
        JsonNodeType.STRING -> jackson2Nodes.textNode(node.stringValue())
        JsonNodeType.NUMBER -> jackson2Number(node)
        JsonNodeType.BOOLEAN -> jackson2Nodes.booleanNode(node.booleanValue())
        JsonNodeType.BINARY -> jackson2Nodes.binaryNode(node.binaryValue())
        JsonNodeType.POJO -> jackson2Nodes.pojoNode((node as POJONode).pojo)
        JsonNodeType.NULL, JsonNodeType.MISSING -> jackson2Nodes.nullNode()
    }

    private fun jackson2Number(node: JsonNode): Jackson2Node = when (node) {
        is ShortNode -> jackson2Nodes.numberNode(node.shortValue())
        is IntNode -> jackson2Nodes.numberNode(node.intValue())
        is LongNode -> jackson2Nodes.numberNode(node.longValue())
        is BigIntegerNode -> jackson2Nodes.numberNode(node.bigIntegerValue())
        is FloatNode -> jackson2Nodes.numberNode(node.floatValue())
        is DoubleNode -> jackson2Nodes.numberNode(node.doubleValue())
        is DecimalNode -> jackson2Nodes.numberNode(node.decimalValue())
        else -> jackson2Nodes.numberNode(node.decimalValue())
    }

    private fun jackson3(node: Jackson2Node): JsonNode = when (node.nodeType) {
        Jackson2NodeType.OBJECT -> jackson3Nodes.objectNode().also { target ->
            node.properties().forEach { (name, value) -> target.replace(name, jackson3(value)) }
        }
        Jackson2NodeType.ARRAY -> jackson3Nodes.arrayNode().also { target -> node.forEach { target.add(jackson3(it)) } }
        Jackson2NodeType.STRING -> jackson3Nodes.stringNode(node.textValue())
        Jackson2NodeType.NUMBER -> jackson3Number(node)
        Jackson2NodeType.BOOLEAN -> jackson3Nodes.booleanNode(node.booleanValue())
        Jackson2NodeType.BINARY -> jackson3Nodes.binaryNode(node.binaryValue())
        Jackson2NodeType.POJO -> jackson3Nodes.pojoNode((node as Jackson2POJONode).pojo)
        Jackson2NodeType.NULL, Jackson2NodeType.MISSING -> jackson3Nodes.nullNode()
    }

    private fun jackson3Number(node: Jackson2Node): JsonNode = when (node) {
        is Jackson2ShortNode -> jackson3Nodes.numberNode(node.shortValue())
        is Jackson2IntNode -> jackson3Nodes.numberNode(node.intValue())
        is Jackson2LongNode -> jackson3Nodes.numberNode(node.longValue())
        is Jackson2BigIntegerNode -> jackson3Nodes.numberNode(node.bigIntegerValue())
        is Jackson2FloatNode -> jackson3Nodes.numberNode(node.floatValue())
        is Jackson2DoubleNode -> jackson3Nodes.numberNode(node.doubleValue())
        is Jackson2DecimalNode -> jackson3Nodes.numberNode(node.decimalValue())
        else -> jackson3Nodes.numberNode(node.decimalValue())
    }

    private object Jackson2NodeSerializer : StdSerializer<Jackson2Node>(Jackson2Node::class.java) {
        override fun serialize(value: Jackson2Node, gen: JsonGenerator, ctxt: SerializationContext) {
            gen.writeTree(jackson3(value))
        }
    }
}
