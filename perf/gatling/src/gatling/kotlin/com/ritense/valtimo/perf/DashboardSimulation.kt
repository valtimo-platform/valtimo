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

/** D1: loads each perf dashboard's widget data with perf.users concurrent users after a warmup. */
class DashboardSimulation : PerfSimulation("dashboard") {
    init {
        Dashboards.setUp()
        check(PerfApi.countDocuments() > 0) { "No perf-case documents; run SeedSimulation first" }

        setUp(
            warmupThenMeasure("dashboards") { prefix ->
                Dashboards.all.keys.drop(1).fold(dashboardRequest(Dashboards.all.keys.first(), prefix)) { chain, key ->
                    chain.exec(dashboardRequest(key, prefix))
                }
            }
        )
            .protocols(httpProtocol)
            .assertions(global().failedRequests().percent().lt(1.0))
    }

    private fun dashboardRequest(key: String, prefix: String) = getRequest("${prefix}D1 dashboard $key", Config.ADMIN, Dashboards.dataUrl(key))
}
