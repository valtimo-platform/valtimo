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
package com.ritense.form.service

import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.JsonNodeFactory
import tools.jackson.databind.node.ObjectNode
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.AuthorizationSupportedHelper
import com.ritense.case.service.CaseDefinitionService
import com.ritense.document.domain.impl.JsonDocumentContent
import com.ritense.document.domain.impl.JsonSchema
import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinition
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId
import com.ritense.document.exception.DocumentNotFoundException
import com.ritense.document.service.DocumentSequenceGeneratorService
import com.ritense.document.service.impl.JsonSchemaDocumentDefinitionService
import com.ritense.document.service.impl.JsonSchemaDocumentService
import com.ritense.form.domain.FormDefinitionBlueprintId
import com.ritense.form.domain.FormIoFormDefinition
import com.ritense.form.domain.FormProcessLink
import com.ritense.form.domain.FormSpringContextHelper
import com.ritense.form.service.impl.DefaultFormSubmissionService
import com.ritense.form.service.impl.FormIoFormDefinitionService
import com.ritense.form.web.rest.dto.FormSubmissionResultFailed
import com.ritense.form.web.rest.dto.FormSubmissionResultSucceeded
import com.ritense.processdocument.domain.ProcessDocumentInstance
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId
import com.ritense.processdocument.domain.impl.OperatonProcessJsonSchemaDocumentInstanceId
import com.ritense.processdocument.domain.impl.request.ModifyDocumentAndCompleteTaskRequest
import com.ritense.processdocument.domain.impl.request.ModifyDocumentAndStartProcessRequest
import com.ritense.processdocument.domain.impl.request.NewDocumentAndStartProcessRequest
import com.ritense.processdocument.service.ProcessDefinitionCaseDefinitionService
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.processdocument.service.impl.OperatonProcessJsonSchemaDocumentService
import com.ritense.processdocument.service.impl.result.ModifyDocumentAndCompleteTaskResultFailed
import com.ritense.processdocument.service.impl.result.ModifyDocumentAndCompleteTaskResultSucceeded
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.domain.ActivityTypeWithEventName.START_EVENT_START
import com.ritense.processlink.domain.ActivityTypeWithEventName.USER_TASK_CREATE
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition
import com.ritense.valtimo.operaton.domain.OperatonTask
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.contract.document.event.DocumentRelatedFileSubmittedEvent
import com.ritense.valtimo.contract.event.ExternalDataSubmittedEvent
import com.ritense.valtimo.contract.json.MapperSingleton
import com.ritense.valtimo.contract.json.patch.JsonPatchBuilder
import com.ritense.valtimo.contract.result.FunctionResult
import com.ritense.valtimo.contract.result.OperationError
import com.ritense.valtimo.service.OperatonTaskService
import com.ritense.valueresolver.ValueResolverService
import io.mockk.every
import io.mockk.mockkObject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.isA
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.context.ApplicationContext
import org.springframework.context.ApplicationEventPublisher
import java.net.URI
import java.util.Optional
import java.util.UUID
import java.util.stream.Collectors

class DefaultFormSubmissionServiceTest {

    lateinit var defaultFormSubmissionService: DefaultFormSubmissionService
    lateinit var processLinkService: ProcessLinkService
    lateinit var formDefinitionService: FormIoFormDefinitionService
    lateinit var documentService: JsonSchemaDocumentService
    lateinit var documentDefinitionService: JsonSchemaDocumentDefinitionService
    lateinit var processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService
    lateinit var processDocumentService: OperatonProcessJsonSchemaDocumentService
    lateinit var operatonTaskService: OperatonTaskService
    lateinit var repositoryService: OperatonRepositoryService
    lateinit var applicationEventPublisher: ApplicationEventPublisher
    lateinit var prefillFormService: PrefillFormService
    lateinit var documentSequenceGeneratorService: DocumentSequenceGeneratorService
    lateinit var authorizationService: AuthorizationService
    lateinit var valueResolverService: ValueResolverService
    lateinit var processDocumentAssociationService: ProcessDocumentAssociationService

    lateinit var formProcessLink: FormProcessLink
    lateinit var processDefinition: OperatonProcessDefinition
    lateinit var formDefinition: FormIoFormDefinition
    val caseDefinitionId = CaseDefinitionId.of("person", "1.0.0")

