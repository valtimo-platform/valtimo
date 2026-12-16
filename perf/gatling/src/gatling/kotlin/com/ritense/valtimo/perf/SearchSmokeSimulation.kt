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
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.bodyString
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import java.io.File
import java.util.concurrent.ConcurrentSkipListMap
import kotlin.random.Random

/**
 * Runs every search query once with fixed values and writes each result count, plus each dashboard's widget data, to
 * perf.countsFile. Both branches must produce the same file for a dataset, otherwise they are not answering the same
 * question.
 */
class SearchSmokeSimulation : Simulation() {
    private val mapper = ObjectMapper()
    private val counts = ConcurrentSkipListMap<String, Any>()

    init {
        val queries = SearchSetup.prepare().all
        Dashboards.setUp()
        val searches = queries.drop(1).fold(smoke(queries.first())) { chain, query -> chain.exec(smoke(query)) }
        val chain = Dashboards.all.keys.fold(searches) { chain, key -> chain.exec(dashboard(key)) }

        setUp(scenario("search smoke").exec(chain).injectOpen(atOnceUsers(1)))
            .protocols(httpProtocol)
            .assertions(global().failedRequests().count().shouldBe(0L))
    }

    private fun smoke(query: SearchQuery) =
        searchRequest(query, "") { Random(query.name.hashCode()) }
            .exec {
                counts[query.name] = if (it.contains("totalElements")) it.getLong("totalElements") else -1
                it.remove("totalElements")
            }

    private fun dashboard(key: String) =
        getRequest("D1 dashboard $key", Config.ADMIN, Dashboards.dataUrl(key), 200, bodyString().saveAs("responseBody"))
            .exec {
                val widgets = mapper.readTree(if (it.contains("responseBody")) it.getString("responseBody") else "[]")
                counts["D1 dashboard $key"] = widgets.map { widget -> widget.path("data") }
                it.remove("responseBody")
            }

    override fun after() {
        val file = File(Config.countsFile)
        file.parentFile?.mkdirs()
        mapper.writerWithDefaultPrettyPrinter().writeValue(file, counts)
        println("Search result counts written to ${file.absolutePath}")
    }
}
