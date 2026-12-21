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

package com.ritense.case_.caseconfiguration.web.rest.dto

import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType
import com.ritense.case_.caseconfiguration.service.CaseConfigurationItem

data class CaseConfigurationResponseDto(
    val key: String,
    val type: CaseConfigurationValueType,
    val defaultValue: String?,
    val environmentValue: String?,
) {
    companion object {
        fun of(item: CaseConfigurationItem) = CaseConfigurationResponseDto(item.key, item.type, item.defaultValue, item.environmentValue)
    }
}
