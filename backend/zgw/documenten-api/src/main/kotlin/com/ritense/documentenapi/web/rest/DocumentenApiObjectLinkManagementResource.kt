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

package com.ritense.documentenapi.web.rest

import com.ritense.documentenapi.service.DocumentenApiObjectLinkService
import com.ritense.documentenapi.web.rest.dto.DocumentenApiObjectLinkDto
import com.ritense.logging.LoggableResource
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.domain.ValtimoMediaType.APPLICATION_JSON_UTF8_VALUE
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Manages the object link of a case definition ([DocumentenApiObjectLinkService]). */
@RestController
@SkipComponentScan
@RequestMapping("/api/management", produces = [APPLICATION_JSON_UTF8_VALUE])
class DocumentenApiObjectLinkManagementResource(
    private val objectLinkService: DocumentenApiObjectLinkService,
) {

    @EndpointDescription(
        en = "Get the Documenten API object link of a case definition",
        nl = "Documenten API-objectkoppeling van een dossierdefinitie ophalen",
    )
    @GetMapping("/v1/case-definition/{caseDefinitionName}/zgw-document/object-link")
    fun getObjectLink(
        @LoggableResource("documentDefinitionName") @PathVariable caseDefinitionName: String,
    ): ResponseEntity<DocumentenApiObjectLinkDto> =
        objectLinkService.get(caseDefinitionName)?.let { ResponseEntity.ok(DocumentenApiObjectLinkDto.of(it)) }
            ?: ResponseEntity.noContent().build()

    @EndpointDescription(
        en = "Set the Documenten API object link of a case definition",
        nl = "Documenten API-objectkoppeling van een dossierdefinitie instellen",
    )
    @PutMapping("/v1/case-definition/{caseDefinitionName}/zgw-document/object-link")
    fun putObjectLink(
        @LoggableResource("documentDefinitionName") @PathVariable caseDefinitionName: String,
        @Valid @RequestBody objectLink: DocumentenApiObjectLinkDto,
    ): ResponseEntity<DocumentenApiObjectLinkDto> =
        ResponseEntity.ok(DocumentenApiObjectLinkDto.of(objectLinkService.save(objectLink.toEntity(caseDefinitionName))))

    @EndpointDescription(
        en = "Delete the Documenten API object link of a case definition",
        nl = "Documenten API-objectkoppeling van een dossierdefinitie verwijderen",
    )
    @DeleteMapping("/v1/case-definition/{caseDefinitionName}/zgw-document/object-link")
    fun deleteObjectLink(
        @LoggableResource("documentDefinitionName") @PathVariable caseDefinitionName: String,
    ): ResponseEntity<Unit> {
        objectLinkService.delete(caseDefinitionName)
        return ResponseEntity.noContent().build()
    }
}
