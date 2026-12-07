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
import com.ritense.valtimo.perf.Config.ADMIN
import com.ritense.valtimo.perf.Config.CASE_KEY
import com.ritense.valtimo.perf.Config.USER
import kotlin.random.Random

/**
 * One search request shape. [url] and [body] get a random source so values vary between requests while their
 * distribution stays the same on every branch; the smoke run passes a fixed seed so result counts can be compared.
 */
data class SearchQuery(
    val group: String,
    val name: String,
    val user: String = ADMIN,
    val method: String = "POST",
    val url: (Random) -> String,
    val body: (Random) -> String = { "{}" },
)

/** Search scenarios S1..S10 from the perf plan, sized to the number of seeded documents. */
class SearchQueries(private val documentCount: Int) {

    private val mapper = ObjectMapper()
    private val lastPage = maxOf(0, documentCount / PAGE_SIZE - 1)

    val all: List<SearchQuery> = listOf(
        // S1: case list as the UI opens it
        SearchQuery("S1", "S1 case list default", url = { caseList() }),

        // S2: sorting on document fields and deep pages
        SearchQuery("S2", "S2 case list sort achternaam", url = { caseList(sort = "achternaam,ASC") }),
        SearchQuery("S2", "S2 case list sort bedrag", url = { caseList(sort = "bedrag,DESC") }),
        SearchQuery("S2", "S2 case list deep page", url = { caseList(page = minOf(200, lastPage)) }),

        // S3: exact filters, high vs low selectivity
        SearchQuery("S3", "S3 case list referentie exact", url = { caseList() }, body = {
            caseFilters(filter("referentie", PerfData.referentie(it.nextInt(documentCount))))
        }),
        SearchQuery("S3", "S3 case list categorie A (50%)", url = { caseList() }, body = { caseFilters(filter("categorie", "A")) }),
        SearchQuery("S3", "S3 case list categorie E (3%)", url = { caseList() }, body = { caseFilters(filter("categorie", "E")) }),

        // S4: like, ranges and combined filters
        SearchQuery("S4", "S4 case list achternaam like", url = { caseList() }, body = { caseFilters(filter("achternaam", "van")) }),
        SearchQuery("S4", "S4 case list bedrag range", url = { caseList() }, body = {
            val from = it.nextInt(9000)
            caseFilters(range("bedrag", from, from + 1000))
        }),
        SearchQuery("S4", "S4 case list aanvraagDatum range", url = { caseList() }, body = {
            val month = 1 + it.nextInt(12)
            caseFilters(range("aanvraagDatum", "2025-%02d-01".format(month), "2025-%02d-28".format(month)))
        }),
        SearchQuery("S4", "S4 case list combined AND", url = { caseList() }, body = {
            caseFilters(filter("categorie", "B"), filter("plaats", "Amst"), filter("goedgekeurd", true))
        }),
        SearchQuery("S4", "S4 case list combined OR", url = { caseList() }, body = {
            caseFilters(filter("categorie", "D"), filter("plaats", "Zwolle"), operator = "OR")
        }),

        // S5: global search
        SearchQuery("S5", "S5 case list global hit", url = { caseList() }, body = { json("globalSearchFilter" to "Visser") }),
        SearchQuery("S5", "S5 case list global miss", url = { caseList() }, body = { json("globalSearchFilter" to "zzqqxx") }),

        // S6: status, tags and assignee
        SearchQuery("S6", "S6 case list status", url = { caseList() }, body = {
            json("statusFilter" to listOf("in-behandeling", "wacht-op-info"))
        }),
        SearchQuery("S6", "S6 case list tag", url = { caseList() }, body = { json("caseTagsFilter" to listOf("prioriteit")) }),
        SearchQuery("S6", "S6 case list assignee mine", url = { caseList() }, body = { json("assigneeFilter" to "MINE") }),
        SearchQuery("S6", "S6 case list status tag mine", url = { caseList() }, body = {
            json("statusFilter" to listOf("nieuw", "in-behandeling"), "caseTagsFilter" to listOf("extern"), "assigneeFilter" to "MINE")
        }),

        // S7: document search, same filters as the case list but returning whole documents
        SearchQuery("S7", "S7 document search default", url = { documentSearch() }),
        SearchQuery("S7", "S7 document search categorie C", url = { documentSearch() }, body = { caseFilters(filter("categorie", "C")) }),
        SearchQuery("S7", "S7 document search achternaam like", url = { documentSearch() }, body = { caseFilters(filter("achternaam", "de")) }),
        SearchQuery("S7", "S7 document search bedrag range", url = { documentSearch() }, body = {
            val from = it.nextInt(9000)
            caseFilters(range("bedrag", from, from + 1000))
        }),
        SearchQuery("S7", "S7 document search global", url = { documentSearch() }, body = { json("globalSearchFilter" to "Jansen") }),
        SearchQuery("S7", "S7 document search bedrag from", url = { documentSearch() }, body = {
            caseFilters(mapOf("key" to "bedrag", "rangeFrom" to 9000 + it.nextInt(900)))
        }),
        SearchQuery("S7", "S7 document search bedrag to", url = { documentSearch() }, body = {
            caseFilters(mapOf("key" to "bedrag", "rangeTo" to 100 + it.nextInt(900)))
        }),
        SearchQuery("S7", "S7 document search aanvraagDag", url = { documentSearch() }, body = {
            caseFilters(filter("aanvraagDag", "2025-%02d-%02d".format(1 + it.nextInt(12), 1 + it.nextInt(28))))
        }),
        SearchQuery("S7", "S7 document search categorieen in", url = { documentSearch() }, body = {
            caseFilters(filter("categorieen", "C", "D"))
        }),
        SearchQuery("S7", "S7 document search sort doc bedrag", url = { documentSearch(sort = "doc:bedrag,DESC") }),

        // S8: generic document search
        SearchQuery("S8", "S8 document-search sequence", url = { "/api/v1/document-search?page=0&size=$PAGE_SIZE" }, body = {
            json("documentDefinitionName" to CASE_KEY, "sequence" to 1 + it.nextInt(documentCount))
        }),
        SearchQuery("S8", "S8 document-search createdBy", url = { "/api/v1/document-search?page=0&size=$PAGE_SIZE" }, body = {
            json("documentDefinitionName" to CASE_KEY, "createdBy" to "admin@example.com")
        }),
        SearchQuery("S8", "S8 document-search global", url = { "/api/v1/document-search?page=0&size=$PAGE_SIZE" }, body = {
            json("documentDefinitionName" to CASE_KEY, "globalSearchFilter" to "Bakker")
        }),

        // S9: task searches over the open perf-review tasks
        SearchQuery("S9", "S9 task list v3", url = { "/api/v3/task?filter=ALL&page=0&size=$PAGE_SIZE" }, body = {
            json("caseDefinitionKey" to CASE_KEY)
        }),
        SearchQuery("S9", "S9 case task search", url = { "/api/v1/document-definition/$CASE_KEY/task/search?page=0&size=$PAGE_SIZE" }),
        SearchQuery("S9", "S9 task list v2", method = "GET", url = { "/api/v2/task?filter=ALL&page=0&size=$PAGE_SIZE" }),

        // S10: the same searches as a user whose results PBAC filters
        SearchQuery("S10", "S10 user case list default", user = USER, url = { caseList() }),
        SearchQuery("S10", "S10 user case list categorie A", user = USER, url = { caseList() }, body = { caseFilters(filter("categorie", "A")) }),
        SearchQuery("S10", "S10 user document search categorie C", user = USER, url = { documentSearch() }, body = {
            caseFilters(filter("categorie", "C"))
        }),
        SearchQuery("S10", "S10 user task list v3", user = USER, url = { "/api/v3/task?filter=ALL&page=0&size=$PAGE_SIZE" }, body = {
            json("caseDefinitionKey" to CASE_KEY)
        }),
        SearchQuery("S10", "S10 user task list v3 without case", user = USER, url = { "/api/v3/task?filter=ALL&page=0&size=$PAGE_SIZE" }),
    )

    fun groups(groups: List<String>): List<SearchQuery> {
        val unknown = groups - all.map { it.group }.toSet()
        require(unknown.isEmpty()) { "Unknown search groups: $unknown" }
        return all.filter { it.group in groups }
    }

    private fun caseList(page: Int = 0, sort: String = "createdOn,DESC") =
        "/api/v1/case/$CASE_KEY/search?page=$page&size=$PAGE_SIZE&sort=$sort"

    private fun documentSearch(sort: String = "createdOn,DESC") =
        "/api/v1/document-definition/$CASE_KEY/search?page=0&size=$PAGE_SIZE&sort=$sort"

    private fun filter(key: String, vararg values: Any?) = mapOf("key" to key, "values" to values.toList())

    private fun range(key: String, from: Any, to: Any) = mapOf("key" to key, "rangeFrom" to from, "rangeTo" to to)

    private fun caseFilters(vararg filters: Map<String, Any?>, operator: String = "AND") =
        json("searchOperator" to operator, "otherFilters" to filters.toList())

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    companion object {
        const val PAGE_SIZE = 20
    }
}
