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

package com.ritense.formflow.json

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import tools.jackson.databind.MapperFeature
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer
import tools.jackson.databind.module.SimpleModule
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import com.ritense.valtimo.contract.json.MapperSingleton as ContractMapperSingleton

object MapperSingleton {

    const val DATE_TIME_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"

    val customizer = JsonMapperBuilderCustomizer { builder ->
        builder.defaultDateFormat(SimpleDateFormat(DATE_TIME_FORMAT))
        builder.disable(MapperFeature.DEFAULT_VIEW_INCLUSION)
        builder.addModule(
            SimpleModule("FormFlowMapperSingleton")
                .addSerializer(LocalDateTime::class.java, LocalDateTimeSerializer(DateTimeFormatter.ofPattern(DATE_TIME_FORMAT)))
        )
    }

    private var mapper: ObjectMapper

    fun set(mapper: ObjectMapper) {
        MapperSingleton.mapper = mapper
    }

    fun get(): ObjectMapper = mapper

    init {
        val builder = ContractMapperSingleton.jackson2DefaultsBuilder()
        customizer.customize(builder)
        mapper = builder.build()
    }

}
