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

/** Shared setup for search simulations: picks the engine, checks it can serve, and sizes the queries. */
object SearchSetup {
    fun prepare(): SearchQueries {
        val engine = Config.engine ?: PerfApi.activeEngine()
        PerfApi.setEngine("POSTGRES")
        val databaseCount = PerfApi.countDocuments()
        PerfApi.setEngine(engine)
        if (engine == "OPENSEARCH") {
            if (Config.rebuildIndex) {
                PerfApi.rebuildOpenSearchIndex()
            }
            val problems = PerfApi.openSearchProblems()
            check(problems.isEmpty()) { "OpenSearch would fall back to PostgreSQL: $problems" }
        }
        val documentCount = PerfApi.countDocuments().toInt()
        check(documentCount > 0) { "No perf-case documents; run SeedSimulation first" }
        check(documentCount.toLong() == databaseCount) {
            "$engine sees $documentCount perf-case documents but the database has $databaseCount; use -Dperf.rebuildIndex=true"
        }
        println("Search engine $engine, $documentCount perf-case documents")
        return SearchQueries(documentCount)
    }
}
