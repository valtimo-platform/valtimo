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

package com.ritense.case.configuration

import tools.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationService
import com.ritense.case.deployment.CaseTabDeploymentService
import com.ritense.case.listener.CaseDefinitionConfigurationIssueListener
import com.ritense.case.listener.StartableItemCaseEventListener
import com.ritense.case.mapper.ConfigurationIssueSseEventMapper
import com.ritense.case.repository.CaseDefinitionConfigurationIssueRepository
import com.ritense.case.repository.CaseDefinitionGroupMemberRepository
import com.ritense.case.repository.CaseDefinitionGroupRepository
import com.ritense.case.repository.CaseDefinitionListColumnRepository
import com.ritense.case.repository.CaseTabDocumentDefinitionMapper
import com.ritense.case.repository.CaseTabRepository
import com.ritense.case.repository.CaseTabSpecificationFactory
import com.ritense.case.repository.GroupHiddenListColumnRepository
import com.ritense.case.repository.GroupListColumnPathMappingRepository
import com.ritense.case.repository.GroupListColumnRepository
import com.ritense.case.repository.GroupSearchFieldPathMappingRepository
import com.ritense.case.repository.GroupQuickSearchRepository
import com.ritense.case.repository.GroupSearchFieldRepository
import com.ritense.case.repository.PinnedItemRepository
import com.ritense.case.repository.HiddenTaskListColumnRepository
import com.ritense.case.repository.QuickSearchRepository
import com.ritense.case.repository.StartableItemRepository
import com.ritense.case.repository.TaskListColumnRepository
import com.ritense.case.security.config.CaseHttpSecurityConfigurer
import com.ritense.case.service.CaseDefinitionCheckerImpl
import com.ritense.case.service.CaseDefinitionDeploymentService
import com.ritense.case.service.CaseDefinitionExporter
import com.ritense.case.service.CaseDefinitionGroupService
import com.ritense.case.service.GroupCaseInstanceService
import com.ritense.case.service.PinnedItemService
import com.ritense.case.service.CaseDefinitionImportPreviewService
import com.ritense.case.service.CaseDefinitionImportService
import com.ritense.case.service.CaseDefinitionImporter
import com.ritense.case.service.CaseDefinitionService
import com.ritense.case.service.CaseExporter
import com.ritense.case.service.CaseInstanceService
import com.ritense.case.service.CaseListExporter
import com.ritense.case.service.CaseListImporter
import com.ritense.case.service.CaseListRowMapper
import com.ritense.case.service.CaseDefinitionGroupExporter
import com.ritense.case.service.CaseDefinitionGroupImporter
import com.ritense.case.service.CaseTabExporter
import com.ritense.case.service.CaseTabImporter
import com.ritense.case.service.CaseTabService
import com.ritense.case.service.CaseTaskListExporter
import com.ritense.case.service.CaseTaskListImporter
import com.ritense.case.service.ConfigurationIssueCaseDefinitionFinalizationChecker
import com.ritense.case.service.StartableItemExporter
import com.ritense.case.service.StartableItemImporter
import com.ritense.case.service.StartableItemManagementService
import com.ritense.case.service.StartableItemProvider
import com.ritense.case.service.StartableItemService
import com.ritense.case.service.TaskColumnService
import com.ritense.case.service.finalization.CaseDefinitionFinalizationChecker
import com.ritense.case.web.rest.CaseDefinitionGroupManagementResource
import com.ritense.case.web.rest.CaseDefinitionGroupResource
import com.ritense.case.web.rest.PinnedItemResource
import com.ritense.case.web.rest.CaseDefinitionResource
import com.ritense.case.web.rest.CaseInstanceResource
import com.ritense.case.web.rest.CaseTabManagementResource
import com.ritense.case.web.rest.CaseTabResource
import com.ritense.case.web.rest.StartableItemManagementResource
import com.ritense.case.web.rest.StartableItemResource
import com.ritense.case.web.rest.TaskListResource
import com.ritense.case.web.rest.error.InvalidGroupListColumnExceptionMapper
import com.ritense.case.web.rest.error.InvalidGroupListColumnSortExceptionMapper
import com.ritense.case.web.rest.error.InvalidGroupSearchFieldExceptionMapper
import com.ritense.case_.authorization.CaseDefinitionSpecificationFactory
import com.ritense.case_.listener.CaseMigrationCaseEventListener
import com.ritense.case_.repository.CaseDefinitionMigrationExecutionRepository
import com.ritense.case_.repository.CaseDefinitionMigrationRepository
import com.ritense.case_.repository.CaseDefinitionRepository
import com.ritense.case_.repository.CaseMigrationCaseRepository
import com.ritense.case_.repository.CaseMigrationDryRunCaseRepository
import com.ritense.case_.repository.CaseMigrationDryRunRepository
import com.ritense.case_.repository.DataMigrationConfigurationRepository
import com.ritense.case_.repository.HiddenCaseListColumnRepository
import com.ritense.case_.rest.CaseMigrationManagementResource
import com.ritense.case_.service.ActiveCaseDefinitionService
import com.ritense.case_.service.ExternalPluginCaseTabResolver
import com.ritense.case_.service.migration.CaseMigrationCandidateProvider
import com.ritense.case_.service.migration.CaseMigrationRunner
import com.ritense.case_.service.migration.CaseMigrationService
import com.ritense.case_.service.migration.DataMigrationComponentDeployer
import com.ritense.case_.service.migration.DataMigrationComponentValidator
import com.ritense.case_.service.migration.DataMigrationComponentExecutor
import com.ritense.case_.service.migration.DataMigrationComponentSuggester
import com.ritense.case_.service.migration.MigrationConditionEvaluator
import com.ritense.case_.service.migration.MigrationDataPatchApplier
import com.ritense.case_.service.migration.MigrationPlanApplier
import com.ritense.case_.service.migration.MigrationPlanExporter
import com.ritense.case_.service.migration.MigrationPlanImporter
import com.ritense.case_.service.migration.MigrationSuggestionService
import com.ritense.case_.service.migration.MigrationTriggerScheduler
import com.ritense.dataprovider.service.DataProviderService
import com.ritense.document.repository.impl.JsonSchemaDocumentDefinitionRepository
import com.ritense.document.repository.impl.JsonSchemaDocumentRepository
import com.ritense.document.service.DocumentDefinitionService
import com.ritense.document.service.DocumentSearchService
import com.ritense.document.service.DocumentService
import com.ritense.document.service.InternalCaseStatusService
import com.ritense.document.service.impl.JsonSchemaDocumentSearchService
import com.ritense.exporter.ExportService
import com.ritense.importer.ImportService
import com.ritense.importer.ValtimoImportService
import com.ritense.outbox.OutboxService
import com.ritense.valtimo.changelog.service.ChangelogDeployer
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.contract.blueprint.migration.ActivityMappingSuggester
import com.ritense.valtimo.contract.blueprint.migration.ActivityMappingValidator
import com.ritense.valtimo.contract.blueprint.migration.BlueprintVersionLineage
import com.ritense.valtimo.contract.blueprint.migration.BuildingBlockEntryOwnership
import com.ritense.valtimo.contract.blueprint.migration.MigrationCandidateProvider
import com.ritense.valtimo.contract.blueprint.migration.MigrationComponentDeployer
import com.ritense.valueresolver.IsolatedValueResolverService
import com.ritense.valueresolver.ValueResolverFactory
import com.ritense.valtimo.contract.blueprint.migration.MigrationComponentExecutor
import com.ritense.valtimo.contract.blueprint.migration.MigrationComponentSuggester
import com.ritense.valtimo.contract.blueprint.migration.MigrationComponentValidator
import com.ritense.valtimo.contract.case_.CaseDefinitionChecker
import com.ritense.valtimo.contract.database.QueryDialectHelper
import com.ritense.valtimo.contract.importer.ImportPreviewContributor
import com.ritense.valtimo.contract.plugin.PluginConfigurationMappingResolver
import com.ritense.valueresolver.ValueResolverService
import java.time.Duration
import java.util.Optional
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.context.annotation.Lazy
import org.springframework.core.Ordered.HIGHEST_PRECEDENCE
import org.springframework.core.annotation.Order
import org.springframework.core.env.Environment
import org.springframework.core.io.ResourceLoader
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.core.io.support.ResourcePatternResolver
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.transaction.support.TransactionTemplate

