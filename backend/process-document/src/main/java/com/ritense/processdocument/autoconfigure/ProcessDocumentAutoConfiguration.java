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

package com.ritense.processdocument.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritense.authorization.AuthorizationService;
import com.ritense.case_.caseconfiguration.service.CaseConfigurationService;
import com.ritense.case_.service.ActiveCaseDefinitionService;
import com.ritense.document.config.DocumentProperties;
import com.ritense.document.service.DocumentDefinitionService;
import com.ritense.document.service.DocumentService;
import com.ritense.document.service.impl.JsonSchemaDocumentDefinitionService;
import com.ritense.document.service.impl.JsonSchemaDocumentService;
import com.ritense.logging.scope.CaseLogScopeContributor;
import com.ritense.logging.service.LoggingEventService;
import com.ritense.processdocument.domain.delegate.ProcessDocumentStartEventMessageDelegate;
import com.ritense.processdocument.domain.impl.delegate.ProcessDocumentStartEventMessageDelegateImpl;
import com.ritense.processdocument.domain.impl.listener.StartEventFromCallActivityListenerImpl;
import com.ritense.processdocument.domain.impl.listener.StartEventListenerImpl;
import com.ritense.processdocument.domain.impl.listener.UndeployDocumentDefinitionEventListener;
import com.ritense.processdocument.domain.listener.StartEventFromCallActivityListener;
import com.ritense.processdocument.domain.listener.StartEventListener;
import com.ritense.processdocument.repository.CaseDefinitionProcessLinkRepository;
import com.ritense.processdocument.repository.ProcessDocumentInstanceRepository;
import com.ritense.processdocument.resolver.CaseConfigurationValueResolverFactory;
import com.ritense.processdocument.resolver.CaseDocumentJsonValueResolverFactory;
import com.ritense.processdocument.resolver.DocumentTableValueResolver;
import com.ritense.processdocument.resolver.TaskValueResolver;
import com.ritense.processdocument.service.BuildingBlockProcessLookup;
import com.ritense.processdocument.service.CaseDefinitionProcessLinkService;
import com.ritense.processdocument.service.ProcessDefinitionCaseDefinitionService;
import com.ritense.processdocument.service.ProcessDocumentAssociationService;
import com.ritense.processdocument.service.ProcessDocumentCaseLogScopeContributor;
import com.ritense.processdocument.service.ProcessDocumentService;
import com.ritense.processdocument.service.ProcessInstanceCaseAccessService;
import com.ritense.processdocument.service.impl.OperatonProcessJsonSchemaDocumentAssociationService;
import com.ritense.processdocument.service.impl.OperatonProcessJsonSchemaDocumentService;
import com.ritense.processdocument.web.rest.CaseProcessDiagramResource;
import com.ritense.processdocument.web.rest.LogInspectionResource;
import com.ritense.processdocument.web.rest.ProcessDocumentResource;
import com.ritense.processdocument.web.rest.ProcessInspectionResource;
import com.ritense.processdocument.web.rest.ProcessTimerResource;
import com.ritense.valtimo.contract.authentication.UserManagementService;
import com.ritense.valtimo.contract.case_.CaseDefinitionChecker;
import com.ritense.valtimo.contract.document.CaseDocumentResolver;
import com.ritense.valtimo.operaton.service.OperatonRepositoryService;
import com.ritense.valtimo.service.OperatonProcessService;
import com.ritense.valtimo.service.OperatonTaskService;
import com.ritense.valtimo.service.ProcessInstanceDiagramService;
import com.ritense.valueresolver.ValueResolverFactory;
import org.operaton.bpm.engine.HistoryService;
import org.operaton.bpm.engine.ManagementService;
import org.operaton.bpm.engine.RuntimeService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@AutoConfiguration
@EnableJpaRepositories(basePackages = "com.ritense.processdocument.repository")
@EntityScan("com.ritense.processdocument.domain")
public class ProcessDocumentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentService.class)
    public OperatonProcessJsonSchemaDocumentService processDocumentService(
        JsonSchemaDocumentService documentService,
        OperatonTaskService operatonTaskService,
        OperatonProcessService operatonProcessService,
        ProcessDocumentAssociationService processDocumentAssociationService,
        AuthorizationService authorizationService,
        CaseDocumentResolver caseDocumentResolver
    ) {
        return new OperatonProcessJsonSchemaDocumentService(
            documentService,
            operatonTaskService,
            operatonProcessService,
            processDocumentAssociationService,
            authorizationService,
            caseDocumentResolver
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentAssociationService.class)
    public OperatonProcessJsonSchemaDocumentAssociationService processDocumentAssociationService(
        ProcessDocumentInstanceRepository processDocumentInstanceRepository,
        OperatonRepositoryService repositoryService,
        RuntimeService runtimeService,
        HistoryService historyService,
        AuthorizationService authorizationService,
        DocumentService documentService,
        UserManagementService userManagementService
    ) {
        return new OperatonProcessJsonSchemaDocumentAssociationService(
            processDocumentInstanceRepository,
            repositoryService,
            runtimeService,
            historyService,
            authorizationService,
            documentService,
            userManagementService
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentStartEventMessageDelegate.class)
    public ProcessDocumentStartEventMessageDelegateImpl processDocumentStartEventMessageDelegate(
        ProcessDocumentAssociationService processDocumentAssociationService,
        DocumentService documentService,
        RuntimeService runtimeService
    ) {
        return new ProcessDocumentStartEventMessageDelegateImpl(
            processDocumentAssociationService,
            documentService,
            runtimeService
        );
    }

    @Bean
    @ConditionalOnMissingBean(StartEventFromCallActivityListener.class)
    public StartEventFromCallActivityListenerImpl startEventFromCallActivityListener(
        ProcessDocumentAssociationService processDocumentAssociationService
    ) {
        return new StartEventFromCallActivityListenerImpl(
            processDocumentAssociationService
        );
    }

    @Bean
    @ConditionalOnMissingBean(StartEventListener.class)
    public StartEventListenerImpl startEventListener(
        ProcessDocumentService processDocumentService,
        ProcessDocumentAssociationService processDocumentAssociationService,
        ProcessDefinitionCaseDefinitionService processDefinitionCaseDefinitionService,
        DocumentDefinitionService documentDefinitionService,
        ApplicationEventPublisher applicationEventPublisher,
        ObjectMapper objectMapper
    ) {
        return new StartEventListenerImpl(
            processDocumentService,
            processDocumentAssociationService,
            processDefinitionCaseDefinitionService,
            documentDefinitionService,
            applicationEventPublisher,
            objectMapper
        );
    }

    @Bean
    @ConditionalOnMissingBean(UndeployDocumentDefinitionEventListener.class)
    public UndeployDocumentDefinitionEventListener undeployDocumentDefinitionEventListener(
        ProcessDocumentAssociationService processDocumentAssociationService,
        ProcessDefinitionCaseDefinitionService processDefinitionCaseDefinitionService,
        OperatonProcessService operatonProcessService
    ) {
        return new UndeployDocumentDefinitionEventListener(
            processDocumentAssociationService,
            processDefinitionCaseDefinitionService,
            operatonProcessService
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentResource.class)
    public ProcessDocumentResource processDocumentResource(
        ProcessDocumentService processDocumentService,
        ProcessDocumentAssociationService processDocumentAssociationService,
        ProcessDefinitionCaseDefinitionService processDefinitionCaseDefinitionService,
        ActiveCaseDefinitionService activeCaseDefinitionService,
        DocumentService documentService,
        AuthorizationService authorizationService
    ) {
        return new ProcessDocumentResource(
            processDocumentService,
            processDocumentAssociationService,
            processDefinitionCaseDefinitionService,
            activeCaseDefinitionService,
            documentService,
            authorizationService
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessInstanceCaseAccessService.class)
    public ProcessInstanceCaseAccessService processInstanceCaseAccessService(
        ProcessDocumentAssociationService processDocumentAssociationService
    ) {
        return new ProcessInstanceCaseAccessService(
            processDocumentAssociationService
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessInspectionResource.class)
    public ProcessInspectionResource processInspectionResource(
        DocumentService documentService,
        AuthorizationService authorizationService,
        ProcessInstanceCaseAccessService processInstanceCaseAccessService,
        ProcessDocumentAssociationService processDocumentAssociationService,
        RuntimeService runtimeService,
        HistoryService historyService,
        ManagementService managementService,
        OperatonTaskService operatonTaskService,
        ProcessInstanceDiagramService processInstanceDiagramService,
        java.util.Optional<BuildingBlockProcessLookup> buildingBlockProcessLookup,
        ApplicationEventPublisher eventPublisher,
        ObjectMapper objectMapper
    ) {
        return new ProcessInspectionResource(
            documentService,
            authorizationService,
            processInstanceCaseAccessService,
            processDocumentAssociationService,
            runtimeService,
            historyService,
            managementService,
            operatonTaskService,
            processInstanceDiagramService,
            buildingBlockProcessLookup.orElse(null),
            eventPublisher,
            objectMapper
        );
    }

    @Bean
    @ConditionalOnMissingBean(CaseProcessDiagramResource.class)
    public CaseProcessDiagramResource caseProcessDiagramResource(
        ProcessInstanceCaseAccessService processInstanceCaseAccessService,
        DocumentService documentService,
        AuthorizationService authorizationService,
        ProcessInstanceDiagramService processInstanceDiagramService
    ) {
        return new CaseProcessDiagramResource(
            processInstanceCaseAccessService,
            documentService,
            authorizationService,
            processInstanceDiagramService
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessTimerResource.class)
    public ProcessTimerResource processTimerResource(
        ProcessInstanceCaseAccessService processInstanceCaseAccessService,
        DocumentService documentService,
        AuthorizationService authorizationService,
        ManagementService managementService,
        ApplicationEventPublisher eventPublisher
    ) {
        return new ProcessTimerResource(
            processInstanceCaseAccessService,
            documentService,
            authorizationService,
            managementService,
            eventPublisher
        );
    }

    @Bean
    @ConditionalOnMissingBean(LogInspectionResource.class)
    public LogInspectionResource logInspectionResource(
        DocumentService documentService,
        AuthorizationService authorizationService,
        LoggingEventService loggingEventService,
        java.util.List<CaseLogScopeContributor> scopeContributors
    ) {
        return new LogInspectionResource(
            documentService,
            authorizationService,
            loggingEventService,
            scopeContributors
        );
    }

    @Bean
    @ConditionalOnMissingBean(ProcessDocumentCaseLogScopeContributor.class)
    public ProcessDocumentCaseLogScopeContributor processDocumentCaseLogScopeContributor(
        ProcessDocumentAssociationService processDocumentAssociationService
    ) {
        return new ProcessDocumentCaseLogScopeContributor(processDocumentAssociationService);
    }

    @Bean
    @ConditionalOnMissingBean(CaseDocumentJsonValueResolverFactory.class)
    public ValueResolverFactory documentJsonValueResolver(
        ProcessDocumentService processDocumentService,
        DocumentService documentService,
        JsonSchemaDocumentDefinitionService documentDefinitionService,
        ObjectMapper objectMapper,
        DocumentProperties documentProperties
    ) {
        return new CaseDocumentJsonValueResolverFactory(
            processDocumentService,
            documentService,
            documentDefinitionService,
            objectMapper,
            documentProperties
        );
    }

    @Bean
    @ConditionalOnMissingBean(DocumentTableValueResolver.class)
    public ValueResolverFactory documentTableValueResolver(
        ProcessDocumentService processDocumentService,
        DocumentService documentService
    ) {
        return new DocumentTableValueResolver(processDocumentService, documentService);
    }

    @Bean
    @ConditionalOnMissingBean(CaseConfigurationValueResolverFactory.class)
    public ValueResolverFactory caseConfigurationValueResolverFactory(
        ProcessDocumentService processDocumentService,
        DocumentService documentService,
        CaseDocumentResolver caseDocumentResolver,
        CaseConfigurationService caseConfigurationService
    ) {
        return new CaseConfigurationValueResolverFactory(
            processDocumentService,
            documentService,
            caseDocumentResolver,
            caseConfigurationService
        );
    }

    @Bean
    @ConditionalOnMissingBean(TaskValueResolver.class)
    public ValueResolverFactory taskValueResolver() {
        return new TaskValueResolver();
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionProcessLinkService.class)
    public CaseDefinitionProcessLinkService documentDefinitionProcessLinkService(
        CaseDefinitionProcessLinkRepository caseDefinitionProcessLinkRepository,
        OperatonRepositoryService repositoryService,
        CaseDefinitionChecker caseDefinitionChecker
    ) {
        return new CaseDefinitionProcessLinkService(
            caseDefinitionProcessLinkRepository,
            repositoryService,
            caseDefinitionChecker
        );
    }


}
