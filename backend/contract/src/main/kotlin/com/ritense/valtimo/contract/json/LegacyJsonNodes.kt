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
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.node.BigIntegerNode
import tools.jackson.databind.node.DecimalNode
import tools.jackson.databind.node.DoubleNode
import tools.jackson.databind.node.FloatNode
import tools.jackson.databind.node.IntNode
import tools.jackson.databind.node.JsonNodeType
import tools.jackson.databind.node.LongNode
import tools.jackson.databind.node.POJONode
import tools.jackson.databind.node.ShortNode
import tools.jackson.databind.ser.std.StdSerializer
import com.fasterxml.jackson.databind.JsonNode as Jackson2Node
import com.fasterxml.jackson.databind.node.JsonNodeFactory as Jackson2NodeFactory

/**
 * Operaton Java-serializes a JSON node process variable, so the stored bytes name the node's class. Valtimo 13 stored
 * Jackson 2 nodes, and new ones stay Jackson 2 too:
 * - variables of old and new process instances have the same type, so BPMN expressions on them behave the same;
 * - after a rollback to Valtimo 13, which has no Jackson 3, the variables still load.
 * Valtimo's own mapper writes these nodes as the JSON they hold.
 */
object LegacyJsonNodes {

    private val parser = JsonMapper.builderWithJackson2Defaults().build()
    private val jackson2Nodes = Jackson2NodeFactory.withExactBigDecimals(true)

    @JvmStatic
    fun isJackson2Node(value: Any?): Boolean = value is Jackson2Node

    /** [value] as a Jackson 3 node when it is a Jackson 2 node, otherwise [value] itself. */
    @JvmStatic
    fun toJackson3(value: Any?): Any? = if (value is Jackson2Node) parser.readTree(value.toString()) else value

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

    private object Jackson2NodeSerializer : StdSerializer<Jackson2Node>(Jackson2Node::class.java) {
        override fun serialize(value: Jackson2Node, gen: JsonGenerator, ctxt: SerializationContext) {
            gen.writeTree(parser.readTree(value.toString()) as JsonNode)
        }
    }
}
