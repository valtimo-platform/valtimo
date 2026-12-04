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

package com.ritense.processdocument.autoconfigure

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationService
import com.ritense.case.repository.TaskListColumnRepository
import com.ritense.case.service.CaseDefinitionService
import com.ritense.document.DocumentCaseDefinitionPredicateProvider
import com.ritense.document.repository.impl.JsonSchemaDocumentRepository
import com.ritense.document.service.DocumentService
import com.ritense.document.service.impl.JsonSchemaDocumentService
import com.ritense.processdocument.domain.impl.delegate.DocumentDelegate
import com.ritense.processdocument.exporter.CaseDefinitionProcessLinkExporter
import com.ritense.processdocument.exporter.ProcessDocumentLinkExporter
import com.ritense.processdocument.importer.CaseDefinitionProcessLinkImporter
import com.ritense.processdocument.importer.ProcessDocumentLinkImporter
import com.ritense.processdocument.listener.CaseAssigneeListener
import com.ritense.processdocument.listener.CaseAssigneeTaskCreatedListener
import com.ritense.processdocument.listener.CaseTaskTeamAutoAssignListener
import com.ritense.processdocument.listener.DecisionCaseEventListener
import com.ritense.processdocument.listener.ProcessDefinitionCaseEventListener
import com.ritense.processdocument.listener.ProcessDocumentLinkEventListener
import com.ritense.processdocument.operaton.authorization.OperatonTaskDocumentMapper
import com.ritense.processdocument.repository.CaseDefinitionProcessLinkRepository
import com.ritense.processdocument.repository.OperatonExecutionCaseDefinitionMapper
import com.ritense.processdocument.repository.OperatonExecutionJsonSchemaDocumentMapper
import com.ritense.processdocument.repository.OperatonProcessDefinitionCaseDefinitionMapper
import com.ritense.processdocument.migration.CaseProcessDefinitionBlueprintResolver
import com.ritense.processdocument.migration.CaseUndeployedRunningProcessResolver
import com.ritense.processdocument.migration.ProcessActivityMapper
import com.ritense.processdocument.migration.ProcessMigrationActivityValidator
import com.ritense.processdocument.migration.ProcessMigrationComponentValidator
import com.ritense.processdocument.migration.ProcessDefinitionBlueprintResolver
import com.ritense.processdocument.migration.ProcessMigrationComponentExecutor
import com.ritense.processdocument.migration.ProcessMigrationComponentSuggester
import com.ritense.processdocument.migration.ProcessMigrationVariableResolver
import com.ritense.processdocument.repository.ProcessDefinitionCaseDefinitionRepository
import com.ritense.valtimo.migration.repository.ProcessMigrationConfigurationRepository
import com.ritense.valtimo.operaton.repository.OperatonExecutionRepository
import com.ritense.processdocument.repository.ProcessDocumentInstanceRepository
import com.ritense.processdocument.repository.TaskQuickSearchRepository
import com.ritense.processdocument.service.CaseCorrelationBusinessKeyProvider
import com.ritense.processdocument.service.CaseCorrelationStartTargetProvider
import com.ritense.processdocument.service.CaseDefinitionProcessLinkService
import com.ritense.processdocument.service.CaseTaskListSearchService
import com.ritense.processdocument.service.CorrelationService
import com.ritense.processdocument.service.DocumentTaskCaseDefinitionSpecificationFactory
import com.ritense.processdocument.service.CorrelationServiceImpl
import com.ritense.processdocument.service.DefaultProcessDefinitionCaseDefinitionLinker
import com.ritense.processdocument.service.DocumentDelegateService
import com.ritense.processdocument.service.DraftProcessDefinitionCaseDefinitionFinalizationChecker
import com.ritense.processdocument.service.ProcessDefinitionCaseDefinitionService
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.processdocument.service.ProcessDocumentDeletedEventListener
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processdocument.service.ProcessDocumentsService
import com.ritense.processdocument.service.StartableProcessItemProvider
import com.ritense.processdocument.service.TaskQuickSearchService
import com.ritense.processdocument.service.ValueResolverDelegateService
import com.ritense.processdocument.service.impl.OperatonProcessJsonSchemaDocumentService
import com.ritense.processdocument.tasksearch.TaskSearchFieldExporter
import com.ritense.processdocument.tasksearch.TaskSearchFieldImporter
import com.ritense.processdocument.web.CaseDefinitionProcessManagementResource
import com.ritense.processdocument.web.ProcessCaseManagementResource
import com.ritense.processdocument.web.TaskListResource
import com.ritense.search.repository.SearchFieldV2Repository
import com.ritense.search.service.SearchFieldV2Service
import com.ritense.valtimo.contract.annotation.ProcessBean
import com.ritense.valtimo.contract.blueprint.migration.BlueprintProcessOwnership
import com.ritense.valtimo.contract.blueprint.migration.UndeployedRunningProcessResolver
import com.ritense.valtimo.contract.authentication.TeamManagementService
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.contract.case_.CaseDefinitionChecker
import com.ritense.valtimo.contract.database.QueryDialectHelper
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.valtimo.decision.OperatonDecisionService
import com.ritense.valtimo.operaton.repository.OperatonTaskRepository
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import com.ritense.valtimo.operaton.service.OperatonRuntimeService
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonTaskService
import com.ritense.valtimo.service.ProcessDefinitionCaseDefinitionLinker
import com.ritense.valtimo.service.TaskBusinessKeyResolver
import com.ritense.valtimo.service.TaskCaseDefinitionSpecificationFactory
import com.ritense.valtimo.task.service.UserTaskOpenedStatusService
import com.ritense.valueresolver.ValueResolverService
import jakarta.persistence.EntityManager
import java.util.Optional
import org.operaton.bpm.engine.HistoryService
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.engine.RuntimeService
import org.operaton.bpm.engine.TaskService
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Lazy
import org.springframework.core.annotation.Order

