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

package com.ritense.zakenapi.service

import com.ritense.authorization.Action
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.permission.Permission
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.catalogiapi.service.CatalogiService
import com.ritense.document.domain.RelatedFile
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.document.service.DocumentService
import com.ritense.document.service.findByOrNull
import com.ritense.document.service.requireDocumentPermission
import com.ritense.documentenapi.DocumentenApiPlugin
import com.ritense.documentenapi.authorization.ZgwDocument
import com.ritense.documentenapi.authorization.ZgwDocumentActionProvider
import com.ritense.documentenapi.client.DocumentInformatieObject
import com.ritense.documentenapi.domain.DocumentenApiColumnKey
import com.ritense.documentenapi.domain.DocumentenApiColumnKey.AUTEUR
import com.ritense.documentenapi.domain.DocumentenApiColumnKey.CREATIEDATUM
import com.ritense.documentenapi.domain.DocumentenApiColumnKey.INFORMATIEOBJECTTYPE_OMSCHRIJVING
import com.ritense.documentenapi.domain.DocumentenApiColumnKey.TITEL
import com.ritense.documentenapi.domain.DocumentenApiColumnKey.TREFWOORDEN
import com.ritense.documentenapi.domain.DocumentenApiColumnKey.VERTROUWELIJKHEIDAANDUIDING
import com.ritense.documentenapi.domain.DocumentenApiVersion
import com.ritense.documentenapi.owner.CaseDocumentsOwner
import com.ritense.documentenapi.owner.CaseDocumentsOwnerResolver
import com.ritense.documentenapi.owner.resolveOwner
import com.ritense.documentenapi.service.DocumentenApiService
import com.ritense.documentenapi.service.DocumentenApiVersionService
import com.ritense.documentenapi.web.rest.dto.DocumentSearchRequest
import com.ritense.documentenapi.web.rest.dto.DocumentenApiDocumentDto
import com.ritense.documentenapi.web.rest.dto.ModifyDocumentRequest
import com.ritense.documentenapi.web.rest.dto.RelatedFileDto
import com.ritense.logging.LoggableResource
import com.ritense.plugin.domain.PluginConfiguration
import com.ritense.plugin.domain.PluginConfigurationId
import com.ritense.plugin.service.PluginService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.utils.SecurityUtils
import com.ritense.zakenapi.ZaakUrlProvider
import com.ritense.zakenapi.ZakenApiPlugin
import com.ritense.zakenapi.domain.ZaakInformatieObject
import com.ritense.zakenapi.domain.ZaakResponse
import com.ritense.zakenapi.exception.InformatieObjectNotRelatedToCaseException
import com.ritense.zakenapi.link.ZaakInstanceLinkNotFoundException
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.client.HttpClientErrorException
import org.springframework.transaction.annotation.Transactional
import java.io.InputStream
import java.net.URI
import java.util.UUID
import kotlin.math.min

