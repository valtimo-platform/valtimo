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

package com.ritense.document.exporter

import com.ritense.BaseIntegrationTest
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.dataprovider.domain.DataProviderConstants.Companion.DROPDOWN_CATEGORY
import com.ritense.dataprovider.service.DataProviderService
import com.ritense.document.importer.SearchFieldImporter
import com.ritense.exporter.request.DocumentDefinitionExportRequest
import com.ritense.importer.ImportRequest
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper

@Transactional
class SearchFieldDropdownValuesIntTest @Autowired constructor(
    private val searchFieldExporter: SearchFieldExporter,
    private val searchFieldImporter: SearchFieldImporter,
    private val dataProviderService: DataProviderService,
    private val objectMapper: ObjectMapper,
) : BaseIntegrationTest() {

    @Test
    fun `export includes fixed dropdown options of a search field`() {
        importSearchFields(searchConfiguration(dropdownValues = null))
        postDropdownValues(OPTIONS)

        val export = runWithoutAuthorization {
            searchFieldExporter.export(DocumentDefinitionExportRequest(CASE_KEY, CASE_DEFINITION_ID))
        }.exportFiles.single()

        val field = objectMapper.readTree(export.content)["searchFields"]
            .single { it["key"].asString() == FIELD_KEY }
        assertThat(objectMapper.convertValue(field["dropdownValues"], Map::class.java)).isEqualTo(OPTIONS)
    }

    @Test
    fun `import restores fixed dropdown options of a search field`() {
        importSearchFields(searchConfiguration(dropdownValues = OPTIONS))

        assertThat(getDropdownValues()).isEqualTo(OPTIONS)
    }

    @Test
    fun `import without dropdown options keeps existing options`() {
        postDropdownValues(OPTIONS)

        importSearchFields(searchConfiguration(dropdownValues = null))

        assertThat(getDropdownValues()).isEqualTo(OPTIONS)
    }

    private fun importSearchFields(json: String) = searchFieldImporter.import(
        ImportRequest(
            fileName = "config/case/$CASE_KEY/1-1-0/case/search-field/$CASE_KEY.case-search-field.json",
            content = json.toByteArray(),
            caseDefinitionId = CASE_DEFINITION_ID,
        )
    )

    private fun postDropdownValues(values: Map<String, String>) =
        dataProviderService.postData(DROPDOWN_CATEGORY, PROVIDER, mapOf("key" to DROPDOWN_KEY), values)

    private fun getDropdownValues(): Map<String, String>? =
        dataProviderService.getData(DROPDOWN_CATEGORY, PROVIDER, mapOf("key" to DROPDOWN_KEY))

    private fun searchConfiguration(dropdownValues: Map<String, String>?): String {
        val field = mutableMapOf<String, Any>(
            "key" to FIELD_KEY,
            "path" to "doc:street",
            "dataType" to "text",
            "fieldType" to "multi-select-dropdown",
            "matchType" to "exact",
            "dropdownDataProvider" to PROVIDER,
        )
        dropdownValues?.let { field["dropdownValues"] = it }
        return objectMapper.writeValueAsString(mapOf("searchFields" to listOf(field)))
    }

    private companion object {
        const val CASE_KEY = "house"
        const val FIELD_KEY = "status"
        const val DROPDOWN_KEY = "${CASE_KEY}_$FIELD_KEY"
        const val PROVIDER = "dropdownDatabaseDataProvider"
        val CASE_DEFINITION_ID: CaseDefinitionId = CaseDefinitionId.of(CASE_KEY, "1.1.0")
        val OPTIONS = mapOf("open" to "Open", "closed" to "Closed")
    }
}
