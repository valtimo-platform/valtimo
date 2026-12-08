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

import java.time.Duration

object Config {
    val baseUrl: String = prop("baseUrl", "http://localhost:8080")
    val tokenUrl: String = prop("tokenUrl", "http://localhost:8081/auth/realms/valtimo/protocol/openid-connect/token")
    val clientId: String = prop("clientId", "valtimo-console")
    val caseDir: String = prop("caseDir", "../perf-case")

    val users: Int = prop("users", "20").toInt()
    val warmup: Duration = Duration.ofSeconds(prop("warmupSeconds", "60").toLong())
    val duration: Duration = Duration.ofSeconds(prop("durationSeconds", "180").toLong())

    /** OPENSEARCH or POSTGRES; when unset the app's current engine is used */
    val engine: String? = System.getProperty("perf.engine")?.uppercase()

    /** Rebuild the perf-case OpenSearch index before searching, needed after restoring a database dump */
    val rebuildIndex: Boolean = prop("rebuildIndex", "false").toBoolean()

    /** How long to wait for OpenSearch to catch up before giving up */
    val openSearchWait: Duration = Duration.ofSeconds(prop("openSearchWaitSeconds", "1200").toLong())

    /** Comma separated search groups (S1..S10) for SearchSimulation */
    val groups: List<String> = prop("groups", "S1").split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
    /** Latency summary written by measured simulations; the harness points this into the results directory */
    val statsFile: String = prop("statsFile", "build/latencies.json")
    val countsFile: String = prop("countsFile", "build/search-counts.json")

    val seedCount: Int = prop("seedCount", "20000").toInt()
    val seedConcurrency: Int = prop("seedConcurrency", "8").toInt()

    val tokenRefreshAfter: Duration = Duration.ofSeconds(240)

    const val CASE_KEY = "perf-case"
    const val CASE_VERSION = "1.0.0"
    const val ADMIN = "admin"
    const val USER = "user"

    private fun prop(name: String, default: String): String = System.getProperty("perf.$name") ?: default
}
