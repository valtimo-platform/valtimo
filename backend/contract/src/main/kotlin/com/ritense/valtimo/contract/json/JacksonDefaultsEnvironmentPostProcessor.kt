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
import org.springframework.boot.context.properties.source.ConfigurationPropertyName
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource
import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.env.MapPropertySource
import tools.jackson.databind.cfg.DateTimeFeature
import tools.jackson.databind.cfg.EnumFeature
import tools.jackson.databind.cfg.JsonNodeFeature

/**
 * Valtimo's mapper keeps Jackson 2 defaults, so stricter Jackson 3 parsing can't reject JSON that worked before:
 * `spring.jackson.use-jackson2-defaults` is `true` and the nesting limits are Jackson 2's 1000, unless set otherwise.
 *
 * Valtimo 13 on Spring Boot 4 read `spring.jackson2.*`. Nothing reads those keys any more, so startup fails and names
 * the `spring.jackson.*` key to use instead.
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
        val jackson2Keys = ConfigurationPropertySources.get(environment)
            .filterIsInstance<IterableConfigurationPropertySource>()
            .flatMap { source -> source.filter { JACKSON2.isAncestorOf(it) }.toList() }
            .map { it.toString() }
            .distinct()
            .sorted()
        check(jackson2Keys.isEmpty()) {
            "Valtimo no longer reads spring.jackson2.* properties. Move them to spring.jackson.*: " +
                jackson2Keys.joinToString("; ") { "$it -> ${jackson3Key(it)}" }
        }
    }

    companion object {
        const val PROPERTY_SOURCE_NAME = "valtimoJacksonDefaults"
        const val USE_JACKSON2_DEFAULTS = "spring.jackson.use-jackson2-defaults"
        const val FIND_AND_ADD_MODULES = "spring.jackson.find-and-add-modules"
        const val READ_MAX_NESTING_DEPTH = "spring.jackson.factory.constraints.read.max-nesting-depth"
        const val WRITE_MAX_NESTING_DEPTH = "spring.jackson.factory.constraints.write.max-nesting-depth"
        private val JACKSON2 = ConfigurationPropertyName.of("spring.jackson2")

        fun jackson3Key(jackson2Key: String): String {
            val path = jackson2Key.removePrefix("spring.jackson2.")
            val group = path.substringBefore('.')
            val feature = path.substringAfter('.', "")
            val featureName = feature.uppercase().replace('-', '_')
            return when {
                group !in FEATURE_GROUPS || feature.isEmpty() -> "spring.jackson.$path"
                group == "parser" -> "spring.jackson.json.read.$feature"
                group == "generator" -> "spring.jackson.json.write.$feature"
                isFeature<DateTimeFeature>(featureName) -> "spring.jackson.datatype.datetime.$feature"
                isFeature<EnumFeature>(featureName) -> "spring.jackson.datatype.enum.$feature"
                isFeature<JsonNodeFeature>(featureName) -> "spring.jackson.datatype.json-node.$feature"
                else -> "spring.jackson.$path"
            }
        }

        private inline fun <reified E : Enum<E>> isFeature(name: String) = enumValues<E>().any { it.name == name }

        private val FEATURE_GROUPS = setOf("serialization", "deserialization", "mapper", "parser", "generator")
    }
}
