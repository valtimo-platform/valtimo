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

package com.ritense.processlink.service

import com.ritense.logging.LoggableResource
import com.ritense.logging.withLoggingContext
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.domain.ProcessLink
import com.ritense.processlink.domain.ProcessLinkType
import com.ritense.processlink.domain.SupportedProcessLinkTypeHandler
import com.ritense.processlink.event.ProcessLinkCreatedEvent
import com.ritense.processlink.event.ProcessLinkDeletedEvent
import com.ritense.processlink.event.ProcessLinkUpdatedEvent
import com.ritense.processlink.exception.ProcessLinkExistsException
import com.ritense.processlink.exception.ProcessLinkNotFoundException
import com.ritense.processlink.importer.ProcessLinkImportScope.isDeferringRecheck
import com.ritense.processlink.mapper.ProcessLinkMapper
import com.ritense.processlink.repository.ProcessLinkRepository
import com.ritense.processlink.web.rest.dto.ProcessLinkCreateRequestDto
import com.ritense.processlink.web.rest.dto.ProcessLinkUpdateRequestDto
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionChecker
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionChecker
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import com.ritense.valtimo.operaton.domain.OperatonProcessDefinition
import com.ritense.valtimo.operaton.repository.OperatonProcessDefinitionSpecificationHelper.Companion.byKey
import com.ritense.valtimo.operaton.repository.OperatonProcessDefinitionSpecificationHelper.Companion.byLatestVersion
import com.ritense.valtimo.operaton.service.OperatonRepositoryService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import kotlin.jvm.optionals.getOrElse

