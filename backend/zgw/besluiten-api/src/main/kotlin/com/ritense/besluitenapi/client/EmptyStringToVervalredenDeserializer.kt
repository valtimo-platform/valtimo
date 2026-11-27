/*
 * Copyright 2015-2024 Ritense BV, the Netherlands.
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

package com.ritense.besluitenapi.client

import tools.jackson.core.JsonParser
import com.ritense.valtimo.contract.json.asTextLenient
import tools.jackson.core.JacksonException
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.ValueDeserializer
import tools.jackson.databind.JsonNode
import java.io.IOException


class EmptyStringToVervalredenDeserializer :  ValueDeserializer<Vervalreden?>() {
    @Throws(IOException::class, JacksonException::class)

    override fun deserialize(jsonParser: JsonParser, context: DeserializationContext?): Vervalreden? {
        val node: JsonNode = jsonParser.readValueAsTree()
        if (node.asTextLenient().isEmpty()) {
            return null
        }
        return Vervalreden.valueOf(node.asTextLenient().uppercase())
    }
}