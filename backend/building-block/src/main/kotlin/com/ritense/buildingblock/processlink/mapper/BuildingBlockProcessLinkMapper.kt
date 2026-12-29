/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

package com.ritense.buildingblock.processlink.mapper

import tools.jackson.databind.JacksonModule
import tools.jackson.databind.module.SimpleModule
import com.ritense.buildingblock.processlink.domain.BuildingBlockInputMapping
import com.ritense.buildingblock.processlink.domain.BuildingBlockOutputMapping
import com.ritense.buildingblock.processlink.domain.BuildingBlockProcessLink
import com.ritense.buildingblock.processlink.service.BuildingBlockCallActivityBusinessKeyValidator
import com.ritense.buildingblock.processlink.dto.BuildingBlockProcessLinkCreateRequestDto
import com.ritense.buildingblock.processlink.dto.BuildingBlockProcessLinkDeployDto
import com.ritense.buildingblock.processlink.dto.BuildingBlockProcessLinkExportResponseDto
import com.ritense.buildingblock.processlink.dto.BuildingBlockProcessLinkResponseDto
import com.ritense.buildingblock.processlink.dto.BuildingBlockProcessLinkUpdateRequestDto
import com.ritense.buildingblock.repository.BuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.ProcessDefinitionBuildingBlockDefinitionRepository
import com.ritense.buildingblock.repository.lockForNewReference
import com.ritense.logging.withLoggingContext
import com.ritense.plugin.domain.PluginConfigurationReferenceType
import com.ritense.plugin.domain.PluginProcessLink
import com.ritense.processlink.autodeployment.ProcessLinkDeployDto
import com.ritense.processlink.domain.ProcessLink
import com.ritense.processlink.mapper.ProcessLinkMapper
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.processlink.web.rest.dto.ProcessLinkCreateRequestDto
import com.ritense.processlink.web.rest.dto.ProcessLinkExportResponseDto
import com.ritense.processlink.web.rest.dto.ProcessLinkResponseDto
import com.ritense.processlink.web.rest.dto.ProcessLinkUpdateRequestDto
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import java.util.UUID
import io.github.oshai.kotlinlogging.KotlinLogging
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.model.bpmn.instance.CallActivity
import org.operaton.bpm.model.bpmn.instance.Process
import org.operaton.bpm.model.xml.instance.ModelElementInstance
import org.springframework.stereotype.Component

