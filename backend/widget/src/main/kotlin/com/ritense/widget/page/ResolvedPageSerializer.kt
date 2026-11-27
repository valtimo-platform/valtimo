/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

import tools.jackson.core.JsonGenerator
import tools.jackson.databind.ValueSerializer
import tools.jackson.databind.SerializationContext
import com.ritense.valtimo.contract.annotation.AllOpen
import com.ritense.widget.page.ResolvedPage

@AllOpen
class ResolvedPageSerializer : ValueSerializer<ResolvedPage<*>>() {

    override fun serialize(
        page: ResolvedPage<*>,
        jsonGenerator: JsonGenerator,
        serializerProvider: SerializationContext
    ) {
        jsonGenerator.writeStartObject()
        jsonGenerator.writeName("content")
        serializerProvider.defaultSerializeValue(page.content, jsonGenerator)

        jsonGenerator.writeBooleanProperty("first", page.first)
        jsonGenerator.writeBooleanProperty("last", page.last)
        jsonGenerator.writeNumberProperty("totalPages", page.totalPages)
        jsonGenerator.writeNumberProperty("totalElements", page.totalElements)
        jsonGenerator.writeNumberProperty("numberOfElements", page.numberOfElements)

        jsonGenerator.writeNumberProperty("size", page.size)
        jsonGenerator.writeNumberProperty("number", page.number)
        jsonGenerator.writePOJOProperty("resolved", page.resolved)

        jsonGenerator.writeName("sort")
        serializerProvider.defaultSerializeValue(page.sort, jsonGenerator)

        jsonGenerator.writeEndObject()
    }
}
