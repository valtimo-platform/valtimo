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

package com.ritense.testutilscommon.http

import com.ritense.valtimo.contract.json.MapperSingleton
import org.springframework.http.converter.HttpMessageConverters
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestTemplate
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper

/**
 * Bare Spring 7 builders use a plain Jackson 3 mapper. These give tests the converters production gets from Boot,
 * built on Valtimo's mapper.
 */
object JacksonHttp {

    @JvmStatic
    @JvmOverloads
    fun restClientBuilder(objectMapper: ObjectMapper = MapperSingleton.get()): RestClient.Builder =
        RestClient.builder().configureMessageConverters {
            it.registerDefaults().withJsonConverter(converter(objectMapper))
        }

    @JvmStatic
    @JvmOverloads
    fun restTemplate(objectMapper: ObjectMapper = MapperSingleton.get()): RestTemplate =
        RestTemplate(
            HttpMessageConverters.forClient()
                .registerDefaults()
                .withJsonConverter(converter(objectMapper))
                .build()
                .toList()
        )

    @JvmStatic
    @JvmOverloads
    fun serverConverters(objectMapper: ObjectMapper = MapperSingleton.get()) =
        HttpMessageConverters.forServer()
            .registerDefaults()
            .withJsonConverter(converter(objectMapper))
            .build()
            .toList()
            .toTypedArray()

    @JvmStatic
    @JvmOverloads
    fun converter(objectMapper: ObjectMapper = MapperSingleton.get()) =
        JacksonJsonHttpMessageConverter(objectMapper as JsonMapper)
}