@AutoConfiguration
class ProcessDocumentsAutoConfiguration {

    @ProcessBean(description = "Case document operations (deprecated, use documentDelegateService)")
    @Bean
    @ConditionalOnMissingBean(DocumentDelegate::class)
    fun documentDelegate(
        userManagementService: UserManagementService,
        documentService: DocumentService,
        caseDocumentResolver: CaseDocumentResolver,
    ): DocumentDelegate {
        return DocumentDelegate(
            userManagementService,
            documentService,
            caseDocumentResolver,
        )
    }

    @ProcessBean(description = "Resolves and sets values using value resolver keys")
    @Bean
    @ConditionalOnMissingBean
    fun valueResolverDelegateService(
        valueResolverService: ValueResolverService
    ): ValueResolverDelegateService {
        return ValueResolverDelegateService(
            valueResolverService,
        )
    }

    @ProcessBean(description = "Case document metadata, assignments, tags, and status")
    @Bean
    @ConditionalOnMissingBean(DocumentDelegateService::class)
    fun documentDelegateService(
        documentService: DocumentService,
        jsonSchemaDocumentService: JsonSchemaDocumentService,
        userManagementService: UserManagementService,
        objectMapper: ObjectMapper,
        caseDocumentResolver: CaseDocumentResolver,
    ): DocumentDelegateService {
        return DocumentDelegateService(
            documentService,
            jsonSchemaDocumentService,
            userManagementService,
            objectMapper,
            caseDocumentResolver,
        )
    }

    @ProcessBean(description = "Sends messages to start or catch events in processes")
    @Bean
    @ConditionalOnMissingBean(CorrelationService::class)
    fun correlationService(
        runtimeService: RuntimeService,
        operatonRuntimeService: OperatonRuntimeService,
        documentService: DocumentService,
        processDocumentAssociationService: ProcessDocumentAssociationService,
        operatonProcessService: OperatonProcessService,
        repositoryService: RepositoryService,
        operatonRepositoryService: OperatonRepositoryService,
        caseDocumentResolver: CaseDocumentResolver,
        caseCorrelationBusinessKeyProviders: List<CaseCorrelationBusinessKeyProvider>,
        caseCorrelationStartTargetProviders: List<CaseCorrelationStartTargetProvider>,
    ): CorrelationService {
        return CorrelationServiceImpl(
            runtimeService = runtimeService,
            operatonRuntimeService = operatonRuntimeService,
            documentService = documentService,
            operatonRepositoryService = operatonRepositoryService,
            repositoryService = repositoryService,
            associationService = processDocumentAssociationService,
            caseDocumentResolver = caseDocumentResolver,
            businessKeyProviders = caseCorrelationBusinessKeyProviders,
            startTargetProviders = caseCorrelationStartTargetProviders,
        )
    }