@Transactional
@Service
@SkipComponentScan
class ZaakDocumentService(
    private val zaakUrlProvider: ZaakUrlProvider,
    private val pluginService: PluginService,
    private val catalogiService: CatalogiService,
    private val documentenApiService: DocumentenApiService,
    private val documentenApiVersionService: DocumentenApiVersionService,
    private val authorizationService: AuthorizationService,
    private val documentService: DocumentService,
    private val caseDocumentsOwnerResolvers: List<CaseDocumentsOwnerResolver> = emptyList(),
) {

    fun getInformatieObjectenAsRelatedFiles(
        @LoggableResource(resourceType = JsonSchemaDocument::class) caseDocumentId: UUID,
    ): List<RelatedFileDto> {
        if (!authorizationService.hasPermission(
                EntityAuthorizationRequest(
                    ZgwDocument::class.java,
                    ZgwDocumentActionProvider.VIEW_LIST,
                    ZgwDocument(caseDocumentId = caseDocumentId)
                )
            )
        ) {
            return emptyList()
        }

        val owner = getDocumentsOwner(caseDocumentId)
        if (owner.kind == CaseDocumentsOwner.Kind.OBJECT) {
            val (viewPermissions, modifyPermissions, deletePermissions) = prefetchDocumentPermissions()
            return getObjectInformatieObjecten(caseDocumentId, owner).map { (pluginConfiguration, informatieObject) ->
                mapRelatedFile(informatieObject, pluginConfiguration, caseDocumentId, viewPermissions, modifyPermissions, deletePermissions)
            }
        }
        val zaakUri = owner.url

        val zakenApiPlugin = checkNotNull(
            pluginService.createInstance(
                ZakenApiPlugin::class.java,
                ZakenApiPlugin.findConfigurationByUrl(zaakUri)
            )
        ) { "Could not find ${ZakenApiPlugin::class.simpleName} configuration for zaak with url: $zaakUri" }

        val (viewPermissions, modifyPermissions, deletePermissions) = prefetchDocumentPermissions()

        return zakenApiPlugin.getZaakInformatieObjecten(caseDocumentId, zaakUri)
            .mapNotNull { getRelatedFiles(it, caseDocumentId, viewPermissions, modifyPermissions, deletePermissions) }
    }

    fun getInformatieObjectenAsRelatedFilesPage(
        @LoggableResource(resourceType = JsonSchemaDocument::class) caseDocumentId: UUID,
        documentSearchRequest: DocumentSearchRequest,
        pageable: Pageable,
    ): Page<DocumentenApiDocumentDto> {
        val owner = getDocumentsOwner(caseDocumentId)
        val version = documentenApiVersionService.getVersionByDocumentId(caseDocumentId)
        check(documentSearchRequest.informatieobjecttype != null, INFORMATIEOBJECTTYPE_OMSCHRIJVING, version)
        check(documentSearchRequest.titel != null, TITEL, version)
        check(documentSearchRequest.vertrouwelijkheidaanduiding != null, VERTROUWELIJKHEIDAANDUIDING, version)
        check(documentSearchRequest.creatiedatumFrom != null, CREATIEDATUM, version)
        check(documentSearchRequest.creatiedatumTo != null, CREATIEDATUM, version)
        check(documentSearchRequest.auteur != null, AUTEUR, version)
        check(documentSearchRequest.trefwoorden != null, TREFWOORDEN, version)
        if (!version.supportsTrefwoorden) {
            require(documentSearchRequest.trefwoorden == null) {
                "Unsupported field 'trefwoorden' on Documenten API version '$version'"
            }
        }

        if (!authorizationService.hasPermission(
                EntityAuthorizationRequest(
                    ZgwDocument::class.java,
                    ZgwDocumentActionProvider.VIEW_LIST,
                    ZgwDocument(caseDocumentId = caseDocumentId)
                )
            )
        ) {
            return Page.empty(pageable)
        }

        val (viewPermissions, modifyPermissions, deletePermissions) = prefetchDocumentPermissions()

        return if (version.supportsFilterableColumns() && version.supportsSortableColumns()) {
            val ownerSearchRequest = when (owner.kind) {
                CaseDocumentsOwner.Kind.ZAAK -> documentSearchRequest.copy(zaakUrl = owner.url)
                CaseDocumentsOwner.Kind.OBJECT -> documentSearchRequest.copy(objectUrl = owner.url, objectType = owner.objectType)
            }
            documentenApiService.getCaseInformatieObjecten(
                caseDocumentId,
                ownerSearchRequest,
                pageable
            ).map {
                mapDocumentenApiDocument(it, version, caseDocumentId, viewPermissions, modifyPermissions, deletePermissions)
            }
        } else if (owner.kind == CaseDocumentsOwner.Kind.OBJECT) {
            val documenten = getObjectInformatieObjecten(caseDocumentId, owner).map { (_, informatieObject) ->
                mapDocumentenApiDocument(informatieObject, version, caseDocumentId, viewPermissions, modifyPermissions, deletePermissions)
            }
            toPage(documenten, pageable)
        } else {
            val zaakUri = owner.url
            val zakenApiPlugin = getZakenApiPlugin(zaakUri)
            val documenten = zakenApiPlugin.getZaakInformatieObjecten(caseDocumentId, zaakUri)
                .mapNotNull { mapDocumentenApiDocument(it, version, caseDocumentId, viewPermissions, modifyPermissions, deletePermissions) }
            toPage(documenten, pageable)
        }
    }

    fun deleteRelatedInformatieObjecten(
        @LoggableResource(resourceType = JsonSchemaDocument::class) caseDocumentId: UUID,
        zaakInstanceUrl: URI,
    ) {
        val zakenApiPlugin = checkNotNull(
            pluginService.createInstance(
                ZakenApiPlugin::class.java,
                ZakenApiPlugin.findConfigurationByUrl(zaakInstanceUrl)
            )
        ) { "Could not find ${ZakenApiPlugin::class.simpleName} configuration for zaak with url: $zaakInstanceUrl" }

        val zaakInformatieObjecten = try {
            zakenApiPlugin.getZaakInformatieObjecten(caseDocumentId, zaakInstanceUrl)
        } catch (e: HttpClientErrorException) {
            if (e.statusCode == HttpStatus.NOT_FOUND) {
                logger.warn(e) {
                    "Skipping cleanup of the informatieobjecten of case '$caseDocumentId': " +
                        "zaak '$zaakInstanceUrl' was not found in the Zaken API"
                }
                return
            } else {
                throw e
            }
        }

        zaakInformatieObjecten.forEach { zaakInformatieobject ->
            if (zakenApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(
                    caseDocumentId,
                    zaakInformatieobject.informatieobject
                ).size == 1
            ) {
                try {
                    // Call the plugin directly instead of DocumentenApiService: an exception that
                    // crossed the service's @Transactional proxy would have marked the transaction
                    // rollback-only, so catching it here would no longer save the case deletion.
                    val pluginConfiguration =
                        getDocumentenApiPluginByInformatieobjectUrl(zaakInformatieobject.informatieobject)
                    val plugin = pluginService.createInstance(pluginConfiguration) as DocumentenApiPlugin
                    plugin.deleteInformatieObject(caseDocumentId, zaakInformatieobject.informatieobject)
                } catch (e: HttpClientErrorException) {
                    if (e.statusCode == HttpStatus.NOT_FOUND) {
                        logger.warn(e) {
                            "Skipping deletion of informatieobject '${zaakInformatieobject.informatieobject}' " +
                                "of case '$caseDocumentId': it was not found in the Documenten API"
                        }
                    } else {
                        throw e
                    }
                }
            } else {
                zakenApiPlugin.deleteZaakInformatieobject(zaakInformatieobject.url, caseDocumentId)
            }
        }
    }

    private fun check(shouldCheck: Boolean, columnKey: DocumentenApiColumnKey, version: DocumentenApiVersion) {
        if (shouldCheck) {
            val fieldName = columnKey.property
            check(version.filterableColumns.contains(fieldName)) {
                "Unsupported filter '$fieldName' on Documenten API with version $version"
            }
        }
    }

    private fun <T> toPage(list: List<T>, pageable: Pageable): Page<T> {
        // The offset can point past the end of the list, e.g. when documents that are missing
        // in the Documenten API were filtered out. Clamp to avoid an out-of-bounds subList.
        val startIndex = min(pageable.offset.toInt(), list.size)
        val endIndex = min(startIndex + pageable.pageSize, list.size)
        return PageImpl(list.subList(startIndex, endIndex), pageable, list.size.toLong())
    }

    private fun getRelatedFiles(
        zaakInformatieObject: ZaakInformatieObject,
        caseDocumentId: UUID,
        viewPermissions: List<Permission>,
        modifyPermissions: List<Permission>,
        deletePermissions: List<Permission>,
    ): RelatedFileDto? {
        val pluginConfiguration = getDocumentenApiPluginByInformatieobjectUrl(zaakInformatieObject.informatieobject)
        val plugin = pluginService.createInstance(pluginConfiguration) as DocumentenApiPlugin
        val informatieObject = getInformatieObjectOrNull(plugin, zaakInformatieObject, caseDocumentId) ?: return null
        return mapRelatedFile(informatieObject, pluginConfiguration, caseDocumentId, viewPermissions, modifyPermissions, deletePermissions)
    }

    private fun mapRelatedFile(
        informatieObject: DocumentInformatieObject,
        pluginConfiguration: PluginConfiguration,
        caseDocumentId: UUID,
        viewPermissions: List<Permission>,
        modifyPermissions: List<Permission>,
        deletePermissions: List<Permission>,
    ): RelatedFileDto {
        val zgwDocument = buildZgwDocument(informatieObject, caseDocumentId)
        return RelatedFileDto(
            fileId = UUID.fromString(informatieObject.url.path.substringAfterLast("/")),
            fileName = informatieObject.bestandsnaam,
            sizeInBytes = informatieObject.bestandsomvang,
            createdOn = informatieObject.creatiedatum.atStartOfDay(),
            createdBy = informatieObject.auteur,
            author = informatieObject.auteur,
            title = informatieObject.titel,
            status = informatieObject.status?.key,
            language = informatieObject.taal,
            pluginConfigurationId = pluginConfiguration.id.id,
            identification = informatieObject.identificatie,
            description = informatieObject.beschrijving,
            informatieobjecttype = informatieObject.informatieobjecttype,
            informatieobjecttypeOmschrijving = getInformatieobjecttypeOmschrijvingByUri(informatieObject.informatieobjecttype),
            keywords = informatieObject.trefwoorden,
            format = informatieObject.formaat,
            sendDate = informatieObject.verzenddatum,
            receiptDate = informatieObject.ontvangstdatum,
            confidentialityLevel = informatieObject.vertrouwelijkheidaanduiding?.key,
            version = informatieObject.versie,
            indicationUsageRights = informatieObject.indicatieGebruiksrecht,
            canView = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.VIEW, viewPermissions),
            canModify = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.MODIFY, modifyPermissions),
            canDelete = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.DELETE, deletePermissions),
        )
    }

    private fun mapDocumentenApiDocument(
        informatieObject: DocumentInformatieObject,
        version: DocumentenApiVersion,
        caseDocumentId: UUID,
        viewPermissions: List<Permission>,
        modifyPermissions: List<Permission>,
        deletePermissions: List<Permission>,
    ): DocumentenApiDocumentDto {
        val pluginConfiguration = getDocumentenApiPluginByInformatieobjectUrl(informatieObject.url)
        val trefwoorden = if (version.supportsTrefwoorden) {
            informatieObject.trefwoorden
        } else {
            listOf()
        }
        val zgwDocument = buildZgwDocument(informatieObject, caseDocumentId)
        return DocumentenApiDocumentDto(
            fileId = UUID.fromString(informatieObject.url.path.substringAfterLast("/")),
            pluginConfigurationId = pluginConfiguration.id.id,
            bestandsnaam = informatieObject.bestandsnaam,
            bestandsomvang = informatieObject.bestandsomvang,
            creatiedatum = informatieObject.creatiedatum.atStartOfDay(),
            auteur = informatieObject.auteur,
            titel = informatieObject.titel,
            status = informatieObject.status?.key,
            taal = informatieObject.taal,
            identificatie = informatieObject.identificatie,
            beschrijving = informatieObject.beschrijving,
            informatieobjecttype = informatieObject.informatieobjecttype,
            informatieobjecttypeOmschrijving = getInformatieobjecttypeOmschrijvingByUri(informatieObject.informatieobjecttype),
            trefwoorden = trefwoorden,
            formaat = informatieObject.formaat,
            verzenddatum = informatieObject.verzenddatum,
            ontvangstdatum = informatieObject.ontvangstdatum,
            vertrouwelijkheidaanduiding = informatieObject.vertrouwelijkheidaanduiding?.key,
            versie = informatieObject.versie,
            indicatieGebruiksrecht = informatieObject.indicatieGebruiksrecht,
            canView = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.VIEW, viewPermissions),
            canModify = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.MODIFY, modifyPermissions),
            canDelete = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.DELETE, deletePermissions),
        )
    }

    private fun mapDocumentenApiDocument(
        zaakInformatieObject: ZaakInformatieObject,
        version: DocumentenApiVersion,
        caseDocumentId: UUID,
        viewPermissions: List<Permission>,
        modifyPermissions: List<Permission>,
        deletePermissions: List<Permission>,
    ): DocumentenApiDocumentDto? {
        val pluginConfiguration = getDocumentenApiPluginByInformatieobjectUrl(zaakInformatieObject.informatieobject)
        val plugin = pluginService.createInstance(pluginConfiguration) as DocumentenApiPlugin
        val informatieObject = getInformatieObjectOrNull(plugin, zaakInformatieObject, caseDocumentId) ?: return null
        val trefwoorden = if (version.supportsTrefwoorden) {
            informatieObject.trefwoorden
        } else {
            listOf()
        }
        val zgwDocument = buildZgwDocument(informatieObject, caseDocumentId)
        return DocumentenApiDocumentDto(
            fileId = UUID.fromString(informatieObject.url.path.substringAfterLast("/")),
            pluginConfigurationId = pluginConfiguration.id.id,
            bestandsnaam = informatieObject.bestandsnaam,
            bestandsomvang = informatieObject.bestandsomvang,
            creatiedatum = informatieObject.creatiedatum.atStartOfDay(),
            auteur = informatieObject.auteur,
            titel = informatieObject.titel,
            status = informatieObject.status?.key,
            taal = informatieObject.taal,
            identificatie = informatieObject.identificatie,
            beschrijving = informatieObject.beschrijving,
            informatieobjecttype = informatieObject.informatieobjecttype,
            informatieobjecttypeOmschrijving = getInformatieobjecttypeOmschrijvingByUri(informatieObject.informatieobjecttype),
            trefwoorden = trefwoorden,
            formaat = informatieObject.formaat,
            verzenddatum = informatieObject.verzenddatum,
            ontvangstdatum = informatieObject.ontvangstdatum,
            vertrouwelijkheidaanduiding = informatieObject.vertrouwelijkheidaanduiding?.key,
            versie = informatieObject.versie,
            indicatieGebruiksrecht = informatieObject.indicatieGebruiksrecht,
            canView = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.VIEW, viewPermissions),
            canModify = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.MODIFY, modifyPermissions),
            canDelete = evaluatePermission(zgwDocument, ZgwDocumentActionProvider.DELETE, deletePermissions),
        )
    }

    private fun getInformatieObjectOrNull(
        plugin: DocumentenApiPlugin,
        zaakInformatieObject: ZaakInformatieObject,
        caseDocumentId: UUID,
    ): DocumentInformatieObject? {
        return try {
            plugin.getInformatieObject(zaakInformatieObject.informatieobject, caseDocumentId)
        } catch (e: HttpClientErrorException) {
            if (e.statusCode == HttpStatus.NOT_FOUND) {
                logger.warn(e) {
                    "Skipping zaakinformatieobject '${zaakInformatieObject.url}' of case '$caseDocumentId': " +
                        "informatieobject '${zaakInformatieObject.informatieobject}' was not found in the Documenten API"
                }
                null
            } else if (e.statusCode == HttpStatus.FORBIDDEN) {
                logger.warn(e) {
                    "Skipping zaakinformatieobject '${zaakInformatieObject.url}' of case '$caseDocumentId': " +
                        "GZAC is not authorized to view informatieobject '${zaakInformatieObject.informatieobject}' " +
                        "in the Documenten API"
                }
                null
            } else {
                throw e
            }
        }
    }

    private fun prefetchDocumentPermissions(): Triple<List<Permission>, List<Permission>, List<Permission>> {
        val userRoles = SecurityUtils.getCurrentUserRoles()
        val viewPermissions = authorizationService.getPermissions(ZgwDocument::class.java, ZgwDocumentActionProvider.VIEW)
            .filter { it.role.key in userRoles }
        val modifyPermissions = authorizationService.getPermissions(ZgwDocument::class.java, ZgwDocumentActionProvider.MODIFY)
            .filter { it.role.key in userRoles }
        val deletePermissions = authorizationService.getPermissions(ZgwDocument::class.java, ZgwDocumentActionProvider.DELETE)
            .filter { it.role.key in userRoles }
        return Triple(viewPermissions, modifyPermissions, deletePermissions)
    }

    private fun buildZgwDocument(informatieObject: DocumentInformatieObject, caseDocumentId: UUID): ZgwDocument {
        return ZgwDocument(
            caseDocumentId = caseDocumentId,
            vertrouwelijkheidaanduiding = informatieObject.vertrouwelijkheidaanduiding?.key,
            status = informatieObject.status?.key,
            informatieobjecttypeUrl = informatieObject.informatieobjecttype,
            informatieobjecttypeOmschrijving = getInformatieobjecttypeOmschrijvingByUri(informatieObject.informatieobjecttype),
        )
    }

    private fun evaluatePermission(
        zgwDocument: ZgwDocument,
        action: Action<ZgwDocument>,
        permissions: List<Permission>,
    ): Boolean {
        val request = EntityAuthorizationRequest(ZgwDocument::class.java, action, zgwDocument)
        return authorizationService.hasPermission(request, permissions)
    }

    private fun getInformatieobjecttypeOmschrijvingByUri(uri: String?): String? {
        return uri?.let { catalogiService.getInformatieobjecttype(URI(it))?.omschrijving }
    }

    private fun getDocumentenApiPluginByInformatieobjectUrl(informatieobjectUrl: URI): PluginConfiguration {
        return checkNotNull(
            pluginService.findPluginConfiguration(
                DocumentenApiPlugin::class.java,
                DocumentenApiPlugin.findConfigurationByUrl(informatieobjectUrl)
            )
        ) { "Could not find ${DocumentenApiPlugin::class.simpleName} configuration for informatieobjectUrl: $informatieobjectUrl" }

    }

    fun getZaakByCaseDocumentId(
        @LoggableResource(resourceType = JsonSchemaDocument::class) caseDocumentId: UUID,
    ): ZaakResponse? {
        val url = try {
            zaakUrlProvider.getZaakUrl(caseDocumentId)
        } catch (e: ZaakInstanceLinkNotFoundException) {
            return null
        }
        val plugin = pluginService.createInstance(
            ZakenApiPlugin::class.java,
            ZakenApiPlugin.findConfigurationByUrl(url)
        )

        return plugin?.getZaak(url)
    }

    fun getZaakByDocumentIdOrThrow(
        @LoggableResource(resourceType = JsonSchemaDocument::class) caseDocumentId: UUID,
    ): ZaakResponse {
        val url = zaakUrlProvider.getZaakUrl(caseDocumentId)
        val plugin = pluginService.createInstance(
            ZakenApiPlugin::class.java,
            ZakenApiPlugin.findConfigurationByUrl(url)
        )
            ?: throw IllegalStateException("Missing plugin configuration of type '${ZakenApiPlugin.PLUGIN_KEY}' for url '$url'")
        return plugin.getZaak(url)
    }

    private fun getZakenApiPlugin(zaakUri: URI): ZakenApiPlugin {
        return checkNotNull(
            pluginService.createInstance(
                ZakenApiPlugin::class.java,
                ZakenApiPlugin.findConfigurationByUrl(zaakUri)
            )
        ) { "Could not find ${ZakenApiPlugin::class.simpleName} configuration for zaak with url: $zaakUri" }
    }

    fun deleteInformatieObject(pluginConfigurationId: String, caseDocumentId: UUID, documentId: String) {

        val (documentenApiPlugin, informatieobjectUrl) = getVerifiedInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
        documentenApiService.deleteInformatieObject(documentenApiPlugin, caseDocumentId, informatieobjectUrl)
    }

    fun modifyInformatieObject(
        pluginConfigurationId: String,
        caseDocumentId: UUID,
        documentId: String,
        modifyDocumentRequest: ModifyDocumentRequest,
    ): RelatedFile? {
        getVerifiedInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
        return documentenApiService.modifyInformatieObject(
            pluginConfigurationId,
            caseDocumentId,
            documentId,
            modifyDocumentRequest
        )
    }

    /**
     * Asserts that the given document is related to the given case, throwing when it is not.
     * Use this from read/download paths (e.g. document preview) that would otherwise serve
     * document content without verifying the case-document linkage.
     */
    fun verifyInformatieObjectRelatedToCase(
        pluginConfigurationId: String,
        caseDocumentId: UUID,
        documentId: String,
    ) {
        getVerifiedInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
    }

    private fun getVerifiedInformatieObject(
        pluginConfigurationId: String,
        caseDocumentId: UUID,
        documentId: String,
    ): Pair<DocumentenApiPlugin, URI> {
        requireCaseViewPermission(caseDocumentId)
        val owner = getDocumentsOwner(caseDocumentId)
        if (owner.kind == CaseDocumentsOwner.Kind.OBJECT) {
            val documentenApiPlugin = pluginService.createInstance(
                PluginConfigurationId.existingId(UUID.fromString(pluginConfigurationId))
            ) as DocumentenApiPlugin
            val informatieobjectUrl = documentenApiPlugin.createInformatieObjectUrl(documentId)
            if (!documentenApiPlugin.supportsObjectInformatieObjecten() ||
                documentenApiPlugin.getObjectInformatieObjecten(owner.url, informatieobjectUrl).isEmpty()
            ) {
                throw InformatieObjectNotRelatedToCaseException("InformatieObject is not related to the object of this case")
            }
            return Pair(documentenApiPlugin, informatieobjectUrl)
        }
        val zaakUrl = owner.url
        val zakenApiPlugin = getZakenApiPlugin(zaakUrl)

        val documentenApiPlugin = pluginService.createInstance(
            PluginConfigurationId.existingId(UUID.fromString(pluginConfigurationId))
        ) as DocumentenApiPlugin

        val informatieobjectUrl = documentenApiPlugin.createInformatieObjectUrl(documentId)

        val zaakInformatieObject = zakenApiPlugin.getZaakInformatieObject(
            caseDocumentId,
            zaakUrl,
            informatieobjectUrl
        )

        if (zaakInformatieObject == null) {
            throw InformatieObjectNotRelatedToCaseException("InformatieObject is not related to this Zaak")
        }

        return Pair(documentenApiPlugin, informatieobjectUrl)
    }

    /**
     * What the documents of case [caseDocumentId] are linked to: its zaak, or, for a case without
     * a zaak, the object a [CaseDocumentsOwnerResolver] names. Without either the case has no
     * documents to show, which fails as it always has: [ZaakInstanceLinkNotFoundException].
     */
    private fun getDocumentsOwner(caseDocumentId: UUID): CaseDocumentsOwner {
        val zaakUrl = try {
            zaakUrlProvider.getZaakUrl(caseDocumentId)
        } catch (e: ZaakInstanceLinkNotFoundException) {
            return caseDocumentsOwnerResolvers.resolveOwner(caseDocumentId) ?: throw e
        }
        return CaseDocumentsOwner(zaakUrl, CaseDocumentsOwner.Kind.ZAAK)
    }

    /**
     * The informatieobjecten linked to object [owner], read through the Documenten API plugin of
     * the case's definition (the one its upload process uses), each with the plugin configuration
     * that holds it. Informatieobjecten that are gone are skipped.
     */
    private fun getObjectInformatieObjecten(
        caseDocumentId: UUID,
        owner: CaseDocumentsOwner,
    ): List<Pair<PluginConfiguration, DocumentInformatieObject>> {
        val caseDefinitionName = runWithoutAuthorization { documentService.get(caseDocumentId.toString()).definitionId().name() }
        val (_, plugin) = documentenApiVersionService.getPluginVersion(caseDefinitionName)
        if (plugin == null || !plugin.supportsObjectInformatieObjecten()) {
            logger.warn { "Case '$caseDocumentId' has documents linked to object '${owner.url}', but its case definition has no Documenten API plugin that supports objectinformatieobjecten" }
            return emptyList()
        }
        return plugin.getObjectInformatieObjecten(owner.url).mapNotNull { link ->
            val pluginConfiguration = getDocumentenApiPluginByInformatieobjectUrl(link.informatieobject)
            val linkPlugin = pluginService.createInstance(pluginConfiguration) as DocumentenApiPlugin
            try {
                pluginConfiguration to linkPlugin.getInformatieObject(link.informatieobject, caseDocumentId)
            } catch (e: HttpClientErrorException) {
                if (e.statusCode == HttpStatus.NOT_FOUND) {
                    logger.warn(e) { "Skipping informatieobject '${link.informatieobject}' of object '${owner.url}': it was not found in the Documenten API" }
                    null
                } else {
                    throw e
                }
            }
        }
    }

    fun requireCaseViewPermission(caseDocumentId: UUID) {
        val document = runWithoutAuthorization {
            documentService.findByOrNull(JsonSchemaDocumentId.existingId(caseDocumentId))
        } as JsonSchemaDocument? ?: throw NoSuchElementException("Document with id '$caseDocumentId' not found.")
        authorizationService.requireDocumentPermission(document)
    }

    fun downloadInformatieObject(pluginConfigurationId: String, caseDocumentId: UUID, documentId: String): InputStream {
        getVerifiedInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
        return documentenApiService.downloadInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
    }

    fun getInformatieObject(pluginConfigurationId: String, caseDocumentId: UUID, documentId: String): DocumentInformatieObject {
        getVerifiedInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
        return documentenApiService.getInformatieObject(pluginConfigurationId, caseDocumentId, documentId)
    }

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}