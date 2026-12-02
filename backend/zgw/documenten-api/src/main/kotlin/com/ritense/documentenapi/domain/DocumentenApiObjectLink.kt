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

package com.ritense.documentenapi.domain

import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * Links the documents of the cases of a case definition to an object instead of a zaak:
 * [objectUrl] is a value resolver expression (e.g. `doc:/planUrl`) that gives the object URL
 * of a case, [objectType] the objectType of the objectinformatieobjecten. [informatieobjecttypen]
 * are the informatieobjecttypen a document of such a case can have when the case definition has
 * no zaaktype to take them from.
 */
@Entity
@Table(name = "zgw_document_object_link")
data class DocumentenApiObjectLink(
    @Id
    @Column(name = "case_definition_name", nullable = false, updatable = false)
    val caseDefinitionName: String,

    @Column(name = "object_url", nullable = false)
    val objectUrl: String,

    @Column(name = "object_type", nullable = false)
    val objectType: String,

    @Convert(converter = StringListConverter::class)
    @Column(name = "informatieobjecttypen", columnDefinition = "TEXT", nullable = false)
    val informatieobjecttypen: List<String> = emptyList(),
)
