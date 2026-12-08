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

import io.gatling.javaapi.core.Simulation
import java.io.File

/** A measured simulation: switches to perf.engine when given and writes the latency summary for compare.py. */
abstract class PerfSimulation(private val scenario: String) : Simulation() {

    init {
        Config.engine?.let { PerfApi.setEngine(it) }
    }

    protected open fun metadata(): Map<String, Any?> = emptyMap()

    override fun after() {
        Recorder.write(
            File(Config.statsFile),
            mapOf(
                "simulation" to scenario,
                "users" to Config.users,
                "warmupSeconds" to Config.warmup.seconds,
                "durationSeconds" to Config.duration.seconds,
                "engine" to Config.engine,
            ) + metadata(),
        )
    }
}
