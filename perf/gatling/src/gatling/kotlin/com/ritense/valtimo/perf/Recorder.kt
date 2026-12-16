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
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Collects response times per request name and writes a JSON summary that compare.py reads. Gatling 3.16 only writes
 * a binary simulation.log and an HTML report.
 */
object Recorder {
    private data class Sample(val millis: Long, val ok: Boolean, val at: Long)

    private val samples = ConcurrentHashMap<String, ConcurrentLinkedQueue<Sample>>()

    fun record(name: String, millis: Long, ok: Boolean) {
        samples.computeIfAbsent(name) { ConcurrentLinkedQueue() }.add(Sample(millis, ok, System.currentTimeMillis()))
    }

    fun write(file: File, metadata: Map<String, Any?>) {
        val requests = samples.filterKeys { !it.startsWith(WARMUP_PREFIX) }.toSortedMap().mapValues { (_, queue) ->
            val all = queue.toList()
            val ok = all.filter { it.ok }.map { it.millis }.sorted()
            val seconds = maxOf(1L, all.maxOf { it.at } - all.minOf { it.at }) / 1000.0
            mapOf(
                "count" to all.size,
                "ko" to all.count { !it.ok },
                "mean" to if (ok.isEmpty()) null else ok.average(),
                "p50" to percentile(ok, 50.0),
                "p75" to percentile(ok, 75.0),
                "p95" to percentile(ok, 95.0),
                "p99" to percentile(ok, 99.0),
                "max" to ok.lastOrNull(),
                "rps" to all.size / seconds,
            )
        }
        file.parentFile?.mkdirs()
        // Postgres statistics cover the warmup too, so compare.py normalises them by every request sent
        val allRequests = samples.values.sumOf { it.size }
        ObjectMapper().writerWithDefaultPrettyPrinter()
            .writeValue(file, mapOf("metadata" to metadata + ("allRequests" to allRequests), "requests" to requests))
        println("Latency summary written to ${file.absolutePath}")
    }

    private fun percentile(sorted: List<Long>, p: Double): Long? =
        if (sorted.isEmpty()) null else sorted[((p / 100.0) * (sorted.size - 1)).toInt()]
}