    @ProcessBean(description = "Starts processes and manages process-document associations")
    @Bean("processService")
    @ConditionalOnMissingBean(ProcessDocumentsService::class)
    fun processDocumentsService(
        documentService: DocumentService,
        operatonProcessService: OperatonProcessService,
        associationService: ProcessDocumentAssociationService,
        repositoryService: RepositoryService,
        operatonRuntimeService: OperatonRuntimeService
    ): ProcessDocumentsService {
        return ProcessDocumentsService(
            documentService,
            operatonProcessService,
            associationService,
            repositoryService,
            operatonRuntimeService
        )
    }

    @Bean
    fun caseAssigneeOperatonTaskListener(
        taskService: TaskService,
        documentService: DocumentService,
        caseDefinitionService: CaseDefinitionService,
        userManagementService: UserManagementService,
        caseDocumentResolver: CaseDocumentResolver,
        authorizationService: AuthorizationService,
        operatonTaskRepository: OperatonTaskRepository,
    ): CaseAssigneeTaskCreatedListener {
        return CaseAssigneeTaskCreatedListener(
            taskService,
            documentService,
            caseDefinitionService,
            userManagementService,
            caseDocumentResolver,
            authorizationService,
            operatonTaskRepository
        )
    }

    @Bean
    fun caseAssigneeListener(
        operatonTaskService: OperatonTaskService,
        documentService: DocumentService,
        caseDefinitionService: CaseDefinitionService,
        userManagementService: UserManagementService,
        caseDocumentResolver: CaseDocumentResolver,
        authorizationService: AuthorizationService,
    ): CaseAssigneeListener {
        return CaseAssigneeListener(
            operatonTaskService,
            documentService,
            caseDefinitionService,
            userManagementService,
            caseDocumentResolver,
            authorizationService
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseTaskTeamAutoAssignListener::class)
    fun caseTaskTeamAutoAssignListener(
        operatonTaskService: OperatonTaskService,
        documentService: DocumentService,
        caseDefinitionService: CaseDefinitionService,
        processDocumentService: ProcessDocumentService,
        teamManagementService: TeamManagementService?,
        caseDocumentResolver: CaseDocumentResolver,
    ): CaseTaskTeamAutoAssignListener {
        return CaseTaskTeamAutoAssignListener(
            operatonTaskService,
            documentService,
            caseDefinitionService,
            processDocumentService,
            teamManagementService,
            caseDocumentResolver,
        )
    }

    @Bean
    @ConditionalOnMissingBean(OperatonTaskDocumentMapper::class)
    fun operatonTaskDocumentMapper(
        processDocumentInstanceRepository: ProcessDocumentInstanceRepository,
        documentRepository: JsonSchemaDocumentRepository,
        queryDialectHelper: QueryDialectHelper
    ): OperatonTaskDocumentMapper {
        return OperatonTaskDocumentMapper(processDocumentInstanceRepository, documentRepository, queryDialectHelper)
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentLinkExporter::class)
    fun processDocumentLinkExporter(
        objectMapper: ObjectMapper,
        operatonRepositoryService: OperatonRepositoryService,
        processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService
    ): ProcessDocumentLinkExporter {
        return ProcessDocumentLinkExporter(
            objectMapper,
            operatonRepositoryService,
            processDefinitionCaseDefinitionService
        )
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentLinkImporter::class)
    fun processDocumentLinkImporter(
        processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService,
        objectMapper: ObjectMapper,
        processService: OperatonProcessService
    ): ProcessDocumentLinkImporter {
        return ProcessDocumentLinkImporter(
            processDefinitionCaseDefinitionService,
            objectMapper,
            processService
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionProcessLinkExporter::class)
    fun caseDefinitionProcessLinkExporter(
        objectMapper: ObjectMapper,
        caseDefinitionProcessLinkService: CaseDefinitionProcessLinkService
    ): CaseDefinitionProcessLinkExporter {
        return CaseDefinitionProcessLinkExporter(
            objectMapper,
            caseDefinitionProcessLinkService
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionProcessLinkImporter::class)
    fun caseDefinitionProcessLinkImporter(
        caseDefinitionProcessLinkRepository: CaseDefinitionProcessLinkRepository,
        caseDefinitionProcessLinkService: CaseDefinitionProcessLinkService,
        objectMapper: ObjectMapper
    ): CaseDefinitionProcessLinkImporter {
        return CaseDefinitionProcessLinkImporter(
            caseDefinitionProcessLinkRepository,
            caseDefinitionProcessLinkService,
            objectMapper
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseTaskListSearchService::class)
    fun caseTaskListSearchService(
        entityManager: EntityManager,
        valueResolverService: ValueResolverService,
        taskListColumnRepository: TaskListColumnRepository,
        userManagementService: UserManagementService,
        authorizationService: AuthorizationService,
        searchFieldV2Service: SearchFieldV2Service,
        queryDialectHelper: QueryDialectHelper,
        userTaskOpenedStatusService: UserTaskOpenedStatusService,
        taskBusinessKeyResolvers: List<TaskBusinessKeyResolver>,
        teamManagementService: Optional<TeamManagementService>
    ): CaseTaskListSearchService {
        return CaseTaskListSearchService(
            entityManager,
            valueResolverService,
            taskListColumnRepository,
            userManagementService,
            authorizationService,
            searchFieldV2Service,
            queryDialectHelper,
            userTaskOpenedStatusService,
            taskBusinessKeyResolvers,
            teamManagementService.orElse(null)
        )
    }

    @Bean
    @ConditionalOnMissingBean(TaskCaseDefinitionSpecificationFactory::class)
    fun documentTaskCaseDefinitionSpecificationFactory(
        queryDialectHelper: QueryDialectHelper,
        taskBusinessKeyResolvers: List<TaskBusinessKeyResolver>
    ): DocumentTaskCaseDefinitionSpecificationFactory {
        return DocumentTaskCaseDefinitionSpecificationFactory(queryDialectHelper, taskBusinessKeyResolvers)
    }

    @Bean
    @ConditionalOnMissingBean(TaskQuickSearchService::class)
    fun taskQuickSearchService(
        taskQuickSearchRepository: TaskQuickSearchRepository,
        caseDefinitionService: CaseDefinitionService,
        authorizationService: AuthorizationService,
    ): TaskQuickSearchService {
        return TaskQuickSearchService(
            taskQuickSearchRepository,
            caseDefinitionService,
            authorizationService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(TaskListResource::class)
    fun processDocumentTaskListResource(
        caseTaskListSearchService: CaseTaskListSearchService,
        operatonTaskService: OperatonTaskService,
        taskQuickSearchService: TaskQuickSearchService,
    ): TaskListResource {
        return TaskListResource(
            caseTaskListSearchService,
            operatonTaskService,
            taskQuickSearchService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(TaskSearchFieldExporter::class)
    fun taskSearchFieldExporter(
        objectMapper: ObjectMapper,
        searchFieldService: SearchFieldV2Service,
    ): TaskSearchFieldExporter {
        return TaskSearchFieldExporter(
            objectMapper,
            searchFieldService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(TaskSearchFieldImporter::class)
    fun taskSearchFieldImporter(
        objectMapper: ObjectMapper,
        repository: SearchFieldV2Repository,
        searchFieldService: SearchFieldV2Service,
    ): TaskSearchFieldImporter {
        return TaskSearchFieldImporter(
            objectMapper, repository, searchFieldService
        )
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDefinitionCaseDefinitionService::class)
    fun processDefinitionCaseDefinitionService(
        authorizationService: AuthorizationService,
        processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
        documentService: JsonSchemaDocumentService,
        runtimeService: RuntimeService,
        repositoryService: OperatonRepositoryService,
        caseDefinitionChecker: CaseDefinitionChecker,
        caseDocumentResolver: CaseDocumentResolver,
    ): ProcessDefinitionCaseDefinitionService {
        return ProcessDefinitionCaseDefinitionService(
            authorizationService,
            processDefinitionCaseDefinitionRepository,
            documentService,
            runtimeService,
            repositoryService,
            caseDefinitionChecker,
            caseDocumentResolver,
        )
    }

    @Bean
    @ConditionalOnMissingBean(ProcessMigrationComponentExecutor::class)
    fun processMigrationComponentExecutor(
        processMigrationConfigurationRepository: ProcessMigrationConfigurationRepository,
        processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
        runtimeService: RuntimeService,
        processMigrationVariableResolver: ProcessMigrationVariableResolver,
    ): ProcessMigrationComponentExecutor {
        return ProcessMigrationComponentExecutor(
            processMigrationConfigurationRepository,
            processDefinitionCaseDefinitionRepository,
            runtimeService,
            processMigrationVariableResolver,
        )
    }

    @Bean
    @ConditionalOnMissingBean(ProcessMigrationActivityValidator::class)
    fun processMigrationActivityValidator(
        runtimeService: RuntimeService,
    ) = ProcessMigrationActivityValidator(runtimeService)

    @Bean
    @ConditionalOnMissingBean(ProcessActivityMapper::class)
    fun processActivityMapper(
        repositoryService: RepositoryService,
        processMigrationActivityValidator: ProcessMigrationActivityValidator,
    ) = ProcessActivityMapper(repositoryService, processMigrationActivityValidator)

    @Bean
    @ConditionalOnMissingBean(CaseProcessDefinitionBlueprintResolver::class)
    fun caseProcessDefinitionBlueprintResolver(
        processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
    ) = CaseProcessDefinitionBlueprintResolver(processDefinitionCaseDefinitionRepository)

    @Bean
    @ConditionalOnMissingBean(CaseUndeployedRunningProcessResolver::class)
    fun caseUndeployedRunningProcessResolver(
        entityManager: EntityManager,
        queryDialectHelper: QueryDialectHelper,
        caseProcessDefinitionBlueprintResolver: CaseProcessDefinitionBlueprintResolver,
    ) = CaseUndeployedRunningProcessResolver(
        entityManager,
        queryDialectHelper,
        caseProcessDefinitionBlueprintResolver,
    )

    @Bean
    @ConditionalOnMissingBean(ProcessMigrationComponentSuggester::class)
    fun processMigrationComponentSuggester(
        processDefinitionBlueprintResolvers: List<ProcessDefinitionBlueprintResolver>,
        processActivityMapper: ProcessActivityMapper,
        // Contributed by `building-block` when on the classpath; absent otherwise, which means nothing can have been relocated into a block.
        blueprintProcessOwnerships: List<BlueprintProcessOwnership>,
    ): ProcessMigrationComponentSuggester {
        return ProcessMigrationComponentSuggester(
            processDefinitionBlueprintResolvers,
            processActivityMapper,
            blueprintProcessOwnerships,
        )
    }

    @Bean
    @ConditionalOnMissingBean(ProcessMigrationComponentValidator::class)
    fun processMigrationComponentValidator(
        processDefinitionBlueprintResolvers: List<ProcessDefinitionBlueprintResolver>,
        processMigrationActivityValidator: ProcessMigrationActivityValidator,
        objectMapper: ObjectMapper,
        undeployedRunningProcessResolvers: List<UndeployedRunningProcessResolver>,
    ) = ProcessMigrationComponentValidator(
        processDefinitionBlueprintResolvers,
        processMigrationActivityValidator,
        objectMapper,
        undeployedRunningProcessResolvers,
    )

    @Bean
    @ConditionalOnMissingBean(ProcessMigrationVariableResolver::class)
    fun processMigrationVariableResolver(
        valueResolverService: ValueResolverService,
        objectMapper: ObjectMapper,
        operatonExecutionRepository: OperatonExecutionRepository,
    ): ProcessMigrationVariableResolver {
        return ProcessMigrationVariableResolver(valueResolverService, objectMapper, operatonExecutionRepository)
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentDeletedEventListener::class)
    @Order(100)
    fun processDocumentDeletedEventListener(
        runtimeService: RuntimeService,
        historyService: HistoryService,
        processDocumentAssociationService: ProcessDocumentAssociationService
    ): ProcessDocumentDeletedEventListener {
        return ProcessDocumentDeletedEventListener(
            runtimeService,
            historyService,
            processDocumentAssociationService
        )
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDefinitionCaseDefinitionLinker::class)
    fun defaultProcessDefinitionCaseDefinitionLinker(
        processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService
    ): ProcessDefinitionCaseDefinitionLinker {
        return DefaultProcessDefinitionCaseDefinitionLinker(
            processDefinitionCaseDefinitionService
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionProcessManagementResource::class)
    fun caseDefinitionProcessManagementResource(
        caseDefinitionProcessLinkService: CaseDefinitionProcessLinkService
    ): CaseDefinitionProcessManagementResource {
        return CaseDefinitionProcessManagementResource(caseDefinitionProcessLinkService)
    }

    @Bean
    @ConditionalOnMissingBean(ProcessCaseManagementResource::class)
    fun processCaseManagementResource(
        processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService
    ): ProcessCaseManagementResource {
        return ProcessCaseManagementResource(processDefinitionCaseDefinitionService)
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDefinitionCaseEventListener::class)
    fun processDefinitionCaseEventListener(
        processService: OperatonProcessService,
        associationService: ProcessDefinitionCaseDefinitionService,
    ): ProcessDefinitionCaseEventListener {
        return ProcessDefinitionCaseEventListener(processService, associationService)
    }

    @Bean
    @ConditionalOnMissingBean(DecisionCaseEventListener::class)
    fun decisionCaseEventListener(
        decisionService: OperatonDecisionService,
        processService: OperatonProcessService,
    ): DecisionCaseEventListener {
        return DecisionCaseEventListener(decisionService, processService)
    }

    @Bean
    @ConditionalOnMissingBean(OperatonExecutionCaseDefinitionMapper::class)
    fun operatonExecutionCaseDefinitionMapper(
        processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
        @Lazy caseDefinitionService: CaseDefinitionService,
        executionDocumentMapper: OperatonExecutionJsonSchemaDocumentMapper,
        @Lazy authorizationService: AuthorizationService,
        queryDialectHelper: QueryDialectHelper,
        documentCaseDefinitionPredicateProvider: DocumentCaseDefinitionPredicateProvider,
    ): OperatonExecutionCaseDefinitionMapper {
        return OperatonExecutionCaseDefinitionMapper(
            processDefinitionCaseDefinitionRepository,
            caseDefinitionService,
            executionDocumentMapper,
            authorizationService,
            queryDialectHelper,
            documentCaseDefinitionPredicateProvider,
        )
    }

    @Bean
    @ConditionalOnMissingBean(OperatonProcessDefinitionCaseDefinitionMapper::class)
    fun operatonProcessDefinitionCaseDefinitionMapper(
        processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
        @Lazy caseDefinitionService: CaseDefinitionService,
    ): OperatonProcessDefinitionCaseDefinitionMapper {
        return OperatonProcessDefinitionCaseDefinitionMapper(
            processDefinitionCaseDefinitionRepository,
            caseDefinitionService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(OperatonExecutionJsonSchemaDocumentMapper::class)
    fun operatonExecutionJsonSchemaDocumentMapper(
        @Lazy processDocumentService: OperatonProcessJsonSchemaDocumentService,
        queryDialectHelper: QueryDialectHelper,
    ): OperatonExecutionJsonSchemaDocumentMapper {
        return OperatonExecutionJsonSchemaDocumentMapper(
            processDocumentService,
            queryDialectHelper,
        )
    }

    @Bean
    @ConditionalOnMissingBean
    fun processDocumentLinkEventListener(
        caseDefinitionProcessLinkService: CaseDefinitionProcessLinkService
    ): ProcessDocumentLinkEventListener = ProcessDocumentLinkEventListener(caseDefinitionProcessLinkService)

    @Bean
    @ConditionalOnMissingBean(StartableProcessItemProvider::class)
    fun startableProcessItemProvider(
        processDefinitionCaseDefinitionRepository: ProcessDefinitionCaseDefinitionRepository,
        authorizationService: AuthorizationService,
        repositoryService: OperatonRepositoryService,
    ): StartableProcessItemProvider {
        return StartableProcessItemProvider(
            processDefinitionCaseDefinitionRepository,
            authorizationService,
            repositoryService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(DraftProcessDefinitionCaseDefinitionFinalizationChecker::class)
    fun draftProcessDefinitionCaseDefinitionFinalizationChecker(
        operatonProcessService: OperatonProcessService
    ) = DraftProcessDefinitionCaseDefinitionFinalizationChecker(operatonProcessService)
}