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

package com.ritense.exporter

import tools.jackson.core.util.DefaultIndenter
import tools.jackson.core.util.DefaultPrettyPrinter
import tools.jackson.core.util.Separators

/**
 * Pretty printer for exported files: arrays one element per line, and empty objects and arrays as `{}` and `[]`.
 */
class ExportPrettyPrinter : DefaultPrettyPrinter {
    constructor() : super(SEPARATORS) {
        _arrayIndenter = DefaultIndenter.SYSTEM_LINEFEED_INSTANCE
        _objectIndenter = DefaultIndenter.SYSTEM_LINEFEED_INSTANCE
    }

    constructor(base: ExportPrettyPrinter) : super(base)

    override fun createInstance(): ExportPrettyPrinter {
        check(javaClass == ExportPrettyPrinter::class.java) {
            "Failed `createInstance()`: ${javaClass.name} does not override method; it has to"
        }
        return ExportPrettyPrinter(this)
    }

    companion object {
        private val SEPARATORS = Separators.createDefaultInstance()
            .withObjectEmptySeparator("")
            .withArrayEmptySeparator("")
    }
}
