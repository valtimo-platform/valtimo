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

package com.ritense.zakenapi

import tools.jackson.databind.JsonNode
import com.ritense.valtimo.contract.json.textOrNull
import com.ritense.valtimo.contract.json.asTextLenient
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.ArrayNode
import tools.jackson.databind.node.ObjectNode
import tools.jackson.databind.node.StringNode
import tools.jackson.module.kotlin.convertValue
import tools.jackson.module.kotlin.readValue
import com.ritense.catalogiapi.CatalogiApiPlugin
import com.ritense.logging.withLoggingContext
import com.ritense.plugin.annotation.Plugin
import com.ritense.plugin.annotation.PluginAction
import com.ritense.plugin.annotation.PluginActionProperty
import com.ritense.plugin.annotation.PluginProperty
import com.ritense.plugin.domain.PluginDependency
import com.ritense.plugin.service.PluginService
import com.ritense.processdocument.helper.GetJsonSchemaDocumentHelper.getJsonSchemaDocumentId
import com.ritense.processlink.domain.ActivityTypeWithEventName.SERVICE_TASK_START
import com.ritense.resource.service.TemporaryResourceStorageService
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.valtimo.contract.validation.Url
import com.ritense.valueresolver.ValueResolverService
import com.ritense.zakenapi.ZakenApiPlugin.Companion.GZAC_BEHANDELAAR_TOELICHTING
import com.ritense.zakenapi.client.LinkDocumentRequest
import com.ritense.zakenapi.client.ZakenApiClient
import com.ritense.zakenapi.domain.AardRelatie
import com.ritense.zakenapi.domain.Archiefstatus
import com.ritense.zakenapi.domain.Betalingsindicatie
import com.ritense.zakenapi.domain.CreateZaakNotitieRequest
import com.ritense.zakenapi.domain.CreateZaakRequest
import com.ritense.zakenapi.domain.CreateZaakResultaatRequest
import com.ritense.zakenapi.domain.CreateZaakStatusRequest
import com.ritense.zakenapi.domain.CreateZaakStatusResponse
import com.ritense.zakenapi.domain.CreateZaakSubstatusRequest
import com.ritense.zakenapi.domain.CreateZaakeigenschapRequest
import com.ritense.zakenapi.domain.Doelgroep
import com.ritense.zakenapi.domain.Geometry
import com.ritense.zakenapi.domain.GeometryType
import com.ritense.zakenapi.domain.Kenmerk
import com.ritense.zakenapi.domain.GetZaakResultatenRequest
import com.ritense.zakenapi.domain.NotitieStatus
import com.ritense.zakenapi.domain.NotitieType
import com.ritense.zakenapi.domain.Opschorting
import com.ritense.zakenapi.domain.Processobject
import com.ritense.zakenapi.domain.PatchZaakNotitieRequest
import com.ritense.zakenapi.domain.PatchZaakRequest
import com.ritense.zakenapi.domain.PutZaakNotitieRequest
import com.ritense.zakenapi.domain.GerelateerdeZaak
import com.ritense.zakenapi.domain.RelevanteZaak
import com.ritense.zakenapi.domain.SearchParameter
import com.ritense.zakenapi.domain.UpdateZaakeigenschapRequest
import com.ritense.zakenapi.domain.Verlenging
import com.ritense.zakenapi.domain.ZaakHersteltermijn
import com.ritense.zakenapi.domain.ZaakInformatieObject
import com.ritense.zakenapi.domain.ZaakInstanceLink
import com.ritense.zakenapi.domain.ZaakInstanceLinkId
import com.ritense.zakenapi.domain.ZaakNotitie
import com.ritense.zakenapi.domain.ZaakNotitieLink
import com.ritense.zakenapi.domain.ZaakNotitieLinkId
import com.ritense.zakenapi.domain.ZaakObject
import com.ritense.zakenapi.domain.ZaakResponse
import com.ritense.zakenapi.domain.ZaakResultaat
import com.ritense.zakenapi.domain.ZaakStatus
import com.ritense.zakenapi.domain.ZaakbesluitResponse
import com.ritense.zakenapi.domain.ZaakeigenschapResponse
import com.ritense.zakenapi.domain.ZaakopschortingRequest
import com.ritense.zakenapi.domain.rol.BetrokkeneType
import com.ritense.zakenapi.domain.rol.Rol
import com.ritense.zakenapi.domain.rol.RolMedewerker
import com.ritense.zakenapi.domain.rol.RolNatuurlijkPersoon
import com.ritense.zakenapi.domain.rol.RolNietNatuurlijkPersoon
import com.ritense.zakenapi.domain.rol.RolOrganisatorischeEenheid
import com.ritense.zakenapi.domain.rol.RolTypeGeneriekeBeschrijving
import com.ritense.zakenapi.domain.rol.RolVestiging
import com.ritense.zakenapi.domain.zaakobjectrequest.ZaakObjectOverigeRequest
import com.ritense.zakenapi.domain.zaakobjectrequest.ZaakObjectRequest
import com.ritense.zakenapi.link.ZaakInstanceLinkNotFoundException
import com.ritense.zakenapi.repository.ZaakHersteltermijnRepository
import com.ritense.zakenapi.repository.ZaakInstanceLinkRepository
import com.ritense.zakenapi.repository.ZaakNotitieLinkRepository
import com.ritense.zakenapi.service.ZaakDocumentService
import com.ritense.zgw.domain.Archiefnominatie
import com.ritense.zgw.domain.Vertrouwelijkheid
import com.ritense.zgw.LoggingConstants
import com.ritense.zgw.LoggingConstants.CATALOGI_API
import com.ritense.zgw.LoggingConstants.DOCUMENTEN_API
import com.ritense.zgw.Page
import com.ritense.zgw.Rsin
import io.github.oshai.kotlinlogging.KotlinLogging
import org.operaton.bpm.engine.delegate.DelegateExecution
import org.springframework.data.domain.Pageable
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit.DAYS
import java.util.UUID