@Transactional(readOnly = true)
@Service
@SkipComponentScan
class ProcessLinkService(
    private val processLinkRepository: ProcessLinkRepository,
    private val processLinkMappers: List<ProcessLinkMapper>,
    private val processLinkTypes: List<SupportedProcessLinkTypeHandler>,
    private val operatonRepositoryService: OperatonRepositoryService,
    private val caseDefinitionChecker: CaseDefinitionChecker,
    private val buildingBlockDefinitionChecker: BuildingBlockDefinitionChecker,
    private val applicationEventPublisher: ApplicationEventPublisher,
) {

    fun <T : ProcessLink> getProcessLink(
        @LoggableResource(resourceType = ProcessLink::class) processLinkId: UUID,
        clazz: Class<T>
    ): T {
        val processLink = processLinkRepository.findByIdOrNull(processLinkId)
            ?: throw ProcessLinkNotFoundException("For id $processLinkId")

        return try {
            clazz.cast(processLink)
        } catch (e: ClassCastException) {
            throw IllegalStateException("Failed to get process link by id '$processLinkId'", e)
        }
    }

    fun getProcessLinks(
        @LoggableResource(resourceType = OperatonProcessDefinition::class) processDefinitionId: String,
        activityId: String
    ): List<ProcessLink> {
        return processLinkRepository.findByProcessDefinitionIdAndActivityId(processDefinitionId, activityId)
    }

    fun getProcessLinks(
        @LoggableResource(resourceType = OperatonProcessDefinition::class) processDefinitionId: String
    ): List<ProcessLink> {
        return processLinkRepository.findByProcessDefinitionId(processDefinitionId)
    }

    fun getProcessLinksByProcessDefinitionKey(
        @LoggableResource("processDefinitionKey") processDefinitionKey: String
    ): List<ProcessLink> {
        return operatonRepositoryService.findProcessDefinitions(byKey(processDefinitionKey).and(byLatestVersion()))
            .flatMap { processLinkRepository.findByProcessDefinitionId(it.id) }
    }

    fun getProcessLinksByProcessDefinitionIdAndActivityType(
        @LoggableResource(resourceType = OperatonProcessDefinition::class) processDefinitionId: String,
        activityType: ActivityTypeWithEventName
    ): ProcessLink? {
        return processLinkRepository.findByProcessDefinitionIdAndActivityType(processDefinitionId, activityType)
    }

    fun getProcessLinksByProcessDefinitionIdAndActivityTypes(
        @LoggableResource(resourceType = OperatonProcessDefinition::class) processDefinitionId: String,
        activityTypes: List<ActivityTypeWithEventName>
    ): List<ProcessLink> {
        return processLinkRepository.findByProcessDefinitionIdAndActivityTypeIn(processDefinitionId, activityTypes)
    }

    @Transactional(noRollbackFor = [ProcessLinkExistsException::class])
    @Throws(ProcessLinkExistsException::class)
    fun createProcessLink(createRequest: ProcessLinkCreateRequestDto, blueprintId: BlueprintId?): ProcessLink {
        return withLoggingContext(OperatonProcessDefinition::class, createRequest.processDefinitionId) {
            val mapper = getProcessLinkMapper(createRequest.processLinkType)
            val newProcessLink = mapper.toNewProcessLink(createRequest, blueprintId)

            val currentProcessLinks = getProcessLinks(createRequest.processDefinitionId, createRequest.activityId)
            if (currentProcessLinks.isNotEmpty()) {
                val contentsDiffer = currentProcessLinks.any { processLinkEntity ->
                    newProcessLink.copy(id = processLinkEntity.id) != processLinkEntity
                }

                throw ProcessLinkExistsException(
                    "A process-link for process-definition '${createRequest.processDefinitionId}' and activity '${createRequest.activityId}' already exists!",
                    contentsDiffer,
                    currentProcessLinks.first().id
                )
            }

            mapper.beforeSave(newProcessLink)
            processLinkRepository.save(newProcessLink).also {
                applicationEventPublisher.publishEvent(
                    ProcessLinkCreatedEvent(createRequest.processLinkType, it.processDefinitionId, isDeferringRecheck())
                )
            }
        }
    }

    @Transactional
    fun updateProcessLink(updateRequest: ProcessLinkUpdateRequestDto, blueprintId: BlueprintId?): ProcessLink {
        return withLoggingContext(ProcessLink::class, updateRequest.id) {
            if (blueprintId is CaseDefinitionId) {
                caseDefinitionChecker.assertCanUpdateCaseDefinition(blueprintId)
            } else if (blueprintId is BuildingBlockDefinitionId) {
                buildingBlockDefinitionChecker.assertCanUpdateBuildingBlockDefinition(blueprintId)
            } else if (blueprintId == null) {
                caseDefinitionChecker.assertCanUpdateGlobalConfiguration()
            }
            val processLinkToUpdate = processLinkRepository.findById(updateRequest.id)
                .getOrElse { throw IllegalStateException("No ProcessLink found with id ${updateRequest.id}") }
            val mapper = getProcessLinkMapper(updateRequest.processLinkType)
            val processLinkUpdated = mapper.toUpdatedProcessLink(processLinkToUpdate, updateRequest, blueprintId)
            if (processLinkToUpdate::class != processLinkUpdated::class) {
                // Hibernate does not allow 2 different objects with the same identifier in the session, so do delete + insert instead
                processLinkRepository.delete(processLinkToUpdate)
            }
            mapper.beforeSave(processLinkUpdated)
            processLinkRepository.save(processLinkUpdated).also {
                applicationEventPublisher.publishEvent(
                    ProcessLinkUpdatedEvent(updateRequest.processLinkType, it.processDefinitionId, isDeferringRecheck())
                )
            }
        }
    }

    @Transactional
    fun deleteProcessLink(
        @LoggableResource(resourceType = ProcessLink::class) id: UUID
    ) {
        val processLink = processLinkRepository.findByIdOrNull(id)
        processLinkRepository.deleteById(id)
        if (processLink != null) {
            applicationEventPublisher.publishEvent(
                ProcessLinkDeletedEvent(processLink.processLinkType, processLink.processDefinitionId, isDeferringRecheck())
            )
        }
    }

    @Transactional
    fun deleteProcessLinksForProcessDefinition(processDefinitionId: String) {
        val deletedProcessLinks = processLinkRepository.findByProcessDefinitionId(processDefinitionId)
        processLinkRepository.deleteAllByProcessDefinitionId(processDefinitionId)
        // One event per type is enough: listeners react per process definition, so emitting one event per
        // deleted link would only trigger the same work again for every link of the same type.
        deletedProcessLinks.distinctBy { it.processLinkType }.forEach { processLink ->
            applicationEventPublisher.publishEvent(
                ProcessLinkDeletedEvent(processLink.processLinkType, processDefinitionId, isDeferringRecheck())
            )
        }
    }

    fun getProcessLinkMapper(processLinkType: String): ProcessLinkMapper {
        return processLinkMappers.singleOrNull { it.supportsProcessLinkType(processLinkType) }
            ?: throw IllegalStateException("No ProcessLinkMapper found for processLinkType $processLinkType")
    }

    fun getImporterDependsOnTypes(): Set<String> {
        return processLinkMappers.mapNotNull {
            it.getImporterType()
        }.toSet()
    }

    fun getSupportedProcessLinkTypes(activityType: String): List<ProcessLinkType> {
        if (!ActivityTypeWithEventName.contains(activityType)) {
            logger.warn { "Unsupported activity type: $activityType" }
            return emptyList()
        }
        return processLinkTypes.mapNotNull {
            it.getProcessLinkType(activityType)
        }
    }

    companion object {
        val logger = KotlinLogging.logger {}
    }
}
