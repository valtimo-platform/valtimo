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

package com.ritense.form.service

import com.fasterxml.jackson.databind.node.ObjectNode
import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.authorization.AuthorizationService
import com.ritense.authorization.request.EntityAuthorizationRequest
import com.ritense.form.domain.FormIoFormDefinition
import com.ritense.form.domain.FormProcessLink
import com.ritense.form.domain.IntermediateSubmission
import com.ritense.form.domain.submission.formfield.FormField
import com.ritense.form.domain.submission.formfield.UploadField
import com.ritense.form.repository.IntermediateSubmissionRepository
import com.ritense.form.service.impl.FormIoFormDefinitionService
import com.ritense.form.util.EventDispatcherHelper.Companion.dispatchEvents
import com.ritense.logging.LoggableResource
import com.ritense.processdocument.domain.impl.CamundaProcessInstanceId
import com.ritense.processdocument.service.ProcessDocumentAssociationService
import com.ritense.processlink.service.ProcessLinkService
import com.ritense.resource.service.ResourceService
import com.ritense.valtimo.camunda.authorization.CamundaTaskActionProvider.Companion.COMPLETE
import com.ritense.valtimo.camunda.authorization.CamundaTaskActionProvider.Companion.VIEW
import com.ritense.valtimo.camunda.domain.CamundaTask
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.service.CamundaTaskService
import mu.KotlinLogging
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import kotlin.jvm.optionals.getOrNull

@Transactional
@Service
@SkipComponentScan
class IntermediateSubmissionService(
    private val intermediateSubmissionRepository: IntermediateSubmissionRepository,
    private val userManagementService: UserManagementService,
    private val authorizationService: AuthorizationService,
    private val camundaTaskService: CamundaTaskService,
    private val processLinkService: ProcessLinkService,
    private val formDefinitionService: FormIoFormDefinitionService,
    private val processDocumentAssociationService: ProcessDocumentAssociationService,
    private val applicationEventPublisher: ApplicationEventPublisher,
    private val resourceService: ObjectProvider<ResourceService>
) {

    @Transactional(readOnly = true)
    fun get(
        @LoggableResource(resourceType = CamundaTask::class) taskInstanceId: String
    ): IntermediateSubmission? {
        val task = camundaTaskService.findTaskById(taskInstanceId)
        authorizationService.requirePermission(
            EntityAuthorizationRequest(CamundaTask::class.java, VIEW, task)
        )
        return intermediateSubmissionRepository.getByTaskInstanceId(taskInstanceId)
    }

    fun store(
        submission: ObjectNode,
        @LoggableResource(resourceType = CamundaTask::class) taskInstanceId: String
    ): IntermediateSubmission {
        val task = camundaTaskService.findTaskById(taskInstanceId)
        authorizationService.requirePermission(
            EntityAuthorizationRequest(CamundaTask::class.java, COMPLETE, task)
        )
        claimUploads(task, submission)
        val currentUser: String = userManagementService.currentUser.userIdentifier
        val existingIntermediateSubmission = intermediateSubmissionRepository.getByTaskInstanceId(taskInstanceId)
        if (existingIntermediateSubmission != null) {
            return intermediateSubmissionRepository.save(
                existingIntermediateSubmission.changeSubmissionContent(
                    editedBy = currentUser,
                    content = submission
                )
            ).also {
                dispatchEvents(it)
                logger.info { "Updated existing intermediate submission for taskInstanceId($taskInstanceId)" }
            }
        } else {
            return intermediateSubmissionRepository.save(
                IntermediateSubmission.new(
                    createdBy = currentUser,
                    content = submission,
                    taskInstanceId = taskInstanceId
                )
            ).also {
                dispatchEvents(it)
                logger.info { "Inserted intermediate submission for taskInstanceId($taskInstanceId)" }
            }
        }
    }

    fun clear(
        @LoggableResource(resourceType = CamundaTask::class) taskInstanceId: String
    ) {
        val task = camundaTaskService.findTaskById(taskInstanceId)
        authorizationService.requirePermission(
            EntityAuthorizationRequest(CamundaTask::class.java, COMPLETE, task)
        )
        intermediateSubmissionRepository.getByTaskInstanceId(taskInstanceId)?.let { intermediateSubmission ->
            intermediateSubmissionRepository.deleteById(intermediateSubmission.intermediateSubmissionId)
        }
    }

    // Claim at save: whoever submits this draft later may not be the uploader
    private fun claimUploads(task: CamundaTask, submission: ObjectNode) {
        val resourceService = resourceService.ifAvailable ?: return
        val formDefinition = findFormDefinition(task) ?: return
        val resourceIds = FormField.getFormFields(formDefinition, submission, applicationEventPublisher)
            .filterIsInstance<UploadField>()
            .flatMap { it.resourceIds() }
        if (resourceIds.isEmpty()) {
            return
        }
        val documentId = runWithoutAuthorization {
            processDocumentAssociationService.findProcessDocumentInstance(
                CamundaProcessInstanceId(task.getProcessInstanceId())
            )
        }.getOrNull()?.processDocumentInstanceId()?.documentId()?.id ?: return
        resourceIds.forEach { resourceService.claimForDocument(it, documentId) }
    }

    private fun findFormDefinition(task: CamundaTask): FormIoFormDefinition? {
        val taskDefinitionKey = task.taskDefinitionKey ?: return null
        val formProcessLink = processLinkService.getProcessLinks(task.getProcessDefinitionId(), taskDefinitionKey)
            .filterIsInstance<FormProcessLink>()
            .firstOrNull()
            ?: return null
        return formDefinitionService.getFormDefinitionById(formProcessLink.formDefinitionId).getOrNull()
    }

    companion object {
        private val logger = KotlinLogging.logger {}
    }

}