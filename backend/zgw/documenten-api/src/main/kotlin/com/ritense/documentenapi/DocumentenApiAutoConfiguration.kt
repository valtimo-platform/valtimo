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

package com.ritense.documentenapi

import com.fasterxml.jackson.databind.ObjectMapper
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.deployment.ResourceTypeRename
import com.ritense.case_.service.ActiveCaseDefinitionService
import com.ritense.catalogiapi.service.CatalogiService
import com.ritense.document.repository.impl.JsonSchemaDocumentRepository
import com.ritense.document.service.DocumentDefinitionService
import com.ritense.document.service.DocumentService
import com.ritense.document.service.impl.JsonSchemaDocumentDefinitionService
import com.ritense.documentenapi.authorization.ZgwDocumentActionProvider
import com.ritense.documentenapi.authorization.ZgwDocumentSpecificationFactory
import com.ritense.documentenapi.authorization.ZgwDocumentToJsonSchemaDocumentMapper
import com.ritense.documentenapi.authorization.ZgwResourceDocumentMapper
import com.ritense.documentenapi.client.DocumentenApiClient
import com.ritense.documentenapi.domain.DocumentenApiVersion
import com.ritense.documentenapi.exporter.DocumentenApiObjectLinkExporter
import com.ritense.documentenapi.exporter.DocumentenApiUploadFieldExporter
import com.ritense.documentenapi.exporter.ZgwDocumentListColumnExporter
import com.ritense.documentenapi.importer.DocumentenApiObjectLinkImporter
import com.ritense.documentenapi.importer.DocumentenApiUploadFieldImporter
import com.ritense.documentenapi.importer.ZgwDocumentListColumnImporter
import com.ritense.documentenapi.owner.ObjectLinkCaseDocumentsOwnerResolver
import com.ritense.documentenapi.owner.ObjectLinkDocumentDeleteHandler
import com.ritense.documentenapi.owner.ObjectLinkInformatieobjecttypeUrlsProvider
import com.ritense.documentenapi.repository.DocumentenApiColumnRepository
import com.ritense.documentenapi.repository.DocumentenApiObjectLinkRepository
import com.ritense.documentenapi.repository.DocumentenApiUploadFieldRepository
import com.ritense.documentenapi.security.DocumentenApiHttpSecurityConfigurer
import com.ritense.documentenapi.service.DocumentDeleteHandler
import com.ritense.documentenapi.service.DocumentenApiColumnDeploymentService
import com.ritense.documentenapi.service.DocumentenApiObjectLinkService
import com.ritense.documentenapi.service.DocumentenApiService
import com.ritense.documentenapi.service.DocumentenApiVersionService
import com.ritense.documentenapi.service.InformatieObjectCaseResolver
import com.ritense.documentenapi.web.rest.DocumentenApiManagementResource
import com.ritense.documentenapi.web.rest.DocumentenApiObjectLinkManagementResource
import com.ritense.documentenapi.web.rest.DocumentenApiResource
import com.ritense.outbox.OutboxService
import com.ritense.plugin.service.PluginService
import com.ritense.processdocument.service.CaseDefinitionProcessLinkService
import com.ritense.resource.service.TemporaryResourceStorageService
import com.ritense.resource.service.VirusScanService
import com.ritense.valtimo.contract.document.CaseDocumentResolver
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import com.ritense.valtimo.operaton.service.OperatonRuntimeService
import com.ritense.valtimo.processlink.service.PluginProcessLinkService
import com.ritense.valueresolver.ValueResolverService
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Lazy
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.core.io.ResourceLoader
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.web.client.RestClient

@AutoConfiguration
@EnableJpaRepositories(basePackages = ["com.ritense.documentenapi.repository"])
@EntityScan("com.ritense.documentenapi.domain")
class DocumentenApiAutoConfiguration {

    // Temporary rename for forward compatibility. Remove at next major release.
    @Bean
    fun resourcePermissionToZgwDocumentRename() = ResourceTypeRename(
        oldName = "com.ritense.resource.authorization.ResourcePermission",
        newName = "com.ritense.documentenapi.authorization.ZgwDocument"
    )

    @Bean
    fun zgwResourceDocumentMapper(
        documentRepository: JsonSchemaDocumentRepository
    ): ZgwResourceDocumentMapper {
        return ZgwResourceDocumentMapper(documentRepository)
    }

    @Bean
    @ConditionalOnMissingBean(ZgwDocumentActionProvider::class)
    fun zgwDocumentActionProvider(): ZgwDocumentActionProvider = ZgwDocumentActionProvider()

    @Bean
    @ConditionalOnMissingBean(ZgwDocumentSpecificationFactory::class)
    fun zgwDocumentSpecificationFactory(): ZgwDocumentSpecificationFactory =
        ZgwDocumentSpecificationFactory()

