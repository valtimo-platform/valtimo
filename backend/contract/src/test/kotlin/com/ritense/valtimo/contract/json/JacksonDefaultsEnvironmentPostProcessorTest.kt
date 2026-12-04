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

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.SpringApplication
import org.springframework.core.env.MapPropertySource
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource
import java.util.Properties

class JacksonDefaultsEnvironmentPostProcessorTest {

    @Test
    fun `should default use-jackson2-defaults to true`() {
        val environment = process()

        assertThat(environment.getProperty("spring.jackson.use-jackson2-defaults")).isEqualTo("true")
    }

    @Test
    fun `should keep use-jackson2-defaults when set`() {
        val environment = process(mapOf("spring.jackson.use-jackson2-defaults" to "false"))

        assertThat(environment.getProperty("spring.jackson.use-jackson2-defaults")).isEqualTo("false")
    }

    @Test
    fun `should stop startup on spring jackson2 keys and name where they move`() {
        val exception = assertThrows<IllegalStateException> {
            process(
                mapOf(
                    "spring.jackson2.date-format" to "yyyy",
                    "spring.jackson2.serialization.write-dates-as-timestamps" to "true",
                    "spring.jackson2.serialization.indent-output" to "true",
                    "spring.jackson2.deserialization.read-unknown-enum-values-as-null" to "true",
                )
            )
        }

        assertThat(exception.message)
            .contains("spring.jackson2.date-format -> spring.jackson.date-format")
            .contains(
                "spring.jackson2.serialization.write-dates-as-timestamps -> " +
                    "spring.jackson.datatype.datetime.write-dates-as-timestamps"
            )
            .contains("spring.jackson2.serialization.indent-output -> spring.jackson.serialization.indent-output")
            .contains(
                "spring.jackson2.deserialization.read-unknown-enum-values-as-null -> " +
                    "spring.jackson.datatype.enum.read-unknown-enum-values-as-null"
            )
    }

    @Test
    fun `should find spring jackson2 keys set as environment variables`() {
        val environment = StandardEnvironment()
        environment.propertySources.addFirst(
            SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                mapOf("SPRING_JACKSON2_DATEFORMAT" to "yyyy")
            )
        )

        val exception = assertThrows<IllegalStateException> {
            JacksonDefaultsEnvironmentPostProcessor().postProcessEnvironment(environment, SpringApplication())
        }

        assertThat(exception.message).contains("spring.jackson2.dateformat")
    }

    @Test
    fun `should be registered as an environment post processor`() {
        val registered = javaClass.classLoader.getResources("META-INF/spring.factories").toList()
            .map { url -> url.openStream().use { Properties().apply { load(it) } } }
            .mapNotNull { it.getProperty(EnvironmentPostProcessor::class.java.name) }

        assertThat(registered).anyMatch { it.contains(JacksonDefaultsEnvironmentPostProcessor::class.java.name) }
    }

    private fun process(properties: Map<String, Any> = emptyMap()): StandardEnvironment {
        val environment = StandardEnvironment()
        environment.propertySources.addFirst(MapPropertySource("test", properties))
        JacksonDefaultsEnvironmentPostProcessor().postProcessEnvironment(environment, SpringApplication())
        return environment
    }
}
