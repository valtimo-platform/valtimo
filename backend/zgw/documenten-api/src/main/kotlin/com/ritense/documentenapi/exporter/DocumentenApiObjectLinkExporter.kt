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

package com.ritense.documentenapi.exporter

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.documentenapi.service.DocumentenApiObjectLinkService
import com.ritense.documentenapi.web.rest.dto.DocumentenApiObjectLinkDto
import com.ritense.exporter.ExportFile
import com.ritense.exporter.ExportPrettyPrinter
import com.ritense.exporter.ExportResult
import com.ritense.exporter.Exporter
import com.ritense.exporter.request.DocumentDefinitionExportRequest

/** Exports the object link of a case definition, when it has one. */
class DocumentenApiObjectLinkExporter(
    private val objectLinkService: DocumentenApiObjectLinkService,
    private val objectMapper: ObjectMapper,
) : Exporter<DocumentDefinitionExportRequest> {
    override fun supports(): Class<DocumentDefinitionExportRequest> = DocumentDefinitionExportRequest::class.java

    override fun export(request: DocumentDefinitionExportRequest): ExportResult {
        val objectLink = objectLinkService.get(request.name) ?: return ExportResult()
        val version = request.caseDefinitionId.versionTag.let { "${it.major}-${it.minor}-${it.patch}" }
        return ExportResult(
            ExportFile(
                PATH.format(request.caseDefinitionId.key, version, request.name),
                objectMapper.writer(ExportPrettyPrinter()).writeValueAsBytes(DocumentenApiObjectLinkDto.of(objectLink))
            )
        )
    }

    private companion object {
        const val PATH = "config/case/%s/%s/zgw/document-object-link/%s.zgw-document-object-link.json"
    }
}
