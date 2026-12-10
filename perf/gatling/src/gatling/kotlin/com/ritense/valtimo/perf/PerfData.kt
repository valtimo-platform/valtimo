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

package com.ritense.valtimo.perf

import com.fasterxml.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.SplittableRandom

/**
 * Generates perf-case documents. Document i is always the same on every machine and branch, so both branches are
 * searched over identical data. Distributions the search scenarios rely on:
 * - referentie: unique, `PERF-000000` .. (exact match, 1 hit)
 * - categorie: A 50%, B 25%, C 15%, D 7%, E 3% (low vs high selectivity)
 * - achternaam: 50 values, plaats: 20 values, voornaam: 20 values
 * - bedrag: 0..10000 with 2 decimals, aanvraagDatum: 2025-01-01 + 0..729 days
 * - opmerking: null for 10%
 * - goedgekeurd: ~33% true, spoed: ~14% true
 * - status: nieuw 40%, in-behandeling 30%, wacht-op-info 15%, afgerond 10%, gearchiveerd 5%
 * - tag: prioriteit / extern / controle / none, 25% each
 * - assignee: admin 20%, user 20%, unassigned 60%
 * - withTask: 10% stop at the perf-review user task, half on admin and half on user documents, so a user sees
 *   tasks in the case task list, which also checks document permissions
 */
object PerfData {
    private val mapper = ObjectMapper()

    private val voornamen = listOf(
        "Anna", "Bram", "Carla", "Daan", "Eva", "Femke", "Gijs", "Hanna", "Ivo", "Jesse",
        "Kim", "Lars", "Maaike", "Niels", "Olga", "Pieter", "Quinten", "Roos", "Sven", "Tess",
    )
    private val achternamen = listOf(
        "de Jong", "Jansen", "de Vries", "van den Berg", "van Dijk", "Bakker", "Janssen", "Visser", "Smit", "Meijer",
        "de Boer", "Mulder", "de Groot", "Bos", "Vos", "Peters", "Hendriks", "van Leeuwen", "Dekker", "Brouwer",
        "de Wit", "Dijkstra", "Smits", "de Graaf", "van der Meer", "van der Linden", "Kok", "Jacobs", "de Haan", "Vermeulen",
        "van den Heuvel", "van der Veen", "van den Broek", "de Bruijn", "de Bruin", "van der Heijden", "Schouten", "van Beek", "Willems", "van Vliet",
        "van de Ven", "Hoekstra", "Maas", "Verhoeven", "Koster", "van Dam", "van der Wal", "Prins", "Blom", "Huisman",
    )
    private val plaatsen = listOf(
        "Amsterdam", "Rotterdam", "Den Haag", "Utrecht", "Eindhoven", "Groningen", "Tilburg", "Almere", "Breda", "Nijmegen",
        "Apeldoorn", "Haarlem", "Arnhem", "Enschede", "Amersfoort", "Zaanstad", "Den Bosch", "Haarlemmermeer", "Zwolle", "Zoetermeer",
    )
    private val tags = listOf("prioriteit", "extern", "controle", "")
    private val words = "aanvraag besluit dossier termijn bijlage advies controle melding verzoek onderzoek".split(" ")
    private val startDate = LocalDate.of(2025, 1, 1)

    fun referentie(i: Int) = "PERF-%06d".format(i)

    /** [withTask] overrides the seed distribution, for scenarios that work the task. */
    fun newCaseRequest(i: Int, withTask: Boolean? = null): String = mapper.writeValueAsString(
        mapOf(
            "processDefinitionKey" to Config.CASE_KEY,
            "request" to mapOf(
                "definition" to Config.CASE_KEY,
                "caseDefinitionKey" to Config.CASE_KEY,
                "caseDefinitionVersionTag" to Config.CASE_VERSION,
                "content" to content(i).let { content ->
                    if (withTask == null) content else content + ("seed" to (content["seed"] as Map<*, *>) + ("withTask" to withTask))
                },
            ),
        )
    )

    fun content(i: Int): Map<String, Any?> {
        val random = SplittableRandom(i.toLong())
        val percentile = random.nextInt(100)
        return mapOf(
            "referentie" to referentie(i),
            "categorie" to weighted(percentile, listOf(50 to "A", 75 to "B", 90 to "C", 97 to "D", 100 to "E")),
            "voornaam" to voornamen[random.nextInt(voornamen.size)],
            "achternaam" to achternamen[random.nextInt(achternamen.size)],
            "plaats" to plaatsen[random.nextInt(plaatsen.size)],
            "bedrag" to random.nextInt(1_000_001) / 100.0,
            "aanvraagDatum" to startDate.plusDays(random.nextInt(730).toLong()).toString(),
            "opmerking" to if (i % 10 == 0) null else sentence(random, 8),
            "goedgekeurd" to (i % 3 == 0),
            "spoed" to (i % 7 == 0),
            "beschrijving" to sentence(random, 80),
            "adres" to mapOf(
                "straat" to "${achternamen[random.nextInt(achternamen.size)]}straat",
                "huisnummer" to 1 + random.nextInt(300),
                "postcode" to "%04d%s".format(1000 + random.nextInt(9000), "AB"),
            ),
            "regels" to (1..3).map { mapOf("omschrijving" to sentence(random, 4), "aantal" to 1 + random.nextInt(10)) },
            "seed" to mapOf(
                "status" to weighted(random.nextInt(100), listOf(40 to "nieuw", 70 to "in-behandeling", 85 to "wacht-op-info", 95 to "afgerond", 100 to "gearchiveerd")),
                "tag" to tags[i % tags.size],
                "assignee" to when (i % 5) {
                    0 -> "admin@example.com"
                    1 -> "user@example.com"
                    else -> ""
                },
                "withTask" to (i % 20 < 2),
            ),
        )
    }

    private fun weighted(percentile: Int, buckets: List<Pair<Int, String>>) = buckets.first { percentile < it.first }.second

    private fun sentence(random: SplittableRandom, length: Int) =
        (1..length).joinToString(" ") { words[random.nextInt(words.size)] }
}
