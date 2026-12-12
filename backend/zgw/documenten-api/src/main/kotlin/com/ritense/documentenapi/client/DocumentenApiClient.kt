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

package com.ritense.documentenapi.client

import BestandsdelenResult
import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.catalogiapi.service.CatalogiService
import com.ritense.documentenapi.DocumentenApiAuthentication
import com.ritense.documentenapi.authorization.ZgwDocument
import com.ritense.documentenapi.authorization.ZgwDocumentActionProvider
import com.ritense.documentenapi.domain.DocumentenApiColumnKey
import com.ritense.documentenapi.domain.FileUploadPart
import com.ritense.documentenapi.event.DocumentAuditTrailListed
import com.ritense.documentenapi.event.DocumentDeleted
import com.ritense.documentenapi.event.DocumentInformatieObjectDownloaded
import com.ritense.documentenapi.event.DocumentInformatieObjectViewed
import com.ritense.documentenapi.event.DocumentListed
import com.ritense.documentenapi.event.DocumentStored
import com.ritense.documentenapi.event.DocumentUpdated
import com.ritense.documentenapi.event.ObjectInformatieObjectCreated
import com.ritense.documentenapi.event.ObjectInformatieObjectDeleted
import com.ritense.documentenapi.web.rest.dto.DocumentSearchRequest
import com.ritense.outbox.OutboxService
import com.ritense.resource.authorization.ResourcePermission
import com.ritense.resource.authorization.ResourcePermissionActionProvider
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.zgw.ClientTools
import com.ritense.zgw.ClientTools.Companion.optionalQueryParam
import com.ritense.zgw.Page
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.core.io.Resource
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.http.MediaType
import org.springframework.http.converter.ResourceHttpMessageConverter
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import org.springframework.web.util.UriBuilder
import org.springframework.web.util.UriComponentsBuilder
import java.io.InputStream
import java.net.URI
import java.util.UUID
import kotlin.math.min

