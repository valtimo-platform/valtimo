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

package com.ritense.documentenapi.importer

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.documentenapi.service.DocumentenApiObjectLinkService
import com.ritense.documentenapi.web.rest.dto.DocumentenApiObjectLinkDto
import com.ritense.importer.ImportRequest
import com.ritense.importer.Importer
import com.ritense.importer.ValtimoImportTypes.Companion.DOCUMENT_DEFINITION
import com.ritense.importer.ValtimoImportTypes.Companion.ZGW_DOCUMENT_OBJECT_LINK
import io.github.oshai.kotlinlogging.KotlinLogging

/** Imports `zgw/document-object-link/<name>.zgw-document-object-link.json` of a case definition. */
class DocumentenApiObjectLinkImporter(
    private val objectMapper: ObjectMapper,
    private val objectLinkService: DocumentenApiObjectLinkService,
) : Importer {
    override fun type(): String = ZGW_DOCUMENT_OBJECT_LINK

    override fun dependsOn(): Set<String> = setOf(DOCUMENT_DEFINITION)

    override fun supports(fileName: String): Boolean = fileName.matches(FILENAME_REGEX)

    override fun import(request: ImportRequest) {
        logger.info { "Importing the ZGW document object link from file ${request.fileName}" }
        val objectLink = objectMapper.readValue<DocumentenApiObjectLinkDto>(request.content)
        runWithoutAuthorization { objectLinkService.save(objectLink.toEntity(request.caseDefinitionId!!.key)) }
    }

    private companion object {
        private val logger = KotlinLogging.logger {}
        val FILENAME_REGEX = """/zgw/document-object-link/([^/]+)\.zgw-document-object-link\.json""".toRegex()
    }
}
