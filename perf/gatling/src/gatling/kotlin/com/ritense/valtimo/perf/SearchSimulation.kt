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

import io.gatling.javaapi.core.CoreDsl.global

/**
 * Measures the search groups in perf.groups (default S1) with perf.users concurrent users after a warmup. Run one
 * group per run so latency differences can be attributed to one query shape.
 */
class SearchSimulation : PerfSimulation("search") {
    private val engine: String

    init {
        val queries = SearchSetup.prepare().groups(Config.groups)
        engine = PerfApi.activeEngine()
        val name = "search ${Config.groups.joinToString("+")}"

        setUp(warmupThenMeasure(name) { prefix -> searchChain(queries, prefix) })
            .protocols(httpProtocol)
            .assertions(global().failedRequests().percent().lt(1.0))
    }

    // OpenSearch can start routing to PostgreSQL during a run, for example when the reconciler falls behind
    override fun metadata() = mapOf(
        "groups" to Config.groups,
        "engine" to engine,
        "openSearchProblemsAtEnd" to if (engine == "OPENSEARCH") PerfApi.openSearchProblems() else emptyList(),
    )
}
