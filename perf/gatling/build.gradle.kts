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

plugins {
    kotlin("jvm") version "2.4.21"
    id("io.gatling.gradle") version "3.16.1"
}

kotlin {
    jvmToolchain(21)
}

gatling {
    // Forward -Dperf.* from the Gradle command line to the Gatling JVM
    systemProperties = System.getProperties()
        .filterKeys { it.toString().startsWith("perf.") }
        .mapKeys { it.key.toString() }
        .plus("perf.caseDir" to (System.getProperty("perf.caseDir") ?: file("../perf-case").absolutePath))
}
