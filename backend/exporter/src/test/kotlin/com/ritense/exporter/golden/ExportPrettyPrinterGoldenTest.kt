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

package com.ritense.exporter.golden

import tools.jackson.module.kotlin.jacksonObjectMapper
import com.ritense.exporter.ExportPrettyPrinter
import com.ritense.valtimo.test.golden.GoldenZip
import org.junit.jupiter.api.Test

class ExportPrettyPrinterGoldenTest {

    @Test
    fun `exported files keep their exact layout`() {
        val mapper = jacksonObjectMapper()
        val tree = mapper.readTree(SAMPLE)

        GoldenZip.assertMatchesGoldenText(javaClass, "sample.json", mapper.writer().with(ExportPrettyPrinter()).writeValueAsString(tree))
        GoldenZip.assertMatchesGoldenText(javaClass, "empty-object.json", mapper.writer().with(ExportPrettyPrinter()).writeValueAsString(mapper.createObjectNode()))
        GoldenZip.assertMatchesGoldenText(javaClass, "empty-array.json", mapper.writer().with(ExportPrettyPrinter()).writeValueAsString(mapper.createArrayNode()))
        GoldenZip.assertMatchesGoldenText(javaClass, "bean.json", mapper.writer().with(ExportPrettyPrinter()).writeValueAsString(Sample("a", listOf(1, 2), emptyMap(), null)))
    }

    data class Sample(val name: String, val values: List<Int>, val empty: Map<String, String>, val missing: String?)

    companion object {
        private val SAMPLE = """
            {"key":"value","number":1.5,"nested":{"a":[1,{"b":null}],"empty":{},"emptyArray":[]},
             "list":[[],[{}],"text with ✓ and \"quotes\""],"bool":true,"null":null}
        """.trimIndent()
    }
}
