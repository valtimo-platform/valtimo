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

package com.ritense.formflow

import com.ritense.formflow.domain.FormFlowProcessLink
import com.ritense.formflow.domain.instance.FormFlowInstance
import com.ritense.formflow.service.FormFlowService
import io.github.oshai.kotlinlogging.KotlinLogging
import java.util.UUID

/** Puts a task's form flow instance on the form flow its process link resolves to now, e.g. after a case migration. */
internal class FormFlowInstanceVersionAligner(
    private val formFlowService: FormFlowService,
    private val definitionResolver: FormFlowProcessLinkDefinitionResolver,
) {

    /**
     * Same blueprint: kept, so pre-13 instances stay on their own form flow version. Otherwise moved, see
     * [FormFlowInstance.moveTo], with [taskProperties] replacing the task context it was created with, or deleted
     * when its steps do not fit. Kept when the linked definition cannot be resolved.
     */
    fun align(
        instance: FormFlowInstance,
        processLink: FormFlowProcessLink,
        documentId: UUID?,
        taskProperties: () -> Map<String, Any?>,
    ): Outcome {
        val linkedDefinition = try {
            definitionResolver.resolve(processLink, documentId)
        } catch (e: IllegalStateException) {
            logger.debug(e) { "Keeping form flow instance '${instance.id}': linked definition unresolvable" }
            return Outcome.Unresolved(e.message)
        }
        if (instance.formFlowDefinition.id.blueprintId == linkedDefinition.id.blueprintId) {
            return Outcome.Kept
        }
        val source = instance.formFlowDefinition.id.let { "${it.blueprintId}:${it.key}" }
        val target = linkedDefinition.id.let { "${it.blueprintId}:${it.key}" }
        if (instance.moveTo(linkedDefinition)) {
            // Migration may have moved the task to another process or document, e.g. into a building block.
            instance.updateAdditionalProperties(taskProperties())
            logger.info { "Moved form flow instance '${instance.id}' from '$source' to '$target'" }
            formFlowService.save(instance)
            return Outcome.Moved
        }
        logger.info { "Deleted form flow instance '${instance.id}': the steps of '$source' do not fit '$target'" }
        formFlowService.delete(instance)
        return Outcome.Deleted(source, target)
    }

    sealed interface Outcome {
        data object Kept : Outcome
        data object Moved : Outcome
        data class Deleted(val source: String, val target: String) : Outcome
        data class Unresolved(val reason: String?) : Outcome
    }

    private companion object {
        val logger = KotlinLogging.logger {}
    }
}
