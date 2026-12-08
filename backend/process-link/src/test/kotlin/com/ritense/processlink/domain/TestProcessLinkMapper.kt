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

package com.ritense.processlink.domain

import tools.jackson.databind.JacksonModule
import tools.jackson.databind.module.SimpleModule
import com.ritense.exporter.manifest.ArtifactDependency
import com.ritense.exporter.manifest.DependencyType
import com.ritense.exporter.manifest.ResolvableValue
import com.ritense.exporter.request.ExportRequest
import com.ritense.processlink.autodeployment.ProcessLinkDeployDto
import com.ritense.processlink.domain.TestProcessLink.Companion.PROCESS_LINK_TYPE_TEST
import com.ritense.processlink.exporter.CustomProcessLinkNestedExportRequest
import com.ritense.processlink.mapper.ProcessLinkMapper
import com.ritense.processlink.web.rest.dto.ProcessLinkCreateRequestDto
import com.ritense.processlink.web.rest.dto.ProcessLinkExportResponseDto
import com.ritense.processlink.web.rest.dto.ProcessLinkResponseDto
import com.ritense.processlink.web.rest.dto.ProcessLinkUpdateRequestDto
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import java.util.UUID

class TestProcessLinkMapper : ProcessLinkMapper {

    override fun supportsProcessLinkType(processLinkType: String) = processLinkType == PROCESS_LINK_TYPE_TEST

    override fun toProcessLinkResponseDto(processLink: ProcessLink): ProcessLinkResponseDto {
        processLink as TestProcessLink
        return TestProcessLinkResponseDto(
            id = processLink.id,
            processDefinitionId = processLink.processDefinitionId,
            activityId = processLink.activityId,
            activityType = processLink.activityType,
            someValue = processLink.someValue
        )
    }

    override fun toProcessLinkUpdateRequestDto(
        deployDto: ProcessLinkDeployDto,
        existingProcessLinkId: UUID,
        blueprintId: BlueprintId?
    ): ProcessLinkUpdateRequestDto {
        deployDto as TestProcessLinkDeployDto
        return TestProcessLinkUpdateRequestDto(
            id = existingProcessLinkId,
            someValue = deployDto.someValue
        )
    }

    override fun toProcessLinkCreateRequestDto(deployDto: ProcessLinkDeployDto, blueprintId: BlueprintId?): ProcessLinkCreateRequestDto {
        deployDto as TestProcessLinkDeployDto
        return TestProcessLinkCreateRequestDto(
            processDefinitionId = deployDto.processDefinitionId,
            activityId = deployDto.activityId,
            activityType = deployDto.activityType,
            someValue = deployDto.someValue
        )
    }

    override fun toProcessLinkExportResponseDto(processLink: ProcessLink): ProcessLinkExportResponseDto {
        processLink as TestProcessLink
        return TestProcessLinkExportResponseDto(
            activityId = processLink.activityId,
            activityType = processLink.activityType,
            someValue = processLink.someValue
        )
    }

    override fun toNewProcessLink(createRequestDto: ProcessLinkCreateRequestDto, blueprintId: BlueprintId?): ProcessLink {
        createRequestDto as TestProcessLinkCreateRequestDto
        return TestProcessLink(
            id = UUID.randomUUID(),
            processDefinitionId = createRequestDto.processDefinitionId,
            activityId = createRequestDto.activityId,
            activityType = createRequestDto.activityType,
            someValue = createRequestDto.someValue
        )
    }

    override fun toUpdatedProcessLink(
        processLinkToUpdate: ProcessLink,
        updateRequestDto: ProcessLinkUpdateRequestDto,
        blueprintId: BlueprintId?
    ): ProcessLink {
        updateRequestDto as TestProcessLinkUpdateRequestDto

        return TestProcessLink(
            id = updateRequestDto.id,
            processDefinitionId = processLinkToUpdate.processDefinitionId,
            activityId = processLinkToUpdate.activityId,
            activityType = processLinkToUpdate.activityType,
            someValue = updateRequestDto.someValue
        )
    }

    override fun createRelatedExportRequests(processLink: ProcessLink, caseDefinitionId: CaseDefinitionId): Set<ExportRequest> {
        return setOf(CustomProcessLinkNestedExportRequest())
    }

    override fun toManifestDependencies(processLink: ProcessLink): Set<ArtifactDependency> {
        return setOf(
            ArtifactDependency(
                type = DependencyType.PLUGIN,
                key = ResolvableValue.of(TEST_DEPENDENCY_KEY),
                title = ResolvableValue.of("Test Plugin"),
            )
        )
    }

    override fun getImporterType() = PROCESS_LINK_TYPE_TEST

    companion object {
        @JvmStatic
        fun jacksonModule(): JacksonModule = SimpleModule("TestProcessLinkMapper").registerSubtypes(
            TestProcessLinkCreateRequestDto::class.java,
            TestProcessLinkDeployDto::class.java,
            TestProcessLinkExportResponseDto::class.java,
            TestProcessLinkResponseDto::class.java,
            TestProcessLinkUpdateRequestDto::class.java,
        )

        const val TEST_DEPENDENCY_KEY = "test-plugin"
    }
}