    @BeforeEach
    fun beforeEach() {
        processLinkService = mock()
        formDefinitionService = mock()
        documentService = mock()
        documentDefinitionService = mock()
        processDefinitionCaseDefinitionService = mock()
        processDocumentService = mock()
        operatonTaskService = mock()
        repositoryService = mock()
        applicationEventPublisher = mock()
        prefillFormService = mock()
        authorizationService = mock()
        valueResolverService = mock()
        processDocumentAssociationService = mock()
        mockkObject(AuthorizationSupportedHelper)
        defaultFormSubmissionService = DefaultFormSubmissionService(
            processLinkService,
            formDefinitionService,
            documentService,
            documentDefinitionService,
            processDefinitionCaseDefinitionService,
            processDocumentService,
            operatonTaskService,
            repositoryService,
            applicationEventPublisher,
            prefillFormService,
            authorizationService,
            valueResolverService,
            MapperSingleton.get(),
            processDocumentAssociationService
        )

        val task = mock<OperatonTask>()
        whenever(task.getProcessInstanceId()).thenReturn(PROCESS_INSTANCE_ID)
        whenever(operatonTaskService.findTaskById(TASK_INSTANCE_ID)).thenReturn(task)
        doReturn(FunctionResult.Successful(mock<ProcessDocumentInstance>()))
            .whenever(processDocumentAssociationService).getProcessDocumentInstanceResult(any())

        documentSequenceGeneratorService = mock()
        whenever(documentSequenceGeneratorService.next(any())).thenReturn(1L)

        formProcessLink = formProcessLink()

        processDefinition = mock<OperatonProcessDefinition>()
        whenever(processDefinition.id).thenReturn(PROCESS_DEFINITION_ID)
        whenever(processDefinition.key).thenReturn("myProcessDefinitionKey")
        whenever(processDefinition.getBlueprintId()).thenReturn(CaseDefinitionId("test", "1.0.0"))
        whenever(repositoryService.findProcessDefinitionById(formProcessLink.processDefinitionId))
            .thenReturn(processDefinition)

        formDefinition = formDefinitionOf("user-task", caseDefinitionId)
        whenever(formDefinitionService.getFormDefinitionById(formProcessLink.formDefinitionId))
            .thenReturn(Optional.of(formDefinition))

        whenever(prefillFormService.preSubmissionTransform(any(),any(),any(),any()))
            .thenReturn(JsonPatchBuilder().build())

        every {
            AuthorizationSupportedHelper.checkSupported(any())
        } returns Unit
    }

    @Test
    fun `should handle submission - new document and start process`() {
        //Given
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        //When
        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = null,
            taskInstanceId = null,
            documentDefinitionName = "aName"
        )

