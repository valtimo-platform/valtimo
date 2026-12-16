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

import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.asLongAs
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.util.concurrent.atomic.AtomicInteger

/**
 * Imports perf-case, grants ROLE_USER the same permissions as on bezwaar and creates perf.seedCount documents.
 * Rerunning continues from the current document count. Seeds with search on PostgreSQL: an OpenSearch index left over
 * from an earlier database would give a wrong count, so OpenSearch runs rebuild the index afterwards.
 */
class SeedSimulation : Simulation() {

    private val next = AtomicInteger()

    init {
        if (!PerfApi.caseDefinitionExists()) {
            PerfApi.importCaseDefinition()
        }
        PerfApi.grantUserPermissions()
        PerfApi.setEngine("POSTGRES")
        next.set(PerfApi.countDocuments().toInt())
        println("Seeding perf-case documents ${next.get()} until ${Config.seedCount}")

        val seed = scenario("seed").asLongAs { next.get() < Config.seedCount }.on(
            exec { it.set("i", next.getAndIncrement()) }
                .doIf { it.getInt("i") < Config.seedCount }.then(
                    authenticate(Config.ADMIN)
                        .exec { it.set("body", PerfData.newCaseRequest(it.getInt("i"))) }
                        .exec(
                            http("seed: create case")
                                .post("/api/v1/process-document/operation/new-document-and-start-process")
                                .body(StringBody("#{body}"))
                                .check(status().shouldBe(200))
                        )
                )
        )

        setUp(seed.injectOpen(atOnceUsers(Config.seedConcurrency)))
            .protocols(httpProtocol)
            .assertions(global().failedRequests().count().shouldBe(0L))
    }
}