@Plugin(
    key = ZakenApiPlugin.PLUGIN_KEY,
    title = "Zaken API",
    description = "Connects to the Zaken API",
    dependencies = [PluginDependency.ZAAK_TYPE_LINK, PluginDependency.ZAAK_INSTANCE_LINK]
)
class ZakenApiPlugin(
    private val client: ZakenApiClient,
    private val zaakUrlProvider: ZaakUrlProvider,
    private val storageService: TemporaryResourceStorageService,
    private val zaakInstanceLinkRepository: ZaakInstanceLinkRepository,
    private val pluginService: PluginService,
    private val zaakHersteltermijnRepository: ZaakHersteltermijnRepository,
    private val zaakDocumentService: ZaakDocumentService,
    private val platformTransactionManager: PlatformTransactionManager,
    private val valueResolverService: ValueResolverService,
    private val objectMapper: ObjectMapper,
    private val zaakNotitieLinkRepository: ZaakNotitieLinkRepository,
    private val caseDocumentResolver: CaseDocumentResolver,
    private val userManagementService: UserManagementService,
) {
    @Url
    @PluginProperty(key = URL_PROPERTY, secret = false)
    lateinit var url: URI

    @PluginProperty(key = "authenticationPluginConfiguration", secret = false)
    lateinit var authenticationPluginConfiguration: ZakenApiAuthentication

    @PluginAction(
        key = "link-document-to-zaak",
        title = "Link Documenten API document to Zaak",
        description = "Stores a link to an existing document in the Documenten API with a Zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun linkDocumentToZaak(
        execution: DelegateExecution,
        @PluginActionProperty documentUrl: String,
        @PluginActionProperty titel: String?,
        @PluginActionProperty beschrijving: String?,
        @PluginActionProperty vernietigingsdatum: String? = null,
        @PluginActionProperty statusUrl: String? = null
    ) {
        withLoggingContext(
            DOCUMENTEN_API.ENKELVOUDIG_INFORMATIE_OBJECT to documentUrl
        ) {
            logger.debug { "Starting to link document with URL '$documentUrl' to zaak" }

            val documentId = execution.getJsonSchemaDocumentId()
            val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)
            val zaakUrl = zaakUrlProvider.getZaakUrl(caseDocumentId)

            if (getZaakInformatieObject( caseDocumentId, zaakUrl, URI(documentUrl)) != null) {
                logger.warn { "Skipping document-zaak-link creation. Link already exists between zaak '$zaakUrl' and document: '$documentUrl'." }
                return
            }

            val request = LinkDocumentRequest(
                informatieobject = documentUrl,
                zaak = zaakUrl.toString(),
                titel = titel,
                beschrijving = beschrijving,
                vernietigingsdatum = vernietigingsdatum,
                status = statusUrl
            )
            client.linkDocument(authenticationPluginConfiguration, caseDocumentId, url, request)
            logger.info { "Document with URL '$documentUrl' linked successfully to zaak with URL '$zaakUrl'" }
        }
    }

    @PluginAction(
        key = "link-uploaded-document-to-zaak",
        title = "Link Uploaded Documenten API document to Zaak",
        description = "Stores a link to an uploaded document in the Documenten API with a Zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun linkUploadedDocumentToZaak(
        execution: DelegateExecution
    ) {
        logger.debug { "Starting to link uploaded document to zaak." }
        val documentUrl = execution.getVariable(DOCUMENT_URL_PROCESS_VAR) as String
        val resourceId = execution.getVariable(RESOURCE_ID_PROCESS_VAR) as String
        val metadata = storageService.getResourceMetadata(resourceId)

        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)
        val zaakUrl = zaakUrlProvider.getZaakUrl(caseDocumentId)

        if (getZaakInformatieObject(caseDocumentId, zaakUrl, URI(documentUrl)) != null) {
            logger.warn { "Skipping document-zaak-link creation. Link already exists between zaak '$zaakUrl' and document: '$documentUrl'." }
            return
        }

        val request = LinkDocumentRequest(
            informatieobject = documentUrl,
            zaak = zaakUrl.toString(),
            titel = metadata["title"] as String?,
            beschrijving = metadata["description"] as String?,
            vernietigingsdatum = null,
            status = null
        )
        client.linkDocument(
            authenticationPluginConfiguration,
            caseDocumentId,
            url,
            request
        )
        logger.info { "Linked uploaded document with URL '$documentUrl' to zaak with URL '$zaakUrl'" }
    }

    @PluginAction(
        key = "get-zaak-informatieobjecten",
        title = "Retrieve informatieobjecten",
        description = "Retrieve informatieobjecten linked to a zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun getZaakInformatieobjecten(
        execution: DelegateExecution,
        @PluginActionProperty resultProcessVariable: String,
    ) {
        logger.debug { "Fetching informatieobjecten for documentId '${execution.businessKey}'" }
        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)
        val zaakUrl = zaakUrlProvider.getZaakUrl(caseDocumentId)

        withLoggingContext(
            LoggingConstants.ZAKEN_API.ZAAK to zaakUrl.toString()
        ) {
            val relatedFiles = zaakDocumentService.getInformatieObjectenAsRelatedFiles(caseDocumentId)
            relatedFiles.let { relatedFile ->
                execution.setVariable(resultProcessVariable,
                    objectMapper.convertValue(relatedFile)
                )
            }

            logger.info { "Retrieved ${relatedFiles.size} informatieobjecten for zaakUrl '$zaakUrl' and caseDocumentId '${caseDocumentId}'" }
        }
    }

    @PluginAction(
        key = "create-zaak",
        title = "Create zaak",
        description = "Creates a zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createZaak(
        execution: DelegateExecution,
        @PluginActionProperty rsin: Rsin,
        @PluginActionProperty zaaktypeUrl: URI,
        @PluginActionProperty identification: String? = null,
        @PluginActionProperty description: String? = null,
        @PluginActionProperty explanation: String? = null,
        @PluginActionProperty registrationDate: String? = null,
        @PluginActionProperty plannedEndDate: String? = null,
        @PluginActionProperty finalDeliveryDate: String? = null,
        @PluginActionProperty publicationDate: String? = null,
        @PluginActionProperty lastOpenedDate: String? = null,
        @PluginActionProperty communicationChannel: String? = null,
        @PluginActionProperty communicationChannelName: String? = null,
        @PluginActionProperty productsAndServices: String? = null,
        @PluginActionProperty confidentiality: String? = null,
        @PluginActionProperty paymentIndication: String? = null,
        @PluginActionProperty lastPaymentDate: String? = null,
        @PluginActionProperty caseGeometryType: String? = null,
        @PluginActionProperty caseGeometryCoordinates: String? = null,
        @PluginActionProperty extensionReason: String? = null,
        @PluginActionProperty extensionDuration: String? = null,
        @PluginActionProperty suspensionIndication: String? = null,
        @PluginActionProperty suspensionReason: String? = null,
        @PluginActionProperty selectionListClass: String? = null,
        @PluginActionProperty mainCase: String? = null,
        @PluginActionProperty relevantOtherCases: String? = null,
        @PluginActionProperty relatedCases: String? = null,
        @PluginActionProperty characteristics: String? = null,
        @PluginActionProperty archiveNomination: String? = null,
        @PluginActionProperty archiveStatus: String? = null,
        @PluginActionProperty archiveActionDate: String? = null,
        @PluginActionProperty commissioningOrganisation: String? = null,
        @PluginActionProperty processObjectCategory: String? = null,
        @PluginActionProperty startDateRetentionPeriod: String? = null,
        @PluginActionProperty processObjectDateAttribute: String? = null,
        @PluginActionProperty processObjectIdentification: String? = null,
        @PluginActionProperty processObjectObjectType: String? = null,
        @PluginActionProperty processObjectRegistration: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ZAAKTYPE to zaaktypeUrl.toString()
        ) {
            val documentId = execution.getJsonSchemaDocumentId()
            val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)

            createZaak(
                caseDocumentId = caseDocumentId,
                rsin = rsin,
                zaaktypeUrl = zaaktypeUrl,
                identification = identification,
                description = description,
                explanation = explanation,
                registrationDate = registrationDate?.let { LocalDate.parse(it) },
                plannedEndDate = plannedEndDate?.let { LocalDate.parse(it) },
                finalDeliveryDate = finalDeliveryDate?.let { LocalDate.parse(it) },
                publicationDate = publicationDate?.let { LocalDate.parse(it) },
                lastOpenedDate = lastOpenedDate?.let { LocalDateTime.parse(it) },
                communicationChannel = communicationChannel?.let { URI.create(it) },
                communicationChannelName = communicationChannelName,
                productsAndServices = productsAndServices?.let { objectMapper.readValue<List<String>>(it).map { s -> URI.create(s) } },
                confidentiality = confidentiality?.let { Vertrouwelijkheid.fromKey(it) },
                paymentIndication = paymentIndication?.let { Betalingsindicatie.create(it) },
                lastPaymentDate = lastPaymentDate?.let { LocalDate.parse(it) },
                caseGeometry = geometryOrNullFrom(caseGeometryType, caseGeometryCoordinates),
                extension = verlengingOrNullFrom(extensionReason, extensionDuration),
                suspension = opschortingOrNullFrom(suspensionIndication, suspensionReason),
                selectionListClass = selectionListClass?.let { URI.create(it) },
                mainCase = mainCase?.let { URI.create(it) },
                relevantOtherCases = relevantOtherCases?.let { objectMapper.readValue<List<RelevanteZaak>>(it) },
                relatedCases = relatedCases?.let { objectMapper.readValue<List<GerelateerdeZaak>>(it) },
                characteristics = characteristics?.let { objectMapper.readValue<List<Kenmerk>>(it) },
                archiveNomination = archiveNomination?.let { key -> Archiefnominatie.entries.find { it.key == key } },
                archiveStatus = archiveStatus?.let { key -> Archiefstatus.entries.find { it.key == key } },
                archiveActionDate = archiveActionDate?.let { LocalDate.parse(it) },
                commissioningOrganisation = commissioningOrganisation,
                processObjectCategory = processObjectCategory,
                startDateRetentionPeriod = startDateRetentionPeriod?.let { LocalDate.parse(it) },
                processObject = processobjectOrNullFrom(
                    processObjectDateAttribute, processObjectIdentification,
                    processObjectObjectType, processObjectRegistration,
                ),
            )

            logger.info { "Zaak of zaaktype with URL '$zaaktypeUrl' created for document with id '$caseDocumentId'" }
        }
    }

    fun createZaak(
        caseDocumentId: UUID,
        rsin: Rsin,
        zaaktypeUrl: URI,
        identification: String? = null,
        description: String? = null,
        explanation: String? = null,
        registrationDate: LocalDate? = null,
        plannedEndDate: LocalDate? = null,
        finalDeliveryDate: LocalDate? = null,
        publicationDate: LocalDate? = null,
        lastOpenedDate: LocalDateTime? = null,
        communicationChannel: URI? = null,
        communicationChannelName: String? = null,
        productsAndServices: List<URI>? = null,
        confidentiality: Vertrouwelijkheid? = null,
        paymentIndication: Betalingsindicatie? = null,
        lastPaymentDate: LocalDate? = null,
        caseGeometry: Geometry? = null,
        extension: Verlenging? = null,
        suspension: Opschorting? = null,
        selectionListClass: URI? = null,
        mainCase: URI? = null,
        relevantOtherCases: List<RelevanteZaak>? = null,
        relatedCases: List<GerelateerdeZaak>? = null,
        characteristics: List<Kenmerk>? = null,
        archiveNomination: Archiefnominatie? = null,
        archiveStatus: Archiefstatus? = null,
        archiveActionDate: LocalDate? = null,
        commissioningOrganisation: String? = null,
        processObjectCategory: String? = null,
        startDateRetentionPeriod: LocalDate? = null,
        processObject: Processobject? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ZAAKTYPE to zaaktypeUrl.toString(),
            "com.ritense.document.domain.impl.JsonSchemaDocument" to caseDocumentId.toString(),
        ) {
            logger.debug { "Starting creation of zaak of zaaktype with URL '$zaaktypeUrl' for document with id '$caseDocumentId'" }

            val existingZaakUrl = try {
                zaakUrlProvider.getZaakUrl(caseDocumentId)
            } catch (e: ZaakInstanceLinkNotFoundException) {
                null
            }

            if (existingZaakUrl != null) {
                logger.warn { "Skipping zaak creation. Zaak already exists for document with id '$caseDocumentId'. Zaak URL: '$existingZaakUrl'." }
                return
            }

            val startdatum = LocalDate.now()
            val uiterlijkeEinddatumAfdoening =
                finalDeliveryDate ?: calculateUiterlijkeEinddatumAfdoening(zaaktypeUrl, startdatum)

            val zaak = client.createZaak(
                authenticationPluginConfiguration,
                url,
                CreateZaakRequest(
                    identificatie = identification,
                    bronorganisatie = rsin,
                    omschrijving = description,
                    toelichting = explanation,
                    zaaktype = zaaktypeUrl,
                    registratiedatum = registrationDate,
                    verantwoordelijkeOrganisatie = rsin,
                    startdatum = startdatum,
                    einddatumGepland = plannedEndDate,
                    uiterlijkeEinddatumAfdoening = uiterlijkeEinddatumAfdoening,
                    publicatiedatum = publicationDate,
                    laatstGeopend = lastOpenedDate,
                    communicatiekanaal = communicationChannel,
                    communicatiekanaalNaam = communicationChannelName,
                    productenOfDiensten = productsAndServices,
                    vertrouwelijkheidaanduiding = confidentiality,
                    betalingsindicatie = paymentIndication,
                    laatsteBetaaldatum = lastPaymentDate,
                    zaakgeometrie = caseGeometry,
                    verlenging = extension,
                    opschorting = suspension,
                    selectielijstklasse = selectionListClass,
                    hoofdzaak = mainCase,
                    relevanteAndereZaken = relevantOtherCases,
                    gerelateerdeZaken = relatedCases,
                    kenmerken = characteristics,
                    archiefnominatie = archiveNomination,
                    archiefstatus = archiveStatus,
                    archiefactiedatum = archiveActionDate,
                    opdrachtgevendeOrganisatie = commissioningOrganisation,
                    processobjectaard = processObjectCategory,
                    startdatumBewaartermijn = startDateRetentionPeriod,
                    processobject = processObject,
                )
            )

            zaakInstanceLinkRepository.save(
                ZaakInstanceLink(
                    ZaakInstanceLinkId(UUID.randomUUID()),
                    zaak.url,
                    zaak.uuid,
                    caseDocumentId,
                    zaak.zaaktype
                )
            )

            logger.info { "Zaak with URL '${zaak.url}' created successfully for document with id '$caseDocumentId'" }
        }
    }

    @PluginAction(
        key = "patch-zaak",
        title = "Patch zaak",
        description = "Patches a zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun patchZaak(
        execution: DelegateExecution,
        @PluginActionProperty identification: String? = null,
        @PluginActionProperty description: String? = null,
        @PluginActionProperty explanation: String? = null,
        @PluginActionProperty registrationDate: String? = null,
        @PluginActionProperty startDate: String? = null,
        @PluginActionProperty plannedEndDate: String? = null,
        @PluginActionProperty finalDeliveryDate: String? = null,
        @PluginActionProperty publicationDate: String? = null,
        @PluginActionProperty lastOpenedDate: String? = null,
        @PluginActionProperty communicationChannel: String? = null,
        @PluginActionProperty communicationChannelName: String? = null,
        @PluginActionProperty productsAndServices: String? = null,
        @PluginActionProperty confidentiality: String? = null,
        @PluginActionProperty paymentIndication: String? = null,
        @PluginActionProperty lastPaymentDate: String? = null,
        @PluginActionProperty caseGeometryType: String? = null,
        @PluginActionProperty caseGeometryCoordinates: String? = null,
        @PluginActionProperty extensionReason: String? = null,
        @PluginActionProperty extensionDuration: String? = null,
        @PluginActionProperty suspensionIndication: String? = null,
        @PluginActionProperty suspensionReason: String? = null,
        @PluginActionProperty selectionListClass: String? = null,
        @PluginActionProperty mainCase: String? = null,
        @PluginActionProperty relevantOtherCases: String? = null,
        @PluginActionProperty relatedCases: String? = null,
        @PluginActionProperty characteristics: String? = null,
        @PluginActionProperty archiveNomination: String? = null,
        @PluginActionProperty archiveStatus: String? = null,
        @PluginActionProperty archiveActionDate: String? = null,
        @PluginActionProperty commissioningOrganisation: String? = null,
        @PluginActionProperty processObjectCategory: String? = null,
        @PluginActionProperty startDateRetentionPeriod: String? = null,
        @PluginActionProperty processObjectDateAttribute: String? = null,
        @PluginActionProperty processObjectIdentification: String? = null,
        @PluginActionProperty processObjectObjectType: String? = null,
        @PluginActionProperty processObjectRegistration: String? = null,
    ) {
        val documentId = execution.getJsonSchemaDocumentId()

        patchZaak(
            documentId = documentId,
            identification = identification,
            description = description,
            explanation = explanation,
            registrationDate = registrationDate?.let { LocalDate.parse(it) },
            startDate = startDate?.let { LocalDate.parse(it) },
            plannedEndDate = plannedEndDate?.let { LocalDate.parse(it) },
            finalDeliveryDate = finalDeliveryDate?.let { LocalDate.parse(it) },
            publicationDate = publicationDate?.let { LocalDate.parse(it) },
            lastOpenedDate = lastOpenedDate?.let { LocalDateTime.parse(it) },
            communicationChannel = communicationChannel?.let { URI.create(it) },
            communicationChannelName = communicationChannelName,
            productsAndServices = productsAndServices?.let { objectMapper.readValue<List<String>>(it).map { s -> URI.create(s) } },
            confidentiality = confidentiality?.let { Vertrouwelijkheid.fromKey(it) },
            paymentIndication = paymentIndication?.let { Betalingsindicatie.create(it) },
            lastPaymentDate = lastPaymentDate?.let { LocalDate.parse(it) },
            caseGeometry = geometryOrNullFrom(caseGeometryType, caseGeometryCoordinates),
            extension = verlengingOrNullFrom(extensionReason, extensionDuration),
            suspension = opschortingOrNullFrom(suspensionIndication, suspensionReason),
            selectionListClass = selectionListClass?.let { URI.create(it) },
            mainCase = mainCase?.let { URI.create(it) },
            relevantOtherCases = relevantOtherCases?.let { objectMapper.readValue<List<RelevanteZaak>>(it) },
            relatedCases = relatedCases?.let { objectMapper.readValue<List<GerelateerdeZaak>>(it) },
            characteristics = characteristics?.let { objectMapper.readValue<List<Kenmerk>>(it) },
            archiveNomination = archiveNomination?.let { key -> Archiefnominatie.entries.find { it.key == key } },
            archiveStatus = archiveStatus?.let { key -> Archiefstatus.entries.find { it.key == key } },
            archiveActionDate = archiveActionDate?.let { LocalDate.parse(it) },
            commissioningOrganisation = commissioningOrganisation,
            processObjectCategory = processObjectCategory,
            startDateRetentionPeriod = startDateRetentionPeriod?.let { LocalDate.parse(it) },
            processObject = processobjectOrNullFrom(
                processObjectDateAttribute, processObjectIdentification,
                processObjectObjectType, processObjectRegistration,
            ),
        )
    }

    fun patchZaak(
        documentId: UUID,
        identification: String? = null,
        description: String? = null,
        explanation: String? = null,
        registrationDate: LocalDate? = null,
        startDate: LocalDate? = null,
        plannedEndDate: LocalDate? = null,
        finalDeliveryDate: LocalDate? = null,
        publicationDate: LocalDate? = null,
        lastOpenedDate: LocalDateTime? = null,
        communicationChannel: URI? = null,
        communicationChannelName: String? = null,
        productsAndServices: List<URI>? = null,
        confidentiality: Vertrouwelijkheid? = null,
        paymentIndication: Betalingsindicatie? = null,
        lastPaymentDate: LocalDate? = null,
        caseGeometry: Geometry? = null,
        extension: Verlenging? = null,
        suspension: Opschorting? = null,
        selectionListClass: URI? = null,
        mainCase: URI? = null,
        relevantOtherCases: List<RelevanteZaak>? = null,
        relatedCases: List<GerelateerdeZaak>? = null,
        characteristics: List<Kenmerk>? = null,
        archiveNomination: Archiefnominatie? = null,
        archiveStatus: Archiefstatus? = null,
        archiveActionDate: LocalDate? = null,
        commissioningOrganisation: String? = null,
        processObjectCategory: String? = null,
        startDateRetentionPeriod: LocalDate? = null,
        processObject: Processobject? = null,
    ) {
        withLoggingContext(
            "com.ritense.document.domain.impl.JsonSchemaDocument" to documentId.toString(),
        ) {
            logger.debug { "Starting patch of zaak for document with id '$documentId'" }
            val zaakUrl = try {
                zaakUrlProvider.getZaakUrl(documentId)
            } catch (e: ZaakInstanceLinkNotFoundException) {
                logger.warn { "Skipping patch zaak. Zaak does not exist for document with id '$documentId'." }
                return
            }

            val zaak = client.patchZaak(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                zaakUrl = zaakUrl,
                request = PatchZaakRequest(
                    identificatie = identification,
                    omschrijving = description,
                    toelichting = explanation,
                    registratiedatum = registrationDate,
                    startdatum = startDate,
                    einddatumGepland = plannedEndDate,
                    uiterlijkeEinddatumAfdoening = finalDeliveryDate,
                    publicatiedatum = publicationDate,
                    laatstGeopend = lastOpenedDate,
                    communicatiekanaal = communicationChannel,
                    communicatiekanaalNaam = communicationChannelName,
                    productenOfDiensten = productsAndServices,
                    vertrouwelijkheidaanduiding = confidentiality,
                    betalingsindicatie = paymentIndication,
                    laatsteBetaaldatum = lastPaymentDate,
                    zaakgeometrie = caseGeometry,
                    verlenging = extension,
                    opschorting = suspension,
                    selectielijstklasse = selectionListClass,
                    hoofdzaak = mainCase,
                    relevanteAndereZaken = relevantOtherCases,
                    gerelateerdeZaken = relatedCases,
                    kenmerken = characteristics,
                    archiefnominatie = archiveNomination,
                    archiefstatus = archiveStatus,
                    archiefactiedatum = archiveActionDate,
                    opdrachtgevendeOrganisatie = commissioningOrganisation,
                    processobjectaard = processObjectCategory,
                    startdatumBewaartermijn = startDateRetentionPeriod,
                    processobject = processObject,
                )
            )

            logger.info { "Zaak with URL '${zaak.url}' patched successfully for document with id '$documentId''" }
        }
    }

    private fun geometryOrNullFrom(
        geometryType: String?,
        geometryCoordinates: String?
    ): Geometry? =
        if (geometryType != null && geometryCoordinates != null) {
            Geometry(
                type = GeometryType.entries.find { it.key.equals(geometryType, ignoreCase = true) }!!,
                coordinates = objectMapper.readValue(geometryCoordinates)
            )
        } else {
            null
        }

    private fun verlengingOrNullFrom(extensionReason: String?, extensionDuration: String?): Verlenging? {
        if (extensionReason == null && extensionDuration == null) return null
        require(!extensionReason.isNullOrBlank() && !extensionDuration.isNullOrBlank()) {
            "Both extensionReason and extensionDuration must be provided"
        }
        return Verlenging(reden = extensionReason, duur = extensionDuration)
    }

    private fun opschortingOrNullFrom(suspensionIndication: String?, suspensionReason: String?): Opschorting? {
        if (suspensionIndication == null && suspensionReason == null) return null
        require(!suspensionIndication.isNullOrBlank() && !suspensionReason.isNullOrBlank()) {
            "Both suspensionIndication and suspensionReason must be provided"
        }
        require(
            suspensionIndication.equals("true", ignoreCase = true) || suspensionIndication.equals("false", ignoreCase = true)
        ) {
            "suspensionIndication must be either true or false"
        }
        return Opschorting(
            indicatie = suspensionIndication.equals("true", ignoreCase = true),
            reden = suspensionReason
        )
    }

    private fun processobjectOrNullFrom(
        processObjectDateAttribute: String?,
        processObjectIdentification: String?,
        processObjectObjectType: String?,
        processObjectRegistration: String?,
    ): Processobject? =
        if (processObjectDateAttribute != null || processObjectIdentification != null ||
            processObjectObjectType != null || processObjectRegistration != null
        )
            Processobject(
                datumkenmerk = processObjectDateAttribute,
                identificatie = processObjectIdentification,
                objecttype = processObjectObjectType,
                registratie = processObjectRegistration,
            )
        else null

    @PluginAction(
        key = "create-natuurlijk-persoon-zaak-rol",
        title = "Create natuurlijk persoon zaakrol",
        description = "Adds a zaakrol to the zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createNatuurlijkPersoonZaakRol(
        execution: DelegateExecution,
        @PluginActionProperty roltypeUrl: String,
        @PluginActionProperty rolToelichting: String,
        @PluginActionProperty inpBsn: String?,
        @PluginActionProperty anpIdentificatie: String?,
        @PluginActionProperty inpA_nummer: String?,
        @PluginActionProperty beginGeldigheid: LocalDate? = null,
        @PluginActionProperty eindeGeldigheid: LocalDate? = null,
        @PluginActionProperty resultProcessVariable: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ROLTYPE to roltypeUrl,
        ) {
            logger.debug {
                "Creating natuurlijk persoon zaakrol with roltype URL '$roltypeUrl' for " +
                    "document with id '${execution.businessKey}'"
            }

            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

            val rol = client.createZaakRol(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                rol = Rol(
                    zaak = zaakUrl,
                    roltype = URI(roltypeUrl),
                    roltoelichting = rolToelichting,
                    betrokkeneType = BetrokkeneType.NATUURLIJK_PERSOON,
                    betrokkeneIdentificatie = RolNatuurlijkPersoon(
                        inpBsn = inpBsn,
                        anpIdentificatie = anpIdentificatie,
                        inpA_nummer = inpA_nummer
                    ),
                    beginGeldigheid = beginGeldigheid,
                    eindeGeldigheid = eindeGeldigheid
                )
            )

            resultProcessVariable?.let {
                execution.setVariable(it, rol.uuid)
            }

            logger.info {
                "Natuurlijk persoon zaakrol with URL '${rol.url}' created for " +
                    "document with id '$documentId' and zaak with URL '$zaakUrl'."
            }
        }
    }

    @PluginAction(
        key = "create-niet-natuurlijk-persoon-zaak-rol",
        title = "Create niet-natuurlijk persoon zaakrol",
        description = "Adds a zaakrol to the zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createNietNatuurlijkPersoonZaakRol(
        execution: DelegateExecution,
        @PluginActionProperty roltypeUrl: String,
        @PluginActionProperty rolToelichting: String,
        @PluginActionProperty innNnpId: String?,
        @PluginActionProperty annIdentificatie: String?,
        @PluginActionProperty kvkNummer: String? = null,
        @PluginActionProperty vestigingsNummer: String? = null,
        @PluginActionProperty beginGeldigheid: LocalDate? = null,
        @PluginActionProperty eindeGeldigheid: LocalDate? = null,
        @PluginActionProperty resultProcessVariable: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ROLTYPE to roltypeUrl,
        ) {
            logger.debug {
                "Creating niet-natuurlijk persoon zaakrol with roltype URL '$roltypeUrl' for " +
                    "document with id '${execution.businessKey}'"
            }

            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

            val rol = client.createZaakRol(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                rol = Rol(
                    zaak = zaakUrl,
                    roltype = URI(roltypeUrl),
                    roltoelichting = rolToelichting,
                    betrokkeneType = BetrokkeneType.NIET_NATUURLIJK_PERSOON,
                    betrokkeneIdentificatie = RolNietNatuurlijkPersoon(
                        annIdentificatie = annIdentificatie,
                        innNnpId = innNnpId,
                        kvkNummer = kvkNummer,
                        vestigingsNummer = vestigingsNummer
                    ),
                    beginGeldigheid = beginGeldigheid,
                    eindeGeldigheid = eindeGeldigheid
                )
            )

            resultProcessVariable?.let {
                execution.setVariable(it, rol.uuid)
            }

            logger.info {
                "Niet-natuurlijk persoon zaakrol with URL '${rol.url}' created for " +
                    "document with id '$documentId' and " +
                    "zaak with URL '$zaakUrl'."
            }
        }
    }

    @PluginAction(
        key = "create-medewerker-zaak-rol",
        title = "Create medewerker zaakrol",
        description = "Adds a zaakrol of type medewerker to the zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createMedewerkerZaakRol(
        execution: DelegateExecution,
        @PluginActionProperty roltypeUrl: String,
        @PluginActionProperty rolToelichting: String,
        @PluginActionProperty identificatie: String? = null,
        @PluginActionProperty achternaam: String? = null,
        @PluginActionProperty voorletters: String? = null,
        @PluginActionProperty voorvoegselAchternaam: String? = null,
        @PluginActionProperty afwijkendeNaamBetrokkene: String? = null,
        @PluginActionProperty indicatieMachtiging: String? = null,
        @PluginActionProperty beginGeldigheid: LocalDate? = null,
        @PluginActionProperty eindeGeldigheid: LocalDate? = null,
        @PluginActionProperty resultProcessVariable: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ROLTYPE to roltypeUrl,
        ) {
            logger.debug {
                "Creating medewerker zaakrol with roltype URL '$roltypeUrl' for " +
                    "document with id '${execution.businessKey}'"
            }

            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

            val rol = client.createZaakRol(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                rol = Rol(
                    zaak = zaakUrl,
                    roltype = URI(roltypeUrl),
                    roltoelichting = rolToelichting,
                    betrokkeneType = BetrokkeneType.MEDEWERKER,
                    betrokkeneIdentificatie = RolMedewerker(
                        identificatie = identificatie,
                        achternaam = achternaam,
                        voorletters = voorletters,
                        voorvoegselAchternaam = voorvoegselAchternaam
                    ),
                    afwijkendeNaamBetrokkene = afwijkendeNaamBetrokkene,
                    indicatieMachtigingString = indicatieMachtiging,
                    beginGeldigheid = beginGeldigheid,
                    eindeGeldigheid = eindeGeldigheid
                )
            )

            resultProcessVariable?.let {
                execution.setVariable(it, rol.uuid)
            }

            logger.info {
                "Medewerker zaakrol with URL '${rol.url}' created for " +
                    "document with id '$documentId' and " +
                    "zaak with URL '$zaakUrl'."
            }
        }
    }

    @PluginAction(
        key = "create-organisatorische-eenheid-zaak-rol",
        title = "Create organisatorische eenheid zaakrol",
        description = "Adds a zaakrol of type organisatorische eenheid to the zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createOrganisatorischeEenheidZaakRol(
        execution: DelegateExecution,
        @PluginActionProperty roltypeUrl: String,
        @PluginActionProperty rolToelichting: String,
        @PluginActionProperty identificatie: String? = null,
        @PluginActionProperty naam: String? = null,
        @PluginActionProperty isGehuisvestIn: String? = null,
        @PluginActionProperty afwijkendeNaamBetrokkene: String? = null,
        @PluginActionProperty indicatieMachtiging: String? = null,
        @PluginActionProperty beginGeldigheid: LocalDate? = null,
        @PluginActionProperty eindeGeldigheid: LocalDate? = null,
        @PluginActionProperty resultProcessVariable: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ROLTYPE to roltypeUrl,
        ) {
            logger.debug {
                "Creating organisatorische eenheid zaakrol with roltype URL '$roltypeUrl' for " +
                    "document with id '${execution.businessKey}'"
            }

            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

            val rol = client.createZaakRol(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                rol = Rol(
                    zaak = zaakUrl,
                    roltype = URI(roltypeUrl),
                    roltoelichting = rolToelichting,
                    betrokkeneType = BetrokkeneType.ORGANISATORISCHE_EENHEID,
                    betrokkeneIdentificatie = RolOrganisatorischeEenheid(
                        identificatie = identificatie,
                        naam = naam,
                        isGehuisvestIn = isGehuisvestIn
                    ),
                    afwijkendeNaamBetrokkene = afwijkendeNaamBetrokkene,
                    indicatieMachtigingString = indicatieMachtiging,
                    beginGeldigheid = beginGeldigheid,
                    eindeGeldigheid = eindeGeldigheid
                )
            )

            resultProcessVariable?.let {
                execution.setVariable(it, rol.uuid)
            }

            logger.info {
                "Organisatorische eenheid zaakrol with URL '${rol.url}' created for " +
                    "document with id '$documentId' and " +
                    "zaak with URL '$zaakUrl'."
            }
        }
    }

    @PluginAction(
        key = "create-vestiging-zaak-rol",
        title = "Create vestiging zaakrol",
        description = "Adds a zaakrol of type vestiging to the zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createVestigingZaakRol(
        execution: DelegateExecution,
        @PluginActionProperty roltypeUrl: String,
        @PluginActionProperty rolToelichting: String,
        @PluginActionProperty kvkNummer: String? = null,
        @PluginActionProperty vestigingsNummer: String? = null,
        @PluginActionProperty handelsnaam: String? = null,
        @PluginActionProperty beginGeldigheid: LocalDate? = null,
        @PluginActionProperty eindeGeldigheid: LocalDate? = null,
        @PluginActionProperty resultProcessVariable: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.ROLTYPE to roltypeUrl,
        ) {
            logger.debug {
                "Creating vestiging zaakrol with roltype URL '$roltypeUrl' for " +
                    "document with id '${execution.businessKey}'"
            }

            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

            val rol = client.createZaakRol(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                rol = Rol(
                    zaak = zaakUrl,
                    roltype = URI(roltypeUrl),
                    roltoelichting = rolToelichting,
                    betrokkeneType = BetrokkeneType.VESTIGING,
                    betrokkeneIdentificatie = RolVestiging(
                        handelsnaam = handelsnaam?.let { listOf(handelsnaam) },
                        kvkNummer = kvkNummer,
                        vestigingsNummer = vestigingsNummer
                    ),
                    beginGeldigheid = beginGeldigheid,
                    eindeGeldigheid = eindeGeldigheid
                )
            )

            resultProcessVariable?.let {
                execution.setVariable(it, rol.uuid)
            }

            logger.info {
                "Vestiging zaakrol with URL '${rol.url}' created for " +
                    "document with id '$documentId' and " +
                    "zaak with URL '$zaakUrl'."
            }
        }
    }

    @PluginAction(
        key = "delete-zaak-rol",
        title = "Delete vestiging zaakrol",
        description = "Delete a zaakrol from the zaak in the Zaken API",
        activityTypes = [SERVICE_TASK_START]
    )
    fun deleteZaakRol(
        execution: DelegateExecution,
        @PluginActionProperty rolUuid: String,
    ) {
        logger.debug { "Deleting zaakrol with uuid '${rolUuid}' for document with id '${execution.businessKey}'" }
        val documentId = execution.getJsonSchemaDocumentId()
        val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
        client.deleteZaakRol(authenticationPluginConfiguration, url, UUID.fromString(rolUuid))
        logger.info { "Zaakrol with uuid '${rolUuid}' deleted for zaak with URL '$zaakUrl' and document with id '${documentId}'" }

    }

    @PluginAction(
        key = "set-zaakstatus",
        title = "Set zaak status",
        description = "Sets the status of a zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun setZaakStatus(
        execution: DelegateExecution,
        @PluginActionProperty statustypeUrl: URI,
        @PluginActionProperty statustoelichting: String?,
        @PluginActionProperty datumStatusGezet: String? = null,
    ) {
        withLoggingContext(
            CATALOGI_API.STATUSTYPE to statustypeUrl.toString(),
        ) {
            logger.debug { "Setting zaak status with type URL '$statustypeUrl' for document with id '${execution.businessKey}'" }
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
            val convertedDatumStatusGezet = datumStatusGezet?.let {
                ZonedDateTime.parse(datumStatusGezet).toLocalDateTime()
            }

            createZaakStatus(zaakUrl, statustypeUrl, convertedDatumStatusGezet, statustoelichting)
        }
    }

    fun createZaakStatus(
        zaakUrl: URI,
        statustypeUrl: URI,
        datumStatusGezet: LocalDateTime? = null,
        statustoelichting: String? = null,
    ): CreateZaakStatusResponse {
        val status = client.createZaakStatus(
            authenticationPluginConfiguration,
            url,
            CreateZaakStatusRequest(
                zaak = zaakUrl,
                statustype = statustypeUrl,
                datumStatusGezet = datumStatusGezet ?: LocalDateTime.now().minusSeconds(5),
                statustoelichting = statustoelichting,
            )
        )

        logger.info { "Zaak status with type URL '$statustypeUrl' set successfully for zaak with URL '$zaakUrl'" }
        return status
    }

    @PluginAction(
        key = "set-zaak-substatus",
        title = "Sub status zetten",
        description = "Creates a substatus for the (huidige) status of a zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun setZaakSubstatus(
        execution: DelegateExecution,
        @PluginActionProperty omschrijving: String,
        @PluginActionProperty doelgroep: String? = null,
        @PluginActionProperty tijdstip: String? = null,
        @PluginActionProperty statusUrl: String? = null,
        @PluginActionProperty resultProcessVariable: String? = null,
    ) {
        val documentId = execution.getJsonSchemaDocumentId()
        val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

        withLoggingContext(
            LoggingConstants.ZAKEN_API.ZAAK to zaakUrl.toString(),
        ) {
            logger.debug { "Setting zaak substatus for zaak with URL '$zaakUrl' and document with id '$documentId'" }

            val currentStatus = getZaakStatus(zaakUrl)
            val desiredStatustype = statusUrl?.takeIf { it.isNotBlank() }?.let { URI(it) }

            val resolvedStatusUrl = if (desiredStatustype == null) {
                requireNotNull(currentStatus) { "Zaak '$zaakUrl' has no status and no 'statusUrl' was provided" }.url
            } else if (currentStatus != null && currentStatus.statustype == desiredStatustype) {
                currentStatus.url
            } else {
                val existingStatus = getZaakStatussen(zaakUrl)
                    .filter { it.statustype == desiredStatustype }
                    .maxByOrNull { it.datumStatusGezet }

                requireNotNull(existingStatus) {
                    logger.error {
                        "Zaak substatus statusUrl '$desiredStatustype' does not match an existing status for zaak with URL '$zaakUrl'"
                    }
                    "Zaak '$zaakUrl' has no existing status for statustype '$desiredStatustype'"
                }.url
            }

            val convertedTijdstip = tijdstip?.takeIf { it.isNotBlank() }?.let {
                // Normalize to the server's zone instead of dropping the offset, so a tijdstip
                // sent in a different zone (e.g. the frontend's UTC 'Z') isn't read as that wall clock time.
                ZonedDateTime.parse(it).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
            } ?: LocalDateTime.now().minusSeconds(5)

            require(!convertedTijdstip.isAfter(LocalDateTime.now())) {
                logger.error { "Zaak substatus tijdstip '$convertedTijdstip' is in the future for zaak with URL '$zaakUrl'" }
                "Tijdstip '$convertedTijdstip' must be in the past or present"
            }

            val substatus = client.createZaakSubstatus(
                authenticationPluginConfiguration,
                url,
                CreateZaakSubstatusRequest(
                    zaak = zaakUrl,
                    status = resolvedStatusUrl,
                    omschrijving = omschrijving.take(80),
                    tijdstip = convertedTijdstip,
                    doelgroep = Doelgroep.create(doelgroep) ?: Doelgroep.BETROKKENEN,
                )
            )

            resultProcessVariable?.let {
                execution.setVariable(it, substatus.url.toString())
            }

            logger.info { "Zaak substatus with URL '${substatus.url}' created for zaak with URL '$zaakUrl'" }
        }
    }

    @PluginAction(
        key = "create-zaakresultaat",
        title = "Create zaak status",
        description = "Creates a resultaat for a zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createZaakResultaat(
        execution: DelegateExecution,
        @PluginActionProperty resultaattypeUrl: URI,
        @PluginActionProperty toelichting: String?,
    ) {
        withLoggingContext(
            CATALOGI_API.RESULTAATTYPE to resultaattypeUrl.toString(),
        ) {
            logger.debug { "Creating zaak resultaat with type URL '$resultaattypeUrl' for document with id '${execution.businessKey}'" }
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

            val zaakResultaat = client.createZaakResultaat(
                authenticationPluginConfiguration,
                url,
                CreateZaakResultaatRequest(
                    zaak = zaakUrl,
                    resultaattype = resultaattypeUrl,
                    toelichting = toelichting,
                )
            )

            logger.info { "Zaak resultaat with URL '${zaakResultaat.url}' created successfully for document with id '$documentId' and zaak with URL '$zaakUrl'" }
        }
    }

    @PluginAction(
        key = "delete-zaakresultaten",
        title = "Delete zaak resultaten",
        description = "Deletes resultaten for a zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun deleteZaakResultaten(
        execution: DelegateExecution
    ) {
        val documentId = execution.getJsonSchemaDocumentId()
        val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

        withLoggingContext(
            "zaak.url" to zaakUrl.toString(),
            "document.id" to documentId.toString(),
        ) {
            logger.debug { "Deleting all zaak resultaten for document '$documentId' and zaak '$zaakUrl'" }

            // It's only possible for one zaak-resultaat to be linked to a zaak. However, because the api specs allow for multiple results and there's no bulk delete endpoint, we need to page through the results and delete them one by one.
            val resultatenPage = client.getAllZaakResultaten(
                authenticationPluginConfiguration,
                url,
                GetZaakResultatenRequest(
                    zaak = zaakUrl,
                )
            )

            resultatenPage.results.forEach { resultaat ->
                client.deleteZaakResultaat(
                    authenticationPluginConfiguration,
                    url,
                    resultaat.uuid
                )
            }

            logger.info { "Deleted all zaak resultaten for document '$documentId' and zaak '$zaakUrl'" }
        }
    }

    @PluginAction(
        key = "set-zaakopschorting",
        title = "Set case suspension",
        description = "Suspends a case, sets the suspend status to true and adds a duration of time to the planned end date",
        activityTypes = [SERVICE_TASK_START]
    )
    fun setZaakOpschorting(
        execution: DelegateExecution,
        @PluginActionProperty verlengingsduur: String,
        @PluginActionProperty toelichtingVerlenging: String,
        @PluginActionProperty toelichtingOpschorting: String,
    ) {
        logger.debug { "Setting zaak opschorting for document with id '${execution.businessKey}'" }
        val documentId = execution.getJsonSchemaDocumentId()
        val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

        val zaakOpschorting = client.setZaakOpschorting(
            authenticationPluginConfiguration,
            zaakUrl,
            ZaakopschortingRequest(
                verlenging = Verlenging(
                    reden = toelichtingVerlenging,
                    duur = "P$verlengingsduur" + "D"
                ),
                opschorting = Opschorting(
                    indicatie = true,
                    reden = toelichtingOpschorting
                )
            )
        )
        logger.info { "Zaak opschorting with url '${zaakOpschorting.url}' set successfully for zaak with URL '$zaakUrl' and document with id '${documentId}'" }
    }

    @PluginAction(
        key = "start-hersteltermijn",
        title = "Start hersteltermijn",
        description = "Start the recovery period for a case",
        activityTypes = [SERVICE_TASK_START]
    )
    fun startHersteltermijn(
        execution: DelegateExecution,
        @PluginActionProperty maxDurationInDays: Int,
    ) {
        logger.debug { "Setting hersteltermijn for document with id '${execution.businessKey}'" }

        TransactionTemplate(platformTransactionManager).executeWithoutResult {
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
            val startDate = LocalDate.now()
            val hersteltermijn = ZaakHersteltermijn(
                zaakUrl = zaakUrl,
                startDate = startDate,
                maxDurationInDays = maxDurationInDays
            )

            require(zaakHersteltermijnRepository.findByZaakUrlAndEndDateIsNull(zaakUrl) == null) {
                "Hersteltermijn already exists for zaak '$zaakUrl'"
            }

            val zaak = client.getZaak(authenticationPluginConfiguration, zaakUrl)
            val uiterlijkeEinddatumAfdoening = zaak.uiterlijkeEinddatumAfdoening
                ?: calculateUiterlijkeEinddatumAfdoening(zaak.zaaktype, zaak.startdatum)
            require(uiterlijkeEinddatumAfdoening != null) { "No 'uiterlijkeEinddatumAfdoening' available for zaak '$zaakUrl' " }
            require(zaak.opschorting == null || !zaak.opschorting.indicatie) { "Can't start recovery period for a suspended zaak" }

            val patchedZaak = client.patchZaak(
                authenticationPluginConfiguration, url, zaakUrl, PatchZaakRequest(
                    uiterlijkeEinddatumAfdoening = uiterlijkeEinddatumAfdoening.plusDays(maxDurationInDays.toLong()),
                    opschorting = Opschorting(true, "hersteltermijn")
                )
            )

            zaakHersteltermijnRepository.save(hersteltermijn)

            logger.info { "Opschorting because of hersteltermijn set for zaak with URL '${zaak.url}' with updated due date '${patchedZaak.uiterlijkeEinddatumAfdoening}'" }
        }
    }

    @PluginAction(
        key = "end-hersteltermijn",
        title = "End hersteltermijn",
        description = "End the recovery period for a case",
        activityTypes = [SERVICE_TASK_START]
    )
    fun endHersteltermijn(
        execution: DelegateExecution,
    ) {
        logger.debug { "Ending hersteltermijn for document with id '${execution.businessKey}'" }

        TransactionTemplate(platformTransactionManager).executeWithoutResult {
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
            val endDate = LocalDate.now()
            val herseltermijn = zaakHersteltermijnRepository.findByZaakUrlAndEndDateIsNull(zaakUrl)
                ?: throw IllegalStateException("Hersteltermijn doesn't exists for zaak '$zaakUrl'. ")
            val updatedHersteltermijn = herseltermijn.copy(endDate = endDate)

            val zaak = client.getZaak(authenticationPluginConfiguration, zaakUrl)
            if (zaak.uiterlijkeEinddatumAfdoening != null) {
                val newUiterlijkeEinddatumAfdoening = zaak.uiterlijkeEinddatumAfdoening.minusDays(
                    herseltermijn.maxDurationInDays.toLong() - herseltermijn.startDate.until(
                        endDate,
                        DAYS
                    )
                )
                client.patchZaak(
                    authenticationPluginConfiguration, url, zaakUrl, PatchZaakRequest(
                        uiterlijkeEinddatumAfdoening = newUiterlijkeEinddatumAfdoening,
                        opschorting = Opschorting(false, "")
                    )
                )
            }

            zaakHersteltermijnRepository.save(updatedHersteltermijn)

            logger.info { "Hersteltermijn ended for zaak with URL '${zaak.url}' and document with id '${documentId}'" }
        }
    }

    @PluginAction(
        key = "create-zaakeigenschap",
        title = "Create zaakeigenschap",
        description = "Creates a zaakeigenschap",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createZaakeigenschap(
        execution: DelegateExecution,
        @PluginActionProperty eigenschapUrl: URI,
        @PluginActionProperty eigenschapValue: String,
    ) {
        withLoggingContext(
            CATALOGI_API.EIGENSCHAP to eigenschapUrl.toString(),
        ) {
            logger.debug { "Creating zaakeigenschap with URL '$eigenschapUrl' for document with id '${execution.businessKey}'" }
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
            val request = CreateZaakeigenschapRequest(zaakUrl, eigenschapUrl, eigenschapValue)

            client.createZaakeigenschap(authenticationPluginConfiguration, url, request)
            logger.info { "Zaakeigenschap with URL '$eigenschapUrl' created for zaak with URL '$zaakUrl' and document with id '${documentId}'" }
        }
    }

    @PluginAction(
        key = "update-zaakeigenschap",
        title = "Update zaakeigenschap",
        description = "Updates a zaakeigenschap",
        activityTypes = [SERVICE_TASK_START]
    )
    fun updateZaakeigenschap(
        execution: DelegateExecution,
        @PluginActionProperty eigenschapUrl: URI,
        @PluginActionProperty eigenschapValue: String,
    ) {
        withLoggingContext(
            CATALOGI_API.EIGENSCHAP to eigenschapUrl.toString(),
        ) {
            logger.debug { "Updating zaakeigenschap with url '${eigenschapUrl}' for document with id '${execution.businessKey}'" }
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
            val zaakeigenschappen = client.getZaakeigenschappen(authenticationPluginConfiguration, url, zaakUrl)
                .filter { it.eigenschap == eigenschapUrl }
            require(zaakeigenschappen.isNotEmpty()) { "No zaakeigenschap exist for zaak '$zaakUrl' and eigenschap '$eigenschapUrl'" }
            zaakeigenschappen.forEach { zaakeigenschap ->
                if (zaakeigenschap.waarde != eigenschapValue) {
                    val request = UpdateZaakeigenschapRequest(zaakUrl, eigenschapUrl, eigenschapValue)
                    client.updateZaakeigenschap(authenticationPluginConfiguration, url, zaakeigenschap.url, request)
                    logger.info { "Zaakeigenschap with URL '${eigenschapUrl}' updated for zaak with URL '$zaakUrl' and document with id '${documentId}'" }
                }
            }
        }
    }

    @PluginAction(
        key = "delete-zaakeigenschap",
        title = "Delete zaakeigenschap",
        description = "Deletes a zaakeigenschap",
        activityTypes = [SERVICE_TASK_START]
    )
    fun deleteZaakeigenschap(
        execution: DelegateExecution,
        @PluginActionProperty eigenschapUrl: URI,
    ) {
        withLoggingContext(
            CATALOGI_API.EIGENSCHAP to eigenschapUrl.toString(),
        ) {
            logger.debug { "Deleting zaakeigenschap with url '${eigenschapUrl}' for document with id '${execution.businessKey}'" }
            val documentId = execution.getJsonSchemaDocumentId()
            val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)
            client.getZaakeigenschappen(authenticationPluginConfiguration, url, zaakUrl)
                .filter { it.eigenschap == eigenschapUrl }
                .forEach { client.deleteZaakeigenschap(authenticationPluginConfiguration, url, it.url) }
            logger.info { "Zaakeigenschap with URL '${eigenschapUrl}' deleted for zaak with URL '$zaakUrl' and document with id '${documentId}'" }
        }
    }

    @PluginAction(
        key = "relateer-zaken",
        title = "Add a zaak to relevanteAndereZaken",
        description = "This adds the provided (via the action property) zaak to the relevanteAndereZaken of the current zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun relateerZaken(
        execution: DelegateExecution,
        @PluginActionProperty teRelaterenZaakUri: URI,
        @PluginActionProperty aardRelatie: String,
    ) {
        logger.debug { "Making relation between the current zaak and the zaak with URL '$teRelaterenZaakUri'" }
        val documentId = execution.getJsonSchemaDocumentId()
        val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

        addZaakToRelevanteAndereZaken(zaakUrl, teRelaterenZaakUri, aardRelatie)

        logger.info { "Created a relation between the current zaak '$zaakUrl' and the provided zaak '$teRelaterenZaakUri'" }
    }

    private fun addZaakToRelevanteAndereZaken(zaakUrl: URI, teRelaterenZaakUri: URI, aardRelatie: String) {
        logger.trace { "Fetching zaak with URL '$zaakUrl' to determine existing relevanteAndereZaken" }

        val currentZaak = client.getZaak(authenticationPluginConfiguration, zaakUrl)
        val currentRelevanteAndereZaken = currentZaak.relevanteAndereZaken?.toMutableList() ?: mutableListOf()

        if (currentRelevanteAndereZaken.none { relevanteZaak -> relevanteZaak.url == currentZaak.url }) {
            currentRelevanteAndereZaken.add(
                RelevanteZaak(
                    teRelaterenZaakUri,
                    AardRelatie.entries.find { it.key == aardRelatie }!!
                )
            )

            logger.trace { "Sending patch request add the zaak with URL '$teRelaterenZaakUri' to the relevanteAndereZaken of zaak with URL '$zaakUrl'" }
            client.patchZaak(
                authenticationPluginConfiguration, url, zaakUrl, PatchZaakRequest(
                    relevanteAndereZaken = currentRelevanteAndereZaken
                )
            )
        }
    }

    @PluginAction(
        key = "get-zaakbesluiten",
        title = "Get zaakbesluiten",
        description = "This retreives all zaakbesluiten from a zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun getZaakbesluiten(
        execution: DelegateExecution,
        @PluginActionProperty resultProcessVariable: String
    ): List<ZaakbesluitResponse> {
        val documentId = execution.getJsonSchemaDocumentId()
        val zaakUrl = zaakUrlProvider.getZaakUrl(documentId)

        logger.debug { "Retrieving zaakbesluiten from zaak '$zaakUrl' for document '${documentId}'" }

        val zaakbesluiten = client.getZaakbesluiten(authenticationPluginConfiguration, url, zaakUrl)

        resultProcessVariable.let { name ->
            val besluiten = zaakbesluiten.map { it.besluit }
            execution.setVariable(name, besluiten)
        }

        logger.info { "Zaakbesluiten retreived from zaak '$zaakUrl' for document '${documentId}'" }

        return zaakbesluiten
    }

    @PluginAction(
        key = "create-zaak-object",
        title = "Create Zaak Object",
        description = "This creates a Zaak Object for a Zaak.",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createZaakObject(
        execution: DelegateExecution?,
        @PluginActionProperty zaakObjectRequest: ZaakObjectRequest
    ) {
        withLoggingContext(
            LoggingConstants.ZAKEN_API.ZAAK to zaakObjectRequest.zaakUrl.toString(),
            LoggingConstants.ZAKEN_API.OBJECT to zaakObjectRequest.objectUrl.toString()
        ) {
            val resolvedZaakObjectRequest: ZaakObjectRequest = if (execution != null) {
                resolveProperties(zaakObjectRequest, execution)
            } else {
                zaakObjectRequest
            }

            if (execution != null && resolvedZaakObjectRequest.zaakUrl == null) {
                val documentId = execution.getJsonSchemaDocumentId()
                val zaakUrl = try {
                    zaakUrlProvider.getZaakUrl(documentId)
                } catch (e: ZaakInstanceLinkNotFoundException) {
                    null
                }

                if (zaakUrl != null) {
                    resolvedZaakObjectRequest.zaakUrl = zaakUrl
                }
            }

            logger.debug { "Creating zaakobject of type '${resolvedZaakObjectRequest.objectType.value}' with Zaak '${resolvedZaakObjectRequest.zaakUrl}' and Object '${resolvedZaakObjectRequest.objectUrl}'" }

            client.createZaakObject(authenticationPluginConfiguration, url, resolvedZaakObjectRequest)

            logger.info { "Zaakobject with type '${resolvedZaakObjectRequest.objectType.value}', Zaak '${resolvedZaakObjectRequest.zaakUrl}' and Object '${resolvedZaakObjectRequest.objectUrl}' created" }
        }
    }

    private fun resolveProperties(
        zaakObjectRequest: ZaakObjectRequest,
        execution: DelegateExecution
    ): ZaakObjectRequest {
        // Convert object to JsonNode
        val properties = objectMapper.valueToTree<JsonNode>(zaakObjectRequest)

        // Recursively go over all text values and replace them with the value from value resolvers (if applicable)
        resolveProperties(properties, execution)

        // Convert back to object
        return objectMapper.convertValue(properties, ZaakObjectRequest::class.java)
    }

    private fun resolveProperties(node: JsonNode, execution: DelegateExecution) {
        when (node) {
            is ObjectNode -> {
                val fields = node.propertyNames().iterator()
                while (fields.hasNext()) {
                    val field = fields.next()
                    val child = node[field]
                    when {
                        child.isString -> node.replace(field, resolveValueToNode(child, execution))
                        else -> resolveProperties(child, execution)
                    }
                }
            }

            is ArrayNode -> {
                for (i in 0 until node.size()) {
                    val child = node[i]
                    when {
                        child.isString -> node.set(i, resolveValueToNode(child, execution))
                        else -> resolveProperties(child, execution)
                    }
                }
            }
        }
    }

    private fun resolveValueToNode(
        child: JsonNode,
        execution: DelegateExecution
    ): JsonNode {
        val resolvedValues = valueResolverService.resolveValues(
            execution.processInstanceId,
            execution,
            setOf(child.asTextLenient())
        )
        val resolvedValue: JsonNode = if (resolvedValues[child.textOrNull()] != null) {
            StringNode(resolvedValues[child.textOrNull()].toString())
        } else {
            child
        }
        return resolvedValue
    }

    @Deprecated("Use createZaakObject(ZaakObjectRequest) instead")
    fun createZaakObject(
        zaakUrl: URI,
        objectUrl: URI,
        objectTypeOverige: String,
        documentId: UUID
    ) {
        createZaakObject(
            null,
            ZaakObjectOverigeRequest(
                zaakUrl = zaakUrl,
                objectUrl = objectUrl,
                objectTypeOverige = objectTypeOverige
            )
        )
    }

    fun getZaakInformatieObjecten(caseDocumentId: UUID, zaakUrl: URI): List<ZaakInformatieObject> {
        logger.debug { "Fetching zaak informatie objecten for zaak with URL '$zaakUrl'" }
        return client.getZaakInformatieObjecten(
            authentication = authenticationPluginConfiguration,
            caseDocumentId = caseDocumentId,
            baseUrl = url,
            zaakUrl = zaakUrl
        )
    }

    fun getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId: UUID?, informatieobjectUrl: URI): List<ZaakInformatieObject> {
        logger.debug { "Fetching zaak informatie objecten by informatieobject URL '$informatieobjectUrl'" }
        return client.getZaakInformatieObjecten(
            authentication = authenticationPluginConfiguration,
            caseDocumentId,
            baseUrl = url,
            informatieobjectUrl = informatieobjectUrl
        )
    }

    fun getZaakInformatieObject(caseDocumentId: UUID, zaakUrl: URI, informatieobjectUrl: URI): ZaakInformatieObject? {
        logger.debug { "Fetching zaak informatie object by '$zaakUrl' and '$informatieobjectUrl'" }
        val results = client.getZaakInformatieObjecten(
            authentication = authenticationPluginConfiguration,
            caseDocumentId,
            baseUrl = url,
            zaakUrl = zaakUrl,
            informatieobjectUrl = informatieobjectUrl,
        )
        return results.singleOrNull()
    }

    fun getZaakInformatieObjectByUrl(zaakInformatieobjectUrl: URI, caseDocumentId: UUID) =
        client.getZaakInformatieObject(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            zaakInformatieobjectUrl = zaakInformatieobjectUrl,
            caseDocumentId
        )

    fun deleteZaakInformatieobject(zaakInformatieobjectUrl: URI, caseDocumentId: UUID?) {
        logger.debug { "Deleting zaak informatie object for URL '$zaakInformatieobjectUrl'" }
        client.deleteZaakInformatieObject(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            zaakInformatieobjectUrl = zaakInformatieobjectUrl,
            caseDocumentId
        )
        logger.info { "Deleted zaak informatie object with URL '$zaakInformatieobjectUrl'" }
    }

    fun getZaakObjecten(zaakUrl: URI): List<ZaakObject> {
        logger.debug { "Fetching zaak objecten for zaak with URL '$zaakUrl'" }
        var currentPage = 1
        var currentResults: Page<ZaakObject>?
        val results = mutableListOf<ZaakObject>()

        do {
            currentResults = client.getZaakObjecten(
                authenticationPluginConfiguration,
                url,
                zaakUrl,
                currentPage++
            )
            results.addAll(currentResults.results)
        } while (currentResults?.next != null)

        logger.debug { "Fetched ${results.size} zaak objecten for zaak with URL '$zaakUrl'" }
        return results
    }

    fun deleteZaakObject(zaakObjectUrl: URI) {
        logger.debug { "Deleting zaak object for URL '$zaakObjectUrl'" }
        client.deleteZaakObject(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            zaakObjectUrl = zaakObjectUrl
        )
        logger.info { "Deleting zaak object with URL '$zaakObjectUrl'" }
    }

    fun getZaakObject(zaakUrl: URI, objectUrl: URI): ZaakObject? {
        logger.debug { "Fetching zaak object for zaak with URL '$zaakUrl' and object URL '$objectUrl'" }
        val result = client.getZaakObject(
            authenticationPluginConfiguration,
            url,
            zaakUrl,
            objectUrl
        )

        logger.debug { "Fetched zaak object for zaak with URL '$zaakUrl' and object URL '$objectUrl'" }
        return result
    }

    fun getZaakRollen(zaakUrl: URI, omschrijvingGeneriek: RolTypeGeneriekeBeschrijving? = null): List<Rol> {
        logger.debug { "Fetching zaak rollen for zaak with URL '$zaakUrl'" }
        return Page.getAll(100) { page ->
            client.getZaakRollen(
                authenticationPluginConfiguration,
                url, zaakUrl, page, omschrijvingGeneriek
            )
        }
    }

    fun getZaakStatus(zaakUrl: URI): ZaakStatus? {
        logger.debug { "Fetching zaak status for zaak with URL '$zaakUrl'" }
        val zaak = getZaak(zaakUrl)
        return if (zaak.status == null) {
            null
        } else {
            client.getZaakStatus(authenticationPluginConfiguration, zaak.status!!)
        }
    }

    fun getZaakStatussen(zaakUrl: URI): List<ZaakStatus> {
        logger.debug { "Fetching zaak statussen for zaak with URL '$zaakUrl'" }
        return Page.getAll(100) { page ->
            client.getZaakStatussen(
                authenticationPluginConfiguration,
                url, zaakUrl, page
            )
        }
    }

    fun getZaakResultaat(zaakUrl: URI): ZaakResultaat? {
        logger.debug { "Fetching zaak resultaat for zaak with URL '$zaakUrl'" }
        val zaak = getZaak(zaakUrl)
        return if (zaak.resultaat == null) {
            null
        } else {
            client.getZaakResultaat(authenticationPluginConfiguration, zaak.resultaat)
        }
    }

    fun getZaakeigenschappen(zaakUrl: URI): List<ZaakeigenschapResponse> {
        logger.debug { "Fetching zaak eigenschappen for zaak with URL '$zaakUrl'" }
        return client.getZaakeigenschappen(authenticationPluginConfiguration, url, zaakUrl)
    }

    fun getZaakbesluiten(zaakUrl: URI): List<ZaakbesluitResponse> {
        logger.debug { "Fetching zaak besluiten for zaak with URL '$zaakUrl'" }
        return client.getZaakbesluiten(authenticationPluginConfiguration, url, zaakUrl)
    }

    fun getZaak(zaakUrl: URI): ZaakResponse {
        logger.debug { "Fetching zaak for zaak URL '$zaakUrl'" }
        return client.getZaak(authenticationPluginConfiguration, zaakUrl)
    }

    /**
     * Removes every behandelaar rol on the given zaak that was created by GZAC.
     * Identification is done via the [GZAC_BEHANDELAAR_TOELICHTING] marker on `roltoelichting`,
     * so behandelaar rollen created by other systems are left untouched.
     */
    fun removeGzacBehandelaarRollen(zaakUrl: URI) {
        getZaakRollen(zaakUrl, RolTypeGeneriekeBeschrijving.BEHANDELAAR)
            .filter { it.roltoelichting == GZAC_BEHANDELAAR_TOELICHTING }
            .forEach { rol ->
                val rolUuid = rol.uuid
                if (rolUuid == null) {
                    logger.warn { "Existing behandelaar rol on zaak '$zaakUrl' has no uuid. Skipping delete." }
                    return@forEach
                }
                client.deleteZaakRol(authenticationPluginConfiguration, url, rolUuid)
            }
    }

    fun createGzacBehandelaarRol(zaakUrl: URI, roltypeUrl: URI, username: String): Rol {
        return client.createZaakRol(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            rol = buildGzacBehandelaarRol(zaakUrl, roltypeUrl, username),
        )
    }

    fun upsertGzacBehandelaarRol(zaakUrl: URI, roltypeUrl: URI, username: String): Rol {
        val previousRollen = getZaakRollen(zaakUrl, RolTypeGeneriekeBeschrijving.BEHANDELAAR)
            .filter { it.roltoelichting == GZAC_BEHANDELAAR_TOELICHTING }

        val newRol = createGzacBehandelaarRol(zaakUrl, roltypeUrl, username)

        previousRollen.forEach { rol ->
            val rolUuid = rol.uuid
            if (rolUuid == null) {
                logger.warn { "Existing behandelaar rol on zaak '$zaakUrl' has no uuid. Skipping delete." }
                return@forEach
            }
            client.deleteZaakRol(authenticationPluginConfiguration, url, rolUuid)
        }

        return newRol
    }

    private fun buildGzacBehandelaarRol(zaakUrl: URI, roltypeUrl: URI, username: String): Rol {
        val user = userManagementService.findByUsername(username)
        return Rol(
            zaak = zaakUrl,
            roltype = roltypeUrl,
            roltoelichting = GZAC_BEHANDELAAR_TOELICHTING,
            betrokkeneType = BetrokkeneType.MEDEWERKER,
            betrokkeneIdentificatie = RolMedewerker(
                identificatie = username.take(IDENTIFICATIE_MAX_LENGTH),
                achternaam = user?.lastName,
            ),
            beginGeldigheid = LocalDate.now(),
        )
    }

    fun searchZaken(searchParameters: List<SearchParameter>, pageable: Pageable): Page<ZaakResponse> {
        logger.debug { "Searching zaken with query '$searchParameters'" }
        return client.searchZaken(authenticationPluginConfiguration, url, searchParameters, pageable)
    }

    fun deleteZaak(zaakUrl: URI) {
        logger.info { "Deleting zaak for zaak URL '$zaakUrl'" }
        client.deleteZaak(authenticationPluginConfiguration, url, zaakUrl)
    }

    @PluginAction(
        key = "create-zaaknotitie",
        title = "Create zaaknotitie",
        description = "Creates a new Zaaknotitie for the current zaak",
        activityTypes = [SERVICE_TASK_START]
    )
    fun createZaakNotitie(
        execution: DelegateExecution,
        @PluginActionProperty onderwerp: String,
        @PluginActionProperty tekst: String,
        @PluginActionProperty aangemaaktDoor: String? = null,
        @PluginActionProperty notitieType: String? = null,
        @PluginActionProperty status: String? = null,
    ) {
        val documentId = execution.getJsonSchemaDocumentId()
        val caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId)
        val zaakUrl = zaakUrlProvider.getZaakUrl(caseDocumentId)

        createZaakNotitie(
            onderwerp = onderwerp,
            tekst = tekst,
            zaakUrl = zaakUrl,
            aangemaaktDoor = aangemaaktDoor,
            notitieType = notitieTypeFrom(notitieType),
            status = notitieStatusFrom(status)
        ).also { zaakNotitie ->
            zaakNotitieLinkRepository.save(ZaakNotitieLink(
                zaakNotitieLinkId = ZaakNotitieLinkId.newId(UUID.randomUUID()),
                zaakNotitieUrl = zaakNotitie.url,
                documentId = caseDocumentId
            )).also {
                logger.debug { "Created ZaakNotitieLink for " +
                    "zaakNotitieUrl: ${zaakNotitie.url} and"
                    "caseDocumentId: $caseDocumentId"
                }
            }
        }
    }

    fun createZaakNotitie(
        onderwerp: String,
        tekst: String,
        zaakUrl: URI,
        aangemaaktDoor: String? = null,
        notitieType: NotitieType? = null,
        status: NotitieStatus? = null
    ): ZaakNotitie {
        logger.info {
            "Creating Zaaknotitie for Zaak with URL '$zaakUrl'"
        }
        return client.createZaakNotitie(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            request = CreateZaakNotitieRequest(
                onderwerp = onderwerp,
                tekst = tekst,
                gerelateerdAan = zaakUrl,
                aangemaaktDoor = aangemaaktDoor,
                notitieType = notitieType,
                status = status
            )
        ).also {
            logger.info { "Created Zaaknotitie with URL '${it.url}' for Zaak with URL '$zaakUrl'" }
        }
    }

    fun updateZaakNotitie(
        zaakNotitieUrl: URI,
        onderwerp: String,
        tekst: String,
        zaakUrl: URI,
        aangemaaktDoor: String? = null,
        notitieType: NotitieType? = null,
        status: NotitieStatus? = null
    ): ZaakNotitie {
        logger.info {
            "Updating Zaaknotitie with URL '$zaakNotitieUrl' for Zaak with URL '$zaakUrl'"
        }
        return client.updateZaakNotitie(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            notitieUrl = zaakNotitieUrl,
            request = PutZaakNotitieRequest(
                onderwerp = onderwerp,
                tekst = tekst,
                gerelateerdAan = zaakUrl,
                aangemaaktDoor = aangemaaktDoor,
                notitieType = notitieType,
                status = status
            )
        ).also {
            logger.info { "Updated Zaaknotitie with URL '$zaakNotitieUrl'" }
        }
    }

    @PluginAction(
        key = "patch-zaaknotitie",
        title = "Patch zaaknotitie",
        description = "Partially updates an existing Zaaknotitie",
        activityTypes = [SERVICE_TASK_START]
    )
    fun patchZaakNotitie(
        execution: DelegateExecution,
        @PluginActionProperty zaakNotitieUrl: URI,
        @PluginActionProperty onderwerp: String? = null,
        @PluginActionProperty tekst: String? = null,
        @PluginActionProperty aangemaaktDoor: String? = null,
        @PluginActionProperty notitieType: String? = null,
        @PluginActionProperty status: String? = null,
    ) {
        patchZaakNotitie(
            zaakNotitieUrl = zaakNotitieUrl,
            onderwerp = onderwerp,
            tekst = tekst,
            aangemaaktDoor = aangemaaktDoor,
            notitieType = notitieTypeFrom(notitieType),
            status = notitieStatusFrom(status)
        )
    }

    fun patchZaakNotitie(
        zaakNotitieUrl: URI,
        onderwerp: String? = null,
        tekst: String? = null,
        aangemaaktDoor: String? = null,
        notitieType: NotitieType? = null,
        status: NotitieStatus? = null
    ): ZaakNotitie {
        logger.info {
            "Patching Zaaknotitie with URL '$zaakNotitieUrl'"
        }
        return client.patchZaakNotitie(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            notitieUrl = zaakNotitieUrl,
            request = PatchZaakNotitieRequest(
                onderwerp = onderwerp,
                tekst = tekst,
                aangemaaktDoor = aangemaaktDoor,
                notitieType = notitieType,
                status = status
            )
        ).also {
            logger.info { "Patched Zaaknotitie with URL '$zaakNotitieUrl'" }
        }
    }

    fun deleteZaakNotitie(zaakNotitieUrl: URI) {
        logger.debug { "Deleting Zaaknotitie with URL '$zaakNotitieUrl'" }
        return client.deleteZaakNotitie(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            notitieUrl = zaakNotitieUrl
        ).also {
            logger.info { "Deleted Zaaknotitie with URL '$zaakNotitieUrl'" }
        }
    }

    fun getZaakNotitie(zaakNotitieUrl: URI): ZaakNotitie {
        logger.debug { "Fetching Zaaknotitie with URL '$zaakNotitieUrl'" }
        return client.getZaakNotitie(
            authentication = authenticationPluginConfiguration,
            baseUrl = url,
            zaakNotitieUrl = zaakNotitieUrl
        )
    }

    fun getZaakNotities(zaakUrl: URI): List<ZaakNotitie> {
        logger.debug { "Fetching Zaaknotities for Zaak with URL '$zaakUrl'" }
        return Page.getAll(100) { page ->
            client.getZaakNotities(
                authentication = authenticationPluginConfiguration,
                baseUrl = url,
                zaakUrl = zaakUrl,
                page = page
            )
        }
    }

    private fun notitieTypeFrom(value: String?): NotitieType? =
        if (value.isNullOrBlank()) {
            null
        } else {
            NotitieType.entries.single { it.key == value }
        }

    private fun notitieStatusFrom(value: String?): NotitieStatus? =
        if (value.isNullOrBlank()) {
            null
        } else {
            NotitieStatus.entries.single { it.key == value }
        }

    private fun calculateUiterlijkeEinddatumAfdoening(zaaktypeUrl: URI, startdatum: LocalDate): LocalDate? {
        return getCatalogiApiPlugin(zaaktypeUrl)
            ?.getZaaktype(zaaktypeUrl)
            ?.doorlooptijd
            ?.let { doorlooptijd -> startdatum.atStartOfDay() + doorlooptijd }
            ?.toLocalDate()
    }

    private fun getCatalogiApiPlugin(zaakTypeUrl: URI): CatalogiApiPlugin? {
        return pluginService.createInstance(
            CatalogiApiPlugin::class.java,
            CatalogiApiPlugin.findConfigurationByUrl(zaakTypeUrl)
        )
    }

    companion object {
        private val logger = KotlinLogging.logger {}

        const val PLUGIN_KEY = "zakenapi"
        const val URL_PROPERTY = "url"
        const val RESOURCE_ID_PROCESS_VAR = "resourceId"
        const val DOCUMENT_URL_PROCESS_VAR = "documentUrl"

        // Marker stored in roltoelichting so we only delete behandelaar rollen created by GZAC.
        const val GZAC_BEHANDELAAR_TOELICHTING = "GZAC dossier assignee"

        // RolMedewerker.identificatie has a max length of 24 in the OpenZaak API.
        private const val IDENTIFICATIE_MAX_LENGTH = 24

        fun findConfigurationByUrl(url: URI) = { properties: JsonNode ->
            url.toString().startsWith(properties[URL_PROPERTY].stringValue())
        }
    }
}