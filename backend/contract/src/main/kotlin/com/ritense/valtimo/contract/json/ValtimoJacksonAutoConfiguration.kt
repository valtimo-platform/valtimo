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

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JsonFactoryBuilderCustomizer
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order

/**
 * Valtimo's settings for the context JsonMapper, see [MapperSingleton.customizer].
 */
@AutoConfiguration(before = [JacksonAutoConfiguration::class])
class ValtimoJacksonAutoConfiguration {

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun valtimoJsonMapperBuilderCustomizer(): JsonMapperBuilderCustomizer = MapperSingleton.customizer

    /** spring.jackson.use-jackson2-defaults only reaches the mapper; this gives the factory Jackson 2's stream features. */
    @Bean
    fun jackson2DefaultsJsonFactoryBuilderCustomizer() = JsonFactoryBuilderCustomizer { it.configureForJackson2() }
}
