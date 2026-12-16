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

import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.SpringApplication
import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.env.MapPropertySource

/**
 * Valtimo's mapper keeps Jackson 2 defaults, so stricter Jackson 3 parsing can't reject JSON that worked before:
 * `spring.jackson.use-jackson2-defaults` is `true` and the nesting limits are Jackson 2's 1000, unless set otherwise.
 */
class JacksonDefaultsEnvironmentPostProcessor : EnvironmentPostProcessor {

    override fun postProcessEnvironment(environment: ConfigurableEnvironment, application: SpringApplication) {
        if (!environment.propertySources.contains(PROPERTY_SOURCE_NAME)) {
            environment.propertySources.addLast(
                MapPropertySource(
                    PROPERTY_SOURCE_NAME,
                    mapOf(
                        USE_JACKSON2_DEFAULTS to "true",
                        // MapperSingleton's customizer adds the modules, without Scala's
                        FIND_AND_ADD_MODULES to "false",
                        READ_MAX_NESTING_DEPTH to MapperSingleton.JACKSON2_MAX_NESTING_DEPTH.toString(),
                        WRITE_MAX_NESTING_DEPTH to MapperSingleton.JACKSON2_MAX_NESTING_DEPTH.toString(),
                    )
                )
            )
        }
    }

    companion object {
        const val PROPERTY_SOURCE_NAME = "valtimoJacksonDefaults"
        const val USE_JACKSON2_DEFAULTS = "spring.jackson.use-jackson2-defaults"
        const val FIND_AND_ADD_MODULES = "spring.jackson.find-and-add-modules"
        const val READ_MAX_NESTING_DEPTH = "spring.jackson.factory.constraints.read.max-nesting-depth"
        const val WRITE_MAX_NESTING_DEPTH = "spring.jackson.factory.constraints.write.max-nesting-depth"
    }
}
