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

import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.AuthorizationRequest
import com.ritense.catalogiapi.service.CatalogiService
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.service.DocumentService
import com.ritense.document.service.JsonSchemaDocumentActionProvider
import com.ritense.documentenapi.DocumentenApiPlugin
import com.ritense.documentenapi.client.DocumentInformatieObject
import com.ritense.documentenapi.domain.DocumentenApiVersion
import com.ritense.documentenapi.service.DocumentenApiService
import com.ritense.documentenapi.service.DocumentenApiVersionService
import com.ritense.documentenapi.service.DocumentenApiVersionService.Companion.MINIMUM_VERSION
import com.ritense.documentenapi.web.rest.dto.DocumentSearchRequest
import com.ritense.documentenapi.web.rest.dto.DocumentenApiDocumentDto
import com.ritense.documentenapi.web.rest.dto.ModifyDocumentRequest
import com.ritense.plugin.domain.PluginConfiguration
import com.ritense.plugin.domain.PluginConfigurationId
import com.ritense.plugin.service.PluginService
import com.ritense.zakenapi.ZaakUrlProvider
import com.ritense.zakenapi.ZakenApiPlugin
import com.ritense.zakenapi.domain.ZaakInformatieObject
import com.ritense.zakenapi.domain.ZaakResponse
import com.ritense.zgw.Rsin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.never
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.client.HttpClientErrorException
import java.io.ByteArrayInputStream
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

class ZaakDocumentServiceTest {

    lateinit var service: ZaakDocumentService
    lateinit var zaakUrlProvider: ZaakUrlProvider
    lateinit var pluginService: PluginService
    lateinit var catalogiService: CatalogiService
    lateinit var documentenApiService: DocumentenApiService
    lateinit var documentenApiVersionService: DocumentenApiVersionService
    lateinit var authorizationService: AuthorizationService
    lateinit var documentService: DocumentService
    lateinit var modifyDocumentRequest: ModifyDocumentRequest

    @BeforeEach
    fun init() {
        zaakUrlProvider = mock()
        pluginService = mock()
        catalogiService = mock()
        documentenApiService = mock()
        documentenApiVersionService = mock()
        authorizationService = mock()
        documentService = mock()
        whenever(authorizationService.hasPermission<Any>(any())).thenReturn(true)
        whenever(documentService.findBy(any())).thenAnswer { Optional.of(mock<JsonSchemaDocument>()) }
        service = ZaakDocumentService(
            zaakUrlProvider,
            pluginService,
            catalogiService,
            documentenApiService,
            documentenApiVersionService,
            authorizationService,
            documentService
        )
    }

