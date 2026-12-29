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

package com.ritense.form.autoconfigure

import tools.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationService
import com.ritense.document.service.DocumentService
import com.ritense.document.service.impl.JsonSchemaDocumentDefinitionService
import com.ritense.document.service.impl.JsonSchemaDocumentService
import com.ritense.form.autodeployment.FormDefinitionDeploymentService
import com.ritense.form.casewidget.FormIoCaseWidgetDataProvider
import com.ritense.form.casewidget.FormIoCaseWidgetMapper
import com.ritense.form.listener.FormBuildingBlockEventListener
import com.ritense.form.listener.FormCaseEventListener
import com.ritense.form.repository.FormDefinitionRepository
import com.ritense.form.repository.FormProcessLinkRepository
import com.ritense.form.repository.IntermediateSubmissionRepository
import com.ritense.form.security.config.FormHttpSecurityConfigurerKotlin
import com.ritense.form.service.FormDefinitionExporter
import com.ritense.form.service.FormDefinitionImporter
import com.ritense.form.service.FormDefinitionService
import com.ritense.form.service.FormDefinitionUsageGuard
import com.ritense.form.service.FormProcessLinkUsageResolver
import com.ritense.form.service.FormProcessLinkCaseDefinitionFinalizationChecker
import com.ritense.form.service.FormSubmissionService
import com.ritense.form.service.FormSupportedProcessLinksHandler
import com.ritense.form.service.GlobalFormDefinitionExporter
import com.ritense.form.service.GlobalFormDefinitionImporter
import com.ritense.form.service.IntermediateSubmissionService
import com.ritense.form.service.PrefillFormService
import com.ritense.form.service.impl.DefaultFormSubmissionService
import com.ritense.form.service.impl.FormIoFormDefinitionService
import com.ritense.form.validation.FormDefinitionExistsValidator
import com.ritense.form.web.rest.FormOptionResource
import com.ritense.form.web.rest.FormResource
import com.ritense.form.web.rest.IntermediateSubmissionResource
import com.ritense.form.widget.FormIoWidgetDataProvider
import com.ritense.processdocument.service.ProcessDefinitionCaseDefinitionService
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.resource.service.ResourceService
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import com.ritense.valtimo.service.OperatonProcessService
import com.ritense.valtimo.service.OperatonTaskService
import com.ritense.valueresolver.ValueResolverService
import com.ritense.widget.interactivetable.InteractiveTableWidgetDataProvider
import com.ritense.widget.table.TableWidgetDataProvider
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order

@Configuration
class FormAutoConfigurationKotlin {

    @Bean
    @Order(10)
    @ConditionalOnMissingBean(FormSupportedProcessLinksHandler::class)
    fun formSupportedProcessLinks(
        formDefinitionService: FormDefinitionService
    ) = FormSupportedProcessLinksHandler(
        formDefinitionService
    )

    @Order(270)
    @Bean
    @ConditionalOnMissingBean(FormHttpSecurityConfigurerKotlin::class)
    fun formHttpSecurityConfigurerKotlin() = FormHttpSecurityConfigurerKotlin()

    @Bean
    @ConditionalOnMissingBean(FormResource::class)
    fun formResource(
        documentService: DocumentService,
        formSubmissionService: FormSubmissionService,
        prefillFormService: PrefillFormService,
        formDefinitionService: FormDefinitionService,
    ) = FormResource(
        documentService,
        formSubmissionService,
        prefillFormService,
        formDefinitionService
    )

    @Bean
    @ConditionalOnMissingBean
    fun formDefinitionImporter(
        formDefinitionDeploymentService: FormDefinitionDeploymentService
    ): FormDefinitionImporter = FormDefinitionImporter(formDefinitionDeploymentService)

    @Bean
    @ConditionalOnMissingBean(GlobalFormDefinitionImporter::class)
    fun globalFormDefinitionImporter(
        formDefinitionDeploymentService: FormDefinitionDeploymentService
    ): GlobalFormDefinitionImporter = GlobalFormDefinitionImporter(formDefinitionDeploymentService)

    @Bean
    @ConditionalOnMissingBean(FormSubmissionService::class)
    fun formSubmissionService(
        processLinkService: ProcessLinkService,
        formDefinitionService: FormIoFormDefinitionService,
        documentService: JsonSchemaDocumentService,
        documentDefinitionService: JsonSchemaDocumentDefinitionService,
        processDefinitionCaseDefinitionService: ProcessDefinitionCaseDefinitionService,
        processDocumentService: ProcessDocumentService,
        operatonTaskService: OperatonTaskService,
        repositoryService: OperatonRepositoryService,
        applicationEventPublisher: ApplicationEventPublisher,
        prefillFormService: PrefillFormService,
        authorizationService: AuthorizationService,
        valueResolverService: ValueResolverService,
        objectMapper: ObjectMapper,
        processDocumentAssociationService: ProcessDocumentAssociationService,
    ) = DefaultFormSubmissionService(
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
        objectMapper,
        processDocumentAssociationService,
    )

    @Bean
    @ConditionalOnMissingBean(FormDefinitionExporter::class)
    fun formDefinitionExporter(
        objectMapper: ObjectMapper,
        formDefinitionService: FormDefinitionService
    ) = FormDefinitionExporter(
        objectMapper,
        formDefinitionService
    )

    @Bean
    @ConditionalOnMissingBean(GlobalFormDefinitionExporter::class)
    fun globalFormDefinitionExporter(
        objectMapper: ObjectMapper,
        formDefinitionService: FormDefinitionService
    ) = GlobalFormDefinitionExporter(
        objectMapper,
        formDefinitionService
    )

