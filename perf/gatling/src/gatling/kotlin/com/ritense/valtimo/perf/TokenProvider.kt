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

package com.ritense.valtimo.perf

import com.fasterxml.jackson.databind.ObjectMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Caches one Keycloak access token per user outside Gatling, so token requests neither load Keycloak during a run
 * nor show up in the results.
 */
object TokenProvider {
    private data class Token(val value: String, val fetchedAt: Instant) {
        fun isFresh() = fetchedAt.plus(Config.tokenRefreshAfter).isAfter(Instant.now())
    }

    private val tokens = ConcurrentHashMap<String, Token>()
    private val client = HttpClient.newHttpClient()
    private val mapper = ObjectMapper()

    fun token(username: String): String {
        tokens[username]?.takeIf { it.isFresh() }?.let { return it.value }
        val token = tokens.compute(username) { _, existing -> existing?.takeIf { it.isFresh() } ?: fetch(username) }
        return requireNotNull(token).value
    }

    private fun fetch(username: String): Token {
        val form = mapOf(
            "grant_type" to "password",
            "client_id" to Config.clientId,
            "username" to username,
            "password" to username,
        ).entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, UTF_8)}" }
        val request = HttpRequest.newBuilder(URI.create(Config.tokenUrl))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Token request for $username failed: ${response.statusCode()} ${response.body()}" }
        return Token(mapper.readTree(response.body()).get("access_token").asText(), Instant.now())
    }
}
