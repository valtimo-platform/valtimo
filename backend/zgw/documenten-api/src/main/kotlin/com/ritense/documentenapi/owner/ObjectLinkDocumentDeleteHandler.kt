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

package com.ritense.documentenapi.owner

import com.ritense.documentenapi.DocumentenApiPlugin
import com.ritense.documentenapi.service.DocumentDeleteHandler
import com.ritense.documentenapi.service.DocumentenApiObjectLinkService
import com.ritense.plugin.service.PluginService
import io.github.oshai.kotlinlogging.KotlinLogging
import java.net.URI
import java.util.UUID

/**
 * Removes the link between a document and the object of its case before the document is deleted:
 * the Documenten API refuses to delete a document that is still linked to an object.
 */
class ObjectLinkDocumentDeleteHandler(
    private val objectLinkService: DocumentenApiObjectLinkService,
    private val pluginService: PluginService,
) : DocumentDeleteHandler {

    override fun preDocumentDelete(documentUrl: URI, caseDocumentId: UUID?) {
        caseDocumentId ?: return
        val owner = objectLinkService.resolveObject(caseDocumentId) ?: return
        val plugin = pluginService.createInstance(
            DocumentenApiPlugin::class.java,
            DocumentenApiPlugin.findConfigurationByUrl(documentUrl)
        ) ?: return
        if (!plugin.supportsObjectInformatieObjecten()) return
        plugin.getObjectInformatieObjecten(owner.url, documentUrl).forEach { link ->
            logger.debug { "Removing the link of document '$documentUrl' to object '${owner.url}' before deleting it" }
            plugin.deleteDocumentLink(caseDocumentId, link.url)
        }
    }

    private companion object {
        private val logger = KotlinLogging.logger {}
    }
}
