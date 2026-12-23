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

import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.documentenapi.web.rest.dto.RelatedFileDto
import com.ritense.plugin.service.PluginService
import com.ritense.testutilscommon.transaction.NoOpTransactionManager
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.resource.service.TemporaryResourceStorageService
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.contract.authentication.model.ValtimoUser
import com.ritense.valtimo.contract.json.MapperSingleton
import com.ritense.valueresolver.ValueResolverService
import com.ritense.zakenapi.ZakenApiPlugin.Companion.DOCUMENT_URL_PROCESS_VAR
import com.ritense.zakenapi.ZakenApiPlugin.Companion.RESOURCE_ID_PROCESS_VAR
import com.ritense.zakenapi.client.LinkDocumentRequest
import com.ritense.zakenapi.client.ZakenApiClient
import com.ritense.zakenapi.domain.AardRelatie
import com.ritense.zakenapi.domain.Archiefstatus
import com.ritense.zakenapi.domain.Betalingsindicatie
import com.ritense.zakenapi.domain.CreateZaakNotitieRequest
import com.ritense.zakenapi.domain.CreateZaakRequest
import com.ritense.zakenapi.domain.CreateZaakResultaatRequest
import com.ritense.zakenapi.domain.CreateZaakStatusRequest
import com.ritense.zakenapi.domain.CreateZaakSubstatusRequest
import com.ritense.zakenapi.domain.CreateZaakSubstatusResponse
import com.ritense.zakenapi.domain.CreateZaakeigenschapRequest
import com.ritense.zakenapi.domain.Doelgroep
import com.ritense.zakenapi.domain.Geometry
import com.ritense.zakenapi.domain.GeometryType
import com.ritense.zakenapi.domain.GerelateerdeZaak
import com.ritense.zakenapi.domain.GetZaakResultatenRequest
import com.ritense.zakenapi.domain.Kenmerk
import com.ritense.zakenapi.domain.NotitieStatus
import com.ritense.zakenapi.domain.NotitieType
import com.ritense.zakenapi.domain.Opschorting
import com.ritense.zakenapi.domain.PatchZaakNotitieRequest
import com.ritense.zakenapi.domain.PatchZaakRequest
import com.ritense.zakenapi.domain.Processobject
import com.ritense.zakenapi.domain.PutZaakNotitieRequest
import com.ritense.zakenapi.domain.RelevanteZaak
import com.ritense.zakenapi.domain.UpdateZaakeigenschapRequest
import com.ritense.zakenapi.domain.Verlenging
import com.ritense.zakenapi.domain.ZaakHersteltermijn
import com.ritense.zakenapi.domain.ZaakInformatieObject
import com.ritense.zakenapi.domain.ZaakInstanceLink
import com.ritense.zakenapi.domain.ZaakNotitie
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
import com.ritense.zakenapi.domain.zaakobjectrequest.ZaakObjectRequest
import com.ritense.zakenapi.repository.ZaakHersteltermijnRepository
import com.ritense.zakenapi.repository.ZaakInstanceLinkRepository
import com.ritense.zakenapi.repository.ZaakNotitieLinkRepository
import com.ritense.zakenapi.service.ZaakDocumentService
import com.ritense.zgw.Page
import com.ritense.zgw.Rsin
import com.ritense.zgw.domain.Archiefnominatie
import com.ritense.zgw.domain.Vertrouwelijkheid
import java.net.URI
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.delegate.DelegateExecution
import org.springframework.security.access.AccessDeniedException
import org.springframework.transaction.PlatformTransactionManager
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal class ZakenApiPluginTest {

    @Test
    fun `should link document to zaak`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(any())).thenReturn(zaakUri())

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.linkDocumentToZaak(
            execution = executionMock,
            documentUrl = documentUrl(),
            titel = "titel",
            beschrijving = "beschrijving",
            vernietigingsdatum = "2025-12-31T23:59:59Z",
            statusUrl = "https://example.com/statustypen/1"
        )

        val captor = argumentCaptor<LinkDocumentRequest>()
        verify(zakenApiClient).linkDocument(any(), any(),any(), captor.capture())

        val request = captor.firstValue
        assertEquals(documentUrl(), request.informatieobject)
        assertEquals(zaakUrl(), request.zaak)
        assertEquals("titel", request.titel)
        assertEquals("beschrijving", request.beschrijving)
        assertEquals("2025-12-31T23:59:59Z", request.vernietigingsdatum)
        assertEquals("https://example.com/statustypen/1", request.status)
    }

    @Test
    fun `should link uploaded document to zaak`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val storageService: TemporaryResourceStorageService = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()
        val documentId = UUID.randomUUID()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(executionMock.getVariable(DOCUMENT_URL_PROCESS_VAR)).thenReturn(documentUrl())
        whenever(executionMock.getVariable(RESOURCE_ID_PROCESS_VAR)).thenReturn("myResourceId")
        whenever(zaakUrlProvider.getZaakUrl(any())).thenReturn(zaakUri())
        whenever(zakenApiClient.linkDocument(any(), any(), any(), any())).thenReturn(mock())
        whenever(storageService.getResourceMetadata("myResourceId")).thenReturn(
            mapOf(
                "title" to "titel",
                "description" to "beschrijving",
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            storageService = storageService,
            authenticationMock = authenticationMock
        )

        plugin.linkUploadedDocumentToZaak(executionMock)

        val captor = argumentCaptor<LinkDocumentRequest>()
        verify(zakenApiClient).linkDocument(any(), any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(documentUrl(), request.informatieobject)
        assertEquals(zaakUrl(), request.zaak)
        assertEquals("titel", request.titel)
        assertEquals("beschrijving", request.beschrijving)
        assertEquals(null, request.vernietigingsdatum)
        assertEquals(null, request.status)
    }

    @Test
    fun `should return list of zaakobjecten`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val resultPage = Page(
            2,
            null,
            null,
            listOf<ZaakObject>(
                mock(),
                mock()
            )
        )

        whenever(
            zakenApiClient.getZaakObjecten(
                authenticationMock,
                zakenApiUri(),
                zaakUri(),
                1
            )
        ).thenReturn(resultPage)

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        val zaakUrl = zaakUri()
        val zaakObjecten = plugin.getZaakObjecten(zaakUrl)

        assertEquals(2, zaakObjecten.size)
    }

    @Test
    fun `should return full list of zaakobjecten when multiple pages are found`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()
        val zaakobjectenUrl = "${zakenApiUrl()}/zaken/api/v1/zaakobjecten"

        val firstResultPage = Page(
            2,
            URI("${zaakobjectenUrl}?page=2"),
            null,
            listOf<ZaakObject>(
                mock(),
                mock()
            )
        )
        val secondResultPage = Page(
            1,
            null,
            URI("${zaakobjectenUrl}?page=1"),
            listOf<ZaakObject>(
                mock()
            )
        )

        whenever(
            zakenApiClient.getZaakObjecten(
                authenticationMock,
                zakenApiUri(),
                zaakUri(),
                1
            )
        ).thenReturn(firstResultPage)
        whenever(
            zakenApiClient.getZaakObjecten(
                authenticationMock,
                zakenApiUri(),
                zaakUri(),
                2
            )
        ).thenReturn(secondResultPage)

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        val zaakUrl = zaakUri()
        val zaakObjecten = plugin.getZaakObjecten(zaakUrl)

        verify(zakenApiClient, times(2)).getZaakObjecten(any(), any(), any(), any())
        assertEquals(3, zaakObjecten.size)
    }

    @Test
    fun `should return full list of zaakrollen when multiple pages are found`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val firstResultPage = Page(
            2,
            URI("${zakenApiUrl()}/zaken/api/v1/rollen?page=2"),
            null,
            listOf<Rol>(
                mock(),
                mock()
            )
        )
        val secondResultPage = Page(
            1,
            null,
            URI("${zakenApiUrl()}/zaken/api/v1/rollen?page=1"),
            listOf<Rol>(
                mock()
            )
        )

        whenever(
            zakenApiClient.getZaakRollen(
                authenticationMock,
                zakenApiUri(),
                zaakUri(),
                1
            )
        ).thenReturn(firstResultPage)
        whenever(
            zakenApiClient.getZaakRollen(
                authenticationMock,
                zakenApiUri(),
                zaakUri(),
                2
            )
        ).thenReturn(secondResultPage)

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        val zaakUrl = zaakUri()
        val zaakRollen = plugin.getZaakRollen(zaakUrl)

        verify(zakenApiClient, times(2)).getZaakRollen(any(), any(), any(), any(), eq(null))
        assertEquals(3, zaakRollen.size)
    }

    @Test
    fun `getZaakeigenschappen should delegate to the client with the plugin's auth and base URL`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()
        val zaakUrl = zaakUri()

        val expected = listOf(
            ZaakeigenschapResponse(
                url = URI("$zaakUrl/zaakeigenschappen/abc"),
                zaak = zaakUrl,
                eigenschap = URI("$zaakUrl/eigenschappen/abc"),
                naam = "naam",
                waarde = "waarde",
            )
        )
        whenever(zakenApiClient.getZaakeigenschappen(authenticationMock, zakenApiUri(), zaakUrl))
            .thenReturn(expected)

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock,
        )

        val result = plugin.getZaakeigenschappen(zaakUrl)

        verify(zakenApiClient).getZaakeigenschappen(authenticationMock, zakenApiUri(), zaakUrl)
        assertEquals(expected, result)
    }

    @Test
    fun `getZaakbesluiten should delegate to the client with the plugin's auth and base URL`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()
        val zaakUrl = zaakUri()

        val expected = listOf(
            ZaakbesluitResponse(
                url = URI("$zaakUrl/zaakbesluiten/xyz"),
                uuid = UUID.randomUUID(),
                besluit = URI("https://openzaak.example.nl/besluiten/api/v1/besluiten/xyz"),
            )
        )
        whenever(zakenApiClient.getZaakbesluiten(authenticationMock, zakenApiUri(), zaakUrl))
            .thenReturn(expected)

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock,
        )

        val result = plugin.getZaakbesluiten(zaakUrl)

        verify(zakenApiClient).getZaakbesluiten(authenticationMock, zakenApiUri(), zaakUrl)
        assertEquals(expected, result)
    }

    @Test
    fun `should create zaakrol for natuurlijk persoon`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createNatuurlijkPersoonZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            inpBsn = "inpBsn",
            anpIdentificatie = "anpIdentificatie",
            inpA_nummer = "inpA_nummer"
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue

        assertEquals(zaakUri(), rol.zaak)
        assertEquals(roltypeUri(), rol.roltype)
        assertEquals("rolToelichting", rol.roltoelichting)

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolNatuurlijkPersoon
        assertEquals("inpBsn", betrokkeneIdentificatie.inpBsn)
        assertEquals("anpIdentificatie", betrokkeneIdentificatie.anpIdentificatie)
        assertEquals("inpA_nummer", betrokkeneIdentificatie.inpA_nummer)
    }

    @Test
    fun `should create zaakrol for niet-natuurlijk persoon`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createNietNatuurlijkPersoonZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            innNnpId = "innNnpId",
            annIdentificatie = "annIdentificatie",
            kvkNummer = "kvkNummer",
            vestigingsNummer = "vestigingsNummer"
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue

        assertEquals(zaakUri(), rol.zaak)
        assertEquals(roltypeUri(), rol.roltype)
        assertEquals("rolToelichting", rol.roltoelichting)

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolNietNatuurlijkPersoon
        assertThat(betrokkeneIdentificatie.annIdentificatie).isEqualTo("annIdentificatie")
        assertThat(betrokkeneIdentificatie.innNnpId).isEqualTo("innNnpId")
        assertThat(betrokkeneIdentificatie.kvkNummer).isNotNull
        assertThat(betrokkeneIdentificatie.kvkNummer).isEqualTo("kvkNummer")
        assertThat(betrokkeneIdentificatie.vestigingsNummer).isNotNull
        assertThat(betrokkeneIdentificatie.vestigingsNummer).isEqualTo("vestigingsNummer")
    }

    @Test
    fun `should create zaakrol for medewerker without voorvoegselAchternaam`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createMedewerkerZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            identificatie = "identificatie",
            achternaam = "achternaam",
            voorletters = "voorletters",
            indicatieMachtiging = "gemachtigde"
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue

        assertThat(rol.zaak).isEqualTo(zaakUri())
        assertThat(rol.roltype).isEqualTo(roltypeUri())
        assertThat(rol.roltoelichting).isEqualTo("rolToelichting")
        assertThat(rol.indicatieMachtiging).isNotNull
        assertThat(rol.indicatieMachtiging!!.key).isEqualTo("gemachtigde")

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolMedewerker
        assertThat(betrokkeneIdentificatie.identificatie).isEqualTo("identificatie")
        assertThat(betrokkeneIdentificatie.achternaam).isEqualTo("achternaam")
        assertThat(betrokkeneIdentificatie.voorletters).isEqualTo("voorletters")
        assertThat(betrokkeneIdentificatie.voorvoegselAchternaam).isNull()
    }

    @Test
    fun `should create zaakrol for medewerker with voorvoegselAchternaam`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createMedewerkerZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            identificatie = "identificatie",
            achternaam = "achternaam",
            voorletters = "voorletters",
            voorvoegselAchternaam = "voorvoegselAchternaam",
            indicatieMachtiging = "gemachtigde"
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue

        assertThat(rol.zaak).isEqualTo(zaakUri())
        assertThat(rol.roltype).isEqualTo(roltypeUri())
        assertThat(rol.roltoelichting).isEqualTo("rolToelichting")
        assertThat(rol.indicatieMachtiging).isNotNull
        assertThat(rol.indicatieMachtiging!!.key).isEqualTo("gemachtigde")

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolMedewerker
        assertThat(betrokkeneIdentificatie.identificatie).isEqualTo("identificatie")
        assertThat(betrokkeneIdentificatie.achternaam).isEqualTo("achternaam")
        assertThat(betrokkeneIdentificatie.voorletters).isEqualTo("voorletters")
        assertThat(betrokkeneIdentificatie.voorvoegselAchternaam).isEqualTo("voorvoegselAchternaam")
    }

    @Test
    fun `should create zaakrol for organisatorische eenheid`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createOrganisatorischeEenheidZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            identificatie = "identificatie",
            naam = "naam",
            isGehuisvestIn = "isGehuisvestIn",
            indicatieMachtiging = "gemachtigde"
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue
        assertThat(rol.zaak).isEqualTo(zaakUri())
        assertThat(rol.roltype).isEqualTo(roltypeUri())
        assertThat(rol.roltoelichting).isEqualTo("rolToelichting")
        assertThat(rol.indicatieMachtiging).isNotNull
        assertThat(rol.indicatieMachtiging!!.key).isEqualTo("gemachtigde")

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolOrganisatorischeEenheid
        assertThat(betrokkeneIdentificatie.identificatie).isEqualTo("identificatie")
        assertThat(betrokkeneIdentificatie.naam).isEqualTo("naam")
        assertThat(betrokkeneIdentificatie.isGehuisvestIn).isEqualTo("isGehuisvestIn")
    }

    @Test
    fun `should create zaakrol for vestiging without handelsnaam`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createVestigingZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            kvkNummer = "kvkNummer",
            vestigingsNummer = "vestigingsNummer",
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue
        assertThat(rol.zaak).isEqualTo(zaakUri())
        assertThat(rol.roltype).isEqualTo(roltypeUri())
        assertThat(rol.roltoelichting).isEqualTo("rolToelichting")

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolVestiging
        assertThat(betrokkeneIdentificatie.handelsnaam).isNull()
        assertThat(betrokkeneIdentificatie.kvkNummer).isEqualTo("kvkNummer")
        assertThat(betrokkeneIdentificatie.vestigingsNummer).isEqualTo("vestigingsNummer")
    }

    @Test
    fun `should create zaakrol for vestiging with handelsnaam`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()

        val plugin = zakenApiPluginAndMocksForZaakRol(
            zakenApiClient = zakenApiClient,
            executionMock = executionMock
        )

        plugin.createVestigingZaakRol(
            execution = executionMock,
            roltypeUrl = roltypeUrl(),
            rolToelichting = "rolToelichting",
            handelsnaam = "handelsnaam",
            kvkNummer = "kvkNummer",
            vestigingsNummer = "vestigingsNummer",
        )

        val rolCaptor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(any(), any(), rolCaptor.capture())

        val rol = rolCaptor.firstValue
        assertThat(rol.zaak).isEqualTo(zaakUri())
        assertThat(rol.roltype).isEqualTo(roltypeUri())
        assertThat(rol.roltoelichting).isEqualTo("rolToelichting")

        val betrokkeneIdentificatie = rol.betrokkeneIdentificatie as RolVestiging
        assertThat(betrokkeneIdentificatie.handelsnaam).isNotNull
        assertThat(betrokkeneIdentificatie.handelsnaam!!.first()).isEqualTo("handelsnaam")
        assertThat(betrokkeneIdentificatie.kvkNummer).isEqualTo("kvkNummer")
        assertThat(betrokkeneIdentificatie.vestigingsNummer).isEqualTo("vestigingsNummer")
    }

    private fun zakenApiPluginAndMocksForZaakRol(
        zakenApiClient: ZakenApiClient,
        executionMock: DelegateExecution
    ): ZakenApiPlugin {
        val zaakUrlProvider: ZaakUrlProvider = mock()

        val documentId = UUID.randomUUID()
        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(any())).thenReturn(zaakUri())

        return zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            zaakUrlProvider = zaakUrlProvider
        )
    }

    @Test
    fun `should create zaak with required properties only`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey)
            .thenReturn(documentId.toString())

        whenever(
            zakenApiClient.createZaak(
                authentication = eq(authenticationMock),
                baseUrl = eq(zakenApiUri()),
                request = any()
            )
        ).thenReturn(
            ZaakResponse(
                url = zaakUri(),
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUrl,
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
            )
        )

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock,
            pluginService = pluginServiceMock(),
        )

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.bronorganisatie).isEqualTo(rsin)
        assertThat(request.zaaktype).isEqualTo(zaaktypeUrl)
        assertThat(request.verantwoordelijkeOrganisatie).isEqualTo(rsin)
        assertThat(request.startdatum).isNotNull()
        assertThat(request.omschrijving).isNull()
        assertThat(request.einddatumGepland).isNull()
        assertThat(request.toelichting).isNull()
        assertThat(request.uiterlijkeEinddatumAfdoening).isNull()
        assertThat(request.communicatiekanaal).isNull()
        assertThat(request.betalingsindicatie).isNull()
        assertThat(request.zaakgeometrie).isNull()
        assertThat(request.hoofdzaak).isNull()
    }

    @Test
    fun `should create zaak with additional properties`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()
        val description = "Omschrijving"
        val plannedEndDate = LocalDate.now().plusDays(10)
        val finalDeliveryDate = null
        val explanation = "Toelichting"
        val communicationChannel = communicationChannel()
        val paymentIndication = Betalingsindicatie.GEDEELTELIJK.key
        val caseGeometryType = GeometryType.POINT.key
        val caseGeometryCoordinates = "[4.932921, 52.370085]"
        val mainCase = zaakUrl("123")

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey)
            .thenReturn(documentId.toString())

        whenever(
            zakenApiClient.createZaak(
                authentication = eq(authenticationMock),
                baseUrl = eq(zakenApiUri()),
                request = any()
            )
        ).thenReturn(
            ZaakResponse(
                url = zaakUri(),
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUrl,
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
            )
        )

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock,
            pluginService = pluginServiceMock(),
        )

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            description = description,
            plannedEndDate = plannedEndDate.toString(),
            finalDeliveryDate = finalDeliveryDate,
            explanation = explanation,
            communicationChannel = communicationChannel,
            paymentIndication = paymentIndication,
            caseGeometryType = caseGeometryType,
            caseGeometryCoordinates = caseGeometryCoordinates,
            mainCase = mainCase
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.bronorganisatie).isEqualTo(rsin)
        assertThat(request.zaaktype).isEqualTo(zaaktypeUrl)
        assertThat(request.verantwoordelijkeOrganisatie).isEqualTo(rsin)
        assertThat(request.startdatum).isNotNull()
        assertThat(request.omschrijving).isEqualTo(description)
        assertThat(request.einddatumGepland).isEqualTo(plannedEndDate)
        assertThat(request.toelichting).isEqualTo(explanation)
        assertThat(request.uiterlijkeEinddatumAfdoening).isNull()
        assertThat(request.communicatiekanaal).isEqualTo(URI.create(communicationChannel))
        assertThat(request.betalingsindicatie).isEqualTo(Betalingsindicatie.GEDEELTELIJK)
        assertThat(request.zaakgeometrie).isEqualTo(Geometry(GeometryType.POINT, listOf(4.932921F, 52.370087F)))
        assertThat(request.hoofdzaak).isEqualTo(URI.create(mainCase))
    }

    @Test
    fun `should create zaak with identification and dates`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()
        val identification = "ZAAK-2026-001"
        val registrationDate = LocalDate.of(2026, 1, 10)
        val publicationDate = LocalDate.of(2026, 1, 15)
        val confidentiality = "intern"
        val lastPaymentDate = LocalDate.of(2026, 3, 1)
        val selectionListClass = "https://example.com/selectielijst/1"

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zakenApiClient.createZaak(authentication = eq(authenticationMock), baseUrl = eq(zakenApiUri()), request = any()))
            .thenReturn(ZaakResponse(url = zaakUri(), uuid = UUID.randomUUID(), zaaktype = zaaktypeUrl, bronorganisatie = rsin, startdatum = LocalDate.now(), verantwoordelijkeOrganisatie = rsin))

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock, pluginService = pluginServiceMock())

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            identification = identification,
            registrationDate = registrationDate.toString(),
            publicationDate = publicationDate.toString(),
            confidentiality = confidentiality,
            lastPaymentDate = lastPaymentDate.toString(),
            selectionListClass = selectionListClass,
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.identificatie).isEqualTo(identification)
        assertThat(request.registratiedatum).isEqualTo(registrationDate)
        assertThat(request.publicatiedatum).isEqualTo(publicationDate)
        assertThat(request.vertrouwelijkheidaanduiding).isEqualTo(Vertrouwelijkheid.INTERN)
        assertThat(request.laatsteBetaaldatum).isEqualTo(lastPaymentDate)
        assertThat(request.selectielijstklasse).isEqualTo(URI.create(selectionListClass))
    }

    @Test
    fun `should create zaak with extension and suspension`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zakenApiClient.createZaak(authentication = eq(authenticationMock), baseUrl = eq(zakenApiUri()), request = any()))
            .thenReturn(ZaakResponse(url = zaakUri(), uuid = UUID.randomUUID(), zaaktype = zaaktypeUrl, bronorganisatie = rsin, startdatum = LocalDate.now(), verantwoordelijkeOrganisatie = rsin))

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock, pluginService = pluginServiceMock())

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            extensionReason = "Reden verlenging",
            extensionDuration = "P14D",
            suspensionIndication = "true",
            suspensionReason = "Reden opschorting",
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.verlenging).isEqualTo(Verlenging(reden = "Reden verlenging", duur = "P14D"))
        assertThat(request.opschorting).isEqualTo(Opschorting(indicatie = true, reden = "Reden opschorting"))
    }

    @Test
    fun `should create zaak with array fields`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()
        val productsAndServicesJson = """["https://example.com/product/1","https://example.com/product/2"]"""
        val characteristicsJson = """[{"kenmerk":"K1","bron":"B1"},{"kenmerk":"K2","bron":"B2"}]"""

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zakenApiClient.createZaak(authentication = eq(authenticationMock), baseUrl = eq(zakenApiUri()), request = any()))
            .thenReturn(ZaakResponse(url = zaakUri(), uuid = UUID.randomUUID(), zaaktype = zaaktypeUrl, bronorganisatie = rsin, startdatum = LocalDate.now(), verantwoordelijkeOrganisatie = rsin))

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock, pluginService = pluginServiceMock())

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            productsAndServices = productsAndServicesJson,
            characteristics = characteristicsJson,
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.productenOfDiensten).containsExactly(
            URI.create("https://example.com/product/1"),
            URI.create("https://example.com/product/2"),
        )
        assertThat(request.kenmerken).containsExactly(
            Kenmerk(kenmerk = "K1", bron = "B1"),
            Kenmerk(kenmerk = "K2", bron = "B2"),
        )
    }

    @Test
    fun `should create zaak with archive properties`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()
        val archiveActionDate = LocalDate.of(2033, 1, 1)
        val startDateRetentionPeriod = LocalDate.of(2026, 1, 1)

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zakenApiClient.createZaak(authentication = eq(authenticationMock), baseUrl = eq(zakenApiUri()), request = any()))
            .thenReturn(ZaakResponse(url = zaakUri(), uuid = UUID.randomUUID(), zaaktype = zaaktypeUrl, bronorganisatie = rsin, startdatum = LocalDate.now(), verantwoordelijkeOrganisatie = rsin))

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock, pluginService = pluginServiceMock())

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            archiveNomination = "vernietigen",
            archiveStatus = "nog_te_archiveren",
            archiveActionDate = archiveActionDate.toString(),
            commissioningOrganisation = "051845623",
            startDateRetentionPeriod = startDateRetentionPeriod.toString(),
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.archiefnominatie).isEqualTo(Archiefnominatie.VERNIETIGEN)
        assertThat(request.archiefstatus).isEqualTo(Archiefstatus.NOG_TE_ARCHIVEREN)
        assertThat(request.archiefactiedatum).isEqualTo(archiveActionDate)
        assertThat(request.opdrachtgevendeOrganisatie).isEqualTo("051845623")
        assertThat(request.startdatumBewaartermijn).isEqualTo(startDateRetentionPeriod)
    }

    @Test
    fun `should create zaak with processobject`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zakenApiClient.createZaak(authentication = eq(authenticationMock), baseUrl = eq(zakenApiUri()), request = any()))
            .thenReturn(ZaakResponse(url = zaakUri(), uuid = UUID.randomUUID(), zaaktype = zaaktypeUrl, bronorganisatie = rsin, startdatum = LocalDate.now(), verantwoordelijkeOrganisatie = rsin))

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock, pluginService = pluginServiceMock())

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            processObjectCategory = "Persoon",
            processObjectDateAttribute = "geboortedatum",
            processObjectIdentification = "999990019",
            processObjectObjectType = "Persoon",
            processObjectRegistration = "BRP",
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.processobjectaard).isEqualTo("Persoon")
        assertThat(request.processobject).isEqualTo(
            Processobject(
                datumkenmerk = "geboortedatum",
                identificatie = "999990019",
                objecttype = "Persoon",
                registratie = "BRP",
            )
        )
    }

    @Test
    fun `should create zaak with related cases and experimental fields`() {
        val zakenApiClient: ZakenApiClient = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val rsin = Rsin("051845623")
        val zaaktypeUrl = zaaktypeUri()
        val relevantOtherCasesJson = """[{"url":"https://zaken.plugin.url/zaken/abc123","aardRelatie":"vervolg"}]"""
        val relatedCasesJson = """[{"url":"https://zaken.plugin.url/zaken/def456"}]"""
        val lastOpenedDate = LocalDateTime.of(2026, 4, 22, 10, 0, 0)

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zakenApiClient.createZaak(authentication = eq(authenticationMock), baseUrl = eq(zakenApiUri()), request = any()))
            .thenReturn(ZaakResponse(url = zaakUri(), uuid = UUID.randomUUID(), zaaktype = zaaktypeUrl, bronorganisatie = rsin, startdatum = LocalDate.now(), verantwoordelijkeOrganisatie = rsin))

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock, pluginService = pluginServiceMock())

        plugin.createZaak(
            execution = executionMock,
            rsin = rsin,
            zaaktypeUrl = zaaktypeUrl,
            relevantOtherCases = relevantOtherCasesJson,
            relatedCases = relatedCasesJson,
            communicationChannelName = "E-mail",
            lastOpenedDate = lastOpenedDate.toString(),
        )

        val captor = argumentCaptor<CreateZaakRequest>()
        verify(zakenApiClient).createZaak(any(), any(), captor.capture())

        val request = captor.firstValue
        assertThat(request.relevanteAndereZaken).containsExactly(
            RelevanteZaak(url = URI.create("https://zaken.plugin.url/zaken/abc123"), aardRelatie = AardRelatie.VERVOLG)
        )
        assertThat(request.gerelateerdeZaken).containsExactly(
            GerelateerdeZaak(url = URI.create("https://zaken.plugin.url/zaken/def456"))
        )
        assertThat(request.communicatiekanaalNaam).isEqualTo("E-mail")
        assertThat(request.laatstGeopend).isEqualTo(lastOpenedDate)
    }

    @Test
    fun `should patch zaak`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakInstanceLinkRepository: ZaakInstanceLinkRepository = mock()
        val executionMock: DelegateExecution = mock()
        val authenticationMock: ZakenApiAuthentication = mock()

        val documentId = UUID.fromString("dff80fb1-e24e-4287-b168-7bb199be5d58")
        val zaakId = "f18146df-4b26-4a32-8e52-122cfa4475bd"
        val zaakUrl = zaakUri(zaakId)
        val zaakInstanceLink: ZaakInstanceLink = mock()
        val zaakResponse: ZaakResponse = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()

        val description = "Omschrijving"
        val explantation = "Toelichting"
        val communicationChannel = communicationChannel()
        val communicationChannelName = "Communicatiekanaal Naam"
        val nowDate = LocalDate.parse("2025-07-23")
        val startDate = nowDate.minusDays(10).toString()
        val plannedEndDate = nowDate.plusMonths(10).toString()
        val finalDeliveryDate = nowDate.plusYears(1).toString()
        val publicationDate = nowDate.minusWeeks(2).toString()
        val paymentIndication = Betalingsindicatie.GEDEELTELIJK.key
        val lastPaymentDate = nowDate.minusWeeks(1).toString()
        val archiveActionDate = nowDate.plusYears(7).toString()
        val startDateRetentionPeriod = nowDate.plusYears(5).toString()
        val mainCase = zaakUrl("3a941618-b0f1-4a0e-a9d9-c9b25ef50eaf")
        val caseGeometryType = GeometryType.POINT.key
        val caseGeometryCoordinates = "[0.0, 1.0]"

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey)
            .thenReturn(documentId.toString())

        whenever(zaakUrlProvider.getZaakUrl(eq(documentId)))
            .thenReturn(zaakUrl)

        whenever(zaakInstanceLink.zaakInstanceUrl)
            .thenReturn(zaakUrl)

        whenever(zaakInstanceLinkRepository.findByDocumentId(eq(documentId)))
            .thenReturn(zaakInstanceLink)

        whenever(zaakResponse.url)
            .thenReturn(zaakUrl)

        whenever(
            zakenApiClient.patchZaak(
                authentication = eq(authenticationMock),
                baseUrl = eq(zakenApiUri()),
                zaakUrl = eq(zaakUrl),
                request = any<PatchZaakRequest>()
            )
        )
            .thenReturn(zaakResponse)

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            zaakInstanceLinkRepository = zaakInstanceLinkRepository,
            authenticationMock = authenticationMock,
            pluginService = pluginServiceMock(),
            zaakUrlProvider = zaakUrlProvider
        )

        plugin.patchZaak(
            execution = executionMock,
            description = description,
            explanation = explantation,
            startDate = startDate,
            plannedEndDate = plannedEndDate,
            finalDeliveryDate = finalDeliveryDate,
            publicationDate = publicationDate,
            communicationChannel = communicationChannel,
            communicationChannelName = communicationChannelName,
            paymentIndication = paymentIndication,
            lastPaymentDate = lastPaymentDate,
            caseGeometryType = caseGeometryType,
            caseGeometryCoordinates = caseGeometryCoordinates,
            mainCase = mainCase,
            archiveActionDate = archiveActionDate,
            startDateRetentionPeriod = startDateRetentionPeriod
        )

        val captor = argumentCaptor<PatchZaakRequest>()
        verify(zakenApiClient).patchZaak(
            authentication = any(),
            baseUrl = any(),
            zaakUrl = any(),
            request = captor.capture()
        )

        val request = captor.firstValue
        assertThat(request.omschrijving).isEqualTo(description)
        assertThat(request.toelichting).isEqualTo(explantation)
        assertThat(request.startdatum).isEqualTo(startDate)
        assertThat(request.einddatumGepland).isEqualTo(plannedEndDate)
        assertThat(request.uiterlijkeEinddatumAfdoening).isEqualTo(finalDeliveryDate)
        assertThat(request.publicatiedatum).isEqualTo(publicationDate)
        assertThat(request.communicatiekanaal).isEqualTo(URI.create(communicationChannel))
        assertThat(request.communicatiekanaalNaam).isEqualTo(communicationChannelName)
        assertThat(request.betalingsindicatie).isEqualTo(Betalingsindicatie.GEDEELTELIJK)
        assertThat(request.laatsteBetaaldatum).isEqualTo(lastPaymentDate)
        assertThat(request.zaakgeometrie).isEqualTo(Geometry(GeometryType.POINT, listOf(0.0F, 1.0F)))
        assertThat(request.hoofdzaak).isEqualTo(URI.create(mainCase))
        assertThat(request.archiefactiedatum).isEqualTo(archiveActionDate)
        assertThat(request.startdatumBewaartermijn).isEqualTo(startDateRetentionPeriod)
    }

    @Test
    fun `should create zaak status`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val statustypeUrl = statustypeUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakStatus(executionMock, statustypeUrl, "Status description", null)

        val captor = argumentCaptor<CreateZaakStatusRequest>()
        verify(zakenApiClient).createZaakStatus(any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(zaakUrl, request.zaak)
        assertEquals(statustypeUrl, request.statustype)
        assertNotNull(request.datumStatusGezet)
        assertEquals("Status description", request.statustoelichting)
    }

    @Test
    fun `should create zaak substatus using current status when statusUrl not provided`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = statustypeUri(),
                datumStatusGezet = LocalDateTime.now().minusDays(1),
            )
        )
        whenever(zakenApiClient.createZaakSubstatus(any(), any(), any())).thenReturn(
            CreateZaakSubstatusResponse(
                url = URI("${zakenApiUrl()}/substatussen/${UUID.randomUUID()}"),
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                omschrijving = "Wacht op aanvullende informatie",
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakSubstatus(executionMock, "Wacht op aanvullende informatie")

        val captor = argumentCaptor<CreateZaakSubstatusRequest>()
        verify(zakenApiClient).createZaakSubstatus(any(), any(), captor.capture())
        verify(zakenApiClient, never()).getZaakStatussen(any(), any(), any(), any())

        val request = captor.firstValue
        assertEquals(zaakUrl, request.zaak)
        assertEquals(currentStatusUrl, request.status)
        assertEquals("Wacht op aanvullende informatie", request.omschrijving)
        assertEquals(Doelgroep.BETROKKENEN, request.doelgroep)
        assertNotNull(request.tijdstip)
        assertTrue(request.tijdstip.isBefore(LocalDateTime.now()))
    }

    @Test
    fun `should throw exception when creating zaak substatus without current status and without statusUrl`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = null,
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        assertEquals(
            "Zaak '$zaakUrl' has no status and no 'statusUrl' was provided",
            assertThrows<IllegalArgumentException> {
                plugin.setZaakSubstatus(executionMock, "Wacht op aanvullende informatie")
            }.message
        )

        verify(zakenApiClient, never()).createZaakSubstatus(any(), any(), any())
    }

    @Test
    fun `should reuse current status url when statusUrl matches the current statustype`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val statustypeUrl = statustypeUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = statustypeUrl,
                datumStatusGezet = LocalDateTime.now().minusDays(1),
            )
        )
        whenever(zakenApiClient.createZaakSubstatus(any(), any(), any())).thenReturn(
            CreateZaakSubstatusResponse(
                url = URI("${zakenApiUrl()}/substatussen/${UUID.randomUUID()}"),
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                omschrijving = "Wacht op aanvullende informatie",
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakSubstatus(
            execution = executionMock,
            omschrijving = "Wacht op aanvullende informatie",
            statusUrl = statustypeUrl.toString(),
        )

        val captor = argumentCaptor<CreateZaakSubstatusRequest>()
        verify(zakenApiClient).createZaakSubstatus(any(), any(), captor.capture())
        verify(zakenApiClient, never()).getZaakStatussen(any(), any(), any(), any())

        assertEquals(currentStatusUrl, captor.firstValue.status)
    }

    @Test
    fun `should use most recent historical status matching statusUrl when current statustype differs`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val currentStatustypeUrl = statustypeUri("94cbae11-df23-41f0-9e6a-d122dd9a7a50")
        val desiredStatustypeUrl = statustypeUri("11111111-df23-41f0-9e6a-d122dd9a7a50")
        val oldMatchUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val recentMatchUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = currentStatustypeUrl,
                datumStatusGezet = LocalDateTime.now(),
            )
        )
        whenever(zakenApiClient.getZaakStatussen(any(), any(), any(), any())).thenReturn(
            Page(
                count = 3,
                next = null,
                results = listOf(
                    ZaakStatus(
                        url = oldMatchUrl,
                        uuid = UUID.randomUUID(),
                        zaak = zaakUrl,
                        statustype = desiredStatustypeUrl,
                        datumStatusGezet = LocalDateTime.now().minusDays(10),
                    ),
                    ZaakStatus(
                        url = recentMatchUrl,
                        uuid = UUID.randomUUID(),
                        zaak = zaakUrl,
                        statustype = desiredStatustypeUrl,
                        datumStatusGezet = LocalDateTime.now().minusDays(2),
                    ),
                    ZaakStatus(
                        url = currentStatusUrl,
                        uuid = UUID.randomUUID(),
                        zaak = zaakUrl,
                        statustype = currentStatustypeUrl,
                        datumStatusGezet = LocalDateTime.now(),
                    ),
                )
            )
        )
        whenever(zakenApiClient.createZaakSubstatus(any(), any(), any())).thenReturn(
            CreateZaakSubstatusResponse(
                url = URI("${zakenApiUrl()}/substatussen/${UUID.randomUUID()}"),
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                omschrijving = "Wacht op aanvullende informatie",
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakSubstatus(
            execution = executionMock,
            omschrijving = "Wacht op aanvullende informatie",
            statusUrl = desiredStatustypeUrl.toString(),
        )

        val captor = argumentCaptor<CreateZaakSubstatusRequest>()
        verify(zakenApiClient).createZaakSubstatus(any(), any(), captor.capture())

        assertEquals(recentMatchUrl, captor.firstValue.status)
    }

    @Test
    fun `should throw exception when statusUrl does not match any existing status`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val currentStatustypeUrl = statustypeUri("94cbae11-df23-41f0-9e6a-d122dd9a7a50")
        val desiredStatustypeUrl = statustypeUri("11111111-df23-41f0-9e6a-d122dd9a7a50")

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = currentStatustypeUrl,
                datumStatusGezet = LocalDateTime.now(),
            )
        )
        whenever(zakenApiClient.getZaakStatussen(any(), any(), any(), any())).thenReturn(
            Page(
                count = 1,
                next = null,
                results = listOf(
                    ZaakStatus(
                        url = currentStatusUrl,
                        uuid = UUID.randomUUID(),
                        zaak = zaakUrl,
                        statustype = currentStatustypeUrl,
                        datumStatusGezet = LocalDateTime.now(),
                    )
                )
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        assertEquals(
            "Zaak '$zaakUrl' has no existing status for statustype '$desiredStatustypeUrl'",
            assertThrows<IllegalArgumentException> {
                plugin.setZaakSubstatus(
                    execution = executionMock,
                    omschrijving = "Wacht op aanvullende informatie",
                    statusUrl = desiredStatustypeUrl.toString(),
                )
            }.message
        )

        verify(zakenApiClient, never()).createZaakSubstatus(any(), any(), any())
    }

    @Test
    fun `should throw exception when tijdstip is in the future`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val futureTijdstip = ZonedDateTime.now().plusDays(1).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val expectedConvertedTijdstip =
            ZonedDateTime.parse(futureTijdstip).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = statustypeUri(),
                datumStatusGezet = LocalDateTime.now().minusDays(1),
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        assertEquals(
            "Tijdstip '$expectedConvertedTijdstip' must be in the past or present",
            assertThrows<IllegalArgumentException> {
                plugin.setZaakSubstatus(
                    execution = executionMock,
                    omschrijving = "Wacht op aanvullende informatie",
                    tijdstip = futureTijdstip,
                )
            }.message
        )

        verify(zakenApiClient, never()).createZaakSubstatus(any(), any(), any())
    }

    @Test
    fun `should normalize tijdstip to the server zone instead of dropping the offset`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val pastTijdstip = "2020-01-01T00:00:00Z"
        val expectedConvertedTijdstip =
            ZonedDateTime.parse(pastTijdstip).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = statustypeUri(),
                datumStatusGezet = LocalDateTime.now().minusDays(1),
            )
        )
        whenever(zakenApiClient.createZaakSubstatus(any(), any(), any())).thenReturn(
            CreateZaakSubstatusResponse(
                url = URI("${zakenApiUrl()}/substatussen/${UUID.randomUUID()}"),
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                omschrijving = "Wacht op aanvullende informatie",
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakSubstatus(
            execution = executionMock,
            omschrijving = "Wacht op aanvullende informatie",
            tijdstip = pastTijdstip,
        )

        val captor = argumentCaptor<CreateZaakSubstatusRequest>()
        verify(zakenApiClient).createZaakSubstatus(any(), any(), captor.capture())

        assertEquals(expectedConvertedTijdstip, captor.firstValue.tijdstip)
    }

    @Test
    fun `should pass explicit doelgroep and truncate omschrijving to 80 characters`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val longOmschrijving = "a".repeat(100)

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = statustypeUri(),
                datumStatusGezet = LocalDateTime.now().minusDays(1),
            )
        )
        whenever(zakenApiClient.createZaakSubstatus(any(), any(), any())).thenReturn(
            CreateZaakSubstatusResponse(
                url = URI("${zakenApiUrl()}/substatussen/${UUID.randomUUID()}"),
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                omschrijving = longOmschrijving.take(80),
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakSubstatus(
            execution = executionMock,
            omschrijving = longOmschrijving,
            doelgroep = "intern",
        )

        val captor = argumentCaptor<CreateZaakSubstatusRequest>()
        verify(zakenApiClient).createZaakSubstatus(any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(Doelgroep.INTERN, request.doelgroep)
        assertEquals(80, request.omschrijving.length)
        assertEquals("a".repeat(80), request.omschrijving)
    }

    @Test
    fun `should set resultProcessVariable with created substatus url`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val rsin = Rsin("051845623")
        val currentStatusUrl = URI("${zakenApiUrl()}/statussen/${UUID.randomUUID()}")
        val substatusUrl = URI("${zakenApiUrl()}/substatussen/${UUID.randomUUID()}")
        val resultProcessVariable = "substatusUrl"

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(
            ZaakResponse(
                url = zaakUrl,
                uuid = UUID.randomUUID(),
                zaaktype = zaaktypeUri(),
                bronorganisatie = rsin,
                startdatum = LocalDate.now(),
                verantwoordelijkeOrganisatie = rsin,
                status = currentStatusUrl,
            )
        )
        whenever(zakenApiClient.getZaakStatus(authenticationMock, currentStatusUrl)).thenReturn(
            ZaakStatus(
                url = currentStatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                statustype = statustypeUri(),
                datumStatusGezet = LocalDateTime.now().minusDays(1),
            )
        )
        whenever(zakenApiClient.createZaakSubstatus(any(), any(), any())).thenReturn(
            CreateZaakSubstatusResponse(
                url = substatusUrl,
                uuid = UUID.randomUUID(),
                zaak = zaakUrl,
                omschrijving = "Wacht op aanvullende informatie",
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.setZaakSubstatus(
            execution = executionMock,
            omschrijving = "Wacht op aanvullende informatie",
            resultProcessVariable = resultProcessVariable,
        )

        verify(executionMock).setVariable(resultProcessVariable, substatusUrl.toString())
    }

    @Test
    fun `should create zaak resultaat`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val resultaatTypeUrl = resultaatTypeUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.createZaakResultaat(executionMock, resultaatTypeUrl, "Result description")

        val captor = argumentCaptor<CreateZaakResultaatRequest>()
        verify(zakenApiClient).createZaakResultaat(any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(zaakUrl, request.zaak)
        assertEquals(resultaatTypeUrl, request.resultaattype)
        assertEquals("Result description", request.toelichting)
    }

    @Test
    fun `should delete zaak resultaat`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)

        val resultaat = mock<ZaakResultaat>()
        val resultaatUuid = UUID.randomUUID()
        whenever(resultaat.uuid).thenReturn(resultaatUuid)

        val page = Page(
            count = 1,
            next = null,
            previous = null,
            results = listOf(resultaat)
        )

        whenever(zakenApiClient.getAllZaakResultaten(any(), any(), any()))
            .thenReturn(page)

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.deleteZaakResultaten(executionMock)

        val requestCaptor = argumentCaptor<GetZaakResultatenRequest>()
        verify(zakenApiClient).getAllZaakResultaten(any(), any(), requestCaptor.capture())

        val request = requestCaptor.firstValue
        assertEquals(zaakUrl, request.zaak)

        verify(zakenApiClient).deleteZaakResultaat(any(), any(), eq(resultaatUuid))
        verifyNoMoreInteractions(zakenApiClient)
    }


    @Test
    fun `should update zaakopschorting and verlenging`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.setZaakOpschorting(
            execution = executionMock,
            verlengingsduur = "P3Y",
            toelichtingVerlenging = "testing verlenging",
            toelichtingOpschorting = "testing opschorting"
        )

        // then
        val captor = argumentCaptor<ZaakopschortingRequest>()
        verify(zakenApiClient).setZaakOpschorting(any(), any(), captor.capture())

        val request = captor.firstValue
        assertTrue(request.opschorting.indicatie)
        assertEquals("testing verlenging", request.verlenging.reden)
        assertEquals("testing opschorting", request.opschorting.reden)
    }

    @Test
    fun `should start hersteltermijn`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl))
            .thenReturn(
                ZaakResponse(
                    uuid = UUID.randomUUID(),
                    url = zaakUrl,
                    bronorganisatie = Rsin("051845623"),
                    startdatum = LocalDate.now(),
                    verantwoordelijkeOrganisatie = Rsin("051845623"),
                    zaaktype = URI("www.ritense.com"),
                    uiterlijkeEinddatumAfdoening = LocalDate.parse("2050-01-01")
                )
            )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.startHersteltermijn(
            execution = executionMock,
            maxDurationInDays = 14
        )

        // then
        val captor = argumentCaptor<PatchZaakRequest>()
        verify(zakenApiClient).patchZaak(any(), any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(LocalDate.parse("2050-01-15"), request.uiterlijkeEinddatumAfdoening)
        assertTrue(request.opschorting!!.indicatie)
        assertEquals("hersteltermijn", request.opschorting.reden)
    }

    @Test
    fun `should not start hersteltermijn twice`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val zaakHersteltermijnRepository: ZaakHersteltermijnRepository = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()
        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl))
            .thenReturn(
                ZaakResponse(
                    uuid = UUID.randomUUID(),
                    url = zaakUrl,
                    bronorganisatie = Rsin("051845623"),
                    startdatum = LocalDate.now(),
                    verantwoordelijkeOrganisatie = Rsin("051845623"),
                    zaaktype = URI("www.ritense.com"),
                    uiterlijkeEinddatumAfdoening = LocalDate.parse("2050-01-01")
                )
            )
        whenever(zaakHersteltermijnRepository.findByZaakUrlAndEndDateIsNull(zaakUrl))
            .thenReturn(ZaakHersteltermijn(UUID.randomUUID(), zaakUrl, LocalDate.now(), null, 12))

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            zaakHersteltermijnRepository = zaakHersteltermijnRepository,
            authenticationMock = authenticationMock
        )

        assertEquals(
            "Hersteltermijn already exists for zaak '$zaakUrl'",
            assertThrows<IllegalArgumentException> {
                plugin.startHersteltermijn(
                    execution = executionMock,
                    maxDurationInDays = 14
                )
            }.message
        )
    }

    @Test
    fun `should end hersteltermijn`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val zaakHersteltermijnRepository: ZaakHersteltermijnRepository = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl))
            .thenReturn(
                ZaakResponse(
                    uuid = UUID.randomUUID(),
                    url = zaakUrl,
                    bronorganisatie = Rsin("051845623"),
                    startdatum = LocalDate.now().minusDays(50),
                    verantwoordelijkeOrganisatie = Rsin("051845623"),
                    zaaktype = URI("www.ritense.com"),
                    uiterlijkeEinddatumAfdoening = LocalDate.now().plusDays(50)
                )
            )
        whenever(zaakHersteltermijnRepository.findByZaakUrlAndEndDateIsNull(zaakUrl)).thenReturn(
            ZaakHersteltermijn(
                zaakUrl = zaakUrl,
                startDate = LocalDate.now().minusDays(8),
                endDate = null,
                maxDurationInDays = 17
            )
        )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            zaakHersteltermijnRepository = zaakHersteltermijnRepository,
            authenticationMock = authenticationMock
        )

        // when
        plugin.endHersteltermijn(
            execution = executionMock
        )

        // then
        val captor = argumentCaptor<PatchZaakRequest>()
        verify(zakenApiClient).patchZaak(any(), any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(LocalDate.now().plusDays(50 - 17 + 8), request.uiterlijkeEinddatumAfdoening)
        assertFalse(request.opschorting!!.indicatie)
        assertEquals("", request.opschorting.reden)
    }

    @Test
    fun `should create zaakeigenschap`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val eigenschapUrl = eigenschapUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.createZaakeigenschap(any(), any(), any()))
            .thenReturn(
                ZaakeigenschapResponse(
                    url = URI("${zaakUrl()}/zaakeigenschappen/5678"),
                    zaak = zaakUrl,
                    eigenschap = eigenschapUrl,
                    waarde = "test-value"
                )
            )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.createZaakeigenschap(
            execution = executionMock,
            eigenschapUrl = eigenschapUrl,
            eigenschapValue = "test-value"
        )

        // then
        val captor = argumentCaptor<CreateZaakeigenschapRequest>()
        verify(zakenApiClient).createZaakeigenschap(any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(zaakUrl, request.zaak)
        assertEquals(eigenschapUrl, request.eigenschap)
        assertEquals("test-value", request.waarde)
    }

    @Test
    fun `should update zaakeigenschap`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val eigenschapUrl = eigenschapUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaakeigenschappen(any(), any(), any()))
            .thenReturn(
                listOf(
                    ZaakeigenschapResponse(
                        url = URI("${zaakUrl()}/zaakeigenschappen/5678"),
                        zaak = zaakUrl,
                        eigenschap = eigenschapUrl,
                        waarde = "test-value"
                    )
                )
            )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.updateZaakeigenschap(
            execution = executionMock,
            eigenschapUrl = eigenschapUrl,
            eigenschapValue = "test-value-updated"
        )

        // then
        val captor = argumentCaptor<UpdateZaakeigenschapRequest>()
        verify(zakenApiClient).updateZaakeigenschap(any(), any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(zaakUrl, request.zaak)
        assertEquals(eigenschapUrl, request.eigenschap)
        assertEquals("test-value-updated", request.waarde)
    }

    @Test
    fun `should delete zaakeigenschap`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val executionMock = mock<DelegateExecution>()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val eigenschapUrl = eigenschapUri()

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zakenApiClient.getZaakeigenschappen(any(), any(), any()))
            .thenReturn(
                listOf(
                    ZaakeigenschapResponse(
                        url = URI("${zaakUrl()}/zaakeigenschappen/5678"),
                        zaak = zaakUrl,
                        eigenschap = eigenschapUrl,
                        waarde = "test-value"
                    )
                )
            )

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.deleteZaakeigenschap(
            execution = executionMock,
            eigenschapUrl = eigenschapUrl
        )

        // then
        verify(zakenApiClient).deleteZaakeigenschap(any(), any(), any())
    }

    @Test
    fun `should relateer zaken`() {
        // given
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()
        val executionMock = mock<DelegateExecution>()
        val zaakResponseMock: ZaakResponse = mock()

        val documentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        val teRelaterenZaakUri = zaakUri("7cbc216f-0fa9-40e8-92b0-00399b5340f8")
        val aardRelatie = "vervolg"

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(documentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(documentId)).thenReturn(zaakUrl)
        whenever(zaakResponseMock.relevanteAndereZaken).thenReturn(listOf())
        whenever(zakenApiClient.getZaak(authenticationMock, zaakUrl)).thenReturn(zaakResponseMock)

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.relateerZaken(
            execution = executionMock,
            teRelaterenZaakUri = teRelaterenZaakUri,
            aardRelatie = aardRelatie
        )

        // then
        val captor = argumentCaptor<PatchZaakRequest>()
        verify(zakenApiClient).patchZaak(
            eq(authenticationMock),
            eq(plugin.url),
            eq(zaakUrl),
            captor.capture()
        )

        val relevanteAndereZaken = captor.firstValue.relevanteAndereZaken
        assertThat(relevanteAndereZaken).hasSize(1)
        assertThat(relevanteAndereZaken!![0].url).isEqualTo(teRelaterenZaakUri)
        assertThat(relevanteAndereZaken[0].aardRelatie).isEqualTo(AardRelatie.VERVOLG)
    }

    @Test
    fun `should link object to zaak`() {
        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val caseDocumentId = UUID.randomUUID()
        whenever(zaakUrlProvider.getZaakUrl(any())).thenReturn(zaakUri())

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        plugin.createZaakObject(zaakUri(), objectUri(), "zaakdetails", caseDocumentId)

        val captor = argumentCaptor<ZaakObjectRequest>()
        verify(zakenApiClient).createZaakObject(any(), any(), captor.capture())

        val request = captor.firstValue
        assertEquals(zaakUrl(), request.zaakUrl.toString())
        assertEquals(objectUrl(), request.objectUrl.toString())
    }

    @Test
    fun `should get zaak informatieobjecten`() {
        // given
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val zaakDocumentService: ZaakDocumentService = mock()
        val executionMock = mock<DelegateExecution>()
        val objectMapper = MapperSingleton.get()
        val resultProcessVariable = "resultVariable"

        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        val relatedFiles = listOf(
            RelatedFileDto(
                fileId = UUID.randomUUID(),
                fileName = "test-file1.pdf",
                sizeInBytes = 1024L,
                createdOn = LocalDate.now().atStartOfDay(),
                createdBy = "Test User 1",
                pluginConfigurationId = UUID.randomUUID(),
                title = "Test Document 1",
                description = "Test Description 1"
            ),
            RelatedFileDto(
                fileId = UUID.randomUUID(),
                fileName = "test-file2.pdf",
                sizeInBytes = 2048L,
                createdOn = LocalDate.now().atStartOfDay(),
                createdBy = "Test User 2",
                pluginConfigurationId = UUID.randomUUID(),
                title = "Test Document 2",
                description = "Test Description 2"
            )
        )

        whenever(executionMock.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(executionMock.businessKey).thenReturn(caseDocumentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUrl)
        whenever(zaakDocumentService.getInformatieObjectenAsRelatedFiles(caseDocumentId)).thenReturn(relatedFiles)

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zaakDocumentService = zaakDocumentService,
            objectMapper = objectMapper
        )

        // when
        plugin.getZaakInformatieobjecten(executionMock, resultProcessVariable)

        // then
        verify(zaakUrlProvider).getZaakUrl(caseDocumentId)
        verify(zaakDocumentService).getInformatieObjectenAsRelatedFiles(caseDocumentId)

        val captor = argumentCaptor<Any>()
        verify(executionMock).setVariable(eq(resultProcessVariable), captor.capture())

        val expected: List<Map<String, Any?>> =
            objectMapper.convertValue(relatedFiles, object : TypeReference<List<Map<String, Any?>>>() {})
        assertEquals(expected, captor.firstValue)
    }

    @Test
    fun `should retreive zaakbesluiten`() {
        val client: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock()
        val authenticationMock = mock<ZakenApiAuthentication>()

        val execution = mock<DelegateExecution>()
        val caseDocumentId = UUID.randomUUID()
        val resultProcessVariable = "zaakbesluiten"

        whenever(execution.processInstanceId).thenReturn(UUID.randomUUID().toString())
        whenever(execution.businessKey).thenReturn(caseDocumentId.toString())
        whenever(zaakUrlProvider.getZaakUrl(caseDocumentId)).thenReturn(zaakUri())

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = client,
            authenticationMock = authenticationMock
        )

        val zaakbesluiten = listOf(
            ZaakbesluitResponse(
                url = zaakbesluitUri1(),
                uuid = zaakbesluitUuid1(),
                besluit = besluitUri1()
            ),
            ZaakbesluitResponse(
                url = zaakbesluitUri2(),
                uuid = zaakbesluitUuid2(),
                besluit = besluitUri2()
            )
        )

        whenever(
            client.getZaakbesluiten(authenticationMock, zakenApiUri(), zaakUri())
        ).thenReturn(zaakbesluiten)

        val result = plugin.getZaakbesluiten(execution, resultProcessVariable)

        assertEquals(2, result.size)
        val first = result[0]
        assertEquals(zaakbesluitUri1(), first.url)
        assertEquals(zaakbesluitUuid1(), first.uuid)
        assertEquals(besluitUri1(), first.besluit)

        val second = result[1]
        assertEquals(zaakbesluitUri2(), second.url)
        assertEquals(zaakbesluitUuid2(), second.uuid)
        assertEquals(besluitUri2(), second.besluit)

        val expectedBesluitenList = zaakbesluiten.map { it.besluit }
        verify(execution).setVariable(resultProcessVariable, expectedBesluitenList)

        verify(client).getZaakbesluiten(authenticationMock, zakenApiUri(), zaakUri())
    }

    @Test
    fun `should create zaaknotitie for current zaak`() {
        // given
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = zaakUri()
        val zaakNotitie: ZaakNotitie = mock {
            on { this.url } doReturn URI("https://example.com/zaaknotities/1")
            on { this.gerelateerdAan } doReturn zaakUrl
        }

        val zakenApiClient: ZakenApiClient = mock {
            on { createZaakNotitie(any(), any(), any()) } doReturn zaakNotitie
        }
        val zaakUrlProvider: ZaakUrlProvider = mock {
            on { getZaakUrl(eq(caseDocumentId)) } doReturn zaakUrl
        }
        val zaakNotitieLinkRepository: ZaakNotitieLinkRepository = mock()
        val executionMock: DelegateExecution = mock {
            on { this.businessKey } doReturn caseDocumentId.toString()
            on { this.processInstanceId } doReturn UUID.randomUUID().toString()
        }

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient,
            zaakNotitieLinkRepository = zaakNotitieLinkRepository
        )

        // when
        plugin.createZaakNotitie(
            execution = executionMock,
            onderwerp = "Onderwerp",
            tekst = "Tekst",
            aangemaaktDoor = "jan",
            notitieType = NotitieType.INTERN.key,
            status = NotitieStatus.CONCEPT.key
        )

        // then
        argumentCaptor<CreateZaakNotitieRequest> {
            verify(zakenApiClient).createZaakNotitie(
                authentication = any(),
                baseUrl = eq(zakenApiUri()),
                request = capture()
            )

            firstValue.let { request ->
                assertThat(request.onderwerp).isEqualTo("Onderwerp")
                assertThat(request.tekst).isEqualTo("Tekst")
                assertThat(request.aangemaaktDoor).isEqualTo("jan")
                assertThat(request.notitieType).isEqualTo(NotitieType.INTERN)
                assertThat(request.status).isEqualTo(NotitieStatus.CONCEPT)
                assertThat(request.gerelateerdAan).isEqualTo(zaakUrl)
            }
        }
        verify(zaakNotitieLinkRepository).save(any())
    }

    @Test
    fun `should update zaaknotitie`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock {
            on { this.getZaakUrl(eq(caseDocumentId)) } doReturn zaakUrl
        }

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient
        )

        val notitieUrl = zaakNotitieUri()

        // when
        plugin.updateZaakNotitie(
            zaakNotitieUrl = notitieUrl,
            onderwerp = "updated",
            tekst = "Tekst",
            zaakUrl = zaakUrl,
            aangemaaktDoor = "jan",
            notitieType = NotitieType.EXTERN,
            status = NotitieStatus.DEFINITIEF
        )

        // then
        argumentCaptor<PutZaakNotitieRequest> {
            verify(zakenApiClient).updateZaakNotitie(
                authentication = any(),
                baseUrl = eq(zakenApiUri()),
                notitieUrl = eq(notitieUrl),
                request = capture()
            )

            firstValue.let { request ->
                assertThat(request.onderwerp).isEqualTo("updated")
                assertThat(request.tekst).isEqualTo("Tekst")
                assertThat(request.aangemaaktDoor).isEqualTo("jan")
                assertThat(request.notitieType).isEqualTo(NotitieType.EXTERN)
                assertThat(request.status).isEqualTo(NotitieStatus.DEFINITIEF)
            }
        }
    }

    @Test
    fun `should patch zaaknotitie`() {
        val caseDocumentId = UUID.randomUUID()
        val zaakUrl = zaakUri()

        val zakenApiClient: ZakenApiClient = mock()
        val zaakUrlProvider: ZaakUrlProvider = mock {
            on { this.getZaakUrl(eq(caseDocumentId)) } doReturn zaakUrl
        }
        val executionMock: DelegateExecution = mock {
            on { this.businessKey } doReturn caseDocumentId.toString()
            on { this.processInstanceId } doReturn UUID.randomUUID().toString()
        }

        val plugin = zakenApiPlugin(
            zaakUrlProvider = zaakUrlProvider,
            zakenApiClient = zakenApiClient
        )

        val notitieUrl = zaakNotitieUri()

        // when
        plugin.patchZaakNotitie(
            execution = executionMock,
            zaakNotitieUrl = notitieUrl,
            onderwerp = "patched",
            tekst = "Tekst",
            aangemaaktDoor = "jan",
            notitieType = NotitieType.EXTERN.key,
            status = NotitieStatus.DEFINITIEF.key
        )

        // then
        argumentCaptor<PatchZaakNotitieRequest> {
            verify(zakenApiClient).patchZaakNotitie(
                authentication = any(),
                baseUrl = eq(zakenApiUri()),
                notitieUrl = eq(notitieUrl),
                request = capture()
            )

            firstValue.let { request ->
                assertThat(request.onderwerp).isEqualTo("patched")
                assertThat(request.tekst).isEqualTo("Tekst")
                assertThat(request.aangemaaktDoor).isEqualTo("jan")
                assertThat(request.notitieType).isEqualTo(NotitieType.EXTERN)
                assertThat(request.status).isEqualTo(NotitieStatus.DEFINITIEF)
            }
        }
    }

    @Test
    fun `should delete zaaknotitie`() {
        // given
        val notitieUrl = zaakNotitieUri()
        val zakenApiClient: ZakenApiClient = mock()

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient
        )

        // when
        plugin.deleteZaakNotitie(
            zaakNotitieUrl = notitieUrl
        )

        // then
        verify(zakenApiClient).deleteZaakNotitie(
            authentication = any(),
            baseUrl = eq(zakenApiUri()),
            notitieUrl = eq(notitieUrl)
        )
    }

    @Test
    fun `should return zaaknotitie`() {
        // given
        val zaakUrl = zaakUri()
        val zaakNotitieUrl = URI("https://example.com/zaaknotities/1")
        val zaakNotitie: ZaakNotitie = mock {
            on { this.url } doReturn zaakNotitieUrl
            on { this.gerelateerdAan } doReturn zaakUrl
        }

        val authenticationMock: ZakenApiAuthentication = mock()
        val zakenApiClient: ZakenApiClient = mock {
            on {
                this.getZaakNotitie(
                    authentication = eq(authenticationMock),
                    baseUrl = eq(zakenApiUri()),
                    zaakNotitieUrl = eq(zaakNotitieUrl)
                )
            } doReturn zaakNotitie
        }

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        plugin.getZaakNotitie(zaakNotitieUrl)

        // then
        verify(zakenApiClient, times(1)).getZaakNotitie(
            authentication = any(),
            baseUrl = eq(zakenApiUri()),
            zaakNotitieUrl = eq(zaakNotitieUrl)
        )
    }

    @Test
    fun `should return list of zaaknotities`() {
        // given
        val zaakUrl = zaakUri()
        val zaakNotitie1: ZaakNotitie = mock {
            on { this.url } doReturn URI("https://example.com/zaaknotities/1")
            on { this.gerelateerdAan } doReturn zaakUrl
        }
        val zaakNotitie2: ZaakNotitie = mock {
            on { this.url } doReturn URI("https://example.com/zaaknotities/2")
            on { this.gerelateerdAan } doReturn zaakUrl
        }
        val page = Page(
            count = 2,
            next = null,
            previous = null,
            results = listOf(zaakNotitie1, zaakNotitie2)
        )

        val authenticationMock: ZakenApiAuthentication = mock()
        val zakenApiClient: ZakenApiClient = mock {
            on {
                this.getZaakNotities(
                    authentication = eq(authenticationMock),
                    baseUrl = eq(zakenApiUri()),
                    zaakUrl = eq(zaakUrl),
                    page = eq(1)
                )
            } doReturn page
        }

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        val actual = plugin.getZaakNotities(zaakUrl)

        // then
        assertThat(actual).hasSize(2)
        verify(zakenApiClient, times(1)).getZaakNotities(
            authentication = any(),
            baseUrl = any(),
            zaakUrl = eq(zaakUrl),
            page = eq(1)
        )
    }

    @Test
    fun `should return zaak informatie object by url`() {
        // given
        val caseDocumentId = UUID.randomUUID()
        val zaakInformatieobjectUrl = URI("${zakenApiUrl()}/zaakinformatieobjecten/abc123")
        val zaakInformatieObject: ZaakInformatieObject = mock()

        val authenticationMock: ZakenApiAuthentication = mock()
        val zakenApiClient: ZakenApiClient = mock {
            on {
                this.getZaakInformatieObject(
                    authentication = eq(authenticationMock),
                    baseUrl = eq(zakenApiUri()),
                    zaakInformatieobjectUrl = eq(zaakInformatieobjectUrl),
                    caseDocumentId = eq(caseDocumentId)
                )
            } doReturn zaakInformatieObject
        }

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when
        val result = plugin.getZaakInformatieObjectByUrl(zaakInformatieobjectUrl, caseDocumentId)

        // then
        assertThat(result).isEqualTo(zaakInformatieObject)
        verify(zakenApiClient, times(1)).getZaakInformatieObject(
            authentication = eq(authenticationMock),
            baseUrl = eq(zakenApiUri()),
            zaakInformatieobjectUrl = eq(zaakInformatieobjectUrl),
            caseDocumentId = eq(caseDocumentId)
        )
    }

    @Test
    fun `should throw exception when not authorized to get zaak informatie object by url`() {
        // given
        val caseDocumentId = UUID.randomUUID()
        val zaakInformatieobjectUrl = URI("${zakenApiUrl()}/zaakinformatieobjecten/abc123")

        val authenticationMock: ZakenApiAuthentication = mock()
        val zakenApiClient: ZakenApiClient = mock {
            on {
                this.getZaakInformatieObject(
                    authentication = eq(authenticationMock),
                    baseUrl = eq(zakenApiUri()),
                    zaakInformatieobjectUrl = eq(zaakInformatieobjectUrl),
                    caseDocumentId = eq(caseDocumentId)
                )
            } doThrow AccessDeniedException("Access denied")
        }

        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock
        )

        // when / then
        assertThrows<AccessDeniedException> {
            plugin.getZaakInformatieObjectByUrl(zaakInformatieobjectUrl, caseDocumentId)
        }
    }

    @Test
    fun `removeGzacBehandelaarRollen deletes only rollen tagged with the GZAC marker`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock: ZakenApiAuthentication = mock()
        val zaakUrl = zaakUri()
        val gzacRolUuid = UUID.randomUUID()
        val externalRolUuid = UUID.randomUUID()
        val noUuidRolUrl = URI("${zakenApiUrl()}/zaken/api/v1/rollen/no-uuid")

        whenever(zakenApiClient.getZaakRollen(eq(authenticationMock), any(), eq(zaakUrl), eq(1), eq(RolTypeGeneriekeBeschrijving.BEHANDELAAR)))
            .thenReturn(
                Page(
                    3, null, null,
                    listOf(
                        behandelaarRol(uuid = gzacRolUuid, toelichting = ZakenApiPlugin.GZAC_BEHANDELAAR_TOELICHTING),
                        behandelaarRol(uuid = externalRolUuid, toelichting = "Manually added"),
                        behandelaarRol(uuid = null, url = noUuidRolUrl, toelichting = ZakenApiPlugin.GZAC_BEHANDELAAR_TOELICHTING),
                    )
                )
            )

        val plugin = zakenApiPlugin(zakenApiClient = zakenApiClient, authenticationMock = authenticationMock)

        plugin.removeGzacBehandelaarRollen(zaakUrl)

        verify(zakenApiClient).deleteZaakRol(eq(authenticationMock), eq(zakenApiUri()), eq(gzacRolUuid))
        verify(zakenApiClient, never()).deleteZaakRol(any(), any(), eq(externalRolUuid))
    }

    @Test
    fun `createGzacBehandelaarRol creates a MEDEWERKER rol with the GZAC marker and truncates identificatie`() {
        val zakenApiClient: ZakenApiClient = mock()
        val authenticationMock: ZakenApiAuthentication = mock()
        val userManagementService: UserManagementService = mock()
        val plugin = zakenApiPlugin(
            zakenApiClient = zakenApiClient,
            authenticationMock = authenticationMock,
            userManagementService = userManagementService,
        )
        val zaakUrl = zaakUri()
        val roltypeUrl = URI("${zakenApiUrl()}/catalogi/api/v1/roltypen/abc")
        val longUsername = "very-long-keycloak-username-exceeding-limit"
        whenever(userManagementService.findByUsername(longUsername)).thenReturn(
            ValtimoUser().apply {
                setUsername(longUsername)
                setLastName("Anderson")
            }
        )

        plugin.createGzacBehandelaarRol(
            zaakUrl = zaakUrl,
            roltypeUrl = roltypeUrl,
            username = longUsername,
        )

        val captor = argumentCaptor<Rol>()
        verify(zakenApiClient).createZaakRol(eq(authenticationMock), eq(zakenApiUri()), captor.capture())
        val rol = captor.firstValue
        assertEquals(zaakUrl, rol.zaak)
        assertEquals(roltypeUrl, rol.roltype)
        assertEquals(BetrokkeneType.MEDEWERKER, rol.betrokkeneType)
        assertEquals(ZakenApiPlugin.GZAC_BEHANDELAAR_TOELICHTING, rol.roltoelichting)
        val medewerker = rol.betrokkeneIdentificatie as RolMedewerker
        assertEquals(24, medewerker.identificatie!!.length)
        assertEquals(longUsername.take(24), medewerker.identificatie)
        assertEquals("Anderson", medewerker.achternaam)
    }

    private fun behandelaarRol(uuid: UUID?, toelichting: String, url: URI? = uuid?.let { URI("${zakenApiUrl()}/zaken/api/v1/rollen/$uuid") }) =
        Rol(
            url = url,
            uuid = uuid,
            zaak = zaakUri(),
            roltype = URI("${zakenApiUrl()}/catalogi/api/v1/roltypen/behandelaar"),
            roltoelichting = toelichting,
            betrokkeneType = BetrokkeneType.MEDEWERKER,
            betrokkeneIdentificatie = RolMedewerker(identificatie = "x", achternaam = "y"),
        )

    private fun zakenApiPlugin(
        url: URI = zakenApiUri(),
        zaakUrlProvider: ZaakUrlProvider = mock(),
        zakenApiClient: ZakenApiClient = mock(),
        storageService: TemporaryResourceStorageService = mock(),
        zaakInstanceLinkRepository: ZaakInstanceLinkRepository = mock(),
        pluginService: PluginService = mock(),
        zaakHersteltermijnRepository: ZaakHersteltermijnRepository = mock(),
        zaakDocumentService: ZaakDocumentService = mock(),
        platformTransactionManager: PlatformTransactionManager = NoOpTransactionManager(),
        authenticationMock: ZakenApiAuthentication = mock(),
        valueResolverService: ValueResolverService = mock(),
        objectMapper: ObjectMapper = MapperSingleton.get(),
        zaakNotitieLinkRepository: ZaakNotitieLinkRepository = mock(),
        caseDocumentResolver: CaseDocumentResolver = mock(),
        userManagementService: UserManagementService = mock(),
    ): ZakenApiPlugin {
        whenever(caseDocumentResolver.resolveCaseDocumentId(any())).thenAnswer { it.arguments[0] }
        return ZakenApiPlugin(
            client = zakenApiClient,
            zaakUrlProvider = zaakUrlProvider,
            storageService = storageService,
            zaakInstanceLinkRepository = zaakInstanceLinkRepository,
            pluginService = pluginService,
            zaakHersteltermijnRepository = zaakHersteltermijnRepository,
            zaakDocumentService = zaakDocumentService,
            platformTransactionManager = platformTransactionManager,
            valueResolverService = valueResolverService,
            objectMapper = objectMapper,
            zaakNotitieLinkRepository = zaakNotitieLinkRepository,
            caseDocumentResolver = caseDocumentResolver,
            userManagementService = userManagementService,
        ).apply {
            this.url = url
            this.authenticationPluginConfiguration = authenticationMock
        }
    }

    private fun pluginServiceMock(): PluginService = mock {
        on { this.getObjectMapper() } doReturn MapperSingleton.get()
    }

    private fun zakenApiUrl() = "https://zaken.plugin.url"
    private fun zakenApiUri() = URI(zakenApiUrl())

    private fun zaakUrl(id: String = "e1e96e94-e7ff-47d1-9ea1-7c7c81713480") = "${zakenApiUrl()}/zaken/$id"
    private fun zaakUri(id: String = "e1e96e94-e7ff-47d1-9ea1-7c7c81713480") = URI(zaakUrl(id))

    private fun zaaktypeUrl(id: String = "e31e478c-97d5-4164-8e62-12a84a573eba") = "${zakenApiUrl()}/zaaktypen/$id"
    private fun zaaktypeUri(id: String = "e31e478c-97d5-4164-8e62-12a84a573eba") = URI(zaaktypeUrl(id))

    private fun statustypeUrl(id: String = "94cbae11-df23-41f0-9e6a-d122dd9a7a50") = "${zakenApiUrl()}/statustypen/$id"
    private fun statustypeUri(id: String = "94cbae11-df23-41f0-9e6a-d122dd9a7a50") = URI(statustypeUrl(id))

    private fun eigenschapUrl(id: String = "626d6b83-1aeb-478f-87b1-898370342c07") =
        "${zakenApiUrl()}/eigenschappen/$id"

    private fun eigenschapUri(id: String = "626d6b83-1aeb-478f-87b1-898370342c07") = URI(eigenschapUrl(id))

    private fun roltypeUrl(id: String = "a860b0ab-47ca-4471-bff6-6fb53c760f07") = "${zakenApiUrl()}/roltypen/$id"
    private fun roltypeUri(id: String = "a860b0ab-47ca-4471-bff6-6fb53c760f07") = URI(roltypeUrl(id))

    private fun resultaatTypeUrl(id: String = "e85ae64e-4083-44a0-b512-e21c6114bd58") =
        "${zakenApiUrl()}/resultaattypen/$id"

    private fun resultaatTypeUri(id: String = "e85ae64e-4083-44a0-b512-e21c6114bd58") = URI(resultaatTypeUrl(id))

    private fun zaakNotitieUrl(id: String = "bd07950e-19af-4ecf-af83-f2d61de70d34") = "${zakenApiUrl()}/zaaknotities/$id"
    private fun zaakNotitieUri(id: String = "bd07950e-19af-4ecf-af83-f2d61de70d34") = URI(resultaatTypeUrl(id))

    private fun objectUrl() = "https://object.url"
    private fun objectUri() = URI(objectUrl())

    private fun zaakbesluitId1() = "cccb4dd3-f4da-4812-b3a3-c05cd35722b0"
    private fun zaakbesluitUuid1() =
        UUID.fromString("cccb4dd3-f4da-4812-b3a3-c05cd35722b0")

    private fun zaakbesluitId2() = "38f55c4a-370d-4530-9909-b486500d7d17"
    private fun zaakbesluitUuid2() =
        UUID.fromString("38f55c4a-370d-4530-9909-b486500d7d17")

    private fun zaakbesluitUrl1(
        zaakId: String = "15e83392-a68f-4c1a-8b93-932b54b2d83e"
    ) = "${zakenApiUrl()}/zaken/$zaakId/besluiten/${zaakbesluitId1()}"

    private fun zaakbesluitUrl2(
        zaakId: String = "15e83392-a68f-4c1a-8b93-932b54b2d83e"
    ) = "${zakenApiUrl()}/zaken/$zaakId/besluiten/${zaakbesluitId2()}"

    private fun zaakbesluitUri1() = URI(zaakbesluitUrl1())
    private fun zaakbesluitUri2() = URI(zaakbesluitUrl2())

    private fun besluitUrl1(
        besluitId: String = zaakbesluitId1()
    ) = "${zakenApiUrl()}/besluiten/$besluitId"

    private fun besluitUrl2(
        besluitId: String = zaakbesluitId2()
    ) = "${zakenApiUrl()}/besluiten/$besluitId"

    private fun besluitUri1() = URI(besluitUrl1())
    private fun besluitUri2() = URI(besluitUrl2())
    private fun documentUrl() = "https://document.url"

    private fun communicationChannel() = "https://example.com/comminicatiekanaal/example"
}