        //Then
        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        assertThat(formSubmissionResult.errors()).isEmpty()
        verify(applicationEventPublisher, times(0)).publishEvent(isA<ExternalDataSubmittedEvent>())
        verify(processDocumentService, times(1)).dispatch(isA<NewDocumentAndStartProcessRequest>())
    }

    @Test
    fun `should handle submission - new document and start process - no process document association`() {
        //Given
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        //When
        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = null,
            taskInstanceId = null,
            documentDefinitionName = "aName"
        )

        //Then
        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        assertThat(formSubmissionResult.errors()).isEmpty()
        verifyNoInteractions(processDefinitionCaseDefinitionService)
        verify(applicationEventPublisher, times(0)).publishEvent(isA<ExternalDataSubmittedEvent>())
        verify(processDocumentService, times(1)).dispatch(isA<NewDocumentAndStartProcessRequest>())
    }

    @Test
    fun `should handle submission - modify document and start process`() {
        //Given
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        //When
        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = null,
            documentDefinitionName = null
        )

        //Then
        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        assertThat(formSubmissionResult.errors()).isEmpty()
        verify(applicationEventPublisher, times(0)).publishEvent(isA<ExternalDataSubmittedEvent>())
        verify(processDocumentService, times(1)).dispatch(isA<ModifyDocumentAndStartProcessRequest>())
    }

    @Test
    fun `should handle submission - modify document and complete task`() {
        //Given
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        //When
        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = "myTaskInstanceId",
            documentDefinitionName = null
        )

        //Then
        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        assertThat(formSubmissionResult.errors()).isEmpty()
        verify(applicationEventPublisher, times(0)).publishEvent(isA<ExternalDataSubmittedEvent>())
        verify(processDocumentService, times(1)).dispatch(isA<ModifyDocumentAndCompleteTaskRequest>())
    }

    @Test
    fun `task submission for a document the task does not belong to is rejected before form fields are processed`() {
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)
        doReturn(FunctionResult.Erroneous<ProcessDocumentInstance>(OperationError.FromString(NOT_ASSOCIATED)))
            .whenever(processDocumentAssociationService).getProcessDocumentInstanceResult(any())
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultFailed(OperationError.FromString(NOT_ASSOCIATED)))

        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = TASK_INSTANCE_ID,
            documentDefinitionName = null
        )

        verify(applicationEventPublisher, never()).publishEvent(isA<DocumentRelatedFileSubmittedEvent>())
        verify(processDocumentService, never()).dispatch(any())
        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultFailed::class.java)
        assertThat(formSubmissionResult.errors().map { it.asString() }).containsExactly(NOT_ASSOCIATED)
        verify(processDocumentAssociationService).getProcessDocumentInstanceResult(
            OperatonProcessJsonSchemaDocumentInstanceId.existingId(
                OperatonProcessInstanceId(PROCESS_INSTANCE_ID),
                document.id()
            )
        )
    }

    @Test
    fun `task submission for the task's own document processes form fields`() {
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = TASK_INSTANCE_ID,
            documentDefinitionName = null
        )

        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        verify(applicationEventPublisher).publishEvent(isA<DocumentRelatedFileSubmittedEvent>())
        verify(processDocumentService).dispatch(isA<ModifyDocumentAndCompleteTaskRequest>())
    }

    @Test
    fun `should not handle submission`() {
        val formData = JsonNodeFactory.instance.objectNode()
        formData.put("name", "value")

        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData,
            documentId = UUID.randomUUID().toString(),
            taskInstanceId = "myTaskInstanceId",
            documentDefinitionName = null
        )

        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultFailed::class.java)
        assertThat(formSubmissionResult.errors()).isNotEmpty()
    }

    @Test
    fun `should not find document`() {
        //Given
        val documentId = UUID.randomUUID().toString()
        whenever(documentService.get(documentId))
            .thenThrow(DocumentNotFoundException("Document not found with id: $documentId"))

        //When
        val documentNotFoundException = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData(),
            documentId = documentId,
            taskInstanceId = "myTaskInstanceId",
            documentDefinitionName = null
        )

        //Then
        assertThat(documentNotFoundException).isNotNull()
        assertThat(documentNotFoundException.errors()).isNotEmpty()
        assertThat(documentNotFoundException.errors().stream().map { obj -> obj.asString() }
            .collect(Collectors.joining())).contains(documentId)
    }

    @Test
    fun `should not find process document definition by prodDefId`() {
        //Given
        val documentId: String? = null
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)

        //When
        val documentNotFoundException = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = "myTaskInstanceId",
            documentDefinitionName = null
        )

        //Then
        assertThat(documentNotFoundException).isNotNull()
        assertThat(documentNotFoundException.errors()).isNotEmpty()
    }

    @Test
    fun `should not find process document definition by prodDefId and version`() {
        //Given
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)

        //When
        val documentNotFoundException = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink.id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = "myTaskInstanceId",
            documentDefinitionName = null
        )

        //Then
        assertThat(documentNotFoundException).isNotNull()
        assertThat(documentNotFoundException.errors()).isNotEmpty()
    }

    @Test
    fun `should pass the process link's process definition id when starting a process for a new document`() {
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = null,
            taskInstanceId = null,
            documentDefinitionName = "aName"
        )

        val captor = argumentCaptor<NewDocumentAndStartProcessRequest>()
        verify(processDocumentService).dispatch(captor.capture())
        assertThat(captor.firstValue.processDefinitionId()).isEqualTo(PROCESS_DEFINITION_ID)
    }

    @Test
    fun `should pass the process link's process definition id when starting a process for an existing document`() {
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = null,
            documentDefinitionName = null
        )

        val captor = argumentCaptor<ModifyDocumentAndStartProcessRequest>()
        verify(processDocumentService).dispatch(captor.capture())
        assertThat(captor.firstValue.processDefinitionId()).isEqualTo(PROCESS_DEFINITION_ID)
    }

    @Test
    fun `should pass the process definition id for a building block process started from a case document`() {
        val documentId = UUID.randomUUID().toString()
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(documentService.get(documentId)).thenReturn(document)
        // A building block's main process is started from the case document, so the blueprint on the
        // process definition is a building block id while the document belongs to a case definition.
        whenever(processDefinition.getBlueprintId())
            .thenReturn(BuildingBlockDefinitionId.of("bezwaar", "1.0.0"))
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = documentId,
            taskInstanceId = null,
            documentDefinitionName = null
        )

        val captor = argumentCaptor<ModifyDocumentAndStartProcessRequest>()
        verify(processDocumentService).dispatch(captor.capture())
        assertThat(captor.firstValue.processDefinitionId()).isEqualTo(PROCESS_DEFINITION_ID)
    }

    @Test
    fun `should resolve the document definition name from the building block blueprint when there is no case definition link`() {
        val formData = formData()
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        // A building-block-owned process definition has no case-definition link row, so the blueprint from
        // its version tag is the only thing left to resolve the document definition with.
        whenever(processDefinition.getBlueprintId())
            .thenReturn(BuildingBlockDefinitionId.of("bezwaar", "1.0.0"))
        whenever(processDefinitionCaseDefinitionService.findByProcessDefinitionIdOrNull(any()))
            .thenReturn(null)
        whenever(documentDefinitionService.findByBlueprintId(any()))
            .thenReturn(Optional.of(definition(caseDefinitionId)))
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = null,
            taskInstanceId = null,
            documentDefinitionName = null
        )

        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        val captor = argumentCaptor<NewDocumentAndStartProcessRequest>()
        verify(processDocumentService).dispatch(captor.capture())
        assertThat(captor.firstValue.newDocumentRequest().documentDefinitionName()).isEqualTo("person")
        assertThat(captor.firstValue.newDocumentRequest().buildingBlockDefinitionKey()).isEqualTo("bezwaar")
        assertThat(captor.firstValue.processDefinitionId()).isEqualTo(PROCESS_DEFINITION_ID)
    }

    @Test
    fun `should not submit values of display-only components`() {
        FormSpringContextHelper.setContext(mock<ApplicationContext>())
        val formDefinition = FormIoFormDefinition(
            UUID.randomUUID(),
            "form-example",
            """
                {
                  "display": "form",
                  "components": [
                    { "key": "voornaam", "type": "textfield", "input": true },
                    { "key": "pv.other", "type": "textfield", "input": true },
                    { "key": "mailPreview.body", "type": "valtimo-mail-preview", "input": true },
                    { "key": "pv.mailPreview", "type": "valtimo-mail-preview", "input": true },
                    { "key": "doc.grid", "type": "datagrid", "input": true, "components": [
                      { "key": "name", "type": "textfield", "input": true },
                      { "key": "rowPreview", "type": "valtimo-mail-preview", "input": true },
                      { "key": "mailPreview.ontvangstbevestiging", "type": "valtimo-mail-preview", "input": true }
                    ]},
                    { "key": "pv.container", "type": "container", "input": true, "components": [
                      { "key": "name", "type": "textfield", "input": true },
                      { "key": "preview", "type": "valtimo-mail-preview", "input": true }
                    ]}
                  ]
                }
            """,
            FormDefinitionBlueprintId.forCase(caseDefinitionId),
            false
        )
        whenever(formDefinitionService.getFormDefinitionById(formProcessLink.formDefinitionId))
            .thenReturn(Optional.of(formDefinition))
        val formData = MapperSingleton.get().readTree(
            """
                {
                  "voornaam": "jan",
                  "mailPreview": { "body": "<img src=x onerror=alert(1)>" },
                  "pv": { "other": "value", "mailPreview": "<img src=x onerror=alert(1)>",
                    "container": { "name": "n", "preview": "<img src=x onerror=alert(1)>" } },
                  "doc": { "grid": [ { "name": "a", "rowPreview": "<img src=x onerror=alert(1)>",
                    "mailPreview.ontvangstbevestiging": "<img src=x onerror=alert(1)>" } ] }
                }
            """
        ) as ObjectNode
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = null,
            taskInstanceId = null,
            documentDefinitionName = "aName"
        )

        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        val captor = argumentCaptor<Map<String, Any?>>()
        verify(valueResolverService, times(2)).preProcessValuesForNewDocument(captor.capture(), any<String>())
        val submittedKeys = captor.allValues.flatMap { it.keys }
        assertThat(submittedKeys).contains("doc:/voornaam", "pv:other")
        assertThat(submittedKeys).doesNotContain("doc:/mailPreview/body", "pv:mailPreview")
        val submitted = captor.allValues.fold(emptyMap<String, Any?>()) { acc, map -> acc + map }
        assertThat(submitted.toString()).doesNotContain("rowPreview", "onerror", "preview=", "ontvangstbevestiging")
    }

    @Test
    fun `should not submit values of document preview components`() {
        FormSpringContextHelper.setContext(mock<ApplicationContext>())
        val formDefinition = FormIoFormDefinition(
            UUID.randomUUID(),
            "form-example",
            """
                {
                  "display": "form",
                  "components": [
                    { "key": "voornaam", "type": "textfield", "input": true },
                    { "key": "pv.other", "type": "textfield", "input": true },
                    { "key": "beschikking", "type": "valtimo-document-preview", "input": true,
                      "properties": { "sourceKey": "pv:beschikkingUrl" } },
                    { "key": "bijlage", "type": "valtimo-document-preview", "input": true,
                      "properties": { "sourceKey": "doc:bijlagen" } }
                  ]
                }
            """,
            FormDefinitionBlueprintId.forCase(caseDefinitionId),
            false
        )
        whenever(formDefinitionService.getFormDefinitionById(formProcessLink.formDefinitionId))
            .thenReturn(Optional.of(formDefinition))
        val formData = MapperSingleton.get().readTree(
            """
                {
                  "voornaam": "jan",
                  "pv": { "other": "value" },
                  "beschikking": "/api/v1/documenten-api/plugin/files/doc/download",
                  "bijlage": [ { "originalName": "aanvraag.pdf", "data": { "resourceId": "temp-1" } } ]
                }
            """
        ) as ObjectNode
        val document = createDocument(JsonDocumentContent.build(formData), caseDefinitionId)
        whenever(processDocumentService.dispatch(any()))
            .thenReturn(ModifyDocumentAndCompleteTaskResultSucceeded(document))

        val formSubmissionResult = defaultFormSubmissionService.handleSubmission(
            processLinkId = formProcessLink(START_EVENT_START).id,
            formData = formData,
            documentId = null,
            taskInstanceId = null,
            documentDefinitionName = "aName"
        )

        assertThat(formSubmissionResult).isInstanceOf(FormSubmissionResultSucceeded::class.java)
        val captor = argumentCaptor<Map<String, Any?>>()
        verify(valueResolverService, times(2)).preProcessValuesForNewDocument(captor.capture(), any())
        val submittedKeys = captor.allValues.flatMap { it.keys }
        assertThat(submittedKeys).contains("doc:/voornaam", "pv:other")
        assertThat(submittedKeys).doesNotContain("pv:beschikkingUrl", "doc:bijlagen", "doc:/beschikking", "doc:/bijlage")
        val submitted = captor.allValues.fold(emptyMap<String, Any?>()) { acc, map -> acc + map }
        assertThat(submitted.toString()).doesNotContain("documenten-api", "temp-1")
    }

    private fun formProcessLink(activityType: ActivityTypeWithEventName = USER_TASK_CREATE): FormProcessLink {
        val formProcessLink = FormProcessLink(
            id = UUID.randomUUID(),
            processDefinitionId = "11111111-1111-1111-1111-111111111111",
            activityId = "myActivityId",
            activityType = activityType,
            formDefinitionId = UUID.fromString("22222222-2222-2222-2222-222222222222"),
            viewModelEnabled = false
        )
        whenever(processLinkService.getProcessLink(formProcessLink.id, FormProcessLink::class.java))
            .thenReturn(formProcessLink)
        return formProcessLink
    }

    private fun formDefinitionOf(formDefinitionId: String, caseDefinitionId: CaseDefinitionId): FormIoFormDefinition {
        val formDefinition = rawFormDefinition(formDefinitionId)
        return FormIoFormDefinition(UUID.randomUUID(), "form-example", formDefinition, FormDefinitionBlueprintId.forCase(caseDefinitionId), false)
    }

    private fun rawFormDefinition(formDefinitionId: String): String {
        return requireNotNull(Thread.currentThread().contextClassLoader.getResourceAsStream("config/case/person/1-0-0/form/$formDefinitionId.form.json"))
            .bufferedReader().use { it.readText() }
    }

    private fun definition(caseDefinitionId: CaseDefinitionId): JsonSchemaDocumentDefinition {
        val jsonSchemaDocumentDefinitionId = JsonSchemaDocumentDefinitionId.of("person", caseDefinitionId)
        val jsonSchema = JsonSchema.fromResourceUri(path(jsonSchemaDocumentDefinitionId.name()))
        return JsonSchemaDocumentDefinition(jsonSchemaDocumentDefinitionId, jsonSchema)
    }

    private fun createDocument(content: JsonDocumentContent, caseDefinitionId: CaseDefinitionId): JsonSchemaDocument {
        return JsonSchemaDocument.create(
            definition(caseDefinitionId),
            content,
            USERNAME,
            documentSequenceGeneratorService,
            null
        )
            .resultingDocument()
            .orElseThrow()
    }

    private fun path(name: String): URI? {
        return URI.create(String.format("config/case/person/1-0-0/document/definition/%s.document-definition.json", "$name.schema"))
    }

    private fun formData(): ObjectNode {
        val formData = JsonNodeFactory.instance.objectNode()
        formData.put("voornaam", "jan")

        //Number
        formData.put("number", 123)

        //Checkbox
        formData.put("checkbox", true)

        //Select Boxes
        val dataSelectBoxes = JsonNodeFactory.instance.objectNode()
        dataSelectBoxes.put("option1", "true")
        formData.set("selectBoxes", dataSelectBoxes)

        //Date / Time
        formData.put("dateTime", "2020-09-24T12:00:00+02:00")

        //Tags
        formData.put("tags", "tag1,tag2,tag3")

        //Phone Number
        formData.put("phoneNumber", "(020) 697-8255")

        //Url
        formData.put("url", "http://www.nu.nl")

        //Email
        formData.put("email", "a@a.com")

        //Radio
        formData.put("radio", "radio1")

        //Password
        formData.put("password", "password")

        //Upload
        val bijlageArray = JsonNodeFactory.instance.arrayNode()
        val file = JsonNodeFactory.instance.objectNode()
        file.put("storage", "url")
        file.put("name", "test-736b4bfc-5ed0-4fac-a9c2-89629ccbe451.rtf")
        file.put(
            "url",
            "https://console.test.valtimo.nl/api/v1/form-file?baseUrl=http%3A%2F%2Flocalhost%3A4200&project=&form=/test-736b4bfc-5ed0-4fac-a9c2-89629ccbe451.rtf"
        )
        file.put("size", 391)
        file.put("type", "text/rtf")
        val data = JsonNodeFactory.instance.objectNode()
        data.put("key", "test-736b4bfc-5ed0-4fac-a9c2-89629ccbe451.rtf")
        data.put("resourceId", "736b4bfc-5ed0-4fac-a9c2-89629ccbe451")
        data.put("baseUrl", "http://localhost:4200")
        data.put("project", "")
        data.put("form", "")
        file.set("data", data)
        file.put("originalName", "test.rtf")
        bijlageArray.add(file)
        formData.set("bijlagen", bijlageArray)
        return formData
    }

    companion object {
        private const val USERNAME = "test@test.com"
        private const val PROCESS_DEFINITION_KEY = "formlink-one-task-process"
        private const val PROCESS_DEFINITION_ID = "myProcessDefinitionKey:1:33333333-3333-3333-3333-333333333333"
        private const val TASK_INSTANCE_ID = "myTaskInstanceId"
        private const val PROCESS_INSTANCE_ID = "44444444-4444-4444-4444-444444444444"
        private const val NOT_ASSOCIATED = "Corresponding process-document-instance is not associated with process-document-instance-id"
    }
}
