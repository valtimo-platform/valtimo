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


package com.ritense.valtimo.contract.json

import com.ritense.valtimo.contract.json.serializer.PageSerializer
import com.ritense.valtimo.contract.json.serializer.SortOrderSerializer
import com.ritense.valtimo.contract.json.serializer.SortSerializer
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.data.domain.Page
import org.springframework.data.domain.Sort
import tools.jackson.core.StreamReadConstraints
import tools.jackson.core.StreamWriteConstraints
import tools.jackson.core.json.JsonFactory
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.MapperFeature
import tools.jackson.databind.cfg.ConstructorDetector
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.ser.std.ToStringSerializer
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object MapperSingleton {

    const val DATE_TIME_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"

    val customizer = JsonMapperBuilderCustomizer { builder ->
        builder.defaultDateFormat(SimpleDateFormat(DATE_TIME_FORMAT))
        builder.disable(MapperFeature.DEFAULT_VIEW_INCLUSION)
        // Jackson 2 found constructor parameter names through the parameter-names module
        builder.enable(MapperFeature.DETECT_PARAMETER_NAMES)
        // but, as in Jackson 2, a class with a default constructor is built through it and its setters
        builder.constructorDetector(ConstructorDetector.DEFAULT.withAllowImplicitWithDefaultConstructor(false))
        builder.addModule(
            SimpleModule("ValtimoMapperSingleton")
                .addSerializer(LocalDateTime::class.java, LocalDateTimeSerializer(DateTimeFormatter.ofPattern(DATE_TIME_FORMAT)))
                .addSerializer(Page::class.java, PageSerializer())
                .addSerializer(Sort::class.java, SortSerializer())
                .addSerializer(Sort.Order::class.java, SortOrderSerializer())
                // Jackson 2 wrote nl_NL; Jackson 3 writes the language tag nl-NL
                .addSerializer(Locale::class.java, ToStringSerializer.instance)
        )
        builder.addModule(LegacyJsonNodes.module())
        builder.addModules(JacksonModules.findModules())
    }

    private var mapper: ObjectMapper

    fun set(mapper: ObjectMapper) {
        MapperSingleton.mapper = mapper
    }

    @JvmStatic
    fun get(): ObjectMapper = mapper

    /**
     * Jackson 2 defaults, as Spring's `Jackson2ObjectMapperBuilder` set them up before Valtimo moved to Jackson 3.
     */
    @JvmStatic
    fun jackson2DefaultsBuilder(): JsonMapper.Builder =
        JsonMapper.builder(jackson2DefaultsFactory())
            .configureForJackson2()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(MapperFeature.DEFAULT_VIEW_INCLUSION)
            .addModules(JacksonModules.findModules())

    /** Jackson 2's stream features and nesting limit of 1000; Jackson 3 allows 500. */
    @JvmStatic
    fun jackson2DefaultsFactory(): JsonFactory =
        JsonFactory.builderWithJackson2Defaults()
            .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(JACKSON2_MAX_NESTING_DEPTH).build())
            .streamWriteConstraints(StreamWriteConstraints.builder().maxNestingDepth(JACKSON2_MAX_NESTING_DEPTH).build())
            .build()

    const val JACKSON2_MAX_NESTING_DEPTH = 1000

    internal fun createDefault(): ObjectMapper {
        val builder = jackson2DefaultsBuilder()
        customizer.customize(builder)
        return builder.build()
    }

    init {
        mapper = createDefault()
    }

}
