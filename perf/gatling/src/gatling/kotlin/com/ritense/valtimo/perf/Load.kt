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

import io.gatling.javaapi.core.ChainBuilder
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CheckBuilder
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.responseTimeInMillis
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.PopulationBuilder
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import kotlin.random.Random

const val WARMUP_PREFIX = "warmup: "

/**
 * Config.users users loop over [chain]: first for the warmup period with request names prefixed by
 * [WARMUP_PREFIX], then for the measured period.
 */
fun warmupThenMeasure(name: String, chain: (prefix: String) -> ChainBuilder): PopulationBuilder {
    val warmup = scenario("$name warmup").during(Config.warmup).on(chain(WARMUP_PREFIX))
    val measured = scenario(name).during(Config.duration).on(chain(""))
    return warmup.injectOpen(atOnceUsers(Config.users))
        .andThen(measured.injectOpen(atOnceUsers(Config.users)))
}

/** One request for [query] with a fresh token and values from [random]; expects 200 and a page. */
fun searchRequest(query: SearchQuery, prefix: String, random: () -> Random): ChainBuilder =
    authenticate(query.user)
        .exec {
            val values = random()
            it.set("url", query.url(values)).set("body", query.body(values))
        }
        .exec(
            http(prefix + query.name)
                .let { if (query.method == "GET") it.get("#{url}") else it.post("#{url}").body(StringBody("#{body}")) }
                .check(
                    responseTimeInMillis().saveAs("responseTime"),
                    status().shouldBe(200),
                    jsonPath("$.totalElements").ofLong().saveAs("totalElements"),
                )
        )
        .exec(record(prefix + query.name))

/** GET [url] as [user]; expects [expectedStatus] and applies [checks], e.g. to save values from the body. */
fun getRequest(name: String, user: String, url: String, expectedStatus: Int = 200, vararg checks: CheckBuilder): ChainBuilder =
    authenticate(user)
        .exec(
            http(name).get(url).check(
                responseTimeInMillis().saveAs("responseTime"),
                status().shouldBe(expectedStatus),
                *checks,
            )
        )
        .exec(record(name))

/** POST [body] to [url] as [user]; expects 200 and applies [checks]. */
fun postRequest(name: String, user: String, url: String, body: String, vararg checks: CheckBuilder): ChainBuilder =
    authenticate(user)
        .exec(
            http(name).post(url).body(StringBody(body)).check(
                responseTimeInMillis().saveAs("responseTime"),
                status().shouldBe(200),
                *checks,
            )
        )
        .exec(record(name))

private fun record(name: String): ChainBuilder = exec {
    if (it.contains("responseTime")) {
        Recorder.record(name, it.getLong("responseTime"), !it.isFailed)
    }
    it.remove("responseTime").markAsSucceeded()
}

/** Every query once, in order. */
fun searchChain(queries: List<SearchQuery>, prefix: String): ChainBuilder =
    queries.drop(1).fold(searchRequest(queries.first(), prefix) { Random.Default }) { chain, query ->
        chain.exec(searchRequest(query, prefix) { Random.Default })
    }