    @Bean
    @ConditionalOnMissingBean(ZgwDocumentToJsonSchemaDocumentMapper::class)
    fun zgwDocumentToJsonSchemaDocumentMapper(
        documentRepository: JsonSchemaDocumentRepository
    ): ZgwDocumentToJsonSchemaDocumentMapper =
        ZgwDocumentToJsonSchemaDocumentMapper(documentRepository)

    @Bean
    fun documentenApiClient(
        restClientBuilder: RestClient.Builder,
        outboxService: OutboxService,
        objectMapper: ObjectMapper,
        platformTransactionManager: PlatformTransactionManager,
        authorizationService: AuthorizationService,
        catalogiService: CatalogiService,
    ) = DocumentenApiClient(
        restClientBuilder,
        outboxService,
        objectMapper,
        platformTransactionManager,
        authorizationService,
        catalogiService,
    )

    @Bean
    @ConditionalOnMissingBean(DocumentenApiPluginFactory::class)
    fun documentenApiPluginFactory(
        pluginService: PluginService,
        client: DocumentenApiClient,
        storageService: TemporaryResourceStorageService,
        applicationEventPublisher: ApplicationEventPublisher,
        objectMapper: ObjectMapper,
        documentDeleteHandlers: List<DocumentDeleteHandler>,
        documentenApiVersionService: DocumentenApiVersionService,
        runtimeService: OperatonRuntimeService,
        virusScanService: VirusScanService,
        @Value("\${valtimo.virusscan.clamav.DocumentenApiPlugin.enabled:false}")
        virusScanEnabledForDocumentenApiPlugin: Boolean,
        caseDocumentResolver: CaseDocumentResolver,
        @Lazy objectLinkService: DocumentenApiObjectLinkService,
    ): DocumentenApiPluginFactory {
        return DocumentenApiPluginFactory(
            pluginService,
            client,
            storageService,
            applicationEventPublisher,
            objectMapper,
            documentDeleteHandlers,
            documentenApiVersionService,
            runtimeService,
            virusScanService,
            virusScanEnabledForDocumentenApiPlugin,
            caseDocumentResolver,
            objectLinkService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(DocumentenApiService::class)
    fun documentenApiService(
        pluginService: PluginService,
        catalogiService: CatalogiService,
        documentenApiColumnRepository: DocumentenApiColumnRepository,
        documentenApiUploadFieldRepository: DocumentenApiUploadFieldRepository,
        authorizationService: AuthorizationService,
        valtimoDocumentService: DocumentService,
        documentDefinitionService: JsonSchemaDocumentDefinitionService,
        documentenApiVersionService: DocumentenApiVersionService,
        valueResolverService: ValueResolverService,
        informatieObjectCaseResolvers: List<InformatieObjectCaseResolver>,
    ): DocumentenApiService {
        return DocumentenApiService(
            pluginService,
            catalogiService,
            documentenApiColumnRepository,
            documentenApiUploadFieldRepository,
            authorizationService,
            valtimoDocumentService,
            documentDefinitionService,
            documentenApiVersionService,
            valueResolverService,
            informatieObjectCaseResolvers,
        )
    }

    @Bean
    @ConditionalOnMissingBean(DocumentenApiVersionService::class)
    fun documentenApiVersionService(
        resourceLoader: ResourceLoader,
        objectMapper: ObjectMapper,
        documentenApiVersions: List<DocumentenApiVersion>,
        pluginService: PluginService,
        authorizationService: AuthorizationService,
        documentService: DocumentService,
        documentDefinitionService: DocumentDefinitionService,
        caseDefinitionProcessLinkService: CaseDefinitionProcessLinkService,
        pluginProcessLinkService: PluginProcessLinkService,
        operatonRepositoryService: OperatonRepositoryService,
        activeCaseDefinitionService: ActiveCaseDefinitionService,
    ): DocumentenApiVersionService {
        return DocumentenApiVersionService(
            resourceLoader,
            objectMapper,
            documentenApiVersions.associateBy { it.version },
            pluginService,
            authorizationService,
            documentService,
            documentDefinitionService,
            caseDefinitionProcessLinkService,
            pluginProcessLinkService,
            operatonRepositoryService,
            activeCaseDefinitionService,
        )
    }

    @Bean
    @ConditionalOnMissingBean(DocumentenApiColumnDeploymentService::class)
    fun documentenApiColumnDeploymentService(
        documentenApiService: DocumentenApiService,
        documentenApiColumnRepository: DocumentenApiColumnRepository,
    ): DocumentenApiColumnDeploymentService {
        return DocumentenApiColumnDeploymentService(documentenApiService, documentenApiColumnRepository)
    }

    @Bean
    @ConditionalOnMissingBean(DocumentenApiResource::class)
    fun documentenApiResource(
        documentenApiService: DocumentenApiService,
        documentenApiVersionService: DocumentenApiVersionService,
    ): DocumentenApiResource {
        return DocumentenApiResource(
            documentenApiService,
            documentenApiVersionService
        )
    }

    @Bean
    @ConditionalOnMissingBean(DocumentenApiManagementResource::class)
    fun documentenApiManagementResource(
        documentenApiService: DocumentenApiService,
        documentenApiVersionService: DocumentenApiVersionService,
    ): DocumentenApiManagementResource {
        return DocumentenApiManagementResource(
            documentenApiService,
            documentenApiVersionService
        )
    }

    @Order(380)
    @Bean
    fun documentenApiHttpSecurityConfigurer(): DocumentenApiHttpSecurityConfigurer {
        return DocumentenApiHttpSecurityConfigurer()
    }

    @Bean
    @ConditionalOnMissingBean(ZgwDocumentListColumnImporter::class)
    fun zgwDocumentListColumnImporter(
        objectMapper: ObjectMapper,
        documentenApiColumnRepository: DocumentenApiColumnRepository,
        documentenApiService: DocumentenApiService,
    ): ZgwDocumentListColumnImporter =
        ZgwDocumentListColumnImporter(objectMapper, documentenApiColumnRepository, documentenApiService)

    @Bean
    @ConditionalOnMissingBean(ZgwDocumentListColumnExporter::class)
    fun zgwDocumentListColumnExporter(
        documentenApiColumnRepository: DocumentenApiColumnRepository,
        objectMapper: ObjectMapper
    ): ZgwDocumentListColumnExporter = ZgwDocumentListColumnExporter(documentenApiColumnRepository, objectMapper)

    @Bean
    @ConditionalOnMissingBean(DocumentenApiUploadFieldImporter::class)
    fun documentenApiUploadFieldImporter(
        objectMapper: ObjectMapper,
        documentenApiService: DocumentenApiService,
    ): DocumentenApiUploadFieldImporter = DocumentenApiUploadFieldImporter(
        objectMapper,
        documentenApiService
    )

    @Bean
    @ConditionalOnMissingBean(DocumentenApiUploadFieldExporter::class)
    fun documentenApiUploadFieldExporter(
        documentenApiUploadFieldRepository: DocumentenApiUploadFieldRepository,
        objectMapper: ObjectMapper
    ): DocumentenApiUploadFieldExporter = DocumentenApiUploadFieldExporter(
        documentenApiUploadFieldRepository,
        objectMapper
    )

    @Bean
    @ConditionalOnMissingBean(DocumentenApiObjectLinkService::class)
    fun documentenApiObjectLinkService(
        repository: DocumentenApiObjectLinkRepository,
        @Lazy documentService: DocumentService,
        @Lazy valueResolverService: ValueResolverService,
    ) = DocumentenApiObjectLinkService(repository, documentService, valueResolverService)

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    @ConditionalOnMissingBean(ObjectLinkCaseDocumentsOwnerResolver::class)
    fun objectLinkCaseDocumentsOwnerResolver(objectLinkService: DocumentenApiObjectLinkService) =
        ObjectLinkCaseDocumentsOwnerResolver(objectLinkService)

    @Bean
    @ConditionalOnMissingBean(ObjectLinkDocumentDeleteHandler::class)
    fun objectLinkDocumentDeleteHandler(
        @Lazy objectLinkService: DocumentenApiObjectLinkService,
        @Lazy pluginService: PluginService,
    ) = ObjectLinkDocumentDeleteHandler(objectLinkService, pluginService)

    @Bean
    @ConditionalOnMissingBean(ObjectLinkInformatieobjecttypeUrlsProvider::class)
    fun objectLinkInformatieobjecttypeUrlsProvider(objectLinkService: DocumentenApiObjectLinkService) =
        ObjectLinkInformatieobjecttypeUrlsProvider(objectLinkService)

    @Bean
    @ConditionalOnMissingBean(DocumentenApiObjectLinkImporter::class)
    fun documentenApiObjectLinkImporter(
        objectMapper: ObjectMapper,
        objectLinkService: DocumentenApiObjectLinkService,
    ) = DocumentenApiObjectLinkImporter(objectMapper, objectLinkService)

    @Bean
    @ConditionalOnMissingBean(DocumentenApiObjectLinkExporter::class)
    fun documentenApiObjectLinkExporter(
        objectLinkService: DocumentenApiObjectLinkService,
        objectMapper: ObjectMapper,
    ) = DocumentenApiObjectLinkExporter(objectLinkService, objectMapper)

    @Bean
    @ConditionalOnMissingBean(DocumentenApiObjectLinkManagementResource::class)
    fun documentenApiObjectLinkManagementResource(objectLinkService: DocumentenApiObjectLinkService) =
        DocumentenApiObjectLinkManagementResource(objectLinkService)
}
