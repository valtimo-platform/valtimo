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

package com.ritense.resource.security

import com.ritense.valtimo.contract.security.RequestBodySizeLimitFilter
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern
import org.springframework.security.web.util.matcher.AndRequestMatcher
import org.springframework.security.web.util.matcher.RequestMatcher

/**
 * Caps the body of JSON uploads to `/api/v1/resource/temp` before anything parses it. Multipart uploads stream to
 * disk and are capped by `spring.servlet.multipart`, but a JSON body is read into memory as a whole, so it needs its
 * own limit: the base64 size of the max file size plus an allowance for the file name and metadata.
 */
class TemporaryResourceJsonUploadSizeFilter(maxFileSizeInBytes: Long) :
    RequestBodySizeLimitFilter(JSON_UPLOAD_MATCHER, base64Length(maxFileSizeInBytes) + ENVELOPE_BYTES) {

    companion object {
        /** Room for `fileName`, `contentType` and `metaData` around the base64 content. */
        const val ENVELOPE_BYTES = 65_536L

        private val JSON_UPLOAD_MATCHER = AndRequestMatcher(
            pathPattern(HttpMethod.POST, "/api/v1/resource/temp"),
            RequestMatcher(::isJson),
        )

        fun base64Length(bytes: Long): Long = (bytes + 2) / 3 * 4

        private fun isJson(request: HttpServletRequest): Boolean {
            val contentType = request.contentType ?: return false
            return runCatching { MediaType.parseMediaType(contentType).isCompatibleWith(MediaType.APPLICATION_JSON) }
                .getOrDefault(false)
        }
    }
}