    @ConditionalOnMissingBean(FormIoCaseWidgetMapper::class)
    @Bean
    fun formIoCaseWidgetMapper() = FormIoCaseWidgetMapper()

    @ConditionalOnMissingBean(FormIoCaseWidgetDataProvider::class)
    @Bean
    fun formIoCaseWidgetDataProvider(
        valueResolverService: ValueResolverService,
        formDefinitionService: FormDefinitionService,
        formService: PrefillFormService,
        objectMapper: ObjectMapper,
    ) = FormIoCaseWidgetDataProvider(valueResolverService,
        formDefinitionService,
        formService,
        objectMapper
    )

    @ConditionalOnMissingBean(TableWidgetDataProvider::class)
    @Bean
    fun tableWidgetDataProvider(
        objectMapper: ObjectMapper,
        valueResolverService: ValueResolverService,
    ) = TableWidgetDataProvider(objectMapper, valueResolverService)

    @ConditionalOnMissingBean(InteractiveTableWidgetDataProvider::class)
    @Bean
    fun interactiveTableWidgetDataProvider(
        objectMapper: ObjectMapper,
        valueResolverService: ValueResolverService,
    ) = InteractiveTableWidgetDataProvider(objectMapper, valueResolverService)

    @ConditionalOnMissingBean(FormDefinitionExistsValidator::class)
    @Bean
    fun formDefinitionExistsValidator(formDefinitionService: FormDefinitionService) =
        FormDefinitionExistsValidator(formDefinitionService)

    @Bean
    @ConditionalOnMissingBean(IntermediateSubmissionService::class)
    fun intermediateSubmissionService(
        intermediateSubmissionRepository: IntermediateSubmissionRepository,
        userManagementService: UserManagementService,
        authorizationService: AuthorizationService,
        operatonTaskService: OperatonTaskService,
        processLinkService: ProcessLinkService,
        formDefinitionService: FormIoFormDefinitionService,
        processDocumentAssociationService: ProcessDocumentAssociationService,
        applicationEventPublisher: ApplicationEventPublisher,
        resourceService: ObjectProvider<ResourceService>
    ) = IntermediateSubmissionService(
        intermediateSubmissionRepository = intermediateSubmissionRepository,
        userManagementService = userManagementService,
        authorizationService = authorizationService,
        operatonTaskService = operatonTaskService,
        processLinkService = processLinkService,
        formDefinitionService = formDefinitionService,
        processDocumentAssociationService = processDocumentAssociationService,
        applicationEventPublisher = applicationEventPublisher,
        resourceService = resourceService
    )

    @Bean
    @ConditionalOnMissingBean(IntermediateSubmissionResource::class)
    fun intermediateSubmissionResource(
        intermediateSubmissionService: IntermediateSubmissionService
    ) = IntermediateSubmissionResource(
        intermediateSubmissionService
    )

    @Bean
    @ConditionalOnMissingBean(FormOptionResource::class)
    fun formOptionResource(
        formDefinitionService: FormDefinitionService
    ) = FormOptionResource(
        formDefinitionService
    )

    @Bean
    @ConditionalOnMissingBean(FormProcessLinkUsageResolver::class)
    fun formProcessLinkUsageResolver(
        operatonProcessService: OperatonProcessService,
    ) = FormProcessLinkUsageResolver(operatonProcessService)

    @Bean
    @ConditionalOnMissingBean(FormDefinitionUsageGuard::class)
    fun formDefinitionUsageGuard(
        formDefinitionRepository: FormDefinitionRepository,
        formProcessLinkRepository: FormProcessLinkRepository,
        operatonProcessService: OperatonProcessService,
        formProcessLinkUsageResolver: FormProcessLinkUsageResolver,
    ) = FormDefinitionUsageGuard(
        formDefinitionRepository,
        formProcessLinkRepository,
        operatonProcessService,
        formProcessLinkUsageResolver,
    )

    @Bean
    @ConditionalOnMissingBean(FormProcessLinkCaseDefinitionFinalizationChecker::class)
    fun formProcessLinkCaseDefinitionFinalizationChecker(
        operatonProcessService: OperatonProcessService,
        formProcessLinkRepository: FormProcessLinkRepository,
    ) = FormProcessLinkCaseDefinitionFinalizationChecker(operatonProcessService, formProcessLinkRepository)

    @Bean
    @ConditionalOnMissingBean(FormCaseEventListener::class)
    fun formCaseEventListener(
        formDefinitionService: FormDefinitionService,
        processLinkService: ProcessLinkService,
        formProcessLinkUsageResolver: FormProcessLinkUsageResolver,
    ) =
        FormCaseEventListener(formDefinitionService, processLinkService, formProcessLinkUsageResolver)

    @Bean
    @ConditionalOnMissingBean(FormBuildingBlockEventListener::class)
    fun formBuildingBlockEventListener(
        formDefinitionRepository: FormDefinitionRepository,
        formDefinitionUsageGuard: FormDefinitionUsageGuard,
    ) = FormBuildingBlockEventListener(formDefinitionRepository, formDefinitionUsageGuard)

    @Bean
    @ConditionalOnMissingBean(FormIoWidgetDataProvider::class)
    fun formIoWidgetDataProvider(
        valueResolverService: ValueResolverService,
        formDefinitionService: FormDefinitionService,
        formService: PrefillFormService,
        documentService: DocumentService,
        objectMapper: ObjectMapper,
    ) = FormIoWidgetDataProvider(
        valueResolverService,
        formDefinitionService,
        formService,
        documentService,
        objectMapper,
    )
}
