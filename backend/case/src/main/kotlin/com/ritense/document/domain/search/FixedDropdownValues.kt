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

package com.ritense.document.domain.search

import com.ritense.dataprovider.domain.DataProviderConstants.Companion.DROPDOWN_CATEGORY
import com.ritense.dataprovider.service.DataProviderService

class FixedDropdownValues(
    private val dataProviderService: DataProviderService,
) {

    fun isFixed(dropdownDataProvider: String?) = dropdownDataProvider == PROVIDER

    fun get(caseDefinitionKey: String, fieldKey: String): Map<String, String>? =
        dataProviderService.getData(DROPDOWN_CATEGORY, PROVIDER, query(caseDefinitionKey, fieldKey))

    fun save(caseDefinitionKey: String, fieldKey: String, values: Map<String, String>) =
        dataProviderService.postData(DROPDOWN_CATEGORY, PROVIDER, query(caseDefinitionKey, fieldKey), values)

    // Same key format as the frontend
    private fun query(caseDefinitionKey: String, fieldKey: String) =
        mapOf("key" to "${caseDefinitionKey}_$fieldKey")

    private companion object {
        const val PROVIDER = "dropdownDatabaseDataProvider"
    }
}
