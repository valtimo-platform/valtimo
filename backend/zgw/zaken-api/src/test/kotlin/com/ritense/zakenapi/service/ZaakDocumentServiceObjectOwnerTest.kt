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
import com.ritense.catalogiapi.service.CatalogiService
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.service.DocumentService
import com.ritense.documentenapi.DocumentenApiPlugin
import com.ritense.documentenapi.client.DocumentInformatieObject
import com.ritense.documentenapi.client.ObjectInformatieObject
import com.ritense.documentenapi.domain.DocumentenApiVersion
import com.ritense.documentenapi.owner.CaseDocumentsOwner
import com.ritense.documentenapi.owner.CaseDocumentsOwnerResolver
import com.ritense.documentenapi.service.DocumentenApiService
import com.ritense.documentenapi.service.DocumentenApiVersionService
import com.ritense.documentenapi.web.rest.dto.DocumentSearchRequest
import com.ritense.plugin.domain.PluginConfiguration
import com.ritense.plugin.domain.PluginConfigurationId
import com.ritense.plugin.service.PluginService
import com.ritense.zakenapi.ZaakUrlProvider
import com.ritense.zakenapi.exception.InformatieObjectNotRelatedToCaseException
import com.ritense.zakenapi.link.ZaakInstanceLinkNotFoundException
import com.ritense.zgw.Rsin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import java.net.URI
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Optional
import java.util.UUID

/** The documents of a case without a zaak, linked to the object a [CaseDocumentsOwnerResolver] names. */
class ZaakDocumentServiceObjectOwnerTest {

    private val zaakUrlProvider: ZaakUrlProvider = mock()
    private val pluginService: PluginService = mock()
    private val documentenApiService: DocumentenApiService = mock()
    private val documentenApiVersionService: DocumentenApiVersionService = mock()
    private val authorizationService: AuthorizationService = mock()
    private val documentService: DocumentService = mock()
    private val ownerResolver: CaseDocumentsOwnerResolver = mock()

    private val caseDocumentId = UUID.randomUUID()
    private val planUrl = URI("https://openplan.example.com/api/v1/plannen/1")
    private val objectOwner = CaseDocumentsOwner(planUrl, CaseDocumentsOwner.Kind.OBJECT, "plan")
    private val pluginConfigurationId = UUID.randomUUID()
    private val documentId = UUID.randomUUID().toString()
    private val informatieobjectUrl = URI("https://dmf.example.com/documenten/api/v1/enkelvoudiginformatieobjecten/$documentId")
    private val documentenApiPlugin: DocumentenApiPlugin = mock()

    private lateinit var service: ZaakDocumentService

    @BeforeEach
    fun init() {
        whenever(authorizationService.hasPermission<Any>(any())).thenReturn(true)
        whenever(authorizationService.getPermissions(any(), any())).thenReturn(emptyList())
        whenever(documentService.findBy(any())).thenAnswer { Optional.of(mock<JsonSchemaDocument>()) }
        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenThrow(ZaakInstanceLinkNotFoundException("no zaak"))
        whenever(ownerResolver.resolve(caseDocumentId)).thenReturn(objectOwner)
        whenever(pluginService.createInstance(eq(PluginConfigurationId.existingId(pluginConfigurationId))))
            .thenReturn(documentenApiPlugin)
        whenever(documentenApiPlugin.createInformatieObjectUrl(documentId)).thenReturn(informatieobjectUrl)
        whenever(documentenApiPlugin.supportsObjectInformatieObjecten()).thenReturn(true)
        val pluginConfiguration = mock<PluginConfiguration>()
        whenever(pluginConfiguration.id).thenReturn(PluginConfigurationId(pluginConfigurationId))
        whenever(pluginService.findPluginConfiguration(eq(DocumentenApiPlugin::class.java), any())).thenReturn(pluginConfiguration)
        service = ZaakDocumentService(
            zaakUrlProvider,
            pluginService,
            mock<CatalogiService>(),
            documentenApiService,
            documentenApiVersionService,
            authorizationService,
            documentService,
            listOf(ownerResolver),
        )
    }

