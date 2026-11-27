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

package com.ritense.valtimo.golden

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.valtimo.BaseIntegrationTest
import com.ritense.valtimo.contract.json.MapperSingleton
import com.ritense.valtimo.test.golden.GoldenJson
import com.ritense.valtimo.test.golden.MapperContract
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource

// Same spring.jackson settings as the four apps
@TestPropertySource(properties = ["spring.jackson.date-format=yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "spring.jackson.time-zone=UTC"])
class MapperContractGoldenIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Test
    fun `the context mapper keeps its contract`() {
        assertThat(MapperSingleton.get()).isSameAs(objectMapper)
        GoldenJson.assertMatchesGolden(javaClass, "context-mapper", MapperContract.mapperReport(objectMapper))
    }
}
