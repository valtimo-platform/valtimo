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

package com.ritense.valtimo.golden

import com.ritense.valtimo.config.JacksonConfiguration
import com.ritense.valtimo.contract.json.JacksonDefaultsEnvironmentPostProcessor
import com.ritense.valtimo.contract.json.ValtimoJacksonAutoConfiguration
import com.ritense.valtimo.test.golden.GoldenJson
import com.ritense.valtimo.test.golden.MapperContract
import org.junit.jupiter.api.Test
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import tools.jackson.databind.json.JsonMapper

/**
 * The context mapper as the apps configure it. Recorded on the baseline from the full core context; a Jackson-only
 * context builds the same mapper without starting a second engine on the test database.
 */
class ContextMapperContractGoldenTest {

    private val contextRunner = ApplicationContextRunner()
        .withInitializer { context ->
            JacksonDefaultsEnvironmentPostProcessor().postProcessEnvironment(context.environment, SpringApplication())
        }
        .withConfiguration(
            AutoConfigurations.of(
                JacksonAutoConfiguration::class.java,
                ValtimoJacksonAutoConfiguration::class.java,
                JacksonConfiguration::class.java,
            )
        )
        .withPropertyValues("spring.jackson.date-format=yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "spring.jackson.time-zone=UTC")

    @Test
    fun `the context mapper keeps its contract`() {
        contextRunner.run { context ->
            GoldenJson.assertMatchesGolden(
                javaClass,
                "context-mapper",
                MapperContract.mapperReport(context.getBean(JsonMapper::class.java))
            )
        }
    }
}
