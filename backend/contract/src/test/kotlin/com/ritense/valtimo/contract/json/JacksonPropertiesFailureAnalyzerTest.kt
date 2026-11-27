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
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.diagnostics.FailureAnalyzer
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import java.util.Properties

class JacksonPropertiesFailureAnalyzerTest {

    private val contextRunner = ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration::class.java))

    @Test
    fun `should name the new key of a feature Jackson 3 moved`() {
        contextRunner
            .withPropertyValues("spring.jackson.serialization.write-dates-as-timestamps=false")
            .run { context ->
                val analysis = checkNotNull(JacksonPropertiesFailureAnalyzer().analyze(checkNotNull(context.startupFailure)))

                assertThat(analysis.description).contains("spring.jackson.serialization.write-dates-as-timestamps")
                assertThat(analysis.action).contains("spring.jackson.datatype.datetime.write-dates-as-timestamps")
            }
    }

    @Test
    fun `should say when Jackson 3 dropped a feature`() {
        contextRunner
            .withPropertyValues("spring.jackson.mapper.use-std-bean-naming=true")
            .run { context ->
                val analysis = checkNotNull(JacksonPropertiesFailureAnalyzer().analyze(checkNotNull(context.startupFailure)))

                assertThat(analysis.description).contains("spring.jackson.mapper.use-std-bean-naming")
                assertThat(analysis.action).contains("doesn't have this feature")
            }
    }

    @Test
    fun `should start with the moved key`() {
        contextRunner
            .withPropertyValues("spring.jackson.datatype.datetime.write-dates-as-timestamps=false")
            .run { context -> assertThat(context.startupFailure).isNull() }
    }

    @Test
    fun `should be registered as a failure analyzer`() {
        val registered = javaClass.classLoader.getResources("META-INF/spring.factories").toList()
            .map { url -> url.openStream().use { Properties().apply { load(it) } } }
            .mapNotNull { it.getProperty(FailureAnalyzer::class.java.name) }

        assertThat(registered).anyMatch { it.contains(JacksonPropertiesFailureAnalyzer::class.java.name) }
    }
}
