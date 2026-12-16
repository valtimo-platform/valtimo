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

package com.ritense.case_.caseconfiguration.importer

import com.fasterxml.jackson.databind.JsonNode
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationDeclaration
import com.ritense.case_.caseconfiguration.domain.CaseConfigurationValueType

// Default value is written as native JSON: a number, boolean or JSON value is not quoted
data class CaseConfigurationDto(
    val key: String,
    val type: CaseConfigurationValueType = CaseConfigurationValueType.TEXT,
    val defaultValue: JsonNode? = null,
) {
    fun defaultValueAsString(): String? {
        if (defaultValue == null || defaultValue.isNull) {
            return null
        }
        return try {
            type.fromNode(defaultValue)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Default value of configuration key '$key': ${e.message}", e)
        }
    }

    companion object {
        fun of(declaration: CaseConfigurationDeclaration) = CaseConfigurationDto(
            declaration.id.key,
            declaration.type,
            declaration.defaultValue?.let(declaration.type::toNode),
        )
    }
}