@SkipComponentScan
@Component
class DocumentenApiClient(
    private val restClientBuilder: RestClient.Builder,
    private val outboxService: OutboxService,
    private val objectMapper: ObjectMapper,
    private val platformTransactionManager: PlatformTransactionManager,
    private val authorizationService: AuthorizationService,
    private val catalogiService: CatalogiService,
) {
    fun storeDocument(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        caseDocumentId: UUID,
        request: CreateDocumentRequest
    ): CreateDocumentResult {

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ZgwDocument::class.java,
                ZgwDocumentActionProvider.CREATE,
                ZgwDocument(
                    caseDocumentId = caseDocumentId,
                    vertrouwelijkheidaanduiding = request.vertrouwelijkheidaanduiding?.key,
                    status = request.status?.key,
                    informatieobjecttypeUrl = request.informatieobjecttype,
                    informatieobjecttypeOmschrijving = resolveOmschrijving(request.informatieobjecttype),
                )
            )
        )

        val result = restClient(authentication)
            .post()
            .uri {
                ClientTools.baseUrlToBuilder(it, baseUrl)
                    .path("enkelvoudiginformatieobjecten")
                    .build()
            }
            .contentType(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve()
            .body<CreateDocumentResult>()!!

        outboxService.send { DocumentStored(result.url, objectMapper.valueToTree(result)) }
        return result
    }

    fun storeDocumentInParts(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        request: BestandsdelenRequest,
        createDocumentResult: CreateDocumentResult,
    ) {
        // Inside the CreateDocumentResult there is an array of bestandsdelen.
        // Each bestandsdeel needs to be sent separately
        // So the documenten api determines the amount (and size) of chunks, not this application.
        logger.info { "Starting upload of file ${createDocumentResult.bestandsnaam} in ${createDocumentResult.bestandsdelen.size} chunks" }

        createDocumentResult.bestandsdelen.forEach { bestandsdeel ->
            logger.debug { "Sending chunk #${bestandsdeel.volgnummer} for a size of ${bestandsdeel.omvang} bytes" }

            val body = FileUploadPart(bestandsdeel, request, createDocumentResult.bestandsnaam)
                .createBody()

            restClient(authentication)
                .put()
                .uri {
                    ClientTools.baseUrlToBuilder(it, baseUrl)
                        .pathSegment("bestandsdelen", "{uuid}")
                        .build(bestandsdeel.url.substringAfterLast('/'))
                }
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body<BestandsdelenResult>()!!
        }

        check(request.inhoud.read() == -1) {
            "Failed to upload the full file. The file is larger than the sum of the omvang of all bestandsdelen."
        }
    }

    fun getInformatieObject(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        caseDocumentId: UUID?,
        objectId: String,
    ): DocumentInformatieObject {
        return getInformatieObject(authentication, caseDocumentId, toObjectUrl(baseUrl, objectId))
    }

    fun getInformatieObject(
        authentication: DocumentenApiAuthentication,
        caseDocumentId: UUID?,
        objectUrl: URI
    ): DocumentInformatieObject {
        val result = restClient(authentication)
            .get()
            .uri(objectUrl)
            .retrieve()
            .body<DocumentInformatieObject>()!!

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ZgwDocument::class.java,
                ZgwDocumentActionProvider.VIEW_LIST,
                ZgwDocument(
                    caseDocumentId = caseDocumentId,
                    vertrouwelijkheidaanduiding = result.vertrouwelijkheidaanduiding?.key,
                    status = result.status?.key,
                    informatieobjecttypeUrl = result.informatieobjecttype,
                    informatieobjecttypeOmschrijving = resolveOmschrijving(result.informatieobjecttype),
                )
            )
        )

        outboxService.send {
            DocumentInformatieObjectViewed(
                result.url.toString(),
                objectMapper.valueToTree(result)
            )
        }

        return result
    }

    fun getAuditTrail(
        authentication: DocumentenApiAuthentication,
        caseDocumentId: UUID?,
        documentUrl: URI
    ): List<AuditTrail> {
        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ResourcePermission::class.java,
                ResourcePermissionActionProvider.VIEW,
                ResourcePermission(caseDocumentId)
            )
        )

        val result = restClient(authentication)
            .get()
            .uri {
                ClientTools.baseUrlToBuilder(it, documentUrl)
                    .pathSegment("audittrail")
                    .build()
            }
            .retrieve()
            .body<List<AuditTrail>>()!!

        outboxService.send {
            DocumentAuditTrailListed(
                documentUrl.toASCIIString(),
                objectMapper.valueToTree(result)
            )
        }

        return result
    }

    fun getInformatieObjecten(
        authentication: DocumentenApiAuthentication,
        caseDocumentId: UUID,
        baseUrl: URI,
        pageable: Pageable,
        documentSearchRequest: DocumentSearchRequest,
    ): org.springframework.data.domain.Page<DocumentInformatieObject> {
        // because the documenten api only supports a fixed page size, we will try to calculate the page we need to request
        // the only page sizes that are supported are those that can fit n times in the itemsPerPage
        require(ITEMS_PER_PAGE % pageable.pageSize == 0) { "Page size is not supported" }
        val objectFilterUrl = documentSearchRequest.zaakUrl ?: documentSearchRequest.objectUrl
        requireNotNull(objectFilterUrl) { "Either zaakUrl or objectUrl is required" }

        if (!authorizationService.hasPermission(
            EntityAuthorizationRequest(
                ZgwDocument::class.java,
                ZgwDocumentActionProvider.VIEW_LIST,
                ZgwDocument(caseDocumentId = caseDocumentId)
            )
        )) {
            return org.springframework.data.domain.Page.empty(pageable)
        }
        val pageToRequest = ((pageable.pageSize * pageable.pageNumber) / ITEMS_PER_PAGE) + 1
        val result =
            restClient(authentication)
                .get()
                .uri {
                    ClientTools.baseUrlToBuilder(it, baseUrl)
                        .path("enkelvoudiginformatieobjecten")
                        .optionalQueryParam("titel", documentSearchRequest.titel)
                        .optionalQueryParam("informatieobjecttype", documentSearchRequest.informatieobjecttype)
                        .optionalQueryParam(
                            "vertrouwelijkheidaanduiding",
                            documentSearchRequest.vertrouwelijkheidaanduiding
                        )
                        .optionalQueryParam("auteur", documentSearchRequest.auteur)
                        .optionalQueryParam("creatiedatum__gte", documentSearchRequest.creatiedatumFrom)
                        .optionalQueryParam("creatiedatum__lte", documentSearchRequest.creatiedatumTo)
                        .optionalQueryParam("trefwoorden", documentSearchRequest.trefwoorden?.joinToString(","))
                        .queryParam("objectinformatieobjecten__object", objectFilterUrl)
                        .optionalQueryParam("objectinformatieobjecten__objectType", documentSearchRequest.objectType)
                        .queryParam("page", pageToRequest)
                        .addSortParameter(pageable)
                        .build()
                }
                .retrieve()
                .body<Page<DocumentInformatieObject>>()!!

        // Fix issue where open-zaak responds contains duplicate results
        val results = result.results.filter { documentInformatieObject ->
            result.results.none {
                it.url == documentInformatieObject.url
                    && it.versie != null
                    && documentInformatieObject.versie != null
                    && it.versie > documentInformatieObject.versie
            }
        }

        // trying to find the chunk of the returned page that we need
        val fromIndex = (pageable.pageSize * (pageable.pageNumber)) % ITEMS_PER_PAGE
        val toIndex = fromIndex + pageable.pageSize
        val pageItems = if (fromIndex > results.size) {
            emptyList()
        } else {
            results.subList(fromIndex, min(results.size, toIndex))
        }

        val returnedPage = PageImpl(pageItems, pageable, results.size.toLong())

        outboxService.send {
            DocumentListed(
                objectMapper.valueToTree(pageItems)
            )
        }

        return returnedPage
    }

    fun downloadInformatieObjectContent(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        objectId: String,
        caseDocumentId: UUID?
    ) = downloadInformatieObjectContent(
        authentication,
        caseDocumentId,
        toObjectUrl(baseUrl, objectId)
    )

    fun downloadInformatieObjectContent(
        authentication: DocumentenApiAuthentication,
        caseDocumentId: UUID?,
        objectUrl: URI
    ): InputStream {
        val document = restClient(authentication)
            .get()
            .uri(objectUrl)
            .retrieve()
            .body<DocumentInformatieObject>()!!

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ZgwDocument::class.java,
                ZgwDocumentActionProvider.VIEW,
                ZgwDocument(
                    caseDocumentId = caseDocumentId,
                    vertrouwelijkheidaanduiding = document.vertrouwelijkheidaanduiding?.key,
                    status = document.status?.key,
                    informatieobjecttypeUrl = document.informatieobjecttype,
                    informatieobjecttypeOmschrijving = resolveOmschrijving(document.informatieobjecttype),
                )
            )
        )

        val result = restClient(authentication)
            .get()
            .uri {
                ClientTools.baseUrlToBuilder(it, objectUrl)
                    .pathSegment("download")
                    .build()
            }
            .accept(MediaType.APPLICATION_OCTET_STREAM)
            .retrieve()
            .body<Resource>()!!

        TransactionTemplate(platformTransactionManager).executeWithoutResult {
            outboxService.send {
                DocumentInformatieObjectDownloaded(
                    objectUrl.toString()
                )
            }
        }
        return result.inputStream
    }

    fun lockInformatieObject(
        authentication: DocumentenApiAuthentication,
        objectUrl: URI
    ): DocumentLock {
        val result = restClient(authentication)
            .post()
            .uri {
                ClientTools.baseUrlToBuilder(it, objectUrl)
                    .pathSegment("lock")
                    .build()
            }
            .retrieve()
            .body<DocumentLock>()!!
        return result
    }

    fun unlockInformatieObject(
        authentication: DocumentenApiAuthentication,
        objectUrl: URI,
        documentLock: DocumentLock,
    ) {
        restClient(authentication)
            .post()
            .uri {
                ClientTools.baseUrlToBuilder(it, objectUrl)
                    .pathSegment("unlock")
                    .build()
            }
            .contentType(MediaType.APPLICATION_JSON)
            .body(documentLock)
            .retrieve()
            .toBodilessEntity()
    }

    fun deleteInformatieObject(authentication: DocumentenApiAuthentication, caseDocumentId: UUID?, url: URI) {

        val document = restClient(authentication)
            .get()
            .uri(url)
            .retrieve()
            .body<DocumentInformatieObject>()!!

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ZgwDocument::class.java,
                ZgwDocumentActionProvider.DELETE,
                ZgwDocument(
                    caseDocumentId = caseDocumentId,
                    vertrouwelijkheidaanduiding = document.vertrouwelijkheidaanduiding?.key,
                    status = document.status?.key,
                    informatieobjecttypeUrl = document.informatieobjecttype,
                    informatieobjecttypeOmschrijving = resolveOmschrijving(document.informatieobjecttype),
                )
            )
        )

        restClient(authentication)
            .delete()
            .uri(url)
            .retrieve()
            .toBodilessEntity()

        outboxService.send { DocumentDeleted(url.toASCIIString()) }
    }

    fun modifyInformatieObject(
        authentication: DocumentenApiAuthentication,
        documentUrl: URI,
        patchDocumentRequest: PatchDocumentRequest,
        caseDocumentId: UUID? = null
    ): DocumentInformatieObject {
        val original = restClient(authentication)
            .get()
            .uri(documentUrl)
            .retrieve()
            .body<DocumentInformatieObject>()!!

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ZgwDocument::class.java,
                ZgwDocumentActionProvider.MODIFY,
                ZgwDocument(
                    caseDocumentId = caseDocumentId,
                    vertrouwelijkheidaanduiding = original.vertrouwelijkheidaanduiding?.key,
                    status = original.status?.key,
                    informatieobjecttypeUrl = original.informatieobjecttype,
                    informatieobjecttypeOmschrijving = resolveOmschrijving(original.informatieobjecttype),
                )
            )
        )

        val result = restClient(authentication)
            .patch()
            .uri(documentUrl)
            .body(patchDocumentRequest)
            .retrieve()
            .body<DocumentInformatieObject>()!!

        outboxService.send {
            DocumentUpdated(result.url.toASCIIString(), objectMapper.valueToTree(result))
        }
        return result
    }

    fun linkDocument(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        caseDocumentId: UUID,
        request: ObjectInformatieObjectRequest,
    ): ObjectInformatieObject {
        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ResourcePermission::class.java,
                ResourcePermissionActionProvider.CREATE,
                ResourcePermission(caseDocumentId)
            )
        )

        val result = restClient(authentication)
            .post()
            .uri {
                ClientTools.baseUrlToBuilder(it, baseUrl)
                    .path("objectinformatieobjecten")
                    .build()
            }
            .contentType(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve()
            .body<ObjectInformatieObject>()!!

        outboxService.send {
            ObjectInformatieObjectCreated(result.url.toString(), objectMapper.valueToTree(result))
        }
        return result
    }

    /**
     * The objectinformatieobjecten of [object], optionally only those of [informatieobject]
     * (\`GET /objectinformatieobjecten\`, a plain list in the Documenten API). Callers check the
     * permission on the case they read for.
     */
    fun getObjectInformatieObjecten(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        `object`: URI,
        informatieobject: URI? = null,
    ): List<ObjectInformatieObject> =
        restClient(authentication)
            .get()
            .uri {
                ClientTools.baseUrlToBuilder(it, baseUrl)
                    .path("objectinformatieobjecten")
                    .queryParam("object", `object`)
                    .optionalQueryParam("informatieobject", informatieobject)
                    .build()
            }
            .retrieve()
            .body<List<ObjectInformatieObject>>()
            .orEmpty()

    fun deleteDocumentLink(
        authentication: DocumentenApiAuthentication,
        baseUrl: URI,
        caseDocumentId: UUID,
        url: URI,
    ) {
        require(url.toString().startsWith(baseUrl.toString())) {
            "objectInformatieObjectUrl '$url' does not start with baseUrl '$baseUrl'"
        }

        authorizationService.requirePermission(
            EntityAuthorizationRequest(
                ResourcePermission::class.java,
                ResourcePermissionActionProvider.DELETE,
                ResourcePermission(caseDocumentId)
            )
        )

        restClient(authentication)
            .delete()
            .uri(url)
            .retrieve()
            .toBodilessEntity()

        outboxService.send { ObjectInformatieObjectDeleted(url.toASCIIString()) }
    }

    private fun resolveOmschrijving(url: String?): String? =
        url?.takeIf { it.isNotBlank() }
            ?.let { catalogiService.getInformatieobjecttype(URI(it))?.omschrijving }

    private fun toObjectUrl(baseUrl: URI, objectId: String): URI {
        return UriComponentsBuilder
            .fromUri(baseUrl)
            .pathSegment("enkelvoudiginformatieobjecten", "{objectId}")
            .build(objectId)
    }

    private fun restClient(authentication: DocumentenApiAuthentication): RestClient {
        return restClientBuilder
            .clone()
            .apply {
                authentication.applyAuth(it)
            }
            .messageConverters {
                it + ResourceHttpMessageConverter(true)
            }
            .build()
    }

    fun UriBuilder.addSortParameter(pageable: Pageable): UriBuilder {
        val sortString = pageable.sort.map {
            val property = DocumentenApiColumnKey.fromProperty(it.property)
                ?: throw IllegalArgumentException("Unknown Documenten API property ${it.property}")
            val directionMarker = if (it.isAscending) "" else "-"
            "$directionMarker${property.name.lowercase()}"
        }.joinToString(",")
        if (sortString.isNotBlank()) {
            this.queryParam("ordering", sortString)
        }
        return this
    }

    companion object {
        const val ITEMS_PER_PAGE = 100
        val logger = KotlinLogging.logger {}
    }
}
