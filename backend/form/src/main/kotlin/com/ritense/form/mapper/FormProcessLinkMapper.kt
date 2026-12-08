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

package com.ritense.form.mapper

import tools.jackson.databind.JacksonModule
import tools.jackson.databind.module.SimpleModule
import com.ritense.exporter.request.ExportRequest
import com.ritense.exporter.request.FormDefinitionExportRequest
import com.ritense.exporter.request.GlobalFormDefinitionExportRequest
import com.ritense.form.domain.FormDefinition
import com.ritense.form.domain.FormDisplayType
import com.ritense.form.domain.FormIoFormDefinition
import com.ritense.form.domain.FormProcessLink
import com.ritense.form.domain.FormSizes
import com.ritense.form.exception.FormDefinitionMissingForProcessLinkException
import com.ritense.form.service.FormProcessLinkUsageResolver
import com.ritense.form.processlink.dto.FormProcessLinkDeployDto
import com.ritense.form.service.FormDefinitionService
import com.ritense.form.web.rest.dto.FormProcessLinkCreateRequestDto
import com.ritense.form.web.rest.dto.FormProcessLinkExportResponseDto
import com.ritense.form.web.rest.dto.FormProcessLinkResponseDto
import com.ritense.form.web.rest.dto.FormProcessLinkUpdateRequestDto
import com.ritense.processlink.autodeployment.ProcessLinkDeployDto
import com.ritense.processlink.domain.ProcessLink
import com.ritense.processlink.mapper.ProcessLinkMapper
import com.ritense.processlink.web.rest.dto.MissingReferenceDto
import com.ritense.processlink.web.rest.dto.MissingReferenceType
import com.ritense.processlink.web.rest.dto.ProcessLinkCreateRequestDto
import com.ritense.processlink.web.rest.dto.ProcessLinkExportResponseDto
import com.ritense.processlink.web.rest.dto.ProcessLinkResponseDto
import com.ritense.processlink.web.rest.dto.ProcessLinkUpdateRequestDto
import com.ritense.processlink.web.rest.dto.ReplacedElementDto
import com.ritense.processlink.web.rest.dto.ReplacedElementType
import com.ritense.valtimo.contract.BlueprintId
import com.ritense.valtimo.contract.case_.CaseDefinitionId
import java.util.UUID

