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
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.listFeeder
import io.gatling.javaapi.core.FeederBuilder
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Request flows shared by the W1, R1, L1/L2 and M1 simulations. */
object Flows {

    /** Random perf-case document ids as "documentId". */
    fun documentFeeder(): FeederBuilder<Any> {
        val ids = PerfApi.documentIds(500)
        check(ids.isNotEmpty()) { "No perf-case documents; run SeedSimulation first" }
        return listFeeder(ids.map { mapOf<String, Any>("documentId" to it) }).random()
    }

    /** W1: open the widget tab as the UI does: tab config, one data request per group, then the header widget. */
    fun widgets(prefix: String): ChainBuilder =
        getRequest(
            "${prefix}W1 widget tab", Config.ADMIN, "/api/v1/document/#{documentId}/widget-tab/widgets",
            checks = arrayOf(jsonPath("$.widgets[*].dataGroupId").findAll().transform { it.distinct() }.saveAs("dataGroupIds")),
        )
            .foreach("#{dataGroupIds}", "dataGroupId").on(
                getRequest("${prefix}W1 widget group data", Config.ADMIN, "/api/v1/document/#{documentId}/widget-tab/widgets/data?group=#{dataGroupId}")
            )
            .exec(getRequest("${prefix}W1 widget data", Config.ADMIN, "/api/v1/document/#{documentId}/widget-tab/widgets/widget/gegevens"))
            .exec(getRequest("${prefix}W1 header widget", Config.ADMIN, "/api/v1/case/#{documentId}/header-widget"))
            .exec(getRequest("${prefix}W1 header widget data", Config.ADMIN, "/api/v1/case/#{documentId}/header-widget/data"))

    /** R1: plain reads and an error response. */
    fun reads(prefix: String): ChainBuilder =
        getRequest("${prefix}R1 document", Config.ADMIN, "/api/v1/document/#{documentId}")
            .exec(getRequest("${prefix}R1 process instances", Config.ADMIN, "/api/v2/process-document/instance/document/#{documentId}"))
            .exec(getRequest("${prefix}R1 audit", Config.ADMIN, "/api/v1/process-document/instance/document/#{documentId}/audit?page=0&size=10"))
            .exec { it.set("missingId", UUID.randomUUID().toString()) }
            .exec(getRequest("${prefix}R1 document not found", Config.ADMIN, "/api/v1/document/#{missingId}", expectedStatus = 404))

    private val nextCase = AtomicInteger(1_000_000)

    /** L1/L2: create a case that stops at the review task, open the task form and submit it. */
    fun lifecycle(prefix: String): ChainBuilder =
        exec { it.set("createBody", PerfData.newCaseRequest(nextCase.getAndIncrement(), withTask = true)) }
            .exec(
                postRequest(
                    "${prefix}L1 create case", Config.ADMIN,
                    "/api/v1/process-document/operation/new-document-and-start-process", "#{createBody}",
                    jsonPath("$.processInstanceId").saveAs("processInstanceId"),
                    jsonPath("$.document.id").saveAs("createdDocumentId"),
                )
            )
            .exec(
                getRequest(
                    "${prefix}L1 process tasks", Config.ADMIN, "/api/v1/process/#{processInstanceId}/tasks",
                    checks = arrayOf(jsonPath("$[0].id").saveAs("taskId")),
                )
            )
            .exec(
                getRequest(
                    "${prefix}L2 task form", Config.ADMIN, "/api/v2/process-link/task/#{taskId}",
                    checks = arrayOf(
                        jsonPath("$.processLinkId").saveAs("processLinkId"),
                        jsonPath("$.properties.prefilledForm.components[0].defaultValue").exists(),
                    ),
                )
            )
            .exec(
                postRequest(
                    "${prefix}L2 submit task form", Config.ADMIN,
                    "/api/v1/process-link/#{processLinkId}/form/submission?documentId=#{createdDocumentId}&taskInstanceId=#{taskId}",
                    """{"achternaam":"Beoordeeld","bedrag":123.45,"opmerking":"beoordeeld","goedgekeurd":true,"submit":true}""",
                    jsonPath("$.errors").ofList().transform { it.isEmpty() }.shouldBe(true),
                )
            )

}
