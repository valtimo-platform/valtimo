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

import io.gatling.javaapi.core.CoreDsl.feed
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.percent
import io.gatling.javaapi.core.CoreDsl.randomSwitch
import io.gatling.javaapi.core.CoreDsl.uniformRandomSwitch
import kotlin.random.Random

/**
 * M1: weighted mix of the scenarios as a sanity check under realistic contention. Not the primary evidence; adds
 * documents through the lifecycle share.
 */
class MixedSimulation : PerfSimulation("mixed") {
    init {
        val queries = SearchSetup.prepare()
        val caseList = queries.groups(listOf("S1", "S3", "S4", "S6"))
        val documentSearch = queries.groups(listOf("S7"))
        val tasks = queries.groups(listOf("S9"))
        val documents = Flows.documentFeeder()

        setUp(
            warmupThenMeasure("mixed") { prefix ->
                randomSwitch().on(
                    percent(35.0).then(anyOf(caseList, prefix)),
                    percent(15.0).then(anyOf(documentSearch, prefix)),
                    percent(10.0).then(anyOf(tasks, prefix)),
                    percent(20.0).then(feed(documents).exec(Flows.widgets(prefix))),
                    percent(15.0).then(feed(documents).exec(Flows.reads(prefix))),
                    percent(5.0).then(Flows.lifecycle(prefix)),
                )
            }
        )
            .protocols(httpProtocol)
            .assertions(global().failedRequests().percent().lt(1.0))
    }

    private fun anyOf(queries: List<SearchQuery>, prefix: String) =
        uniformRandomSwitch().on(queries.map { searchRequest(it, prefix) { Random.Default } })

    override fun metadata() = mapOf("engine" to PerfApi.activeEngine())
}