    @Test
    fun `should get informatieobjecten for document`() {
        val caseId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseId")
        whenever(zaakUrlProvider.getZaakUrl(caseId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)


        val zaakInformatieObjects = createZaakInformatieObjecten(zaakUrl)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseId, zaakUrl)).thenReturn(
            zaakInformatieObjects
        )

        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(documentenApiPluginConfiguration.id)
            .doReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.getInformatieObject(any<URI>(), any())).doAnswer { answer ->
            val uri = answer.getArgument(0) as URI
            createDocumentInformatieObject(uri)
        }

        val relatedFiles = service.getInformatieObjectenAsRelatedFiles(caseId)

        assertEquals(5, relatedFiles.size)
        relatedFiles.forEachIndexed { index, relatedFile ->
            assertEquals(UUID.fromString("b059092c-9557-431a-9118-97f147903270"), relatedFile.fileId)
            assertEquals(documentenApiPluginConfiguration.id.id, relatedFile.pluginConfigurationId)
            assertEquals("http://localhost/informatieobjecttype", relatedFile.informatieobjecttype)
        }
    }

    @Test
    fun `should skip informatieobjecten that no longer exist in the Documenten API`() {
        val caseId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseId")
        whenever(zaakUrlProvider.getZaakUrl(caseId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)

        val zaakInformatieObjects = createZaakInformatieObjecten(zaakUrl)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseId, zaakUrl)).thenReturn(
            zaakInformatieObjects
        )

        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(documentenApiPluginConfiguration.id)
            .doReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        val missingInformatieobjectUrl = zaakInformatieObjects[2].informatieobject
        whenever(documentenApiPlugin.getInformatieObject(any<URI>(), any())).doAnswer { answer ->
            val uri = answer.getArgument(0) as URI
            if (uri == missingInformatieobjectUrl) {
                throw HttpClientErrorException(HttpStatus.NOT_FOUND, "Not Found")
            }
            createDocumentInformatieObject(uri)
        }

        val relatedFiles = service.getInformatieObjectenAsRelatedFiles(caseId)

        assertEquals(4, relatedFiles.size)
    }

    @Test
    fun `should throw when the Documenten API fails with an error other than not found`() {
        val caseId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseId")
        whenever(zaakUrlProvider.getZaakUrl(caseId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)

        val zaakInformatieObjects = createZaakInformatieObjecten(zaakUrl)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseId, zaakUrl)).thenReturn(
            zaakInformatieObjects
        )

        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(documentenApiPluginConfiguration.id)
            .doReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.getInformatieObject(any<URI>(), any()))
            .doAnswer { throw HttpClientErrorException(HttpStatus.UNAUTHORIZED, "Unauthorized") }

        assertThrows<HttpClientErrorException> {
            service.getInformatieObjectenAsRelatedFiles(caseId)
        }
    }

    @Test
    fun `should skip informatieobjecten the Documenten API forbids access to`() {
        val caseId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseId")
        whenever(zaakUrlProvider.getZaakUrl(caseId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)

        val zaakInformatieObjects = createZaakInformatieObjecten(zaakUrl)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseId, zaakUrl)).thenReturn(
            zaakInformatieObjects
        )

        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(documentenApiPluginConfiguration.id)
            .doReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        val forbiddenInformatieobjectUrl = zaakInformatieObjects[2].informatieobject
        whenever(documentenApiPlugin.getInformatieObject(any<URI>(), any())).doAnswer { answer ->
            val uri = answer.getArgument(0) as URI
            if (uri == forbiddenInformatieobjectUrl) {
                throw HttpClientErrorException(HttpStatus.FORBIDDEN, "Forbidden")
            }
            createDocumentInformatieObject(uri)
        }

        val relatedFiles = service.getInformatieObjectenAsRelatedFiles(caseId)

        assertEquals(4, relatedFiles.size)
    }

    @Test
    fun `should page correctly when the Documenten API forbids access to a document`() {
        val caseId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseId")
        whenever(zaakUrlProvider.getZaakUrl(caseId)).thenReturn(zaakUrl)
        whenever(documentenApiVersionService.getVersionByDocumentId(caseId)).thenReturn(MINIMUM_VERSION)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)

        val zaakInformatieObjects = createZaakInformatieObjecten(zaakUrl, count = 10)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseId, zaakUrl)).thenReturn(
            zaakInformatieObjects
        )

        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(documentenApiPluginConfiguration.id)
            .doReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        val forbiddenInformatieobjectUrl = zaakInformatieObjects[2].informatieobject
        whenever(documentenApiPlugin.getInformatieObject(any<URI>(), any())).doAnswer { answer ->
            val uri = answer.getArgument(0) as URI
            if (uri == forbiddenInformatieobjectUrl) {
                throw HttpClientErrorException(HttpStatus.FORBIDDEN, "Forbidden")
            }
            createDocumentInformatieObject(uri)
        }

        val page = service.getInformatieObjectenAsRelatedFilesPage(
            caseId,
            DocumentSearchRequest(),
            PageRequest.of(0, 10)
        )
        assertEquals(9, page.content.size)
        assertEquals(9, page.totalElements)
    }

    @Test
    fun `should page correctly when missing documents shrink the result set below the page offset`() {
        val caseId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseId")
        whenever(zaakUrlProvider.getZaakUrl(caseId)).thenReturn(zaakUrl)
        whenever(documentenApiVersionService.getVersionByDocumentId(caseId)).thenReturn(MINIMUM_VERSION)
        whenever(authorizationService.hasPermission<Any>(any())).thenReturn(true)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)

        val zaakInformatieObjects = createZaakInformatieObjecten(zaakUrl, count = 10)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseId, zaakUrl)).thenReturn(
            zaakInformatieObjects
        )

        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(documentenApiPluginConfiguration.id)
            .doReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        val missingInformatieobjectUrl = zaakInformatieObjects[2].informatieobject
        whenever(documentenApiPlugin.getInformatieObject(any<URI>(), any())).doAnswer { answer ->
            val uri = answer.getArgument(0) as URI
            if (uri == missingInformatieobjectUrl) {
                throw HttpClientErrorException(HttpStatus.NOT_FOUND, "Not Found")
            }
            createDocumentInformatieObject(uri)
        }

        val firstPage = service.getInformatieObjectenAsRelatedFilesPage(
            caseId,
            DocumentSearchRequest(),
            PageRequest.of(0, 10)
        )
        assertEquals(9, firstPage.content.size)
        assertEquals(9, firstPage.totalElements)

        // 10 zaakinformatieobjecten with 1 missing document leaves 9 results, so the offset of
        // page 2 (10) points past the result set. This used to throw an IllegalArgumentException.
        val secondPage = service.getInformatieObjectenAsRelatedFilesPage(
            caseId,
            DocumentSearchRequest(),
            PageRequest.of(1, 10)
        )
        assertEquals(0, secondPage.content.size)
        assertEquals(9, secondPage.totalElements)
    }

    @Test
    fun `should get zaak by document id`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakId = UUID.randomUUID()
        val zaak = ZaakResponse(
            url = URI("http://localhost/$zaakId"),
            uuid = zaakId,
            bronorganisatie = Rsin("002564440"),
            zaaktype = URI("http://localhost/zaaktype"),
            verantwoordelijkeOrganisatie = Rsin("002564440"),
            startdatum = LocalDate.now()
        )
        doReturn(zaak.url).whenever(zaakUrlProvider).getZaakUrl(caseDocumentId)
        val zakenApiPlugin = mock<ZakenApiPlugin>()
        doReturn(zakenApiPlugin).whenever(pluginService).createInstance(eq(ZakenApiPlugin::class.java), any())
        doReturn(zaak).whenever(zakenApiPlugin).getZaak(zaak.url)

        val result = service.getZaakByCaseDocumentId(caseDocumentId)

        assertEquals(zaak, result)
    }

    @Test
    fun `should get InformatieObjecten Page for zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/$caseDocumentId")
        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val documentSearchRequestCaptor = argumentCaptor<DocumentSearchRequest>()
        val pageable = mock<Pageable>()
        val documentSearchRequest = DocumentSearchRequest()
        val documentInformatieObject = createDocumentInformatieObject(URI("http://localhost/doc/${UUID.randomUUID()}"))
        val resultPage = PageImpl(listOf(documentInformatieObject))

        val pluginConfiguration = mock<PluginConfiguration>()
        whenever(pluginConfiguration.id).thenReturn(PluginConfigurationId(UUID.randomUUID()))
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .thenReturn(pluginConfiguration)

        val version = DocumentenApiVersion("1.5.0-test-1.0.0", listOf("titel"), listOf("titel"), true)
        whenever(documentenApiVersionService.getVersionByDocumentId(caseDocumentId))
            .thenReturn(version)

        whenever(
            authorizationService.hasPermission<Any>(any())
        ).thenReturn(true)
        whenever(
            authorizationService.hasPermission<Any>(any(), any())
        ).thenReturn(true)
        whenever(
            authorizationService.getPermissions(any(), any())
        ).thenReturn(emptyList())

        whenever(
            documentenApiService.getCaseInformatieObjecten(
                any(),
                documentSearchRequestCaptor.capture(),
                any()
            )
        ).thenReturn(resultPage)

        val page = service.getInformatieObjectenAsRelatedFilesPage(caseDocumentId, documentSearchRequest, pageable)

        val expectedPage = resultPage.map { it ->
            DocumentenApiDocumentDto(
                fileId = UUID.fromString(it.url.path.substringAfterLast("/")),
                pluginConfigurationId = pluginConfiguration.id.id,
                bestandsnaam = it.bestandsnaam,
                bestandsomvang = it.bestandsomvang,
                creatiedatum = it.creatiedatum.atStartOfDay(),
                auteur = it.auteur,
                titel = it.titel,
                status = it.status?.key,
                taal = it.taal,
                identificatie = it.identificatie,
                beschrijving = it.beschrijving,
                informatieobjecttype = it.informatieobjecttype,
                informatieobjecttypeOmschrijving = null,
                trefwoorden = it.trefwoorden,
                formaat = it.formaat,
                verzenddatum = it.verzenddatum,
                ontvangstdatum = it.ontvangstdatum,
                vertrouwelijkheidaanduiding = it.vertrouwelijkheidaanduiding?.key,
                versie = it.versie,
                indicatieGebruiksrecht = it.indicatieGebruiksrecht
            )
        }

        assertEquals(expectedPage.content.toString(), page.content.toString())
        assertEquals(expectedPage.totalElements, page.totalElements)
        assertEquals(expectedPage.number, page.number)
        assertEquals(expectedPage.size, page.size)
        // Check if the zaakUrl is set in the DocumentSearchRequest
        assertEquals(zaakUrl, documentSearchRequestCaptor.firstValue.zaakUrl)
    }

    @Test
    fun `should throw when get InformatieObjecten Page for zaak does not support filtering`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/1")
        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val pageable = PageRequest.of(0, 10)
        val documentSearchRequest = DocumentSearchRequest(titel = "The Ritensions")

        whenever(documentenApiVersionService.getVersionByDocumentId(caseDocumentId)).thenReturn(MINIMUM_VERSION)
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(mock<ZakenApiPlugin>())

        val exception = assertThrows<IllegalStateException> {
            service.getInformatieObjectenAsRelatedFilesPage(caseDocumentId, documentSearchRequest, pageable)
        }

        assertEquals("Unsupported filter 'titel' on Documenten API with version 1.0.0", exception.message)
    }

    @Test
    fun `should delete all informatie objecten for zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val documentUrl = URI("http://localhost/zaak/$caseDocumentId")
        val zaakApiPlugin = mock<ZakenApiPlugin>()

        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zaakApiPlugin)
        val doc1 = mock<ZaakInformatieObject>()
        val doc2 = mock<ZaakInformatieObject>()

        whenever(zaakApiPlugin.getZaakInformatieObjecten(caseDocumentId, documentUrl)).thenReturn(listOf(doc1, doc2))

        whenever(doc1.informatieobject).thenReturn(URI("http://localhost/doc/1"))
        whenever(doc2.informatieobject).thenReturn(URI("http://localhost/doc/2"))

        whenever(zaakApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId, URI("http://localhost/doc/1")))
            .thenReturn(listOf(doc1))
        whenever(zaakApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId, URI("http://localhost/doc/2")))
            .thenReturn(listOf(doc2))

        val documentenApiPlugin = mockDocumentenApiPlugin()

        service.deleteRelatedInformatieObjecten(caseDocumentId, documentUrl)

        val zaakDocumentCaptor = argumentCaptor<URI>()
        verify(documentenApiPlugin, times(2)).deleteInformatieObject(eq(caseDocumentId), zaakDocumentCaptor.capture())

        assertEquals(URI("http://localhost/doc/1"), zaakDocumentCaptor.firstValue)
        assertEquals(URI("http://localhost/doc/2"), zaakDocumentCaptor.secondValue)
    }

    @Test
    fun `should only delete the link between informatie object and zaak when the informatie object is linked to multiple zaken`() {
        val caseDocumentId = UUID.randomUUID()
        val documentUrl = URI("http://localhost/zaak/$caseDocumentId")
        val zaakApiPlugin = mock<ZakenApiPlugin>()

        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zaakApiPlugin)
        val doc1 = mock<ZaakInformatieObject>()
        val otherZaakDoc = mock<ZaakInformatieObject>()

        whenever(zaakApiPlugin.getZaakInformatieObjecten(caseDocumentId, documentUrl)).thenReturn(listOf(doc1))

        val doc1Url = URI("http://localhost/doc/1")
        val relationUrl = URI("http://localhost/zaak-informatieobject/1")
        whenever(doc1.informatieobject).thenReturn(doc1Url)
        whenever(doc1.url).thenReturn(relationUrl)

        whenever(zaakApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId, doc1Url))
            .thenReturn(listOf(doc1, otherZaakDoc))

        service.deleteRelatedInformatieObjecten(caseDocumentId, documentUrl)

        verify(documentenApiService, times(0)).deleteInformatieObject(any(), any())
        verify(zaakApiPlugin).deleteZaakInformatieobject(relationUrl, caseDocumentId)
    }

    @Test
    fun `should continue deleting when an informatieobject no longer exists in the Documenten API`() {
        val caseDocumentId = UUID.randomUUID()
        val documentUrl = URI("http://localhost/zaak/$caseDocumentId")
        val zaakApiPlugin = mock<ZakenApiPlugin>()

        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zaakApiPlugin)
        val doc1 = mock<ZaakInformatieObject>()
        val doc2 = mock<ZaakInformatieObject>()

        whenever(zaakApiPlugin.getZaakInformatieObjecten(caseDocumentId, documentUrl)).thenReturn(listOf(doc1, doc2))

        whenever(doc1.informatieobject).thenReturn(URI("http://localhost/doc/1"))
        whenever(doc2.informatieobject).thenReturn(URI("http://localhost/doc/2"))

        whenever(zaakApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId, URI("http://localhost/doc/1")))
            .thenReturn(listOf(doc1))
        whenever(zaakApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId, URI("http://localhost/doc/2")))
            .thenReturn(listOf(doc2))

        val documentenApiPlugin = mockDocumentenApiPlugin()
        doThrow(HttpClientErrorException(HttpStatus.NOT_FOUND, "Not Found"))
            .whenever(documentenApiPlugin).deleteInformatieObject(caseDocumentId, URI("http://localhost/doc/1"))

        service.deleteRelatedInformatieObjecten(caseDocumentId, documentUrl)

        verify(documentenApiPlugin).deleteInformatieObject(caseDocumentId, URI("http://localhost/doc/1"))
        verify(documentenApiPlugin).deleteInformatieObject(caseDocumentId, URI("http://localhost/doc/2"))
    }

    @Test
    fun `should throw when deleting an informatieobject fails with an error other than not found`() {
        val caseDocumentId = UUID.randomUUID()
        val documentUrl = URI("http://localhost/zaak/$caseDocumentId")
        val zaakApiPlugin = mock<ZakenApiPlugin>()

        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zaakApiPlugin)
        val doc1 = mock<ZaakInformatieObject>()

        whenever(zaakApiPlugin.getZaakInformatieObjecten(caseDocumentId, documentUrl)).thenReturn(listOf(doc1))

        whenever(doc1.informatieobject).thenReturn(URI("http://localhost/doc/1"))

        whenever(zaakApiPlugin.getZaakInformatieObjectenByInformatieobjectUrl(caseDocumentId, URI("http://localhost/doc/1")))
            .thenReturn(listOf(doc1))

        val documentenApiPlugin = mockDocumentenApiPlugin()
        doThrow(HttpClientErrorException(HttpStatus.FORBIDDEN, "Forbidden"))
            .whenever(documentenApiPlugin).deleteInformatieObject(caseDocumentId, URI("http://localhost/doc/1"))

        assertThrows<HttpClientErrorException> {
            service.deleteRelatedInformatieObjecten(caseDocumentId, documentUrl)
        }
    }

    private fun mockDocumentenApiPlugin(): DocumentenApiPlugin {
        val documentenApiPluginConfiguration = mock<PluginConfiguration>()
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any()))
            .doReturn(documentenApiPluginConfiguration)
        whenever(pluginService.createInstance(eq(documentenApiPluginConfiguration)))
            .doReturn(documentenApiPlugin)
        return documentenApiPlugin
    }

    private fun createZaakInformatieObjecten(zaakUrl: URI, count: Int = 5): List<ZaakInformatieObject> {
        return IntRange(0, count - 1)
            .map { index ->
                ZaakInformatieObject(
                    url = createUrl(zaakUrl, "/$index/f5abe5c3-a36c-485b-9935-407e69bae231"),
                    uuid = UUID.randomUUID(),
                    informatieobject = createUrl(zaakUrl, "/$index/b059092c-9557-431a-9118-97f147903270"),
                    zaak = zaakUrl,
                    aardRelatieWeergave = "...",
                    registratiedatum = LocalDateTime.now()
                )
            }
    }

    private fun createUrl(baseUrl: URI, path: String): URI {
        return URI("$baseUrl$path")
    }

    private fun createDocumentInformatieObject(uri: URI) = DocumentInformatieObject(
        url = uri,
        bronorganisatie = Rsin("404797441"),
        auteur = "y",
        beginRegistratie = OffsetDateTime.now(),
        creatiedatum = LocalDate.now(),
        taal = "nl",
        titel = "titel",
        versie = 1,
        informatieobjecttype = "http://localhost/informatieobjecttype",
    )

    @Test
    fun `should throw exception when deleting informatieObject that is not related to zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)

        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId))
            .thenReturn(informatieobjectUrl)

        // Return null to indicate no relation exists
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(null)

        val exception = assertThrows<IllegalArgumentException> {
            service.deleteInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }

        assertEquals("InformatieObject is not related to this Zaak", exception.message)
        verify(documentenApiService, times(0)).deleteInformatieObject(any<String>(), any<UUID>(), any<String>())
    }

    @Test
    fun `should throw exception when modifying informatieObject that is not related to zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")
        modifyDocumentRequest = mock()

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)

        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId))
            .thenReturn(informatieobjectUrl)

        // Return null to indicate no relation exists
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(null)

        val exception = assertThrows<IllegalArgumentException> {
            service.modifyInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId, modifyDocumentRequest)
        }

        assertEquals("InformatieObject is not related to this Zaak", exception.message)
        verify(documentenApiService, times(0)).modifyInformatieObject(any<String>(), any(), any<String>(), any())
    }

    @Test
    fun `should not upload new version of informatieObject that is not related to zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)
        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId)).thenReturn(informatieobjectUrl)
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(null)

        val exception = assertThrows<IllegalArgumentException> {
            service.uploadNewVersion(
                pluginConfigurationId.toString(), caseDocumentId, documentId,
                "content".byteInputStream(), "besluit.pdf", 7L, "application/pdf"
            )
        }

        assertEquals("InformatieObject is not related to this Zaak", exception.message)
        verify(documentenApiService, times(0))
            .uploadNewVersion(any(), any(), any(), any(), any(), any(), any())
        verify(documentenApiPlugin, times(0)).uploadNewVersion(any(), any(), any(), any())
    }

    @Test
    fun `should throw exception when downloading informatieObject that is not related to zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)

        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId))
            .thenReturn(informatieobjectUrl)

        // Return null to indicate no relation exists between the document and the zaak
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(null)

        val exception = assertThrows<IllegalArgumentException> {
            service.downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }

        assertEquals("InformatieObject is not related to this Zaak", exception.message)
        verify(documentenApiService, times(0)).downloadInformatieObject(any<String>(), any(), any<String>())
    }

    @Test
    fun `should throw exception when getting informatieObject that is not related to zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)

        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId))
            .thenReturn(informatieobjectUrl)

        // Return null to indicate no relation exists between the document and the zaak
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(null)

        val exception = assertThrows<IllegalArgumentException> {
            service.getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }

        assertEquals("InformatieObject is not related to this Zaak", exception.message)
        verify(documentenApiService, times(0)).getInformatieObject(any<String>(), any(), any<String>())
    }

    @Test
    fun `should download informatieObject when it is related to the zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)

        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId))
            .thenReturn(informatieobjectUrl)

        // A relation exists, so the document legitimately belongs to the zaak
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(createZaakInformatieObject(zaakUrl, informatieobjectUrl))

        val inputStream = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        whenever(documentenApiService.downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId))
            .thenReturn(inputStream)

        val result = service.downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)

        assertEquals(inputStream, result)
        verify(documentenApiService).downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
    }

    @Test
    fun `should get informatieObject when it is related to the zaak`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")

        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .thenReturn(zakenApiPlugin)

        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId))
            .thenReturn(informatieobjectUrl)

        // A relation exists, so the document legitimately belongs to the zaak
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(createZaakInformatieObject(zaakUrl, informatieobjectUrl))

        val documentInformatieObject = createDocumentInformatieObject(informatieobjectUrl)
        whenever(documentenApiService.getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId))
            .thenReturn(documentInformatieObject)

        val result = service.getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)

        assertEquals(documentInformatieObject, result)
        verify(documentenApiService).getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
    }

    @Test
    fun `should skip the informatieobjecten cleanup when the zaak no longer exists in the Zaken API`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseDocumentId, zaakUrl))
            .doAnswer { throw HttpClientErrorException(HttpStatus.NOT_FOUND, "Not Found") }

        service.deleteRelatedInformatieObjecten(caseDocumentId, zaakUrl)

        verify(zakenApiPlugin, times(0)).deleteZaakInformatieobject(any(), any())
    }

    @Test
    fun `should throw when the Zaken API fails with an error other than not found during cleanup`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")

        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any()))
            .doReturn(zakenApiPlugin)
        whenever(zakenApiPlugin.getZaakInformatieObjecten(caseDocumentId, zaakUrl))
            .doAnswer { throw HttpClientErrorException(HttpStatus.FORBIDDEN, "Forbidden") }

        assertThrows<HttpClientErrorException> {
            service.deleteRelatedInformatieObjecten(caseDocumentId, zaakUrl)
        }
    }

    @Test
    fun `should deny file access when the user cannot view the case`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        whenever(
            authorizationService.requirePermission(
                argThat<AuthorizationRequest<JsonSchemaDocument>> {
                    resourceType == JsonSchemaDocument::class.java &&
                        action == JsonSchemaDocumentActionProvider.VIEW
                }
            )
        ).doThrow(AccessDeniedException("Unauthorized"))
        modifyDocumentRequest = mock()

        assertThrows<AccessDeniedException> {
            service.downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }
        assertThrows<AccessDeniedException> {
            service.getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }
        assertThrows<AccessDeniedException> {
            service.modifyInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId, modifyDocumentRequest)
        }
        assertThrows<AccessDeniedException> {
            service.deleteInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }
        assertThrows<AccessDeniedException> {
            service.verifyInformatieObjectRelatedToCase(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }

        verify(zaakUrlProvider, never()).getZaakUrl(any())
        verify(documentenApiService, never()).downloadInformatieObject(any<String>(), any(), any<String>())
        verify(documentenApiService, never()).getInformatieObject(any<String>(), any(), any<String>())
        verify(documentenApiService, never()).modifyInformatieObject(any<String>(), any(), any<String>(), any())
        verify(documentenApiService, never()).deleteInformatieObject(any<String>(), any<UUID>(), any<String>())
    }

    @Test
    fun `should require case view permission when downloading a related informatieObject`() {
        val caseDocumentId = UUID.randomUUID()
        val pluginConfigurationId = UUID.randomUUID()
        val documentId = UUID.randomUUID().toString()
        val zaakUrl = URI("https://example.com/zaken/$caseDocumentId")
        val informatieobjectUrl = URI("https://example.com/enkelvoudiginformatieobjecten/$documentId")
        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)
        val zakenApiPlugin = mock<ZakenApiPlugin>()
        whenever(pluginService.createInstance(eq(ZakenApiPlugin::class.java), any())).thenReturn(zakenApiPlugin)
        val documentenApiPlugin = mock<DocumentenApiPlugin>()
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId)).thenReturn(informatieobjectUrl)
        whenever(zakenApiPlugin.getZaakInformatieObject(caseDocumentId, zaakUrl, informatieobjectUrl))
            .thenReturn(createZaakInformatieObject(zaakUrl, informatieobjectUrl))
        val inputStream = ByteArrayInputStream(byteArrayOf(1))
        whenever(documentenApiService.downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId))
            .thenReturn(inputStream)

        val result = service.downloadInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId)

        assertEquals(inputStream, result)
        verify(authorizationService).requirePermission(
            argThat<AuthorizationRequest<JsonSchemaDocument>> {
                resourceType == JsonSchemaDocument::class.java && action == JsonSchemaDocumentActionProvider.VIEW
            }
        )
    }

    @Test
    fun `should throw when the case document does not exist`() {
        whenever(documentService.findBy(any())).thenReturn(Optional.empty())

        assertThrows<NoSuchElementException> {
            service.downloadInformatieObject(UUID.randomUUID().toString(), UUID.randomUUID(), UUID.randomUUID().toString())
        }
    }

    private fun createZaakInformatieObject(zaakUrl: URI, informatieobjectUrl: URI) = ZaakInformatieObject(
        url = URI("$zaakUrl/zaakinformatieobjecten/${UUID.randomUUID()}"),
        uuid = UUID.randomUUID(),
        informatieobject = informatieobjectUrl,
        zaak = zaakUrl,
        aardRelatieWeergave = "...",
        registratiedatum = LocalDateTime.now()
    )
}