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

package com.ritense.zakenapi.web.rest

import com.ritense.document.domain.RelatedFile
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.documentenapi.exception.DefinitiveDocumentNotModifiableException
import com.ritense.documentenapi.web.rest.dto.DocumentSearchRequest
import com.ritense.documentenapi.web.rest.dto.DocumentenApiDocumentDto
import com.ritense.documentenapi.web.rest.dto.ModifyDocumentRequest
import com.ritense.logging.LoggableResource
import com.ritense.plugin.domain.PluginConfiguration
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.domain.ValtimoMediaType.APPLICATION_JSON_UTF8_VALUE
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import com.ritense.valtimo.contract.upload.VirusDetectedException
import com.ritense.zakenapi.domain.ZaakResponse
import com.ritense.zakenapi.exception.InformatieObjectNotRelatedToCaseException
import com.ritense.zakenapi.service.ZaakDocumentService
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.validation.Valid
import org.springframework.core.io.InputStreamResource
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.net.URLConnection
import org.springframework.http.ContentDisposition
import java.util.UUID

@RestController
@SkipComponentScan
@RequestMapping(value = ["/api"], produces = [APPLICATION_JSON_UTF8_VALUE])
class ZaakDocumentResource(
    private val zaakDocumentService: ZaakDocumentService,
) {

    @EndpointDescription(
        en = "Get document files for zaak",
        nl = "Documentbestanden voor zaak ophalen",
    )
    @GetMapping("/v1/zaken-api/document/{documentId}/files")
    fun getFiles(
        @LoggableResource(resourceType = JsonSchemaDocument::class) @PathVariable(name = "documentId") documentId: UUID
    ): List<RelatedFile> {
        zaakDocumentService.requireCaseViewPermission(documentId)
        return zaakDocumentService.getInformatieObjectenAsRelatedFiles(documentId)
    }

    @EndpointDescription(
        en = "Search document files page for zaak",
        nl = "Documentbestandenpagina voor zaak zoeken",
    )
    @GetMapping("/v2/zaken-api/document/{documentId}/files")
    fun getFiles(
        @LoggableResource(resourceType = JsonSchemaDocument::class) @PathVariable(name = "documentId") documentId: UUID,
        documentSearchRequest: DocumentSearchRequest,
        pageable: Pageable,
    ): Page<DocumentenApiDocumentDto> {
        zaakDocumentService.requireCaseViewPermission(documentId)
        return zaakDocumentService.getInformatieObjectenAsRelatedFilesPage(documentId, documentSearchRequest, pageable)
    }

    @EndpointDescription(
        en = "Get zaak metadata for document",
        nl = "Zaakmetadata voor document ophalen",
    )
    @GetMapping("/v1/zaken-api/document/{documentId}/zaak")
    fun getZaakMetadata(
        @LoggableResource(resourceType = JsonSchemaDocument::class) @PathVariable(name = "documentId") documentId: UUID
    ): ZaakResponse? {
        zaakDocumentService.requireCaseViewPermission(documentId)
        return zaakDocumentService.getZaakByCaseDocumentId(documentId)
    }

    @EndpointDescription(
        en = "Delete document from zaak",
        nl = "Document uit zaak verwijderen",
    )
    @DeleteMapping("/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}")
    fun deleteDocument(
        @LoggableResource(resourceType = PluginConfiguration::class) @PathVariable(name = "pluginConfigurationId") pluginConfigurationId: String,
        @PathVariable(name = "caseDocumentId") caseDocumentId: UUID,
        @PathVariable(name = "documentId") documentId: String,
    ): ResponseEntity<Unit> {
        zaakDocumentService.deleteInformatieObject(
            pluginConfigurationId,
            caseDocumentId,
            documentId
        )
        return ResponseEntity
            .noContent()
            .build()
    }

    @EndpointDescription(
        en = "Modify document metadata for zaak",
        nl = "Documentmetadata voor zaak bijwerken",
    )
    @PutMapping("/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}")
    fun modifyDocument(
        @PathVariable(name = "caseDocumentId") caseDocumentId: UUID,
        @LoggableResource(resourceType = PluginConfiguration::class) @PathVariable(name = "pluginConfigurationId") pluginConfigurationId: String,
        @PathVariable(name = "documentId") documentId: String,
        @Valid @RequestBody modifyDocumentRequest: ModifyDocumentRequest,
    ): ResponseEntity<RelatedFile> {
        return ResponseEntity
            .ok()
            .body(
                zaakDocumentService.modifyInformatieObject(
                    pluginConfigurationId,
                    caseDocumentId,
                    documentId,
                    modifyDocumentRequest
                )
            )
    }

    @EndpointDescription(
        en = "Upload new version of document for zaak",
        nl = "Nieuwe versie van document voor zaak uploaden",
    )
    @PostMapping(
        "/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}/versions",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE],
    )
    fun uploadNewVersion(
        @PathVariable(name = "caseDocumentId") caseDocumentId: UUID,
        @LoggableResource(resourceType = PluginConfiguration::class) @PathVariable(name = "pluginConfigurationId") pluginConfigurationId: String,
        @PathVariable(name = "documentId") documentId: String,
        @RequestPart("file") file: MultipartFile,
    ): ResponseEntity<RelatedFile> {
        if (file.isEmpty) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded file is empty")
        return file.inputStream.use { content ->
            ResponseEntity.ok(
                zaakDocumentService.uploadNewVersion(
                    pluginConfigurationId,
                    caseDocumentId,
                    documentId,
                    content,
                    file.originalFilename,
                    file.size,
                    file.contentType,
                )
            )
        }
    }

    @EndpointDescription(
        en = "Download document file for zaak",
        nl = "Documentbestand voor zaak downloaden",
    )
    @GetMapping("/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}/download")
    fun downloadDocument(
        @PathVariable(name = "caseDocumentId") caseDocumentId: UUID,
        @LoggableResource(resourceType = PluginConfiguration::class) @PathVariable(name = "pluginConfigurationId") pluginConfigurationId: String,
        @PathVariable(name = "documentId") documentId: String,
    ): ResponseEntity<InputStreamResource> {

        val documentMetadata =
            zaakDocumentService.getInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
        val documentInputStream =
            zaakDocumentService.downloadInformatieObject(pluginConfigurationId, caseDocumentId, documentId)

        val responseHeaders = HttpHeaders()
        val contentDisposition = ContentDisposition.attachment().filename(documentMetadata.bestandsnaam).build()
        responseHeaders.contentDisposition = contentDisposition

        val documentMediaType = try {
            MediaType.valueOf(URLConnection.guessContentTypeFromName(documentMetadata.bestandsnaam))
        } catch (exception: RuntimeException) {
            logger.debug{"Could not determine media type for '${documentMetadata.bestandsnaam}', falling back to APPLICATION_OCTET_STREAM $exception" }
            MediaType.APPLICATION_OCTET_STREAM
        }
        return ResponseEntity
            .ok()
            .headers(responseHeaders)
            .contentType(documentMediaType)
            .body(InputStreamResource(documentInputStream))
    }

    @ExceptionHandler(InformatieObjectNotRelatedToCaseException::class)
    fun handleInformatieObjectNotRelatedToCase(e: InformatieObjectNotRelatedToCaseException): ResponseEntity<Void> =
        ResponseEntity.badRequest().build()

    @ExceptionHandler(DefinitiveDocumentNotModifiableException::class)
    fun handleDefinitiveDocumentNotModifiable(e: DefinitiveDocumentNotModifiableException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.message)

    @ExceptionHandler(VirusDetectedException::class)
    fun handleVirusDetected(e: VirusDetectedException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.message)

    companion object {
        private val logger = KotlinLogging.logger { }
    }
}
