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

package com.ritense.documentenapi.service

import com.ritense.document.domain.Document
import com.ritense.document.domain.DocumentDefinition
import com.ritense.document.service.DocumentService
import com.ritense.documentenapi.domain.DocumentenApiObjectLink
import com.ritense.documentenapi.owner.CaseDocumentsOwner
import com.ritense.documentenapi.repository.DocumentenApiObjectLinkRepository
import com.ritense.valueresolver.ValueResolverService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.net.URI
import java.util.Optional
import java.util.UUID

class DocumentenApiObjectLinkServiceTest {

    private val repository: DocumentenApiObjectLinkRepository = mock()
    private val documentService: DocumentService = mock()
    private val valueResolverService: ValueResolverService = mock()
    private val service = DocumentenApiObjectLinkService(repository, documentService, valueResolverService)

    private val caseDocumentId = UUID.randomUUID()
    private val objectLink = DocumentenApiObjectLink("inwonerplan", "doc:/planUrl", "plan", listOf("http://catalogi/iot/1"))

    private fun caseOf(definitionName: String) {
        val definitionId = mock<DocumentDefinition.Id>()
        whenever(definitionId.name()).thenReturn(definitionName)
        val document = mock<Document>()
        whenever(document.definitionId()).thenReturn(definitionId)
        whenever(documentService.get(caseDocumentId.toString())).thenReturn(document)
    }

    @Test
    fun `resolves the object of a case from its case definition's object link`() {
        caseOf("inwonerplan")
        whenever(repository.findById("inwonerplan")).thenReturn(Optional.of(objectLink))
        whenever(valueResolverService.resolveValues(caseDocumentId.toString(), listOf("doc:/planUrl")))
            .thenReturn(mapOf("doc:/planUrl" to " http://openplan/plannen/1 "))

        assertEquals(
            CaseDocumentsOwner(URI("http://openplan/plannen/1"), CaseDocumentsOwner.Kind.OBJECT, "plan"),
            service.resolveObject(caseDocumentId)
        )
        assertEquals(listOf(URI("http://catalogi/iot/1")), service.getInformatieobjecttypen("inwonerplan"))
    }

    @Test
    fun `a case definition without object link, or a case without object, has no object`() {
        caseOf("bezwaar")
        whenever(repository.findById("bezwaar")).thenReturn(Optional.empty())
        assertNull(service.resolveObject(caseDocumentId))
        verify(valueResolverService, never()).resolveValues(any<String>(), any<Collection<String>>())

        caseOf("inwonerplan")
        whenever(repository.findById("inwonerplan")).thenReturn(Optional.of(objectLink))
        whenever(valueResolverService.resolveValues(caseDocumentId.toString(), listOf("doc:/planUrl")))
            .thenReturn(mapOf("doc:/planUrl" to null))
        assertNull(service.resolveObject(caseDocumentId))
    }

    @Test
    fun `an object link needs an object URL expression and a valid object type`() {
        assertThrows<IllegalArgumentException> { service.save(objectLink.copy(objectUrl = " ")) }
        assertThrows<IllegalArgumentException> { service.save(objectLink.copy(objectType = "Plan type")) }
        whenever(repository.save(objectLink)).thenReturn(objectLink)
        assertEquals(objectLink, service.save(objectLink))
    }
}
