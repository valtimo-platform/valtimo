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

package com.ritense.documentenapi

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.convertValue
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.documentenapi.DocumentenApiPlugin.Companion.PLUGIN_KEY
import com.ritense.documentenapi.client.AuditTrail
import com.ritense.logging.withLoggingContext
import com.ritense.documentenapi.client.BestandsdelenRequest
import com.ritense.documentenapi.client.CreateDocumentRequest
import com.ritense.documentenapi.client.CreateDocumentResult
import com.ritense.documentenapi.client.DocumentInformatieObject
import com.ritense.documentenapi.client.DocumentLock
import com.ritense.documentenapi.client.DocumentStatusType
import com.ritense.documentenapi.client.DocumentenApiClient
import com.ritense.documentenapi.client.ObjectInformatieObject
import com.ritense.documentenapi.client.ObjectInformatieObjectRequest
import com.ritense.documentenapi.client.PatchDocumentRequest
import com.ritense.documentenapi.event.DocumentCreated
import com.ritense.documentenapi.exception.DefinitiveDocumentNotModifiableException
import com.ritense.documentenapi.service.DocumentDeleteHandler
import com.ritense.documentenapi.service.DocumentenApiVersionService
import com.ritense.documentenapi.web.rest.dto.DocumentSearchRequest
import com.ritense.plugin.annotation.Plugin
import com.ritense.plugin.annotation.PluginAction
import com.ritense.plugin.annotation.PluginActionProperty
import com.ritense.plugin.annotation.PluginEvent
import com.ritense.plugin.annotation.PluginProperty
import com.ritense.plugin.domain.EventType
import com.ritense.plugin.domain.PluginConfiguration
import com.ritense.plugin.domain.PluginDependency
import com.ritense.plugin.service.PluginService
import com.ritense.processdocument.helper.GetJsonSchemaDocumentHelper.getJsonSchemaDocumentId
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.resource.domain.MetadataType
import com.ritense.resource.service.TemporaryResourceStorageService
import com.ritense.resource.service.VirusScanService
import com.ritense.resource.domain.VirusScanStatus
import com.ritense.temporaryresource.domain.StorageMetadataKeys
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.valtimo.contract.upload.VirusDetectedException
import com.ritense.valtimo.contract.validation.Url
import com.ritense.valtimo.operaton.service.OperatonRuntimeService
import com.ritense.zgw.domain.Vertrouwelijkheid
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.validation.ValidationException
import org.hibernate.validator.constraints.Length
import org.operaton.bpm.engine.delegate.DelegateExecution
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.web.util.UriComponentsBuilder
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URI
import java.net.URLConnection
import java.time.LocalDate
import java.util.UUID