    @Test
    fun `lists the documents of the object on a Documenten API with filtering`() {
        val version = DocumentenApiVersion("1.5.0-test", listOf("titel"), listOf("titel"), true, supportsObjectInformatieObjecten = true)
        whenever(documentenApiVersionService.getVersionByDocumentId(caseDocumentId)).thenReturn(version)
        val request = argumentCaptor<DocumentSearchRequest>()
        whenever(documentenApiService.getCaseInformatieObjecten(any(), request.capture(), any()))
            .thenReturn(PageImpl(listOf(informatieObject())))

        val page = service.getInformatieObjectenAsRelatedFilesPage(caseDocumentId, DocumentSearchRequest(), PageRequest.of(0, 10))

        assertEquals(1, page.totalElements)
        assertNull(request.firstValue.zaakUrl)
        assertEquals(planUrl, request.firstValue.objectUrl)
        assertEquals("plan", request.firstValue.objectType)
    }

    @Test
    fun `a case with a zaak keeps the zaak as owner`() {
        val zaakUrl = URI("https://openzaak.example.com/zaken/api/v1/zaken/1")
        doReturn(zaakUrl).whenever(zaakUrlProvider).getZaakUrl(caseDocumentId)
        val version = DocumentenApiVersion("1.5.0-test", listOf("titel"), listOf("titel"), true)
        whenever(documentenApiVersionService.getVersionByDocumentId(caseDocumentId)).thenReturn(version)
        val request = argumentCaptor<DocumentSearchRequest>()
        whenever(documentenApiService.getCaseInformatieObjecten(any(), request.capture(), any())).thenReturn(PageImpl(emptyList()))

        service.getInformatieObjectenAsRelatedFilesPage(caseDocumentId, DocumentSearchRequest(), PageRequest.of(0, 10))

        assertEquals(zaakUrl, request.firstValue.zaakUrl)
        assertNull(request.firstValue.objectUrl)
        verify(ownerResolver, never()).resolve(any())
    }

    @Test
    fun `a case without zaak or object fails as before`() {
        whenever(ownerResolver.resolve(caseDocumentId)).thenReturn(null)

        assertThrows<ZaakInstanceLinkNotFoundException> {
            service.getInformatieObjectenAsRelatedFilesPage(caseDocumentId, DocumentSearchRequest(), PageRequest.of(0, 10))
        }
    }

    @Test
    fun `a document linked to the object of the case can be read, others cannot`() {
        whenever(documentenApiPlugin.getObjectInformatieObjecten(planUrl, informatieobjectUrl))
            .thenReturn(listOf(ObjectInformatieObject(URI("https://dmf.example.com/oio/1"), informatieobjectUrl, planUrl, "plan")))
        whenever(documentenApiService.getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId))
            .thenReturn(informatieObject())

        assertEquals(informatieobjectUrl, service.getInformatieObject(pluginConfigurationId.toString(), caseDocumentId, documentId).url)

        whenever(documentenApiPlugin.getObjectInformatieObjecten(planUrl, informatieobjectUrl)).thenReturn(emptyList())
        assertThrows<InformatieObjectNotRelatedToCaseException> {
            service.verifyInformatieObjectRelatedToCase(pluginConfigurationId.toString(), caseDocumentId, documentId)
        }
    }

    private fun informatieObject() = DocumentInformatieObject(
        url = informatieobjectUrl,
        bronorganisatie = Rsin("404797441"),
        auteur = "GZAC",
        beginRegistratie = OffsetDateTime.now(),
        creatiedatum = LocalDate.now(),
        taal = "nld",
        titel = "Evaluatieverslag",
        versie = 1,
        informatieobjecttype = "https://catalogi.example.com/informatieobjecttypen/1",
    )
}