@AutoConfiguration
@EnableJpaRepositories(
    basePackageClasses = [
        CaseTabRepository::class,
        CaseDefinitionConfigurationIssueRepository::class,
        StartableItemRepository::class,
        CaseDefinitionGroupRepository::class,
        CaseDefinitionGroupMemberRepository::class,
        GroupListColumnRepository::class,
        GroupListColumnPathMappingRepository::class,
        GroupSearchFieldRepository::class,
        GroupSearchFieldPathMappingRepository::class,
        PinnedItemRepository::class,
        GroupHiddenListColumnRepository::class,
    ]
)
@EntityScan(basePackages = ["com.ritense.case.domain", "com.ritense.case.domain.group"])
class CaseAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionImportPreviewService::class)
    fun caseDefinitionImportPreviewService(
        objectMapper: ObjectMapper,
        importPreviewContributors: List<ImportPreviewContributor>,
    ) = CaseDefinitionImportPreviewService(objectMapper, importPreviewContributors)

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionImportService::class)
    fun caseDefinitionImportService(
        importService: ImportService,
        caseDefinitionService: CaseDefinitionService,
        caseDefinitionRepository: CaseDefinitionRepository,
    ) = CaseDefinitionImportService(importService, caseDefinitionService, caseDefinitionRepository)

    @ConditionalOnMissingBean(name = ["caseDefinitionResource"])
    @Bean
    fun caseDefinitionResource(
        service: CaseDefinitionService,
        exportService: ExportService,
        caseDefinitionImportService: CaseDefinitionImportService,
        activeCaseDefinitionService: ActiveCaseDefinitionService,
        caseDefinitionChecker: CaseDefinitionChecker,
        configurationIssueRepository: CaseDefinitionConfigurationIssueRepository,
        caseDefinitionImportPreviewService: CaseDefinitionImportPreviewService,
        pluginConfigurationMappingResolvers: List<PluginConfigurationMappingResolver>,
    ): CaseDefinitionResource {
        return CaseDefinitionResource(
            service,
            activeCaseDefinitionService,
            exportService,
            caseDefinitionImportService,
            caseDefinitionChecker,
            configurationIssueRepository,
            caseDefinitionImportPreviewService,
            pluginConfigurationMappingResolvers,
        )
    }

    @Bean
    @ConditionalOnMissingBean(name = ["caseInstanceResource"]) // because integration tests fail to initialise in portaaltaak
    fun caseInstanceResource(
        service: CaseInstanceService,
        exporter: CaseExporter
    ): CaseInstanceResource {
        return CaseInstanceResource(
            service,
            exporter
        )
    }

    @Bean
    @ConditionalOnMissingBean(TaskListResource::class) // because integration tests fail to initialise in portaaltaak
    fun taskListResource(
        service: TaskColumnService
    ): TaskListResource {
        return TaskListResource(service)
    }

    @ConditionalOnMissingBean(CaseTabResource::class)
    @Bean
    fun caseTabResource(
        caseTabService: CaseTabService
    ): CaseTabResource {
        return CaseTabResource(caseTabService)
    }

    @ConditionalOnMissingBean(CaseTabManagementResource::class)
    @Bean
    fun caseTabManagementResource(
        caseTabService: CaseTabService,
        userManagementService: UserManagementService,
    ): CaseTabManagementResource {
        return CaseTabManagementResource(
            caseTabService,
            userManagementService,
        )
    }

    @Bean
    fun caseDefinitionService(
        caseDefinitionListColumnRepository: CaseDefinitionListColumnRepository,
        documentDefinitionService: DocumentDefinitionService,
        caseDefinitionRepository: CaseDefinitionRepository,
        hiddenCaseListColumnRepository: HiddenCaseListColumnRepository,
        valueResolverService: ValueResolverService,
        authorizationService: AuthorizationService,
        caseDefinitionChecker: CaseDefinitionChecker,
        applicationEventPublisher: ApplicationEventPublisher,
        caseDefinitionFinalizationCheckersProvider: ObjectProvider<CaseDefinitionFinalizationChecker>,
        configurationIssueRepository: CaseDefinitionConfigurationIssueRepository,
    ): CaseDefinitionService {
        return CaseDefinitionService(
            caseDefinitionListColumnRepository,
            documentDefinitionService,
            caseDefinitionRepository,
            hiddenCaseListColumnRepository,
            valueResolverService,
            authorizationService,
            applicationEventPublisher,
            caseDefinitionChecker,
            caseDefinitionFinalizationCheckersProvider,
            configurationIssueRepository
        )
    }

    @ConditionalOnMissingBean(CaseDefinitionChecker::class)
    @Bean
    fun caseDefinitionCheckerImpl(
        caseDefinitionRepository: CaseDefinitionRepository,
        environment: Environment,
        @Value("\${valtimo.draft.environments:inttest,dev,test}") draftEnvironments: String,
        @Value("\${valtimo.draft.enabled:false}") draftsEnabled: Boolean,
        configurationIssueRepository: CaseDefinitionConfigurationIssueRepository,
    ): CaseDefinitionChecker {
        return CaseDefinitionCheckerImpl(
            caseDefinitionRepository,
            environment,
            draftEnvironments,
            draftsEnabled,
            configurationIssueRepository,
        )
    }

    @ConditionalOnMissingBean(CaseTabService::class)
    @Bean
    fun caseTabService(
        caseTabRepository: CaseTabRepository,
        @Lazy authorizationService: AuthorizationService,
        documentDefinitionService: DocumentDefinitionService,
        applicationEventPublisher: ApplicationEventPublisher,
        userManagementService: UserManagementService,
        documentService: DocumentService,
        caseDefinitionChecker: CaseDefinitionChecker,
    ): CaseTabService {
        return CaseTabService(
            caseTabRepository,
            documentDefinitionService,
            authorizationService,
            applicationEventPublisher,
            userManagementService,
            documentService,
            caseDefinitionChecker
        )
    }

    @Bean
    fun caseInstanceService(
        caseDefinitionService: CaseDefinitionService,
        caseDefinitionListColumnRepository: CaseDefinitionListColumnRepository,
        quickSearchRepository: QuickSearchRepository,
        documentSearchService: DocumentSearchService,
        isolatedValueResolverService: IsolatedValueResolverService,
        authorizationService: AuthorizationService,
        transactionManager: PlatformTransactionManager,
    ): CaseInstanceService {
        return CaseInstanceService(
            caseDefinitionService,
            caseDefinitionListColumnRepository,
            quickSearchRepository,
            documentSearchService,
            isolatedValueResolverService,
            authorizationService,
            transactionManager,
        )
    }

    @Bean
    fun taskColumnService(
        repository: TaskListColumnRepository,
        hiddenTaskListColumnRepository: HiddenTaskListColumnRepository,
        documentDefinitionService: DocumentDefinitionService,
        valueResolverService: ValueResolverService,
        authorizationService: AuthorizationService,
        caseDefinitionChecker: CaseDefinitionChecker,
    ): TaskColumnService {
        return TaskColumnService(
            repository,
            hiddenTaskListColumnRepository,
            documentDefinitionService,
            valueResolverService,
            authorizationService,
            caseDefinitionChecker
        )
    }

    @Bean
    fun caseDefinitionDeploymentService(
        resourceLoader: ResourceLoader,
        valtimoImportService: ValtimoImportService,
        caseDefinitionRepository: CaseDefinitionRepository,
        changelogDeployer: ChangelogDeployer,
    ): CaseDefinitionDeploymentService {
        return CaseDefinitionDeploymentService(
            resourceLoader,
            valtimoImportService,
            caseDefinitionRepository,
            changelogDeployer,
        )
    }

    @Bean
    @ConditionalOnMissingBean(ResourcePatternResolver::class)
    fun resourcePatternResolver(resourceLoader: ResourceLoader): ResourcePatternResolver {
        return PathMatchingResourcePatternResolver(resourceLoader)
    }

    @Order(300)
    @Bean
    @ConditionalOnMissingBean(CaseHttpSecurityConfigurer::class)
    fun caseHttpSecurityConfigurer(): CaseHttpSecurityConfigurer {
        return CaseHttpSecurityConfigurer()
    }

    @Bean
    @ConditionalOnMissingBean(CaseTabSpecificationFactory::class)
    fun caseTabSpecificationFactory(
        @Lazy caseTabService: CaseTabService,
        queryDialectHelper: QueryDialectHelper
    ): CaseTabSpecificationFactory {
        return CaseTabSpecificationFactory(
            caseTabService,
            queryDialectHelper
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseTabExporter::class)
    fun caseTabExporter(
        objectMapper: ObjectMapper,
        caseTabService: CaseTabService,
        externalPluginCaseTabResolver: Optional<ExternalPluginCaseTabResolver>,
    ) = CaseTabExporter(
        objectMapper,
        caseTabService,
        externalPluginCaseTabResolver
    )

    @Bean
    @ConditionalOnMissingBean(CaseListExporter::class)
    fun caseListExporter(
        caseDefinitionService: CaseDefinitionService,
        objectMapper: ObjectMapper,
    ) = CaseListExporter(
        caseDefinitionService,
        objectMapper
    )

    @Bean
    @ConditionalOnMissingBean(CaseListImporter::class)
    fun caseListImporter(
        resourcePatternResolver: ResourcePatternResolver,
        objectMapper: ObjectMapper,
        caseDefinitionService: CaseDefinitionService
    ) = CaseListImporter(resourcePatternResolver, objectMapper, caseDefinitionService)

    @Bean
    @ConditionalOnMissingBean(CaseTabImporter::class)
    fun caseTabImporter(
        objectMapper: ObjectMapper,
        caseTabRepository: CaseTabRepository,
        applicationEventPublisher: ApplicationEventPublisher,
        pluginConfigurationMappingResolvers: List<PluginConfigurationMappingResolver>
    ) = CaseTabImporter(objectMapper, caseTabRepository, applicationEventPublisher, pluginConfigurationMappingResolvers)

    @Bean
    @ConditionalOnMissingBean(CaseTaskListExporter::class)
    fun caseTaskListExporter(
        objectMapper: ObjectMapper,
        service: TaskColumnService,
    ) = CaseTaskListExporter(
        objectMapper,
        service
    )

    @Bean
    @ConditionalOnMissingBean(CaseTaskListImporter::class)
    fun caseTaskListImporter(
        objectMapper: ObjectMapper,
        taskColumnService: TaskColumnService,
    ) = CaseTaskListImporter(objectMapper, taskColumnService)

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionExporter::class)
    fun caseDefinitionSettingsExporter(
        objectMapper: ObjectMapper,
        caseDefinitionService: CaseDefinitionService,
        documentDefinitionService: DocumentDefinitionService
    ) = CaseDefinitionExporter(
        objectMapper,
        caseDefinitionService,
        documentDefinitionService
    )

    @Order(HIGHEST_PRECEDENCE)
    @Bean
    @ConditionalOnMissingBean(CaseDefinitionImporter::class)
    fun caseDefinitionSettingsImporter(
        objectMapper: ObjectMapper,
        caseDefinitionRepository: CaseDefinitionRepository,
        caseDefinitionChecker: CaseDefinitionChecker,
        applicationEventPublisher: ApplicationEventPublisher,
    ) = CaseDefinitionImporter(
        objectMapper,
        caseDefinitionRepository,
        caseDefinitionChecker,
        applicationEventPublisher
    )

    @Bean
    fun caseTabDocumentDefinitionMapper(
        @Lazy documentDefinitionService: DocumentDefinitionService,
    ): CaseTabDocumentDefinitionMapper {
        return CaseTabDocumentDefinitionMapper(documentDefinitionService)
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionSpecificationFactory::class)
    fun caseDefinitionSpecificationFactory(
        @Lazy caseDefinitionService: CaseDefinitionService,
        queryDialectHelper: QueryDialectHelper
    ): CaseDefinitionSpecificationFactory {
        return CaseDefinitionSpecificationFactory(
            caseDefinitionService,
            queryDialectHelper
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseTabDeploymentService::class)
    fun caseTabDeploymentService(
        caseTabService: CaseTabService
    ): CaseTabDeploymentService {
        return CaseTabDeploymentService(
            caseTabService
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseExporter::class)
    fun caseExporter(
        caseDefinitionListColumnRepository: CaseDefinitionListColumnRepository,
        documentSearchService: DocumentSearchService,
        outboxService: OutboxService,
        mapper: ObjectMapper,
        caseListRowMapper: CaseListRowMapper,
        authorizationService: AuthorizationService
    ): CaseExporter {
        return CaseExporter(
            caseDefinitionListColumnRepository,
            documentSearchService,
            outboxService,
            mapper,
            caseListRowMapper,
            authorizationService
        )
    }

    @Bean
    fun caseListRowMapper(): CaseListRowMapper {
        return CaseListRowMapper()
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionConfigurationIssueListener::class)
    fun caseDefinitionConfigurationIssueListener(
        repository: CaseDefinitionConfigurationIssueRepository,
        outboxService: OutboxService
    ) = CaseDefinitionConfigurationIssueListener(repository, outboxService)

    @Bean
    @ConditionalOnMissingBean(ConfigurationIssueSseEventMapper::class)
    fun configurationIssueSseEventMapper() = ConfigurationIssueSseEventMapper()

    @Bean
    @ConditionalOnMissingBean(ConfigurationIssueCaseDefinitionFinalizationChecker::class)
    fun configurationIssueCaseDefinitionFinalizationChecker(
        repository: CaseDefinitionConfigurationIssueRepository
    ) = ConfigurationIssueCaseDefinitionFinalizationChecker(repository)

    @Bean
    @ConditionalOnMissingBean(StartableItemService::class)
    fun startableItemService(
        startableItemProviders: List<StartableItemProvider>,
        startableItemRepository: StartableItemRepository,
        documentService: DocumentService,
        caseDefinitionService: CaseDefinitionService,
    ): StartableItemService {
        return StartableItemService(
            startableItemProviders,
            startableItemRepository,
            documentService,
            caseDefinitionService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(StartableItemResource::class)
    fun startableItemResource(
        startableItemService: StartableItemService,
    ): StartableItemResource {
        return StartableItemResource(startableItemService)
    }

    @Bean
    @ConditionalOnMissingBean(StartableItemManagementService::class)
    fun startableItemManagementService(
        startableItemProviders: List<StartableItemProvider>,
        startableItemRepository: StartableItemRepository,
    ): StartableItemManagementService {
        return StartableItemManagementService(
            startableItemProviders,
            startableItemRepository,
        )
    }

    @Bean
    @ConditionalOnMissingBean(StartableItemManagementResource::class)
    fun startableItemManagementResource(
        startableItemManagementService: StartableItemManagementService,
    ): StartableItemManagementResource {
        return StartableItemManagementResource(startableItemManagementService)
    }

    @Bean
    @ConditionalOnMissingBean(StartableItemCaseEventListener::class)
    fun startableItemCaseEventListener(
        startableItemRepository: StartableItemRepository,
    ) = StartableItemCaseEventListener(startableItemRepository)

    @Bean
    @ConditionalOnMissingBean(StartableItemExporter::class)
    fun startableItemExporter(
        objectMapper: ObjectMapper,
        startableItemRepository: StartableItemRepository,
    ) = StartableItemExporter(objectMapper, startableItemRepository)

    @Bean
    @ConditionalOnMissingBean(StartableItemImporter::class)
    fun startableItemImporter(
        objectMapper: ObjectMapper,
        startableItemRepository: StartableItemRepository,
    ) = StartableItemImporter(objectMapper, startableItemRepository)

    @Bean
    @ConditionalOnMissingBean(InvalidGroupListColumnSortExceptionMapper::class)
    fun invalidGroupListColumnSortExceptionMapper() = InvalidGroupListColumnSortExceptionMapper()

    @Bean
    @ConditionalOnMissingBean(InvalidGroupListColumnExceptionMapper::class)
    fun invalidGroupListColumnExceptionMapper() = InvalidGroupListColumnExceptionMapper()

    @Bean
    @ConditionalOnMissingBean(InvalidGroupSearchFieldExceptionMapper::class)
    fun invalidGroupSearchFieldExceptionMapper() = InvalidGroupSearchFieldExceptionMapper()

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionGroupService::class)
    fun caseDefinitionGroupService(
        groupRepository: CaseDefinitionGroupRepository,
        memberRepository: CaseDefinitionGroupMemberRepository,
        listColumnRepository: GroupListColumnRepository,
        listColumnPathMappingRepository: GroupListColumnPathMappingRepository,
        searchFieldRepository: GroupSearchFieldRepository,
        searchFieldPathMappingRepository: GroupSearchFieldPathMappingRepository,
        caseDefinitionRepository: CaseDefinitionRepository,
        authorizationService: AuthorizationService,
        dataProviderService: DataProviderService,
        pinnedItemRepository: PinnedItemRepository,
        quickSearchRepository: GroupQuickSearchRepository
    ): CaseDefinitionGroupService {
        return CaseDefinitionGroupService(
            groupRepository,
            memberRepository,
            listColumnRepository,
            listColumnPathMappingRepository,
            searchFieldRepository,
            searchFieldPathMappingRepository,
            caseDefinitionRepository,
            authorizationService,
            dataProviderService,
            pinnedItemRepository,
            quickSearchRepository
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionGroupExporter::class)
    fun caseDefinitionGroupExporter(
        objectMapper: ObjectMapper,
        groupService: CaseDefinitionGroupService,
    ) = CaseDefinitionGroupExporter(objectMapper, groupService)

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionGroupImporter::class)
    fun caseDefinitionGroupImporter(
        objectMapper: ObjectMapper,
        groupRepository: CaseDefinitionGroupRepository,
        memberRepository: CaseDefinitionGroupMemberRepository,
        listColumnRepository: GroupListColumnRepository,
        listColumnPathMappingRepository: GroupListColumnPathMappingRepository,
        searchFieldRepository: GroupSearchFieldRepository,
        searchFieldPathMappingRepository: GroupSearchFieldPathMappingRepository,
        caseDefinitionRepository: CaseDefinitionRepository,
        dataProviderService: DataProviderService,
    ) = CaseDefinitionGroupImporter(
        objectMapper,
        groupRepository,
        memberRepository,
        listColumnRepository,
        listColumnPathMappingRepository,
        searchFieldRepository,
        searchFieldPathMappingRepository,
        caseDefinitionRepository,
        dataProviderService
    )

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionGroupManagementResource::class)
    fun caseDefinitionGroupManagementResource(
        groupService: CaseDefinitionGroupService,
        caseDefinitionService: CaseDefinitionService,
        exportService: ExportService,
        importService: ValtimoImportService,
    ): CaseDefinitionGroupManagementResource {
        return CaseDefinitionGroupManagementResource(
            groupService,
            caseDefinitionService,
            exportService,
            importService
        )
    }

    @Bean
    @ConditionalOnMissingBean(GroupCaseInstanceService::class)
    fun groupCaseInstanceService(
        groupRepository: CaseDefinitionGroupRepository,
        memberRepository: CaseDefinitionGroupMemberRepository,
        listColumnRepository: GroupListColumnRepository,
        listColumnPathMappingRepository: GroupListColumnPathMappingRepository,
        searchFieldRepository: GroupSearchFieldRepository,
        searchFieldPathMappingRepository: GroupSearchFieldPathMappingRepository,
        quickSearchRepository: GroupQuickSearchRepository,
        documentSearchService: DocumentSearchService,
        isolatedValueResolverService: IsolatedValueResolverService,
        authorizationService: AuthorizationService,
        caseDefinitionService: CaseDefinitionService,
        internalCaseStatusService: InternalCaseStatusService,
        hiddenListColumnRepository: GroupHiddenListColumnRepository,
        transactionManager: PlatformTransactionManager,
    ): GroupCaseInstanceService {
        return GroupCaseInstanceService(
            groupRepository,
            memberRepository,
            listColumnRepository,
            listColumnPathMappingRepository,
            searchFieldRepository,
            searchFieldPathMappingRepository,
            quickSearchRepository,
            documentSearchService,
            isolatedValueResolverService,
            authorizationService,
            caseDefinitionService,
            internalCaseStatusService,
            hiddenListColumnRepository,
            transactionManager,
        )
    }

    @Bean
    @ConditionalOnMissingBean(CaseDefinitionGroupResource::class)
    fun caseDefinitionGroupResource(
        groupCaseInstanceService: GroupCaseInstanceService,
        caseDefinitionService: CaseDefinitionService
    ): CaseDefinitionGroupResource {
        return CaseDefinitionGroupResource(groupCaseInstanceService, caseDefinitionService)
    }

    @Bean
    @ConditionalOnMissingBean(PinnedItemService::class)
    fun pinnedItemService(
        pinnedItemRepository: PinnedItemRepository,
        caseDefinitionService: CaseDefinitionService,
        groupRepository: CaseDefinitionGroupRepository,
        authorizationService: AuthorizationService
    ): PinnedItemService {
        return PinnedItemService(
            pinnedItemRepository,
            caseDefinitionService,
            groupRepository,
            authorizationService
        )
    }

    @Bean
    @ConditionalOnMissingBean(PinnedItemResource::class)
    fun pinnedItemResource(
        pinnedItemService: PinnedItemService
    ): PinnedItemResource {
        return PinnedItemResource(pinnedItemService)
    }

    @Bean
    @ConditionalOnMissingBean(DataMigrationComponentDeployer::class)
    fun dataMigrationComponentDeployer(
        objectMapper: ObjectMapper,
        dataMigrationConfigurationRepository: DataMigrationConfigurationRepository,
    ) = DataMigrationComponentDeployer(objectMapper, dataMigrationConfigurationRepository)

    @Bean
    @ConditionalOnMissingBean(DataMigrationComponentValidator::class)
    fun dataMigrationComponentValidator(
        valueResolverFactories: List<ValueResolverFactory>,
    ) = DataMigrationComponentValidator(valueResolverFactories)

    @Bean
    @ConditionalOnMissingBean(MigrationPlanImporter::class)
    fun migrationPlanImporter(
        objectMapper: ObjectMapper,
        caseDefinitionMigrationRepository: CaseDefinitionMigrationRepository,
        migrationComponentDeployers: List<MigrationComponentDeployer>,
    ) = MigrationPlanImporter(objectMapper, caseDefinitionMigrationRepository, migrationComponentDeployers)

    @Bean
    @ConditionalOnMissingBean(MigrationPlanExporter::class)
    fun migrationPlanExporter(
        objectMapper: ObjectMapper,
        caseDefinitionMigrationRepository: CaseDefinitionMigrationRepository,
        migrationComponentDeployers: List<MigrationComponentDeployer>,
    ) = MigrationPlanExporter(objectMapper, caseDefinitionMigrationRepository, migrationComponentDeployers)

    @Bean
    @ConditionalOnMissingBean(MigrationDataPatchApplier::class)
    fun migrationDataPatchApplier(
        objectMapper: ObjectMapper,
        valueResolverService: ValueResolverService,
    ) = MigrationDataPatchApplier(objectMapper, valueResolverService)

    @Bean
    @ConditionalOnMissingBean(DataMigrationComponentExecutor::class)
    fun dataMigrationComponentExecutor(
        dataMigrationConfigurationRepository: DataMigrationConfigurationRepository,
        migrationDataPatchApplier: MigrationDataPatchApplier,
    ) = DataMigrationComponentExecutor(dataMigrationConfigurationRepository, migrationDataPatchApplier)

    @Bean
    @ConditionalOnMissingBean(DataMigrationComponentSuggester::class)
    fun dataMigrationComponentSuggester(
        valueResolverService: ValueResolverService,
        documentDefinitionService: DocumentDefinitionService,
    ) = DataMigrationComponentSuggester(valueResolverService, documentDefinitionService)

    @Bean
    @ConditionalOnMissingBean(MigrationSuggestionService::class)
    fun migrationSuggestionService(
        objectMapper: ObjectMapper,
        blueprintVersionLineages: List<BlueprintVersionLineage>,
        migrationComponentSuggesters: List<MigrationComponentSuggester>,
        activityMappingSuggesters: List<ActivityMappingSuggester>,
        activityMappingValidators: List<ActivityMappingValidator>,
        migrationComponentValidators: List<MigrationComponentValidator>,
        buildingBlockEntryOwnerships: List<BuildingBlockEntryOwnership>,
    ) = MigrationSuggestionService(
        objectMapper,
        blueprintVersionLineages,
        migrationComponentSuggesters,
        activityMappingSuggesters,
        activityMappingValidators,
        migrationComponentValidators,
        buildingBlockEntryOwnerships,
    )

    @Bean
    @ConditionalOnMissingBean(MigrationConditionEvaluator::class)
    fun migrationConditionEvaluator(
        valueResolverService: ValueResolverService,
    ) = MigrationConditionEvaluator(valueResolverService)

    @Bean
    @ConditionalOnMissingBean(CaseMigrationCandidateProvider::class)
    fun caseMigrationCandidateProvider(
        documentRepository: JsonSchemaDocumentRepository,
        caseDefinitionRepository: CaseDefinitionRepository,
    ) = CaseMigrationCandidateProvider(documentRepository, caseDefinitionRepository)

    @Bean
    @ConditionalOnMissingBean(MigrationPlanApplier::class)
    fun migrationPlanApplier(
        documentRepository: JsonSchemaDocumentRepository,
        documentDefinitionRepository: JsonSchemaDocumentDefinitionRepository,
        migrationComponentExecutors: List<MigrationComponentExecutor>,
    ) = MigrationPlanApplier(documentRepository, documentDefinitionRepository, migrationComponentExecutors)

    @Bean
    @ConditionalOnMissingBean(CaseMigrationService::class)
    fun caseMigrationService(
        caseDefinitionMigrationRepository: CaseDefinitionMigrationRepository,
        caseDefinitionMigrationExecutionRepository: CaseDefinitionMigrationExecutionRepository,
        caseMigrationCaseRepository: CaseMigrationCaseRepository,
        caseMigrationDryRunRepository: CaseMigrationDryRunRepository,
        caseMigrationDryRunCaseRepository: CaseMigrationDryRunCaseRepository,
        migrationPlanApplier: MigrationPlanApplier,
        migrationConditionEvaluator: MigrationConditionEvaluator,
        migrationCandidateProviders: List<MigrationCandidateProvider>,
        blueprintVersionLineages: List<BlueprintVersionLineage>,
        migrationComponentDeployers: List<MigrationComponentDeployer>,
        transactionTemplate: TransactionTemplate,
        applicationEventPublisher: ApplicationEventPublisher,
        @Value("\${valtimo.case.migration.lease-duration:PT5M}") leaseDuration: Duration,
    ) = CaseMigrationService(
        caseDefinitionMigrationRepository,
        caseDefinitionMigrationExecutionRepository,
        caseMigrationCaseRepository,
        caseMigrationDryRunRepository,
        caseMigrationDryRunCaseRepository,
        migrationPlanApplier,
        migrationConditionEvaluator,
        migrationCandidateProviders,
        blueprintVersionLineages,
        migrationComponentDeployers,
        transactionTemplate,
        applicationEventPublisher,
        leaseDuration,
    )

    @Bean
    @ConditionalOnMissingBean(CaseMigrationCaseEventListener::class)
    fun caseMigrationCaseEventListener(
        caseMigrationService: CaseMigrationService,
    ) = CaseMigrationCaseEventListener(caseMigrationService)

    /** The runner, with the pool its runs execute on. The executor is deliberately not a bean: Spring Boot's `applicationTaskExecutor` is conditional on no `Executor` bean existing, so publishing one would withdraw it platform-wide. Pool size is how many different plans may run at once. */
    @Bean
    @ConditionalOnMissingBean(CaseMigrationRunner::class)
    fun caseMigrationRunner(
        caseMigrationService: CaseMigrationService,
        @Value("\${valtimo.case.migration.concurrent-runs:4}") concurrentRuns: Int,
        @Value("\${valtimo.case.migration.queued-runs:8}") queuedRuns: Int,
    ) = CaseMigrationRunner(
        caseMigrationService,
        ThreadPoolTaskExecutor().apply {
            corePoolSize = concurrentRuns
            maxPoolSize = concurrentRuns
            setQueueCapacity(queuedRuns)
            setThreadNamePrefix("case-migration-")
            // A run in progress is not killed on shutdown: it would be reclaimed anyway, but finishing the current case keeps the restart clean.
            setWaitForTasksToCompleteOnShutdown(true)
            setAwaitTerminationSeconds(30)
            initialize()
        },
    )

    @Bean
    @ConditionalOnMissingBean(MigrationTriggerScheduler::class)
    fun migrationTriggerScheduler(
        caseDefinitionMigrationRepository: CaseDefinitionMigrationRepository,
        caseDefinitionMigrationExecutionRepository: CaseDefinitionMigrationExecutionRepository,
        caseMigrationRunner: CaseMigrationRunner,
        caseMigrationService: CaseMigrationService,
    ) = MigrationTriggerScheduler(
        caseDefinitionMigrationRepository,
        caseDefinitionMigrationExecutionRepository,
        caseMigrationRunner,
        caseMigrationService,
    )

    @Bean
    @ConditionalOnMissingBean(CaseMigrationManagementResource::class)
    fun caseMigrationManagementResource(
        caseMigrationService: CaseMigrationService,
        caseMigrationRunner: CaseMigrationRunner,
        migrationPlanImporter: MigrationPlanImporter,
        migrationPlanExporter: MigrationPlanExporter,
        migrationSuggestionService: MigrationSuggestionService,
    ) = CaseMigrationManagementResource(
        caseMigrationService,
        caseMigrationRunner,
        migrationPlanImporter,
        migrationPlanExporter,
        migrationSuggestionService,
    )
}
