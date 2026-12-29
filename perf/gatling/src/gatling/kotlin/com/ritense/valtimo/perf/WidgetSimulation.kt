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

/** W1: case widget tabs and header widgets, where JSON widget properties are loaded and dirty-checked. */
class WidgetSimulation : PerfSimulation("widgets") {
    init {
        val documents = Flows.documentFeeder()
        setUp(warmupThenMeasure("widgets") { prefix -> feed(documents).exec(Flows.widgets(prefix)) })
            .protocols(httpProtocol)
            .assertions(global().failedRequests().percent().lt(1.0))
    }
}
