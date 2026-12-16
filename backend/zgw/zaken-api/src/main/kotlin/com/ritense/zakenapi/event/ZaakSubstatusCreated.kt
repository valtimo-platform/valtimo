package com.ritense.zakenapi.event

import tools.jackson.databind.node.ObjectNode
import com.ritense.outbox.domain.BaseEvent

class ZaakSubstatusCreated(zaakSubstatusUrl: String, zaakSubstatus: ObjectNode) : BaseEvent(
    type = "com.ritense.gzac.zrc.zaaksubstatus.created",
    resultType = "com.ritense.zakenapi.domain.CreateZaakSubstatusResponse",
    resultId = zaakSubstatusUrl,
    result = zaakSubstatus
)
