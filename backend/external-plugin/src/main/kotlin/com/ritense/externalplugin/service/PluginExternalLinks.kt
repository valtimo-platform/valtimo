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

import com.fasterxml.jackson.databind.JsonNode
import java.net.URI

/**
 * The `x-external-link` keyword: which pages a plugin's frontend bundles may open in a new browser
 * tab.
 *
 * A bundle runs in a sandboxed iframe that cannot open a tab itself. It asks the GZAC frontend with
 * the SDK's `openExternal`, and the frontend opens the URL only when it lies within an **external
 * link** of the plugin configuration: the value of a configuration property the author marked
 * `x-external-link: true`. As with `x-egress-target`, the admin typing the value *is* the grant —
 * the page a plugin may open (a forms server, a document viewer) differs per environment, so it
 * is not knowable when the manifest is written, and the admin entering it can see exactly what they
 * allow. Nothing else is ever opened: a manifest without the keyword allows no page at all.
 *
 * A link is matched on **origin and path prefix**: `https://forms.example.nl/aanvragen` allows
 * `https://forms.example.nl/aanvragen`, `https://forms.example.nl/aanvragen/aanvraag/?ref=1`, but not
 * `https://forms.example.nl/other` or another origin. Query string and fragment of the configured
 * value are ignored. Only top-level properties are inspected, like the `x-secret` and
 * `x-egress-target` walkers.
 */
object PluginExternalLinks {

    const val KEYWORD = "x-external-link"

    private val DEFAULT_PORTS = mapOf("http" to 80, "https" to 443)

    /** Names of the top-level configuration properties marked `x-external-link: true`. */
    fun externalLinkFieldNames(schema: JsonNode?): Set<String> {
        val schemaProperties = schema?.get("properties") ?: return emptySet()
        return schemaProperties.properties().asSequence()
            .filter { (_, fieldSchema) -> fieldSchema?.get(KEYWORD)?.asBoolean(false) == true }
            .map { (field, _) -> field }
            .toSet()
    }

    /**
     * Canonical `scheme://host[:port]/path` of one property value — lower-cased scheme and host, the
     * scheme's default port left out, no trailing slash except for the root, query and fragment
     * dropped — or null when it is not a usable absolute http(s) URL without credentials. The
     * frontend parses the result again before matching, so the exact spelling only has to be a
     * valid URL.
     */
    fun normalize(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        val defaultPort = DEFAULT_PORTS[scheme] ?: return null
        val host = uri.host?.lowercase()
        if (host.isNullOrEmpty()) return null
        if (uri.userInfo != null) return null
        val port = if (uri.port == -1 || uri.port == defaultPort) "" else ":${uri.port}"
        val path = uri.rawPath.orEmpty().trimEnd('/').ifEmpty { "/" }
        return "$scheme://$host$port$path"
    }

    /**
     * The external links of a configuration's own properties: one per marked property that carries a
     * value. [missingOrInvalid] names the marked properties whose value is not a usable URL, so the
     * caller can refuse the configuration with a message that points at the field — a value that
     * silently allowed nothing would leave the admin believing they had allowed a page the frontend
     * refuses. A marked property without a value is not an error: an optional link left unset
     * allows nothing.
     */
    fun deriveFrom(schema: JsonNode?, properties: JsonNode?): DerivedExternalLinks {
        val links = linkedSetOf<String>()
        val invalid = mutableListOf<String>()
        externalLinkFieldNames(schema).forEach { field ->
            val value = properties?.get(field)
            if (value == null || value.isNull) return@forEach
            if (!value.isTextual) {
                invalid += field
                return@forEach
            }
            val text = value.asText().trim()
            if (text.isEmpty()) return@forEach
            val link = normalize(text)
            if (link == null) invalid += field else links += link
        }
        return DerivedExternalLinks(links.toList(), invalid)
    }

    data class DerivedExternalLinks(
        val links: List<String>,
        val missingOrInvalid: List<String>,
    )
}