class FormProcessLinkMapper(
    private val formDefinitionService: FormDefinitionService,
    private val formProcessLinkUsageResolver: FormProcessLinkUsageResolver,
) : ProcessLinkMapper {

    override fun supportsProcessLinkType(processLinkType: String) = processLinkType == PROCESS_LINK_TYPE_FORM

    override fun toProcessLinkResponseDto(processLink: ProcessLink): ProcessLinkResponseDto {
        processLink as FormProcessLink
        return FormProcessLinkResponseDto(
            id = processLink.id,
            processDefinitionId = processLink.processDefinitionId,
            activityId = processLink.activityId,
            activityType = processLink.activityType,
            formDefinitionId = processLink.formDefinitionId,
            viewModelEnabled = processLink.viewModelEnabled,
            formDisplayType = processLink.formDisplayType,
            formSize = processLink.formSize,
            subtitles = processLink.subtitles,
        )
    }

    override fun toProcessLinkCreateRequestDto(deployDto: ProcessLinkDeployDto, blueprintId: BlueprintId?): ProcessLinkCreateRequestDto {
        deployDto as FormProcessLinkDeployDto

        val formDefinition = resolveFormDefinition(deployDto.formDefinitionName, blueprintId)

        return FormProcessLinkCreateRequestDto(
            processDefinitionId = deployDto.processDefinitionId,
            activityId = deployDto.activityId,
            activityType = deployDto.activityType,
            formDefinitionId = requireNotNull(formDefinition.id) { "Form definition ${deployDto.formDefinitionName} has no id" },
            viewModelEnabled = deployDto.viewModelEnabled,
            formDisplayType = deployDto.formDisplayType,
            formSize = deployDto.formSize,
            subtitles = deployDto.subtitles,
        )
    }

    override fun toProcessLinkUpdateRequestDto(
        deployDto: ProcessLinkDeployDto,
        existingProcessLinkId: UUID,
        blueprintId: BlueprintId?
    ): ProcessLinkUpdateRequestDto {
        deployDto as FormProcessLinkDeployDto

        val formDefinition = resolveFormDefinition(deployDto.formDefinitionName, blueprintId)

        return FormProcessLinkUpdateRequestDto(
            id = existingProcessLinkId,
            formDefinitionId = requireNotNull(formDefinition.id) { "Form definition ${deployDto.formDefinitionName} has no id" },
            viewModelEnabled = deployDto.viewModelEnabled,
            formDisplayType = deployDto.formDisplayType,
            formSize = deployDto.formSize,
            subtitles = deployDto.subtitles,
        )
    }

    override fun toProcessLinkExportResponseDto(processLink: ProcessLink): ProcessLinkExportResponseDto {
        processLink as FormProcessLink
        val formDefinition = getLinkedFormDefinition(processLink)
        return FormProcessLinkExportResponseDto(
            activityId = processLink.activityId,
            activityType = processLink.activityType,
            formDefinitionName = formDefinition.name,
            viewModelEnabled = processLink.viewModelEnabled,
            formDisplayType = processLink.formDisplayType,
            formSize = processLink.formSize,
            subtitles = processLink.subtitles,
        )
    }

    override fun toNewProcessLink(createRequestDto: ProcessLinkCreateRequestDto, blueprintId: BlueprintId?): ProcessLink {
        createRequestDto as FormProcessLinkCreateRequestDto
        if (!formDefinitionService.formDefinitionExistsByIdWithLock(createRequestDto.formDefinitionId)) {
            throw RuntimeException("Form definition not found with id ${createRequestDto.formDefinitionId}")
        }
        return FormProcessLink(
            id = UUID.randomUUID(),
            processDefinitionId = createRequestDto.processDefinitionId,
            activityId = createRequestDto.activityId,
            activityType = createRequestDto.activityType,
            formDefinitionId = createRequestDto.formDefinitionId,
            viewModelEnabled = createRequestDto.viewModelEnabled ?: false,
            formDisplayType = createRequestDto.formDisplayType ?: FormDisplayType.modal,
            formSize = createRequestDto.formSize ?: FormSizes.medium,
            subtitles = createRequestDto.subtitles,
        )
    }

    override fun toUpdatedProcessLink(
        processLinkToUpdate: ProcessLink,
        updateRequestDto: ProcessLinkUpdateRequestDto,
        blueprintId: BlueprintId?
    ): ProcessLink {
        updateRequestDto as FormProcessLinkUpdateRequestDto
        require(processLinkToUpdate.id == updateRequestDto.id)
        if (!formDefinitionService.formDefinitionExistsByIdWithLock(updateRequestDto.formDefinitionId)) {
            throw RuntimeException("Form definition not found with id ${updateRequestDto.formDefinitionId}")
        }
        return FormProcessLink(
            id = updateRequestDto.id,
            processDefinitionId = processLinkToUpdate.processDefinitionId,
            activityId = processLinkToUpdate.activityId,
            activityType = processLinkToUpdate.activityType,
            formDefinitionId = updateRequestDto.formDefinitionId,
            viewModelEnabled = updateRequestDto.viewModelEnabled ?: false,
            formDisplayType = updateRequestDto.formDisplayType ?: FormDisplayType.modal,
            formSize = updateRequestDto.formSize ?: FormSizes.medium,
            subtitles = updateRequestDto.subtitles ?: emptyList(),
        )
    }

    override fun createRelatedExportRequests(processLink: ProcessLink, caseDefinitionId: CaseDefinitionId): Set<ExportRequest> {
        processLink as FormProcessLink
        val formDefinition = getLinkedFormDefinition(processLink)
        return setOf(FormDefinitionExportRequest(formDefinition.name, caseDefinitionId = caseDefinitionId))
    }

    override fun createGlobalRelatedExportRequests(processLink: ProcessLink): Set<ExportRequest> {
        processLink as FormProcessLink
        val formDefinition = getLinkedFormDefinition(processLink)
        return setOf(GlobalFormDefinitionExportRequest(formDefinition.name))
    }

    override fun getImporterType() = "form"

    override fun getMissingReference(deployDto: ProcessLinkDeployDto, blueprintId: BlueprintId?): MissingReferenceDto? {
        deployDto as FormProcessLinkDeployDto
        return if (formExists(deployDto.formDefinitionName, blueprintId)) {
            null
        } else {
            MissingReferenceDto(
                type = MissingReferenceType.FORM,
                reference = deployDto.formDefinitionName,
                activityId = deployDto.activityId,
            )
        }
    }

    override fun getReplacedReference(deployDto: ProcessLinkDeployDto, blueprintId: BlueprintId?): ReplacedElementDto? {
        deployDto as FormProcessLinkDeployDto
        return if (formExists(deployDto.formDefinitionName, blueprintId)) {
            ReplacedElementDto(
                type = ReplacedElementType.FORM,
                key = deployDto.formDefinitionName,
            )
        } else {
            null
        }
    }

    private fun getLinkedFormDefinition(processLink: FormProcessLink): FormDefinition {
        return formDefinitionService.getFormDefinitionById(processLink.formDefinitionId).orElseThrow {
            FormDefinitionMissingForProcessLinkException(
                processLink.formDefinitionId,
                formProcessLinkUsageResolver.resolve(processLink),
            )
        }
    }

    private fun formExists(formName: String, blueprintId: BlueprintId?): Boolean {
        val formDefinition = if (blueprintId != null) {
            formDefinitionService.getFormDefinitionByName(formName, blueprintId)
        } else {
            formDefinitionService.getFormDefinitionByName(formName)
        }
        return formDefinition.isPresent
    }

    private fun resolveFormDefinition(formName: String, blueprintId: BlueprintId?): FormIoFormDefinition {
        val result = if (blueprintId != null) {
            formDefinitionService.getFormDefinitionByName(formName, blueprintId)
        } else {
            formDefinitionService.getFormDefinitionByName(formName)
        }
        @Suppress("UNCHECKED_CAST")
        return (result as java.util.Optional<FormIoFormDefinition>).orElseThrow {
            IllegalStateException("Form definition $formName not found")
        }
    }

    companion object {
        /** DTO subtypes of this link type, as a module: Jackson 3 mappers can't change once built. */
        @JvmStatic
        fun jacksonModule(): JacksonModule = SimpleModule("FormProcessLinkMapper").registerSubtypes(
            FormProcessLinkCreateRequestDto::class.java,
            FormProcessLinkDeployDto::class.java,
            FormProcessLinkExportResponseDto::class.java,
            FormProcessLinkResponseDto::class.java,
            FormProcessLinkUpdateRequestDto::class.java,
        )

        const val PROCESS_LINK_TYPE_FORM = "form"
    }
}