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

import com.ritense.valtimo.perf.Config.CASE_KEY

/**
 * D1: dashboard widgets aggregate over every perf-case document with JPA, also when search runs on OpenSearch. One
 * dashboard per widget kind so each data request measures one query shape. A doc: path compared with ${null}
 * (case-group-by always adds `path != null`) is the only way to reach the untyped JSON null check in
 * PostgresQueryDialectHelper.
 */
object Dashboards {
    val all: Map<String, List<Map<String, Any?>>> = mapOf(
        "perf-group-by" to listOf(
            widget("case-group-by", "donut", mapOf("documentDefinition" to CASE_KEY, "path" to "doc:categorie", "queryConditions" to emptyList<Any>())),
            widget("case-group-by", "donut", mapOf("documentDefinition" to CASE_KEY, "path" to "doc:plaats", "queryConditions" to emptyList<Any>())),
        ),
        "perf-null-count" to listOf(
            widget("case-count", "gauge", mapOf("documentDefinition" to CASE_KEY, "queryConditions" to listOf(condition("doc:opmerking", "==", "\${null}")))),
            widget("case-count", "gauge", mapOf("documentDefinition" to CASE_KEY, "queryConditions" to listOf(condition("doc:opmerking", "!=", "\${null}")))),
        ),
        "perf-counts" to listOf(
            widget(
                "case-counts", "donut",
                mapOf(
                    "documentDefinition" to CASE_KEY,
                    "queryItems" to listOf("nieuw", "in-behandeling", "wacht-op-info").map {
                        mapOf("label" to it, "queryConditions" to listOf(condition("case:internalStatus.id.key", "==", it)))
                    } + mapOf("label" to "categorie A", "queryConditions" to listOf(condition("doc:categorie", "==", "A"))),
                ),
            ),
        ),
    )

    fun setUp() {
        all.forEach { (key, widgets) -> PerfApi.createDashboard(key, widgets) }
        PerfApi.grantAdminDashboardPermission(all.keys.toList())
    }

    fun dataUrl(key: String) = "/api/v1/dashboard/$key/data"

    private fun widget(dataSourceKey: String, displayType: String, properties: Map<String, Any?>) = mapOf(
        "title" to dataSourceKey,
        "dataSourceKey" to dataSourceKey,
        "displayType" to displayType,
        "dataSourceProperties" to properties,
        "displayTypeProperties" to mapOf("title" to dataSourceKey),
    )

    private fun condition(path: String, operator: String, value: Any?) =
        mapOf("queryPath" to path, "queryOperator" to operator, "queryValue" to value)
}
