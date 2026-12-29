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

package com.ritense.buildingblock.listener

import com.ritense.case_.listener.BuildingBlockMigrationPreDeleteListener
import com.ritense.document.listener.DocumentDefinitionBuildingBlockEventListener
import com.ritense.form.listener.FormBuildingBlockEventListener
import com.ritense.formflow.listener.FormFlowBuildingBlockEventListener
import com.ritense.valtimo.contract.event.BuildingBlockDefinitionPreDeleteEvent
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.AnnotationUtils
import org.springframework.core.annotation.Order
import kotlin.reflect.KClass

class BuildingBlockDefinitionPreDeleteListenerOrderTest {

    @Test
    fun `should remove process definitions before the content and the document definition last`() {
        val processes = orderOf(BuildingBlockProcessDefinitionPreDeleteListener::class)
        val content = listOf(
            BuildingBlockMigrationPreDeleteListener::class,
            FormBuildingBlockEventListener::class,
            FormFlowBuildingBlockEventListener::class,
        ).map { orderOf(it) }
        val documentDefinition = orderOf(DocumentDefinitionBuildingBlockEventListener::class)

        assertThat(content).allSatisfy {
            assertThat(it).isGreaterThan(processes).isLessThan(documentDefinition)
        }
    }

    @Test
    fun `should remove the instances and their documents before the document definition`() {
        val instances = orderOf(BuildingBlockInstancePreDeleteListener::class)
        val documentDefinition = orderOf(DocumentDefinitionBuildingBlockEventListener::class)

        assertThat(instances).isLessThan(documentDefinition)
    }

    private fun orderOf(listener: KClass<*>): Int {
        val handler = listener.java.methods.single {
            val eventListener: EventListener? = AnnotationUtils.findAnnotation(it, EventListener::class.java)
            eventListener?.classes?.contains(BuildingBlockDefinitionPreDeleteEvent::class) == true
        }
        return requireNotNull(AnnotationUtils.findAnnotation(handler, Order::class.java)) {
            "${listener.simpleName} has no @Order"
        }.value
    }
}
