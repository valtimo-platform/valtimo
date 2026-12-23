/*
 * Copyright 2015-2024 Ritense BV, the Netherlands.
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

package com.ritense.processdocument.service.impl;

import com.ritense.authorization.Action;
import com.ritense.authorization.AuthorizationContext;
import com.ritense.authorization.AuthorizationService;
import com.ritense.authorization.request.AuthorizationResourceContext;
import com.ritense.authorization.request.EntityAuthorizationRequest;
import com.ritense.authorization.request.RelatedEntityAuthorizationRequest;
import com.ritense.document.domain.Document;
import com.ritense.document.domain.impl.JsonSchemaDocument;
import com.ritense.document.domain.impl.JsonSchemaDocumentId;
import com.ritense.document.service.impl.JsonSchemaDocumentService;
import com.ritense.processdocument.domain.ProcessInstanceId;
import com.ritense.processdocument.domain.impl.OperatonProcessInstanceId;
import com.ritense.processdocument.domain.impl.OperatonProcessJsonSchemaDocumentInstanceId;
import com.ritense.processdocument.domain.impl.request.ModifyDocumentAndCompleteTaskRequest;
import com.ritense.processdocument.domain.impl.request.ModifyDocumentAndStartProcessRequest;
import com.ritense.processdocument.domain.impl.request.NewDocumentAndStartProcessRequest;
import com.ritense.processdocument.domain.impl.request.NewDocumentForRunningProcessRequest;
import com.ritense.processdocument.domain.impl.request.StartProcessForDocumentRequest;
import com.ritense.processdocument.domain.request.Request;
import com.ritense.processdocument.helper.GetJsonSchemaDocumentHelper;
import com.ritense.processdocument.service.ProcessDocumentAssociationService;
import com.ritense.processdocument.service.ProcessDocumentService;
import com.ritense.processdocument.service.impl.result.ModifyDocumentAndCompleteTaskResultFailed;
import com.ritense.processdocument.service.impl.result.ModifyDocumentAndCompleteTaskResultSucceeded;
import com.ritense.processdocument.service.impl.result.ModifyDocumentAndStartProcessResultFailed;
import com.ritense.processdocument.service.impl.result.ModifyDocumentAndStartProcessResultSucceeded;
import com.ritense.processdocument.service.impl.result.NewDocumentAndStartProcessResultFailed;
import com.ritense.processdocument.service.impl.result.NewDocumentAndStartProcessResultSucceeded;
import com.ritense.processdocument.service.impl.result.NewDocumentForRunningProcessResultFailed;
import com.ritense.processdocument.service.impl.result.NewDocumentForRunningProcessResultSucceeded;
import com.ritense.processdocument.service.impl.result.StartProcessForDocumentResultFailed;
import com.ritense.processdocument.service.impl.result.StartProcessForDocumentResultSucceeded;
import com.ritense.processdocument.service.result.DocumentFunctionResult;
import com.ritense.processdocument.service.result.ModifyDocumentAndCompleteTaskResult;
import com.ritense.processdocument.service.result.ModifyDocumentAndStartProcessResult;
import com.ritense.processdocument.service.result.NewDocumentAndStartProcessResult;
import com.ritense.processdocument.service.result.NewDocumentForRunningProcessResult;
import com.ritense.processdocument.service.result.StartProcessForDocumentResult;
import com.ritense.valtimo.contract.document.CaseDocumentResolver;
import com.ritense.valtimo.contract.result.FunctionResult;
import com.ritense.valtimo.contract.result.OperationError;
import com.ritense.valtimo.operaton.authorization.OperatonExecutionActionProvider;
import com.ritense.valtimo.operaton.domain.OperatonExecution;
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition;
import com.ritense.valtimo.operaton.domain.OperatonTask;
import com.ritense.valtimo.operaton.domain.ProcessInstanceWithDefinition;
import com.ritense.valtimo.service.OperatonProcessService;
import com.ritense.valtimo.service.OperatonTaskService;
import java.util.Map;
import java.util.UUID;
import org.operaton.bpm.engine.delegate.VariableScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

import static com.ritense.authorization.AuthorizationContext.runWithoutAuthorization;
import static com.ritense.document.service.JsonSchemaDocumentActionProvider.CREATE;
import static com.ritense.document.service.JsonSchemaDocumentActionProvider.VIEW;
import static com.ritense.valtimo.operaton.authorization.OperatonTaskActionProvider.COMPLETE;

public class OperatonProcessJsonSchemaDocumentService implements ProcessDocumentService {

    private static final Logger logger = LoggerFactory.getLogger(OperatonProcessJsonSchemaDocumentService.class);
    private final JsonSchemaDocumentService documentService;
    private final OperatonTaskService operatonTaskService;
    private final OperatonProcessService operatonProcessService;
    private final ProcessDocumentAssociationService processDocumentAssociationService;
    private final AuthorizationService authorizationService;
    private final CaseDocumentResolver caseDocumentResolver;

    public OperatonProcessJsonSchemaDocumentService(
        JsonSchemaDocumentService documentService, OperatonTaskService operatonTaskService,
        OperatonProcessService operatonProcessService,
        ProcessDocumentAssociationService processDocumentAssociationService,
        AuthorizationService authorizationService,
        CaseDocumentResolver caseDocumentResolver
    ) {
        this.documentService = documentService;
        this.operatonTaskService = operatonTaskService;
        this.operatonProcessService = operatonProcessService;
        this.processDocumentAssociationService = processDocumentAssociationService;
        this.authorizationService = authorizationService;
        this.caseDocumentResolver = caseDocumentResolver;
    }

    @Override
    @Transactional
    public DocumentFunctionResult dispatch(Request request) {
        if (request instanceof NewDocumentAndStartProcessRequest newDocumentAndStartProcessRequest) {
            return newDocumentAndStartProcess(newDocumentAndStartProcessRequest);
        } else if (request instanceof ModifyDocumentAndCompleteTaskRequest modifyDocumentAndCompleteTaskRequest) {
            return modifyDocumentAndCompleteTask(modifyDocumentAndCompleteTaskRequest);
        } else if (request instanceof NewDocumentForRunningProcessRequest newDocumentForRunningProcessRequest) {
            return newDocumentForRunningProcess(newDocumentForRunningProcessRequest);
        } else if (request instanceof ModifyDocumentAndStartProcessRequest modifyDocumentAndStartProcessRequest) {
            return modifyDocumentAndStartProcess(modifyDocumentAndStartProcessRequest);
        }
        throw new UnsupportedOperationException();
    }

    @Override
    @Transactional
    public NewDocumentAndStartProcessResult newDocumentAndStartProcess(
        final NewDocumentAndStartProcessRequest request
    ) {
        try {
            final var processDefinitionKey = request.processDefinitionKey();
            final var newDocumentRequest = request.newDocumentRequest();

            final var newDocumentResult = runWithoutAuthorization(
                () -> documentService.createDocument(newDocumentRequest));

            if (newDocumentResult.resultingDocument().isEmpty()) {
                return new NewDocumentAndStartProcessResultFailed(newDocumentResult.errors());
            }

            final var document = newDocumentResult.resultingDocument().orElseThrow();

            authorizationService.requirePermission(
                new EntityAuthorizationRequest<>(
                    JsonSchemaDocument.class,
                    CREATE,
                    document
                )
            );

            final var processInstanceWithDefinition = startProcess(
                request.processDefinitionId(),
                document,
                processDefinitionKey,
                request.getProcessVars()
            );

            final var operatonProcessInstanceId = new OperatonProcessInstanceId(
                processInstanceWithDefinition.getProcessInstanceDto().getId());
            runWithoutAuthorization(() ->
                processDocumentAssociationService.createProcessDocumentInstance(
                    operatonProcessInstanceId.toString(),
                    UUID.fromString(document.id().toString()),
                    processInstanceWithDefinition.getProcessDefinition().getName()
                )
            );

            request.doAdditionalModifications(document);

            return new NewDocumentAndStartProcessResultSucceeded(
                document,
                operatonProcessInstanceId
            );
        } catch (Exception ex) {
            return new NewDocumentAndStartProcessResultFailed(parseAndLogException(ex));
        }
    }

    @Override
    @Transactional
    public ModifyDocumentAndCompleteTaskResult modifyDocumentAndCompleteTask(
        final ModifyDocumentAndCompleteTaskRequest request
    ) {
        try {
            final var taskResult = findTaskById(request.taskId());
            if (!taskResult.hasResult()) {
                return new ModifyDocumentAndCompleteTaskResultFailed(taskResult.errors());
            }

            final var task = taskResult.resultingValue().orElseThrow();

            authorizationService.requirePermission(
                new EntityAuthorizationRequest<>(
                    OperatonTask.class,
                    COMPLETE,
                    task
                )
            );

            final var modifyDocumentRequest = request.modifyDocumentRequest();
            final var modifiedDocumentId = JsonSchemaDocumentId.existingId(
                UUID.fromString(modifyDocumentRequest.documentId()));
            final var processInstanceId = new OperatonProcessInstanceId(task.getProcessInstanceId());

            final var processDocumentInstanceResult = runWithoutAuthorization(() ->
                processDocumentAssociationService.getProcessDocumentInstanceResult(
                    OperatonProcessJsonSchemaDocumentInstanceId.existingId(processInstanceId, modifiedDocumentId)
                )
            );

            if (!processDocumentInstanceResult.hasResult()) {
                return new ModifyDocumentAndCompleteTaskResultFailed(processDocumentInstanceResult.errors());
            }

            final var modifyDocumentResult = runWithoutAuthorization(
                () -> documentService.modifyDocument(modifyDocumentRequest));
            if (modifyDocumentResult.resultingDocument().isEmpty()) {
                return new ModifyDocumentAndCompleteTaskResultFailed(modifyDocumentResult.errors());
            }

            final var document = modifyDocumentResult.resultingDocument().orElseThrow();

            request.doAdditionalModifications(document);

            AuthorizationContext.runWithoutAuthorization(
                () -> {
                    operatonTaskService.completeTaskWithFormData(request.taskId(), request.getProcessVars());
                    return null;
                });

            return new ModifyDocumentAndCompleteTaskResultSucceeded(document);
        } catch (Exception ex) {
            return new ModifyDocumentAndCompleteTaskResultFailed(parseAndLogException(ex));
        }
    }

    @Override
    @Transactional
    public NewDocumentForRunningProcessResult newDocumentForRunningProcess(
        final NewDocumentForRunningProcessRequest request
    ) {
        try {
            final var processInstanceId = new OperatonProcessInstanceId(request.processInstanceId());
            final var newDocumentRequest = request.newDocumentRequest();

            final var newDocumentResult = runWithoutAuthorization(
                () -> documentService.createDocument(newDocumentRequest));

            if (newDocumentResult.resultingDocument().isEmpty()) {
                return new NewDocumentForRunningProcessResultFailed(newDocumentResult.errors());
            }

            final var document = newDocumentResult.resultingDocument().orElseThrow();

            authorizationService.requirePermission(
                new EntityAuthorizationRequest<>(
                    JsonSchemaDocument.class,
                    CREATE,
                    document
                )
            );

            final String processName = runWithoutAuthorization(
                () -> operatonProcessService.getLatestDefinitionByKeyAndBlueprint(request.newDocumentRequest().blueprintId(), request.processDefinitionKey()).getName());
            processDocumentAssociationService.createProcessDocumentInstance(
                request.processInstanceId(),
                UUID.fromString(document.id().toString()),
                processName
            );

            request.doAdditionalModifications(document);

            return new NewDocumentForRunningProcessResultSucceeded(
                document,
                processInstanceId
            );
        } catch (Exception ex) {
            return new NewDocumentForRunningProcessResultFailed(parseAndLogException(ex));
        }
    }

    @Override
    @Transactional
    public ModifyDocumentAndStartProcessResult modifyDocumentAndStartProcess(
        final ModifyDocumentAndStartProcessRequest request
    ) {
        try {
            final var originalDocument = runWithoutAuthorization(
                () -> documentService.get(request.modifyDocumentRequest().documentId()));
            requireStartProcessPermission(request.processDefinitionId(), request.processDefinitionKey(), originalDocument);

            //Part 1 Modify document; checks MODIFY on the unmodified document
            final var modifyDocumentResult = documentService.modifyDocument(request.modifyDocumentRequest());

            if (modifyDocumentResult.resultingDocument().isEmpty()) {
                return new ModifyDocumentAndStartProcessResultFailed(modifyDocumentResult.errors());
            }
            final var document = modifyDocumentResult.resultingDocument().orElseThrow();

            request.doAdditionalModifications(document);

            //Part 2 process start
            final var processDefinitionKey = request.processDefinitionKey();
            final var processInstanceWithDefinition = startProcess(
                request.processDefinitionId(), document, processDefinitionKey, request.getProcessVars());
            final var operatonProcessInstanceId = new OperatonProcessInstanceId(
                processInstanceWithDefinition.getProcessInstanceDto().getId()
            );

            runWithoutAuthorization(() -> {
                if (processDocumentAssociationService.findProcessDocumentInstance(operatonProcessInstanceId).isEmpty()) {
                    processDocumentAssociationService.createProcessDocumentInstance(
                        operatonProcessInstanceId.toString(),
                        UUID.fromString(document.id().toString()),
                        processInstanceWithDefinition.getProcessDefinition().getName()
                    );
                }
                return null;
            });

            return new ModifyDocumentAndStartProcessResultSucceeded(document, operatonProcessInstanceId);
        } catch (RuntimeException ex) {
            return new ModifyDocumentAndStartProcessResultFailed(parseAndLogException(ex));
        }
    }

    public StartProcessForDocumentResult startProcessForDocument(StartProcessForDocumentRequest request) {
        try {
            //Part 1 find document
            final var optionalDocument = runWithoutAuthorization(() -> documentService.findBy(request.getDocumentId()));

            if (optionalDocument.isEmpty()) {
                return new StartProcessForDocumentResultFailed(
                    new OperationError.FromString("Document could not be found"));
            }

            final var document = optionalDocument.get();

            authorizationService.requirePermission(
                new EntityAuthorizationRequest<>(
                    JsonSchemaDocument.class,
                    VIEW,
                    document
                )
            );

            //Part 2 process start
            final var processDefinitionKey = request.getProcessDefinitionKey();
            final var processInstanceWithDefinition = startProcess(
                request.getProcessDefinitionId(), document, processDefinitionKey, request.getProcessVars());
            final var operatonProcessInstanceId = new OperatonProcessInstanceId(
                processInstanceWithDefinition.getProcessInstanceDto().getId()
            );

            // Starting the process may already have associated the instance with another document: a building
            // block's start event listener creates the building block document and points the association at
            // it. Leave that association alone, the same way modifyDocumentAndStartProcess does.
            runWithoutAuthorization(() -> {
                if (processDocumentAssociationService.findProcessDocumentInstance(operatonProcessInstanceId).isEmpty()) {
                    processDocumentAssociationService.createProcessDocumentInstance(
                        operatonProcessInstanceId.toString(),
                        document.id().getId(),
                        processInstanceWithDefinition.getProcessDefinition().getName()
                    );
                }
                return null;
            });

            request.doAdditionalModifications(document);

            return new StartProcessForDocumentResultSucceeded(document, operatonProcessInstanceId);
        } catch (RuntimeException ex) {
            return new StartProcessForDocumentResultFailed(parseAndLogException(ex));
        }
    }

    /**
     * Gets the document ID for the given process instance.
     * The document is determined by:
     * 1. Looking up the process's business key (which is set to the document ID)
     * 2. Falling back to the ProcessDocumentInstance association (if it exists)
     * This works for both case processes (business key = case document ID) and
     * building block processes (business key = building block document ID).
     */
    public JsonSchemaDocumentId getDocumentId(
        @Nullable ProcessInstanceId processInstanceId,
        @Nullable VariableScope variableScope
    ) {
        denyAuthorization();

        UUID documentId = variableScope != null
            ? GetJsonSchemaDocumentHelper.getJsonSchemaDocumentIdOrNull(variableScope)
            : null;

        if (documentId != null) {
            return JsonSchemaDocumentId.existingId(documentId);
        }

        if (processInstanceId == null) {
            return null;
        }

        String businessKey = operatonProcessService.findProcessInstanceById(processInstanceId.toString())
            .orElseThrow(() -> new RuntimeException("Process instance not found by id " + processInstanceId))
            .getBusinessKey();

        if (businessKey != null && GetJsonSchemaDocumentHelper.UUID_REGEX.matches(businessKey)) {
            return JsonSchemaDocumentId.existingId(UUID.fromString(businessKey));
        }

        var processDocumentInstance = processDocumentAssociationService
            .findProcessDocumentInstance(processInstanceId)
            .orElse(null);
        if (processDocumentInstance != null) {
            var jsonSchemaDocumentId = processDocumentInstance.processDocumentInstanceId().documentId();
            return JsonSchemaDocumentId.existingId(jsonSchemaDocumentId);
        }

        return null;
    }

    public JsonSchemaDocument getDocument(ProcessInstanceId processInstanceId, VariableScope variableScope) {
        final var document = runWithoutAuthorization(
            () -> documentService.get(getDocumentId(processInstanceId, variableScope).toString())
        );

        authorizationService.requirePermission(
            new EntityAuthorizationRequest<>(
                JsonSchemaDocument.class,
                VIEW,
                document
            )
        );

        return document;
    }

    public JsonSchemaDocumentId getCaseDocumentId(
        ProcessInstanceId processInstanceId,
        @Nullable VariableScope variableScope
    ) {
        var documentId = getDocumentId(processInstanceId, variableScope);
        if (documentId == null) {
            return null;
        }
        var caseDocumentId = caseDocumentResolver.resolveCaseDocumentId(documentId.getId());
        return JsonSchemaDocumentId.existingId(caseDocumentId);
    }

    public JsonSchemaDocument getCaseDocument(
        ProcessInstanceId processInstanceId,
        @Nullable VariableScope variableScope
    ) {
        var caseDocumentId = getCaseDocumentId(processInstanceId, variableScope);
        if (caseDocumentId == null) {
            return null;
        }
        return documentService.getDocumentBy(caseDocumentId);
    }

    /**
     * Starts the process for a document. When the caller knows the exact process definition version -
     * for instance because the request originated from a process link - that version is started
     * directly. Otherwise the definition is resolved from its key and the document's blueprint, which
     * cannot tell versions of a blueprint-owned process apart.
     */
    private void requireStartProcessPermission(
        @Nullable String processDefinitionId,
        String processDefinitionKey,
        JsonSchemaDocument document
    ) {
        final var definitionId = processDefinitionId != null
            ? processDefinitionId
            : operatonProcessService
                .findProcessDefinitionToStart(processDefinitionKey, document.definitionId().asBlueprintId())
                .getId();
        authorizationService.requirePermission(
            new RelatedEntityAuthorizationRequest<>(
                OperatonExecution.class,
                OperatonExecutionActionProvider.CREATE,
                OperatonProcessDefinition.class,
                definitionId
            ).withContext(new AuthorizationResourceContext<>(JsonSchemaDocument.class, document))
        );
    }

    private ProcessInstanceWithDefinition startProcess(
        @Nullable String processDefinitionId,
        Document document,
        String processDefinitionKey,
        Map<String, Object> processVars
    ) {
        return runWithoutAuthorization(() -> {
            if (processDefinitionId != null) {
                return operatonProcessService.startProcessById(
                    processDefinitionId,
                    document.id().toString(),
                    processVars
                );
            }
            return operatonProcessService.startProcess(
                processDefinitionKey,
                document.id().toString(),
                document.definitionId().asBlueprintId(),
                processVars
            );
        });
    }

    private FunctionResult<OperatonTask, OperationError> findTaskById(String taskId) {
        try {
            final var task = runWithoutAuthorization(() ->
                operatonTaskService.findTaskById(taskId)
            );
            return
                new FunctionResult.Successful<>(task);
        } catch (RuntimeException ex) {
            var error = new OperationError.FromException(ex);
            return new FunctionResult.Erroneous<>(error);
        }
    }

    private OperationError parseAndLogException(Exception ex) {
        final UUID referenceId = UUID.randomUUID();
        logger.error("Unexpected error occurred - {}", referenceId, ex);
        return new OperationError.FromString(
            "Unexpected error occurred, please contact support - referenceId: " + referenceId);
    }

    private void denyAuthorization() {
        authorizationService.requirePermission(
            new EntityAuthorizationRequest<>(
                JsonSchemaDocument.class,
                Action.deny()
            )
        );
    }

}
