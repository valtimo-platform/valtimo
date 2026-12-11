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

package com.ritense.externalplugin.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * The `x-external-link` walker: how GZAC turns admin-entered configuration values into the pages a
 * plugin's screens may open in a new tab. The frontend matches on origin and path prefix, so the
 * canonical form keeps the path (unlike an egress origin) and drops what never takes part in the
 * match: query, fragment, a trailing slash and the scheme's default port.
 */
class PluginExternalLinksTest {

    private val objectMapper = ObjectMapper()

    private fun schema(json: String): ObjectNode = objectMapper.readTree(json) as ObjectNode

    private fun properties(vararg pairs: Pair<String, String>): ObjectNode =
        objectMapper.createObjectNode().apply { pairs.forEach { (k, v) -> put(k, v) } }

    private val markedSchema = schema(
        """
        {
          "type": "object",
          "properties": {
            "formsUrl": {"type": "string", "format": "uri", "x-external-link": true},
            "apiUrl": {"type": "string", "format": "uri", "x-egress-target": true},
            "apiKey": {"type": "string", "x-secret": true}
          }
        }
        """.trimIndent(),
    )

    @Test
    fun `finds only the marked top-level properties`() {
        assertThat(PluginExternalLinks.externalLinkFieldNames(markedSchema)).containsExactly("formsUrl")
        assertThat(PluginExternalLinks.externalLinkFieldNames(null)).isEmpty()
        assertThat(PluginExternalLinks.externalLinkFieldNames(schema("""{"type":"object"}"""))).isEmpty()
    }

    @Test
    fun `keeps origin and path, drops query, fragment, trailing slashes and the default port`() {
        assertThat(PluginExternalLinks.normalize("https://Forms.Example.nl:443/aanvragen/?taal=nl#top"))
            .isEqualTo("https://forms.example.nl/aanvragen")
        assertThat(PluginExternalLinks.normalize("http://localhost:7505")).isEqualTo("http://localhost:7505/")
        assertThat(PluginExternalLinks.normalize("http://localhost:7505/")).isEqualTo("http://localhost:7505/")
        assertThat(PluginExternalLinks.normalize("http://legacy.internal:80/forms//")).isEqualTo("http://legacy.internal/forms")
    }

    @Test
    fun `refuses anything that is not an absolute http(s) URL without credentials`() {
        for (value in listOf(
            null, "", "   ", "forms.example.nl", "ftp://forms.example.nl/x", "javascript:alert(1)",
            "https://user:pass@forms.example.nl/aanvragen", "https://", "/aanvragen/aanvraag", "http://[::1", "mailto:a@b.nl",
        )) {
            assertThat(PluginExternalLinks.normalize(value)).describedAs(value).isNull()
        }
    }

    @Test
    fun `derives the links of the marked properties and nothing else`() {
        val derived = PluginExternalLinks.deriveFrom(
            markedSchema,
            properties("formsUrl" to "https://forms.example.nl/aanvragen/", "apiUrl" to "https://api.example.nl", "apiKey" to "s3cr3t"),
        )

        assertThat(derived.links).containsExactly("https://forms.example.nl/aanvragen")
        assertThat(derived.missingOrInvalid).isEmpty()
    }

    @Test
    fun `treats an absent or blank value as an optional link left unset, not an error`() {
        assertThat(PluginExternalLinks.deriveFrom(markedSchema, properties("apiKey" to "x")).missingOrInvalid).isEmpty()
        val blank = PluginExternalLinks.deriveFrom(markedSchema, properties("formsUrl" to "  "))
        assertThat(blank.links).isEmpty()
        assertThat(blank.missingOrInvalid).isEmpty()
    }

    @Test
    fun `names a marked property whose value is no usable URL, so the configuration can be refused`() {
        assertThat(PluginExternalLinks.deriveFrom(markedSchema, properties("formsUrl" to "forms.example.nl")).missingOrInvalid)
            .containsExactly("formsUrl")

        val notText = objectMapper.createObjectNode().put("formsUrl", 7505)
        assertThat(PluginExternalLinks.deriveFrom(markedSchema, notText).missingOrInvalid).containsExactly("formsUrl")
    }
}
