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

package com.ritense.documentenapi.web.rest.dto

import com.ritense.documentenapi.domain.DocumentenApiObjectLink
import jakarta.validation.constraints.NotBlank

/**
 * The object link of a case definition, as imported, exported and managed: [objectUrl] is a value
 * resolver expression giving a case's object URL, [objectType] the objectType of the links.
 */
data class DocumentenApiObjectLinkDto(
    @field:NotBlank val objectUrl: String,
    @field:NotBlank val objectType: String,
    val informatieobjecttypen: List<String> = emptyList(),
) {
    fun toEntity(caseDefinitionName: String) =
        DocumentenApiObjectLink(caseDefinitionName, objectUrl, objectType, informatieobjecttypen)

    companion object {
        fun of(objectLink: DocumentenApiObjectLink) =
            DocumentenApiObjectLinkDto(objectLink.objectUrl, objectLink.objectType, objectLink.informatieobjecttypen)
    }
}
