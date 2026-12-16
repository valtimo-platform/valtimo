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

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ArrayNode
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.isRegularFile
import kotlin.io.path.readBytes

/**
 * Plain HTTP client for setup work that must not be measured: importing the perf case, granting permissions,
 * and looking up ids for feeders.
 */
object PerfApi {
    private val client = HttpClient.newHttpClient()
    private val mapper = ObjectMapper()

    fun caseDefinitionExists(): Boolean =
        send(get("/api/management/v1/case-definition/${Config.CASE_KEY}/version/${Config.CASE_VERSION}")).statusCode() == 200

    fun importCaseDefinition() {
        val boundary = UUID.randomUUID().toString()
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"perf-case.zip\"\r\nContent-Type: application/zip\r\n\r\n".toByteArray())
            write(zip(Path.of(Config.caseDir)))
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val request = builder("/api/management/v1/case/import", Config.ADMIN)
            .header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(HttpRequest.BodyPublishers.ofByteArray(body))
            .build()
        val response = send(request)
        check(response.statusCode() == 200) { "Case import failed: ${response.statusCode()} ${response.body()}" }
    }

    /**
     * ROLE_USER only has permissions for bezwaar in the dev app. Copy every bezwaar permission for perf-case so
     * searches as a non-admin user go through the same PBAC conditions.
     */
    fun grantUserPermissions() = addRolePermissions("ROLE_USER", marker = "\"${Config.CASE_KEY}\"") { current ->
        current
            .filter { it.toString().contains("\"bezwaar\"") }
            .map { mapper.readTree(it.toString().replace("\"bezwaar\"", "\"${Config.CASE_KEY}\"")) }
    }

    /** ROLE_ADMIN can only view my_admin_dashboard in the dev app. */
    fun grantAdminDashboardPermission(dashboardKeys: List<String>) = addRolePermissions("ROLE_ADMIN", marker = dashboardKeys.first()) {
        listOf(
            mapper.valueToTree(
                mapOf(
                    "resourceType" to "com.ritense.dashboard.domain.Dashboard",
                    "actions" to listOf("view", "view_list"),
                    "conditions" to listOf(mapOf("type" to "field", "field" to "key", "operator" to "in", "value" to dashboardKeys)),
                )
            )
        )
    }

    /** Creates the dashboard with its widgets, unless it already exists. */
    fun createDashboard(key: String, widgets: List<Map<String, Any?>>) {
        val created = send(
            builder("/api/management/v1/dashboard", Config.ADMIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(mapOf("key" to key, "title" to key, "description" to "Perf test"))))
                .build()
        )
        if (created.statusCode() == 409) return
        check(created.statusCode() == 200) { "Creating dashboard $key failed: ${created.statusCode()} ${created.body()}" }
        widgets.forEach { widget ->
            val response = send(
                builder("/api/management/v1/dashboard/$key/widget-configuration", Config.ADMIN)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(widget)))
                    .build()
            )
            check(response.statusCode() == 200) { "Creating widget on $key failed: ${response.statusCode()} ${response.body()}" }
        }
    }

    private fun addRolePermissions(role: String, marker: String, additions: (ArrayNode) -> List<JsonNode>) {
        val path = "/api/management/v1/roles/$role/permissions"
        val current = mapper.readTree(send(get(path)).body()) as ArrayNode
        if (current.any { it.toString().contains(marker) }) return
        val updated = current.deepCopy().apply { additions(current).forEach { add(it) } }
        val response = send(
            builder(path, Config.ADMIN)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(updated.toString()))
                .build()
        )
        check(response.statusCode() == 200) { "Granting $role permissions failed: ${response.statusCode()} ${response.body()}" }
    }

    fun activeEngine(): String = mapper.readTree(send(get("/api/management/v1/search-engine")).body()).get("active").asText()

    fun setEngine(engine: String) {
        val response = send(
            builder("/api/management/v1/search-engine", Config.ADMIN)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString("""{"active":"$engine"}"""))
                .build()
        )
        check(response.statusCode() == 200) { "Switching search engine to $engine failed: ${response.statusCode()} ${response.body()}" }
    }

    /**
     * OpenSearch quietly routes searches to PostgreSQL while a reindex runs, its topology is stale, or the reconciler
     * (every 2 minutes) has not caught up, for example right after a database restore. Wait until it serves perf-case.
     */
    fun awaitOpenSearchServing() {
        val deadline = System.currentTimeMillis() + Config.openSearchWait.toMillis()
        var problems = openSearchProblems()
        while (problems.isNotEmpty()) {
            check(System.currentTimeMillis() < deadline) { "OpenSearch would fall back to PostgreSQL: $problems" }
            println("Waiting for OpenSearch to serve perf-case: $problems")
            Thread.sleep(5000)
            problems = openSearchProblems()
        }
    }

    fun openSearchProblems(): List<String> {
        val topology = mapper.readTree(send(get("/api/management/v1/document-opensearch/topology")).body())
        val reindex = send(get("/api/management/v1/document-opensearch/reindex/status")).body()
        return listOfNotNull(
            "topology unavailable".takeUnless { topology.path("available").asBoolean() },
            "topology legacy or stale".takeIf { topology.path("legacyOrStale").asBoolean() },
            "topology catching up".takeIf { topology.path("catchingUp").asBoolean() },
            "perf-case rejected".takeIf { topology.path("rejectedDefinitions").any { it.asText() == Config.CASE_KEY } },
            "reindex running: $reindex".takeIf { reindex.contains("RUNNING") },
        )
    }

    /**
     * Rebuilds the perf-case OpenSearch index from the database and waits for it. Recreating swaps in a fresh index,
     * so documents left over from a previous database are dropped.
     */
    fun rebuildOpenSearchIndex() {
        val started = send(
            builder("/api/management/v1/document-opensearch/reindex", Config.ADMIN)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""{"documentDefinitionName":"${Config.CASE_KEY}","recreateIndex":true}"""))
                .build()
        )
        check(started.statusCode() == 202) { "Starting reindex failed: ${started.statusCode()} ${started.body()}" }
        val runId = mapper.readTree(started.body()).get("runId").asText()
        while (true) {
            val status = mapper.readTree(send(get("/api/management/v1/document-opensearch/reindex/$runId")).body())
            when (status.path("status").asText()) {
                "RUNNING" -> Thread.sleep(1000)
                "COMPLETED" -> return
                else -> error("Reindex $runId ended as: $status")
            }
        }
    }

    fun countDocuments(): Long = searchDocuments(page = 0, size = 1).get("totalElements").asLong()

    fun documentIds(limit: Int): List<String> =
        searchDocuments(page = 0, size = limit).get("content").map { it.get("id").asText() }

    private fun searchDocuments(page: Int, size: Int): JsonNode {
        val request = builder("/api/v1/document-definition/${Config.CASE_KEY}/search?page=$page&size=$size", Config.ADMIN)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("{}"))
            .build()
        val response = send(request)
        check(response.statusCode() == 200) { "Document search failed: ${response.statusCode()} ${response.body()}" }
        return mapper.readTree(response.body())
    }

    private fun zip(root: Path): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            Files.walk(root).use { paths ->
                paths.filter { it.isRegularFile() }.sorted().forEach { file ->
                    zip.putNextEntry(ZipEntry(root.relativize(file).toString().replace('\\', '/')))
                    zip.write(file.readBytes())
                    zip.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }

    private fun get(path: String) = builder(path, Config.ADMIN).GET().build()

    private fun builder(path: String, username: String) = HttpRequest.newBuilder(URI.create(Config.baseUrl + path))
        .header("Authorization", "Bearer ${TokenProvider.token(username)}")
        .header("Accept", "application/json")

    private fun send(request: HttpRequest) = client.send(request, HttpResponse.BodyHandlers.ofString())
}
