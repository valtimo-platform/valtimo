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
import tools.jackson.databind.ser.std.StdSerializer

/**
 * Process variables written by Valtimo 13 can hold Jackson 2 `JsonNode`s, Java-serialized by Operaton. They still read
 * back as Jackson 2 objects. These convert them to Jackson 3 through their JSON text; Jackson 2 itself isn't needed at
 * compile time.
 */
object LegacyJsonNodes {

    private const val JACKSON2_NODE = "com.fasterxml.jackson.databind.JsonNode"
    private val parser = JsonMapper.builderWithJackson2Defaults().build()

    @JvmStatic
    fun isJackson2Node(value: Any?): Boolean = value != null && jackson2NodeClass?.isInstance(value) == true

    /** [value] as a Jackson 3 node when it is a Jackson 2 node, otherwise [value] itself. */
    @JvmStatic
    fun toJackson3(value: Any?): Any? = if (isJackson2Node(value)) parser.readTree(value.toString()) else value

    /** Writes Jackson 2 nodes as the JSON they hold, so `valueToTree` and REST responses see the same data. */
    @JvmStatic
    fun module(): JacksonModule {
        val module = SimpleModule("LegacyJsonNodes")
        jackson2NodeClass?.let {
            @Suppress("UNCHECKED_CAST")
            module.addSerializer(it as Class<Any>, Jackson2NodeSerializer)
        }
        return module
    }

    private val jackson2NodeClass: Class<*>? = try {
        Class.forName(JACKSON2_NODE, false, LegacyJsonNodes::class.java.classLoader)
    } catch (e: ClassNotFoundException) {
        null
    }

    private object Jackson2NodeSerializer : StdSerializer<Any>(Any::class.java) {
        override fun serialize(value: Any, gen: JsonGenerator, ctxt: SerializationContext) {
            gen.writeTree(parser.readTree(value.toString()) as JsonNode)
        }
    }
}