@Component
@SkipComponentScan
class BuildingBlockProcessLinkMapper(
    private val processLinkService: ProcessLinkService,
    private val processDefinitionBuildingBlockDefinitionRepository: ProcessDefinitionBuildingBlockDefinitionRepository,
    private val repositoryService: RepositoryService,
    private val buildingBlockDefinitionRepository: BuildingBlockDefinitionRepository,
) : ProcessLinkMapper {

    override fun supportsProcessLinkType(processLinkType: String): Boolean {
        return processLinkType == BuildingBlockProcessLink.PROCESS_LINK_TYPE
    }

    override fun toProcessLinkResponseDto(processLink: ProcessLink): ProcessLinkResponseDto {
        processLink as BuildingBlockProcessLink
        return withLoggingContext(ProcessLink::class, processLink.id) {
            BuildingBlockProcessLinkResponseDto(
                id = processLink.id,
                processDefinitionId = processLink.processDefinitionId,
                activityId = processLink.activityId,
                activityType = processLink.activityType,
                buildingBlockDefinitionKey = processLink.buildingBlockDefinitionId.key,
                buildingBlockDefinitionVersionTag = processLink.buildingBlockDefinitionId.versionTag.toString(),
                pluginConfigurationMappings = processLink.pluginConfigurationMappings,
                inputMappings = processLink.inputMappings.toInputDto(),
                outputMappings = processLink.outputMappings.toOutputDto()
            )
        }
    }

    override fun toProcessLinkCreateRequestDto(deployDto: ProcessLinkDeployDto, blueprintId: BlueprintId?): ProcessLinkCreateRequestDto {
        deployDto as BuildingBlockProcessLinkDeployDto
        return BuildingBlockProcessLinkCreateRequestDto(
            processDefinitionId = deployDto.processDefinitionId,
            activityId = deployDto.activityId,
            activityType = deployDto.activityType,
            buildingBlockDefinitionKey = deployDto.buildingBlockDefinitionKey,
            buildingBlockDefinitionVersionTag = deployDto.buildingBlockDefinitionVersionTag,
            pluginConfigurationMappings = deployDto.pluginConfigurationMappings,
            inputMappings = deployDto.inputMappings,
            outputMappings = deployDto.outputMappings
        )
    }

    override fun toProcessLinkUpdateRequestDto(
        deployDto: ProcessLinkDeployDto,
        existingProcessLinkId: UUID,
        blueprintId: BlueprintId?
    ): ProcessLinkUpdateRequestDto {
        deployDto as BuildingBlockProcessLinkDeployDto
        return BuildingBlockProcessLinkUpdateRequestDto(
            id = existingProcessLinkId,
            buildingBlockDefinitionKey = deployDto.buildingBlockDefinitionKey,
            buildingBlockDefinitionVersionTag = deployDto.buildingBlockDefinitionVersionTag,
            pluginConfigurationMappings = deployDto.pluginConfigurationMappings,
            inputMappings = deployDto.inputMappings,
            outputMappings = deployDto.outputMappings
        )
    }

    override fun toProcessLinkExportResponseDto(processLink: ProcessLink): ProcessLinkExportResponseDto {
        processLink as BuildingBlockProcessLink
        return withLoggingContext(ProcessLink::class, processLink.id) {
            BuildingBlockProcessLinkExportResponseDto(
                activityId = processLink.activityId,
                activityType = processLink.activityType,
                buildingBlockDefinitionKey = processLink.buildingBlockDefinitionId.key,
                buildingBlockDefinitionVersionTag = processLink.buildingBlockDefinitionId.versionTag.toString(),
                pluginConfigurationMappings = processLink.pluginConfigurationMappings,
                inputMappings = processLink.inputMappings.toInputDto(),
                outputMappings = processLink.outputMappings.toOutputDto()
            )
        }
    }

    override fun toNewProcessLink(
        createRequestDto: ProcessLinkCreateRequestDto,
        blueprintId: BlueprintId?
    ): ProcessLink {
        createRequestDto as BuildingBlockProcessLinkCreateRequestDto
        verifyBuildingBlockDocumentIdBusinessKey(
            createRequestDto.processDefinitionId,
            createRequestDto.activityId
        )
        val isNestedBuildingBlockLink = isNestedBuildingBlockLink(blueprintId, createRequestDto.processDefinitionId)
        val buildingBlockDefinitionId = toDefinitionId(
            createRequestDto.buildingBlockDefinitionKey,
            createRequestDto.buildingBlockDefinitionVersionTag
        )
        val inputMappings = createRequestDto.inputMappings.toInputDomain()
        val outputMappings = createRequestDto.outputMappings.toOutputDomain()
        verifyMappingsUseBuildingBlockFields(inputMappings, outputMappings)
        return BuildingBlockProcessLink(
            id = UUID.randomUUID(),
            processDefinitionId = createRequestDto.processDefinitionId,
            activityId = createRequestDto.activityId,
            activityType = createRequestDto.activityType,
            buildingBlockDefinitionId = buildingBlockDefinitionId,
            pluginConfigurationMappings = resolvePluginMappings(
                isNestedBuildingBlockLink,
                createRequestDto.pluginConfigurationMappings,
                buildingBlockDefinitionId
            ),
            inputMappings = inputMappings,
            outputMappings = outputMappings
        )
    }

    override fun beforeSave(processLink: ProcessLink) {
        processLink as BuildingBlockProcessLink
        buildingBlockDefinitionRepository.lockForNewReference(processLink.buildingBlockDefinitionId)
    }

    override fun beforeCopy(processLink: ProcessLink): Boolean {
        processLink as BuildingBlockProcessLink
        if (buildingBlockDefinitionRepository.findByIdForShare(processLink.buildingBlockDefinitionId) != null) {
            return true
        }
        logger.warn {
            "Not copying process link for activity '${processLink.activityId}' to process definition " +
                "'${processLink.processDefinitionId}': building block ${processLink.buildingBlockDefinitionId} does not exist"
        }
        return false
    }

    override fun toUpdatedProcessLink(
        processLinkToUpdate: ProcessLink,
        updateRequestDto: ProcessLinkUpdateRequestDto,
        blueprintId: BlueprintId?
    ): ProcessLink {
        processLinkToUpdate as BuildingBlockProcessLink
        updateRequestDto as BuildingBlockProcessLinkUpdateRequestDto
        verifyBuildingBlockDocumentIdBusinessKey(
            processLinkToUpdate.processDefinitionId,
            processLinkToUpdate.activityId
        )
        val isNestedBuildingBlockLink = isNestedBuildingBlockLink(blueprintId, processLinkToUpdate.processDefinitionId)
        return withLoggingContext(ProcessLink::class, processLinkToUpdate.id) {
            val buildingBlockDefinitionId = toDefinitionId(
                updateRequestDto.buildingBlockDefinitionKey,
                updateRequestDto.buildingBlockDefinitionVersionTag
            )
            val inputMappings = updateRequestDto.inputMappings.toInputDomain()
            val outputMappings = updateRequestDto.outputMappings.toOutputDomain()
            verifyMappingsUseBuildingBlockFields(inputMappings, outputMappings)
            BuildingBlockProcessLink(
                id = updateRequestDto.id,
                processDefinitionId = processLinkToUpdate.processDefinitionId,
                activityId = processLinkToUpdate.activityId,
                activityType = processLinkToUpdate.activityType,
                buildingBlockDefinitionId = buildingBlockDefinitionId,
                pluginConfigurationMappings = resolvePluginMappings(
                    isNestedBuildingBlockLink,
                    updateRequestDto.pluginConfigurationMappings,
                    buildingBlockDefinitionId
                ),
                inputMappings = inputMappings,
                outputMappings = outputMappings
            )
        }
    }

    /**
     * Determines if this is a nested building block link (a building block referencing another building block).
     * Nested building block links don't require a CaseDefinitionId since they inherit plugin configurations
     * from the root process link at runtime.
     *
     * Also validates that the blueprintId is valid:
     * - CaseDefinitionId for case processes
     * - BuildingBlockDefinitionId for nested building blocks
     * - null for independent processes (not under a case)
     */
    private fun isNestedBuildingBlockLink(blueprintId: BlueprintId?, processDefinitionId: String): Boolean {
        val isNested = blueprintId is BuildingBlockDefinitionId ||
            processDefinitionBuildingBlockDefinitionRepository.existsByIdProcessDefinitionIdId(processDefinitionId)

        val isIndependentProcess = blueprintId == null

        if (!isNested && !isIndependentProcess) {
            require(blueprintId is CaseDefinitionId) {
                "CaseDefinitionId is required for building-block process links in case processes"
            }
        }
        return isNested
    }

    /**
     * Resolves plugin configuration mappings. For nested building blocks, plugin configurations
     * are inherited from the root process link at runtime, so mappings are passed through as-is.
     * For top-level building blocks, mappings are validated against required plugins.
     */
    private fun resolvePluginMappings(
        isNestedBuildingBlockLink: Boolean,
        mappings: Map<String, UUID>,
        buildingBlockDefinitionId: BuildingBlockDefinitionId
    ): Map<String, UUID> {
        return if (isNestedBuildingBlockLink) {
            mappings
        } else {
            ensureMappings(mappings, buildingBlockDefinitionId)
        }
    }

    private fun ensureMappings(
        mappings: Map<String, UUID>,
        buildingBlockDefinitionId: BuildingBlockDefinitionId
    ): Map<String, UUID> {
        val mainProcessDefinitionId = processDefinitionBuildingBlockDefinitionRepository
            .findAllByIdBuildingBlockDefinitionId(buildingBlockDefinitionId)
            .firstOrNull { it.main }
            ?.id
            ?.processDefinitionId
            ?.id
            ?: throw IllegalStateException(
                "No main process definition configured for building block '$buildingBlockDefinitionId'"
            )

        val requiredKeys = processLinkService.getProcessLinks(mainProcessDefinitionId)
            .filterIsInstance<PluginProcessLink>()
            .filter { it.pluginConfigurationReference.type == PluginConfigurationReferenceType.BUILDING_BLOCK }
            .mapNotNull { it.pluginConfigurationReference.pluginDefinitionKey }
            .toSet()

        if (requiredKeys.isEmpty()) {
            return mappings
        }

        require(mappings.keys.none { it.isBlank() }) { "pluginConfigurationMappings contains blank plugin definition keys" }

        val missingKeys = requiredKeys - mappings.keys
        require(missingKeys.isEmpty()) {
            "pluginConfigurationMappings missing entries for plugin definitions: ${missingKeys.joinToString()}"
        }
        return mappings
    }

    private fun toDefinitionId(key: String, versionTag: String): BuildingBlockDefinitionId {
        return BuildingBlockDefinitionId.of(key, versionTag)
    }

    /**
     * The building-block side of a mapping is always a building block field (`doc:`). Values enter a
     * building block through its document before its process instance exists, and are read back from
     * its document after its process instance has ended. Targets/sources with other prefixes (like
     * `pv:`) can never be delivered on the building-block side and would fail silently at runtime.
     * The caller side (input sources, output targets) is unrestricted.
     */
    private fun verifyMappingsUseBuildingBlockFields(
        inputMappings: List<BuildingBlockInputMapping>,
        outputMappings: List<BuildingBlockOutputMapping>
    ) {
        val invalidInputTargets = inputMappings
            .map { it.getPrefixedTarget() }
            .filter { !it.startsWith(DOC_TARGET_PREFIX) }
        require(invalidInputTargets.isEmpty()) {
            "Input mapping targets must be 'doc:' building block fields. Invalid: ${invalidInputTargets.joinToString()}"
        }

        val invalidOutputSources = outputMappings
            .map { it.getPrefixedSource() }
            .filter { !it.startsWith(DOC_TARGET_PREFIX) }
        require(invalidOutputSources.isEmpty()) {
            "Output mapping sources must be 'doc:' building block fields. Invalid: ${invalidOutputSources.joinToString()}"
        }
    }

    private fun verifyBuildingBlockDocumentIdBusinessKey(processDefinitionId: String, activityId: String) {
        val bpmnModel = repositoryService.getBpmnModelInstance(processDefinitionId)
            ?: error("BPMN model not found for process definition '$processDefinitionId'")
        // Typed overload compiles to a checkcast, so a mismatched element type throws rather than reaching the message below.
        val callActivity = bpmnModel.getModelElementById<ModelElementInstance>(activityId) as? CallActivity
            ?: error(
                "Activity '$activityId' in process definition '$processDefinitionId' " +
                    "must be a call activity for a building-block process link."
            )
        val processDefinitionKey = bpmnModel.getModelElementsByType<Process?>(Process::class.java)
            .singleOrNull()?.getId() ?: processDefinitionId
        BuildingBlockCallActivityBusinessKeyValidator.validate(callActivity, processDefinitionKey)
    }

    private fun List<com.ritense.buildingblock.processlink.dto.BuildingBlockInputMappingDto>.toInputDomain(): List<BuildingBlockInputMapping> =
        this.map { BuildingBlockInputMapping(source = it.source, target = it.target) }

    private fun List<com.ritense.buildingblock.processlink.dto.BuildingBlockOutputMappingDto>.toOutputDomain(): List<BuildingBlockOutputMapping> =
        this.map {
            BuildingBlockOutputMapping(
                source = it.source,
                target = it.target,
                syncTiming = it.syncTiming
            )
        }

    private fun List<BuildingBlockInputMapping>.toInputDto(): List<com.ritense.buildingblock.processlink.dto.BuildingBlockInputMappingDto> =
        this.map { com.ritense.buildingblock.processlink.dto.BuildingBlockInputMappingDto(source = it.source, target = it.target) }

    private fun List<BuildingBlockOutputMapping>.toOutputDto(): List<com.ritense.buildingblock.processlink.dto.BuildingBlockOutputMappingDto> =
        this.map {
            com.ritense.buildingblock.processlink.dto.BuildingBlockOutputMappingDto(
                source = it.source,
                target = it.target,
                syncTiming = it.syncTiming
            )
        }

    companion object {
        /** DTO subtypes of this link type, as a module: Jackson 3 mappers can't change once built. */
        @JvmStatic
        fun jacksonModule(): JacksonModule = SimpleModule("BuildingBlockProcessLinkMapper").registerSubtypes(
            BuildingBlockProcessLinkCreateRequestDto::class.java,
            BuildingBlockProcessLinkUpdateRequestDto::class.java,
            BuildingBlockProcessLinkResponseDto::class.java,
            BuildingBlockProcessLinkExportResponseDto::class.java,
            BuildingBlockProcessLinkDeployDto::class.java,
        )

        private const val DOC_TARGET_PREFIX = "doc:"
        private val logger = KotlinLogging.logger {}
    }
}
