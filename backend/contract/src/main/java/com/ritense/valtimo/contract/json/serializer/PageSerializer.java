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

package com.ritense.valtimo.contract.json.serializer;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.SerializationContext;
import java.io.IOException;
import org.springframework.data.domain.Page;

public class PageSerializer extends ValueSerializer<Page<?>> {

    @Override
    public void serialize(Page<?> page, JsonGenerator jsonGenerator, SerializationContext serializerProvider) throws
        IOException {
        jsonGenerator.writeStartObject();
        jsonGenerator.writeName("content");
        serializerProvider.defaultSerializeValue(page.getContent(), jsonGenerator);

        jsonGenerator.writeBooleanProperty("first", page.isFirst());
        jsonGenerator.writeBooleanProperty("last", page.isLast());
        jsonGenerator.writeNumberProperty("totalPages", page.getTotalPages());
        jsonGenerator.writeNumberProperty("totalElements", page.getTotalElements());
        jsonGenerator.writeNumberProperty("numberOfElements", page.getNumberOfElements());

        jsonGenerator.writeNumberProperty("size", page.getSize());
        jsonGenerator.writeNumberProperty("number", page.getNumber());

        jsonGenerator.writeName("sort");
        serializerProvider.defaultSerializeValue(page.getSort(), jsonGenerator);

        jsonGenerator.writeEndObject();
    }

}