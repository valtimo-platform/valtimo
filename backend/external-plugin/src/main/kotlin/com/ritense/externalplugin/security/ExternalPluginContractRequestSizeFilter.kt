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

package com.ritense.externalplugin.security

import com.ritense.valtimo.contract.security.RequestBodySizeLimitFilter
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern

/**
 * Caps the body of requests under `/api/v1/plugin-contract` before anything parses it: the payload
 * limit plus an allowance for the JSON envelope. The body is buffered up to the cap and replayed downstream.
 */
class ExternalPluginContractRequestSizeFilter(maxPayloadBytes: Int) :
    RequestBodySizeLimitFilter(CONTRACT_MATCHER, maxPayloadBytes.toLong() + ENVELOPE_BYTES) {

    companion object {
        /** Room for `contract`, `operation`, `replyTo` and the other envelope fields around the payload. */
        const val ENVELOPE_BYTES = 65_536

        private val CONTRACT_MATCHER = pathPattern("/api/v1/plugin-contract/**")
    }
}