@Plugin(
    key = PLUGIN_KEY,
    title = "Documenten API",
    description = "Connects to the Documenten API to store documents",
    dependencies = [PluginDependency.ZAAK_INSTANCE_LINK]
)
class DocumentenApiPlugin(
    private val client: DocumentenApiClient,
    private val storageService: TemporaryResourceStorageService,
    private val applicationEventPublisher: ApplicationEventPublisher,
    private val objectMapper: ObjectMapper,
    private val documentDeleteHandlers: List<DocumentDeleteHandler>,
    private val documentenApiVersionService: DocumentenApiVersionService,
    private val pluginService: PluginService,
    private val runtimeService: OperatonRuntimeService,
    private val virusScanService: VirusScanService,
    private val virusScanEnabledForDocumentenApiPlugin: Boolean,
    private val caseDocumentResolver: CaseDocumentResolver,
) {
    @Url
    @PluginProperty(key = URL_PROPERTY, secret = false)
    lateinit var url: URI

    @Length(min = 9, max = 9)
    @PluginProperty(key = "bronorganisatie", secret = false)
    lateinit var bronorganisatie: String

    @PluginProperty(key = "authenticationPluginConfiguration", secret = false)
    lateinit var authenticationPluginConfiguration: DocumentenApiAuthentication

    @PluginProperty(key = "apiVersion", secret = false, required = false)
    var apiVersion: String? = null

    @PluginAction(
        key = "store-temp-document",
        title = "Store temporary document",
        description = "Store a temporary document in the Documenten API",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun storeTemporaryDocument(
        execution: DelegateExecution,
        @PluginActionProperty fileName: String?,
        @PluginActionProperty confidentialityLevel: String?,
        @PluginActionProperty title: String?,
        @PluginActionProperty description: String?,
        @PluginActionProperty localDocumentLocation: String,
        @PluginActionProperty storedDocumentUrl: String,
        @PluginActionProperty informatieobjecttype: String,
        @PluginActionProperty taal: String = DEFAULT_LANGUAGE,
        @PluginActionProperty status: DocumentStatusType = DocumentStatusType.DEFINITIEF
    ) {
        val resourceId = getResourceId(execution, localDocumentLocation)
        val documentUrl = storageService.getMetadataValueOrNull(resourceId, StorageMetadataKeys.DOCUMENT_URL)
        if (documentUrl?.startsWith(url.toString()) == true) {
            logger.warn { "Skipping document upload. Document already exists with url '$documentUrl'." }
            execution.setVariable(localDocumentLocation, documentUrl)
            return
        }
        val contentAsInputStream = storageService.getResourceContentAsInputStream(resourceId)
        val metadata = storageService.getResourceMetadata(resourceId)

        val result = storeDocument(
            execution = execution,
            metadata = metadata,
            titel = title,
            vertrouwelijkheidaanduiding = confidentialityLevel,
            status = status,
            taal = taal,
            bestandsnaam = fileName,
            inhoudAsInputStream = contentAsInputStream,
            beschrijving = description,
            informatieobjecttype = informatieobjecttype,
            storedDocumentKey = storedDocumentUrl
        )
        storageService.saveMetadataValue(resourceId, StorageMetadataKeys.DOCUMENT_URL, result.url)
    }

    @PluginAction(
        key = "store-uploaded-document",
        title = "Store uploaded document",
        description = "Store an uploaded document in the Documenten API",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun storeUploadedDocument(
        execution: DelegateExecution
    ) {
        val resourceId = getResourceId(execution)
        val documentUrl = storageService.getMetadataValueOrNull(resourceId, StorageMetadataKeys.DOCUMENT_URL)
        if (documentUrl?.startsWith(url.toString()) == true) {
            logger.warn { "Skipping document upload. Document already exists with url '$documentUrl'." }
            execution.setVariable(DOCUMENT_URL_PROCESS_VAR, documentUrl)
            return
        }
        val contentAsInputStream = storageService.getResourceContentAsInputStream(resourceId)
        val metadata = storageService.getResourceMetadata(resourceId)
        val processInstanceId = metadata[StorageMetadataKeys.PROCESS_INSTANCE_ID.key] as? String
        val documentUrlProcessVariable = metadata[StorageMetadataKeys.DOCUMENT_URL_PROCESS_VARIABLE.key] as? String
        val result = storeDocument(
            execution = execution,
            metadata = metadata,
            inhoudAsInputStream = contentAsInputStream,
            informatieobjecttype = null,
            storedDocumentKey = DOCUMENT_URL_PROCESS_VAR,
        )

        setDocumentUrlProcessVariableForRelatedProcess(processInstanceId, result.url, documentUrlProcessVariable)
        storageService.saveMetadataValue(resourceId, StorageMetadataKeys.DOCUMENT_URL, result.url)
    }

    @PluginAction(
        key = "store-uploaded-document-in-parts",
        title = "Store uploaded document in parts",
        description = "Store an uploaded document in the Documenten API in parts using the bestandsdelen api",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun storeUploadedDocumentInParts(
        execution: DelegateExecution
    ) {
        val resourceId = getResourceId(execution)
        val documentUrl = storageService.getMetadataValueOrNull(resourceId, StorageMetadataKeys.DOCUMENT_URL)
        if (documentUrl?.startsWith(url.toString()) == true) {
            logger.warn { "Skipping document upload. Document already exists with url '$documentUrl'." }
            execution.setVariable(DOCUMENT_URL_PROCESS_VAR, documentUrl)
            return
        }
        val contentAsInputStream = storageService.getResourceContentAsInputStream(resourceId)
        val metadata = storageService.getResourceMetadata(resourceId)
        val processInstanceId = metadata[StorageMetadataKeys.PROCESS_INSTANCE_ID.key] as? String
        val documentUrlProcessVariable = metadata[StorageMetadataKeys.DOCUMENT_URL_PROCESS_VARIABLE.key] as? String
        val result = storeDocumentInParts(
            execution = execution,
            metadata = metadata,
            inhoudAsInputStream = contentAsInputStream,
        )

        setDocumentUrlProcessVariableForRelatedProcess(processInstanceId, result.url, documentUrlProcessVariable)
        storageService.saveMetadataValue(resourceId, StorageMetadataKeys.DOCUMENT_URL, result.url)
    }

    @PluginAction(
        key = "download-document",
        title = "Download document",
        description = "Download a document from the Documenten API and store it as a temporary document",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun downloadInformatieObject(
        execution: DelegateExecution,
        @PluginActionProperty processVariableName: String? = null
    ): String {
        val documentUrl = resolveDocumentUrl(execution)
        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)
        val metaData = client.getInformatieObject(
            authenticationPluginConfiguration,
            caseDocumentId,
            documentUrl
        )
        val content = client.downloadInformatieObjectContent(
            authenticationPluginConfiguration,
            caseDocumentId,
            documentUrl
        )

        val metaDataMap = objectMapper.convertValue<MutableMap<String, Any>>(metaData)
        metaDataMap[MetadataType.DOCUMENT_ID.key] = caseDocumentId.toString()
        metaDataMap["title"] = metaData.titel
        metaData.beschrijving?.let { metaDataMap["description"] = it }
        metaData.bestandsnaam?.let { metaDataMap[MetadataType.FILE_NAME.key] = it }

        val tempResourceId = storageService.store(
            inputStream = content,
            metadata = metaDataMap
        )

        execution.setVariable(processVariableName ?: RESOURCE_ID_PROCESS_VAR, tempResourceId)

        return tempResourceId
    }

    @PluginAction(
        key = "add-document-trefwoord",
        title = "Add trefwoord to document",
        description = "Adds a trefwoord (keyword) to an existing document in the Documenten API",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun addTrefwoordToDocument(
        execution: DelegateExecution,
        @PluginActionProperty trefwoord: String,
    ) {
        require(trefwoord.isNotBlank()) { "Failed to add trefwoord to document. Trefwoord may not be blank." }
        requireTrefwoordenSupport()

        val documentUrl = resolveDocumentUrl(execution)
        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)

        val informatieObject = getInformatieObject(documentUrl, caseDocumentId)
        if (informatieObject.trefwoorden?.contains(trefwoord) == true) {
            logger.info { "Trefwoord '$trefwoord' is already present on document with url '$documentUrl'. Skipping." }
            return
        }

        val patchDocumentRequest = PatchDocumentRequest(
            creatiedatum = informatieObject.creatiedatum,
            titel = informatieObject.titel,
            auteur = informatieObject.auteur,
            status = informatieObject.status,
            taal = informatieObject.taal,
            bestandsnaam = informatieObject.bestandsnaam,
            beschrijving = informatieObject.beschrijving,
            ontvangstdatum = informatieObject.ontvangstdatum,
            verzenddatum = informatieObject.verzenddatum,
            indicatieGebruiksrecht = informatieObject.indicatieGebruiksrecht,
            vertrouwelijkheidaanduiding = informatieObject.vertrouwelijkheidaanduiding?.key,
            informatieobjecttype = informatieObject.informatieobjecttype,
            trefwoorden = (informatieObject.trefwoorden ?: emptyList()) + trefwoord,
        )

        modifyInformatieObject(caseDocumentId, documentUrl, patchDocumentRequest)
        logger.info { "Added trefwoord '$trefwoord' to document with url '$documentUrl'." }
    }

    @PluginAction(
        key = "get-audit-trail",
        title = "Get audit trail",
        description = "Get the audit trail for a document from the Documenten API",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun getAuditTrail(
        execution: DelegateExecution,
        @PluginActionProperty documentUrl: URI,
        @PluginActionProperty processVariableName: String
    ) {
        check(documentUrl.toASCIIString().startsWith(url.toASCIIString())) {
            "Failed to get audit trail for document with url '$documentUrl'. Document isn't part of Documenten API with url '$url'."
        }

        getAuditTrail(documentUrl, execution.getJsonSchemaDocumentId())
            .let {
                execution.setVariable(processVariableName, objectMapper.writeValueAsString(it))
            }
    }

    fun getAuditTrail(documentUrl: URI, caseDocumentId: UUID?): List<AuditTrail> {
        return client.getAuditTrail(authenticationPluginConfiguration, caseDocumentId, documentUrl)
    }

    fun downloadInformatieObject(caseDocumentId: UUID?, objectId: String): InputStream {
        return client.downloadInformatieObjectContent(authenticationPluginConfiguration, url, objectId, caseDocumentId)
    }

    fun getInformatieObject(objectId: String, caseDocumentId: UUID?): DocumentInformatieObject {
        return client.getInformatieObject(authenticationPluginConfiguration, url, caseDocumentId,objectId)
    }

    fun getInformatieObject(objectUrl: URI, caseDocumentId: UUID?): DocumentInformatieObject {
        return client.getInformatieObject(authenticationPluginConfiguration, caseDocumentId, objectUrl)
    }

    fun getInformatieObjecten(
        caseDocumentId: UUID,
        documentSearchRequest: DocumentSearchRequest,
        pageable: Pageable
    ): Page<DocumentInformatieObject> {
        return client.getInformatieObjecten(
            authentication = authenticationPluginConfiguration,
            caseDocumentId = caseDocumentId,
            baseUrl = url,
            pageable = pageable,
            documentSearchRequest = documentSearchRequest
        )
    }

    @PluginAction(
        key = "delete-informatie-object",
        title = "Delete informatie object",
        description = "Deletes a document (enkelvoudiginformatieobject) from the Documenten API",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun deleteInformatieObject(
        execution: DelegateExecution,
        @PluginActionProperty documentUrl: URI,
    ) {
        check(documentUrl.toASCIIString().startsWith(url.toASCIIString())) {
            "Failed to delete informatie object with url '$documentUrl'. Document isn't part of Documenten API with url '$url'."
        }

        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)

        withLoggingContext(
            "DOCUMENT_URL" to documentUrl.toString()
        ) {
            deleteInformatieObject(caseDocumentId, documentUrl)
        }
    }

    fun deleteInformatieObject(caseDocumentId: UUID?, objectUrl: URI) {
        logger.info { "Deleting informatie object from documenten API with url $objectUrl" }
        documentDeleteHandlers.forEach { it.preDocumentDelete(objectUrl, caseDocumentId) }
        client.deleteInformatieObject(authenticationPluginConfiguration, caseDocumentId, objectUrl)
    }

    fun createInformatieObjectUrl(objectId: String) = UriComponentsBuilder
        .fromUri(url)
        .pathSegment("enkelvoudiginformatieobjecten", objectId)
        .build()
        .toUri()

    fun modifyInformatieObject(
        caseDocumentId: UUID?,
        documentUrl: URI,
        patchDocumentRequest: PatchDocumentRequest
    ): DocumentInformatieObject {
        val documentLock = client.lockInformatieObject(authenticationPluginConfiguration, documentUrl)
        try {
            patchDocumentRequest.lock = documentLock.lock

            runWithoutAuthorization {
                if (!documentenApiVersionService.getVersionByTag(apiVersion).supportsUpdatingDefinitiveDocument
                    && getInformatieObject(objectUrl = documentUrl, caseDocumentId).status == DocumentStatusType.DEFINITIEF
                ) {
                    throw DefinitiveDocumentNotModifiableException(
                        "InformatieObject ${documentUrl.path.substringAfterLast("/")} with status 'definitief' cannot be updated in Documenten API with '$apiVersion'"
                    )
                }
            }

            val modifiedDocument =
                client.modifyInformatieObject(
                    authenticationPluginConfiguration,
                    documentUrl,
                    patchDocumentRequest,
                    caseDocumentId
                )
            return modifiedDocument
        } finally {
            client.unlockInformatieObject(authenticationPluginConfiguration, documentUrl, documentLock)
        }
    }

    @PluginAction(
        key = "upload-new-document-version",
        title = "Upload new document version",
        description = "Replaces the content of an existing document in the Documenten API, creating a new version",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun uploadNewDocumentVersion(
        execution: DelegateExecution,
        @PluginActionProperty localDocumentLocation: String = RESOURCE_ID_PROCESS_VAR,
    ) {
        val documentUrl = resolveDocumentUrl(execution)
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(execution.getJsonSchemaDocumentId())
        val resourceId = getResourceId(execution, localDocumentLocation)

        if (storageService.getMetadataValueOrNull(resourceId, StorageMetadataKeys.NEW_VERSION_OF) == documentUrl.toString()) {
            logger.warn { "Skipping new version upload. Resource '$resourceId' is already a version of '$documentUrl'." }
            val current = runWithoutAuthorization { getInformatieObject(documentUrl, caseDocumentId) }
            execution.setVariable(DOCUMENT_VERSION_PROCESS_VAR, current.versie)
            return
        }

        val result = uploadNewVersion(
            caseDocumentId = caseDocumentId,
            documentUrl = documentUrl,
            content = storageService.getResourceContentAsInputStream(resourceId),
            metadata = storageService.getResourceMetadata(resourceId),
        )
        storageService.saveMetadataValueInNewTransaction(resourceId, StorageMetadataKeys.NEW_VERSION_OF, documentUrl.toString())
        execution.setVariable(DOCUMENT_VERSION_PROCESS_VAR, result.versie)
    }

    fun uploadNewVersion(
        caseDocumentId: UUID?,
        documentUrl: URI,
        content: InputStream,
        metadata: Map<String, Any?>,
    ): DocumentInformatieObject {
        val (scannedContent, scannedMetadata) = scanForVirusesIfEnabled(content, metadata)
        val current = runWithoutAuthorization { getInformatieObject(documentUrl, caseDocumentId) }
        val newFileName: String? = getUploadField(scannedMetadata, BESTANDSNAAM_FIELD)

        val patchDocumentRequest = PatchDocumentRequest(
            creatiedatum = current.creatiedatum,
            titel = getUploadField(scannedMetadata, listOf("title", "titel")) ?: current.titel,
            auteur = current.auteur,
            status = current.status,
            taal = current.taal,
            bestandsnaam = newFileName ?: current.bestandsnaam,
            beschrijving = getUploadField(scannedMetadata, BESCHRIJVING_FIELD) ?: current.beschrijving,
            ontvangstdatum = current.ontvangstdatum,
            verzenddatum = current.verzenddatum,
            indicatieGebruiksrecht = current.indicatieGebruiksrecht,
            vertrouwelijkheidaanduiding = current.vertrouwelijkheidaanduiding?.key,
            informatieobjecttype = current.informatieobjecttype,
            trefwoorden = current.trefwoorden,
            inhoud = scannedContent,
            bestandsomvang = (scannedMetadata[MetadataType.FILE_SIZE.key] as String?)?.toLong(),
            formaat = getUploadField(scannedMetadata, FORMAAT_FIELD)
                ?: newFileName?.let { URLConnection.guessContentTypeFromName(it) },
        )

        val result = modifyInformatieObject(caseDocumentId, documentUrl, patchDocumentRequest)
        logger.info { "Uploaded version ${result.versie} of document with url '$documentUrl'" }
        return result
    }

    @PluginAction(
        key = "link-document-to-object",
        title = "Link document to object (objectinformatieobject)",
        description = "Creates an objectinformatieobject link between the uploaded document and a ZGW object",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun linkDocumentToObject(
        execution: DelegateExecution,
        @PluginActionProperty objectUrl: String,
        @PluginActionProperty objectType: String,
    ): ObjectInformatieObject {
        requireObjectInformatieObjectenSupport()
        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)
        val documentUrl = execution.getVariable(DOCUMENT_URL_PROCESS_VAR) as String?
            ?: throw IllegalStateException("Failed to link document. No process variable '$DOCUMENT_URL_PROCESS_VAR' found.")

        withLoggingContext(
            "OBJECT_INFORMATIE_OBJECT" to objectUrl
        ) {
            logger.debug { "Starting to link document with URL '$documentUrl' to object '$objectUrl' (type: '$objectType')" }

            val request = ObjectInformatieObjectRequest(
                informatieobject = URI(documentUrl),
                `object` = URI(objectUrl),
                objectType = objectType,
            )
            val result = client.linkDocument(authenticationPluginConfiguration, url, caseDocumentId, request)
            execution.setVariable(OBJECT_INFORMATIE_OBJECT_URL_PROCESS_VAR, result.url.toString())
            execution.setVariable(OBJECT_INFORMATIE_OBJECT_ID_PROCESS_VAR, result.url.toString().substringAfterLast('/'))

            logger.info { "Document with URL '$documentUrl' linked successfully to object '$objectUrl' with link URL '${result.url}'" }
            return result
        }
    }

    fun linkDocumentToObject(caseDocumentId: UUID, request: ObjectInformatieObjectRequest): ObjectInformatieObject {
        requireObjectInformatieObjectenSupport()
        return client.linkDocument(authenticationPluginConfiguration, url, caseDocumentId, request)
    }

    @PluginAction(
        key = "delete-document-link",
        title = "Delete document link (objectinformatieobject)",
        description = "Deletes an objectinformatieobject link by its URL",
        activityTypes = [ActivityTypeWithEventName.SERVICE_TASK_START]
    )
    fun deleteDocumentLink(
        execution: DelegateExecution,
        @PluginActionProperty objectInformatieObjectUrl: String,
    ) {
        requireObjectInformatieObjectenSupport()
        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)

        withLoggingContext(
            "OBJECT_INFORMATIE_OBJECT" to objectInformatieObjectUrl
        ) {
            logger.debug { "Starting to delete objectinformatieobject with URL '$objectInformatieObjectUrl'" }
            client.deleteDocumentLink(authenticationPluginConfiguration, url, caseDocumentId, URI(objectInformatieObjectUrl))
            logger.info { "Objectinformatieobject with URL '$objectInformatieObjectUrl' deleted successfully" }
        }
    }

    fun deleteDocumentLink(caseDocumentId: UUID, objectInformatieObjectUrl: URI) {
        requireObjectInformatieObjectenSupport()

        withLoggingContext(
            "OBJECT_INFORMATIE_OBJECT" to objectInformatieObjectUrl.toString()
        ) {
            logger.debug { "Starting to delete objectinformatieobject with URL '$objectInformatieObjectUrl'" }
            client.deleteDocumentLink(authenticationPluginConfiguration, url, caseDocumentId, objectInformatieObjectUrl)
            logger.info { "Objectinformatieobject with URL '$objectInformatieObjectUrl' deleted successfully" }
        }
    }


    private fun requireObjectInformatieObjectenSupport() {
        require(documentenApiVersionService.getVersionByTag(apiVersion).supportsObjectInformatieObjecten) {
            "Documenten API version '$apiVersion' does not support objectinformatieobjecten"
        }
    }

    private fun requireTrefwoordenSupport() {
        require(documentenApiVersionService.getVersionByTag(apiVersion).supportsTrefwoorden) {
            "Documenten API version '$apiVersion' does not support trefwoorden"
        }
    }

    @PluginEvent(invokedOn = [EventType.CREATE, EventType.UPDATE])
    fun onSave() {
        logger.info { "Documenten API plugin saved" }
        if (apiVersion != null && !documentenApiVersionService.isValidVersion(apiVersion!!)) {
            throw ValidationException("Unknown API version '$apiVersion'.")
        }
    }

    private fun resolveDocumentUrl(execution: DelegateExecution): URI {
        val documentUrlString = (execution.getVariable(DOCUMENT_URL_PROCESS_VAR) as String?)
            ?.takeIf { it.isNotBlank() }
        if (documentUrlString != null) {
            check(documentUrlString.startsWith(url.toASCIIString())) {
                "Failed to resolve document with url '$documentUrlString'. Document isn't part of Documenten API with url '$url'."
            }
            return URI(documentUrlString)
        }
        val documentId = (execution.getVariable(DOCUMENT_ID_PROCESS_VAR) as String?)
            ?.takeIf { it.isNotBlank() }
        if (documentId != null) {
            return createInformatieObjectUrl(documentId)
        }
        throw IllegalStateException(
            "Failed to resolve document. No process variable '$DOCUMENT_URL_PROCESS_VAR' or '$DOCUMENT_ID_PROCESS_VAR' found."
        )
    }

    private fun getResourceId(
        execution: DelegateExecution,
        localDocumentLocation: String = RESOURCE_ID_PROCESS_VAR,
    ): String {
        return execution.getVariable(localDocumentLocation) as String?
            ?: throw IllegalStateException("Failed to store document. No process variable '$localDocumentLocation' found.")
    }

    private fun storeDocument(
        execution: DelegateExecution,
        metadata: Map<String, Any?>,
        titel: String? = null,
        vertrouwelijkheidaanduiding: String? = null,
        status: DocumentStatusType? = null,
        taal: String? = null,
        bestandsnaam: String? = null,
        inhoudAsInputStream: InputStream = InputStream.nullInputStream(),
        beschrijving: String? = null,
        informatieobjecttype: String? = null,
        storedDocumentKey: String,
    ): CreateDocumentResult {
        val (contentInputStream, augmentedMetadata) = scanForVirusesIfEnabled(inhoudAsInputStream, metadata)

        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)

        val vertrouwelijkheidaanduidingEnum = Vertrouwelijkheid.fromKey(
            vertrouwelijkheidaanduiding ?: getUploadField(
                augmentedMetadata,
                VERTROUWELIJKHEIDAANDUIDING_FIELD
            )
        )
        val trefwoorden = (getUploadField(augmentedMetadata, TREFWOORDEN_FIELD) as String?)
            ?.split(',')
            ?.filter { it.isNotBlank() }

        val request = CreateDocumentRequest(
            bronorganisatie = bronorganisatie,
            creatiedatum = getLocalDateFromMetaData(augmentedMetadata, CREATIEDATUM_FIELD) ?: LocalDate.now(),
            titel = titel ?: getUploadField(augmentedMetadata, TITEL_FIELD)!!,
            vertrouwelijkheidaanduiding = vertrouwelijkheidaanduidingEnum,
            auteur = getUploadField(augmentedMetadata, AUTEUR_FIELD) ?: DEFAULT_AUTHOR,
            status = status ?: getStatusFromMetaData(augmentedMetadata),
            taal = taal ?: getUploadField(augmentedMetadata, TAAL_FIELD) ?: DEFAULT_LANGUAGE,
            bestandsnaam = bestandsnaam ?: getUploadField(augmentedMetadata, BESTANDSNAAM_FIELD),
            bestandsomvang = (augmentedMetadata[MetadataType.FILE_SIZE.key] as String?)?.toLong(),
            inhoud = contentInputStream,
            beschrijving = beschrijving ?: getUploadField(augmentedMetadata, BESCHRIJVING_FIELD),
            ontvangstdatum = getLocalDateFromMetaData(augmentedMetadata, ONTVANGSTDATUM_FIELD),
            verzenddatum = getLocalDateFromMetaData(augmentedMetadata, VERZENDDATUM_FIELD),
            informatieobjecttype = informatieobjecttype ?: getUploadField(
                augmentedMetadata,
                INFORMATIEOBJECTTYPE_FIELD
            ),
            formaat = getUploadField(augmentedMetadata, FORMAAT_FIELD),
            trefwoorden = trefwoorden,
        )
        logger.info { "Store document $request" }

        val documentCreateResult = client.storeDocument(
            authenticationPluginConfiguration,
            url,
            caseDocumentId,
            request
        )

        val event = DocumentCreated(
            documentCreateResult.url,
            documentCreateResult.auteur,
            documentCreateResult.bestandsnaam,
            documentCreateResult.bestandsomvang,
            documentCreateResult.beginRegistratie.toLocalDateTime()
        )
        applicationEventPublisher.publishEvent(event)
        execution.setVariable(storedDocumentKey, documentCreateResult.url)
        val documentApiDocumentId = documentCreateResult.url.substringAfterLast('/')
        execution.setVariable(DOCUMENT_ID_PROCESS_VAR, documentApiDocumentId)
        try {
            val test = URI.create(documentCreateResult.url)
            val pluginConfiguration = getDocumentenApiPluginByInformatieobjectUrl(test)
            execution.setVariable(DOWNLOAD_URL_PROCESS_VAR, createDownloadUrl(pluginConfiguration.id.id, documentApiDocumentId))
        } catch (e: Exception) {
            throw IllegalStateException(
                "Failed to set the $DOWNLOAD_URL_PROCESS_VAR variable in the DelegateExecution", e
            )
        }

        return documentCreateResult
    }

    // InputStream is one-shot: buffer to bytes when scanning, rebuild a stream for the upload
    private fun scanForVirusesIfEnabled(
        inhoudAsInputStream: InputStream,
        metadata: Map<String, Any?>,
    ): Pair<InputStream, Map<String, Any?>> {
        if (!virusScanEnabledForDocumentenApiPlugin) return inhoudAsInputStream to metadata
        if (metadata[MetadataType.VIRUS_SCANNED_RESULT.key]?.toString() == VirusScanStatus.OK.toString()) {
            return inhoudAsInputStream to metadata
        }
        val bytes = inhoudAsInputStream.readBytes()
        val scanResult = virusScanService.scan(bytes)
        if (scanResult.status == VirusScanStatus.VIRUS_FOUND) {
            throw VirusDetectedException(
                "virus detected, found viruses: " +
                    scanResult.foundViruses.entries.joinToString("; ") { (k, v) -> "$k=${v.joinToString(",")}" }
            )
        }
        return ByteArrayInputStream(bytes) to (metadata + mapOf(
            MetadataType.VIRUS_SCANNED_RESULT.key to scanResult.status.toString()
        ))
    }

    /**
     * Using the bestandsdelen api a document can be uploaded in chunks. This upload method entails several api calls
     * to store a document:
     *  - First the document metadata is uploaded without the 'inhoud' parameter. The response of this method will
     *    contain a 'lock' parameter that must be used in the next call
     *  - Using the provided lock the contents of the file is uploaded to the bestandsdelen api
     *  - When the complete file is uploaded the unlock api must be called. This will unlock the document enabling it
     *    for download.
     */
    private fun storeDocumentInParts(
        execution: DelegateExecution,
        metadata: Map<String, Any>,
        inhoudAsInputStream: InputStream,
    ): CreateDocumentResult {
        val documentCreateResult = storeDocument(
            execution = execution,
            metadata = metadata,
            storedDocumentKey = DOCUMENT_URL_PROCESS_VAR
        )

        val bestandsdelenRequest = BestandsdelenRequest(
            inhoud = inhoudAsInputStream
        )

        client.storeDocumentInParts(
            authenticationPluginConfiguration,
            url,
            bestandsdelenRequest,
            documentCreateResult,
        )

        val documentLock = DocumentLock(documentCreateResult.getLockOrEmpty())
        client.unlockInformatieObject(
            authenticationPluginConfiguration,
            URI.create(documentCreateResult.url),
            documentLock
        )
        return documentCreateResult
    }

    private fun getDocumentenApiPluginByInformatieobjectUrl(informatieobjectUrl: URI): PluginConfiguration {
        return checkNotNull(
            pluginService.findPluginConfiguration(
                DocumentenApiPlugin::class.java,
                findConfigurationByUrl(informatieobjectUrl)
            )
        ) { "Could not find ${DocumentenApiPlugin::class.simpleName} configuration for informatieobjectUrl: $informatieobjectUrl" }
    }

    private fun createDownloadUrl(pluginId: UUID, documentId: String): String {
        return "/api/v1/documenten-api/${pluginId}/files/${documentId}/download"
    }

    private fun <T> getUploadField(metadata: Map<String, Any?>, field: List<String>): T? =
        field.firstNotNullOfOrNull { metadata[it] as T? }

    private fun getLocalDateFromMetaData(metadata: Map<String, Any?>, field: List<String>): LocalDate? {
        return getUploadField<String?>(metadata, field)?.let { LocalDate.parse(it) }
    }

    private fun getStatusFromMetaData(metadata: Map<String, Any?>): DocumentStatusType? {
        val status: String? = getUploadField(metadata, STATUS_FIELD)
        return if (status != null) {
            DocumentStatusType.fromKey(status)
                ?: throw IllegalStateException("Failed to store document. Invalid status '$status' found in metadata.")
        } else {
            null
        }
    }

    private fun setDocumentUrlProcessVariableForRelatedProcess(
        processInstanceId: String?,
        documentUrl: String,
        documentUrlProcessVariable: String?,
    ) {
        if (processInstanceId.isNullOrBlank()) return
        if (runWithoutAuthorization { runtimeService.findProcessInstanceById(processInstanceId) } == null) {
            logger.warn {
                "Skipping setting document url on process instance '$processInstanceId'. Process instance not found."
            }
            return
        }
        val variableName = documentUrlProcessVariable?.takeIf { it.isNotBlank() } ?: DOCUMENT_URL_PROCESS_VAR
        runtimeService.setVariable(processInstanceId, variableName, documentUrl)
    }

    companion object {
        const val PLUGIN_KEY = "documentenapi"
        const val URL_PROPERTY = "url"
        const val DEFAULT_AUTHOR = "GZAC"
        const val DEFAULT_LANGUAGE = "nld"
        const val RESOURCE_ID_PROCESS_VAR = "resourceId"
        const val DOCUMENT_URL_PROCESS_VAR = "documentUrl"
        const val DOCUMENT_ID_PROCESS_VAR = "documentId"
        const val DOWNLOAD_URL_PROCESS_VAR = "downloadUrl"
        const val DOCUMENT_VERSION_PROCESS_VAR = "documentVersion"
        const val OBJECT_INFORMATIE_OBJECT_URL_PROCESS_VAR = "objectInformatieObjectUrl"
        const val OBJECT_INFORMATIE_OBJECT_ID_PROCESS_VAR = "objectInformatieObjectId"

        val BESTANDSNAAM_FIELD = listOf("bestandsnaam", MetadataType.FILE_NAME.key)
        val TITEL_FIELD = listOf("title", "titel") + BESTANDSNAAM_FIELD
        val AUTEUR_FIELD = listOf("author", "auteur", MetadataType.USER.key)
        val BESCHRIJVING_FIELD = listOf("description", "beschrijving")
        val TAAL_FIELD = listOf("language", "taal")
        val INFORMATIEOBJECTTYPE_FIELD = listOf("informatieobjecttype")
        val STATUS_FIELD = listOf("status")
        val VERTROUWELIJKHEIDAANDUIDING_FIELD = listOf("confidentialityLevel", "vertrouwelijkheidaanduiding")
        val ONTVANGSTDATUM_FIELD = listOf("receiptDate", "ontvangstdatum")
        val VERZENDDATUM_FIELD = listOf("sendDate", "verzenddatum")
        val CREATIEDATUM_FIELD = listOf("creationDate", "creatiedatum")
        val FORMAAT_FIELD = listOf("contentType", "formaat")
        val TREFWOORDEN_FIELD = listOf("trefwoorden")

        val logger = KotlinLogging.logger { }

        fun findConfigurationByUrl(url: URI) = { properties: JsonNode ->
            url.toString().startsWith(properties[URL_PROPERTY].textValue())
        }
    }
}
