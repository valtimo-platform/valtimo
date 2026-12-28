package com.ritense.note.event

import tools.jackson.databind.node.ObjectNode
import com.ritense.outbox.domain.BaseEvent

class NoteViewed (noteId: String, note: ObjectNode) : BaseEvent(
    type = "com.ritense.valtimo.note.viewed",
    resultType = "com.ritense.document.domain.Note",
    resultId = noteId,
    result = note
)