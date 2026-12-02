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

package com.ritense.processdocument.service.impl;

import static com.ritense.document.service.JsonSchemaDocumentActionProvider.VIEW;

import com.ritense.audit.domain.AuditRecord;
import com.ritense.audit.service.AuditService;
import com.ritense.authorization.AuthorizationContext;
import com.ritense.authorization.AuthorizationService;
import com.ritense.authorization.request.EntityAuthorizationRequest;
import com.ritense.document.domain.Document;
import com.ritense.document.domain.impl.JsonSchemaDocument;
import com.ritense.document.domain.impl.event.JsonSchemaDocumentCreatedEvent;
import com.ritense.document.domain.impl.event.JsonSchemaDocumentModifiedEvent;
import com.ritense.document.event.DocumentAssigneeChangedEvent;
import com.ritense.document.event.DocumentRetentionPeriodSetEvent;
import com.ritense.document.event.DocumentRetentionPeriodUnsetEvent;
import com.ritense.document.event.DocumentUnassignedEvent;
import com.ritense.document.event.InformatieObjectReceivedEvent;
import com.ritense.document.service.impl.JsonSchemaDocumentService;
import com.ritense.processdocument.event.BesluitAddedEvent;
import com.ritense.processdocument.event.ProcessTimerSkippedEvent;
import com.ritense.processdocument.service.CaseAuditLogDocumentProvider;
import com.ritense.processdocument.service.ProcessDocumentAuditService;
import com.ritense.valtimo.operaton.processaudit.ProcessEndedEvent;
import com.ritense.valtimo.operaton.processaudit.ProcessStartedEvent;
import com.ritense.valtimo.contract.audit.AuditEvent;
import com.ritense.valtimo.contract.blueprint.migration.event.CaseMigratedEvent;
import com.ritense.valtimo.contract.document.event.DocumentRelatedFileAddedEvent;
import com.ritense.valtimo.contract.document.event.DocumentRelatedFileRemovedEvent;
import com.ritense.valtimo.contract.documentgeneration.event.DossierDocumentGeneratedEvent;
import com.ritense.valtimo.contract.event.TaskAssignedEvent;
import com.ritense.valtimo.contract.event.TaskCompletedEvent;
import com.ritense.valtimo.contract.event.TaskDueDateSetEvent;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class OperatonProcessJsonSchemaDocumentAuditService implements ProcessDocumentAuditService {

    private static final List<Class<? extends AuditEvent>> RELATED_DOCUMENT_EVENT_TYPES = List.of(
        TaskAssignedEvent.class,
        TaskCompletedEvent.class,
        TaskDueDateSetEvent.class,
        ProcessStartedEvent.class,
        ProcessEndedEvent.class
    );

    private final AuditService auditService;
    private final JsonSchemaDocumentService documentService;

    private final AuthorizationService authorizationService;
    private final List<CaseAuditLogDocumentProvider> caseAuditLogDocumentProviders;

    public OperatonProcessJsonSchemaDocumentAuditService(
        AuditService auditService,
        JsonSchemaDocumentService documentService,
        AuthorizationService authorizationService
    ) {
        this(auditService, documentService, authorizationService, List.of());
    }

    public OperatonProcessJsonSchemaDocumentAuditService(
        AuditService auditService,
        JsonSchemaDocumentService documentService,
        AuthorizationService authorizationService,
        List<CaseAuditLogDocumentProvider> caseAuditLogDocumentProviders
    ) {
        this.auditService = auditService;
        this.documentService = documentService;
        this.authorizationService = authorizationService;
        this.caseAuditLogDocumentProviders = caseAuditLogDocumentProviders;
    }

    @Override
    public Page<AuditRecord> getAuditLog(
        final Document.Id id,
        final Pageable pageable
    ) {
        final List<Class<? extends AuditEvent>> eventTypes = List.of(
            InformatieObjectReceivedEvent.class,
            JsonSchemaDocumentCreatedEvent.class,
            JsonSchemaDocumentModifiedEvent.class,
            DocumentRetentionPeriodSetEvent.class,
            DocumentRetentionPeriodUnsetEvent.class,
            TaskAssignedEvent.class,
            TaskCompletedEvent.class,
            ProcessStartedEvent.class,
            ProcessEndedEvent.class,
            DossierDocumentGeneratedEvent.class,
            DocumentRelatedFileAddedEvent.class,
            DocumentRelatedFileRemovedEvent.class,
            BesluitAddedEvent.class,
            DocumentAssigneeChangedEvent.class,
            DocumentUnassignedEvent.class,
            TaskDueDateSetEvent.class,
            CaseMigratedEvent.class,
            ProcessTimerSkippedEvent.class
        );

        final var document = documentService.getDocumentBy(id);
        authorizationService.requirePermission(
            new EntityAuthorizationRequest<>(
                JsonSchemaDocument.class,
                VIEW,
                document
            )
        );

        final var caseDocumentId = UUID.fromString(id.toString());
        return AuthorizationContext.runWithoutAuthorization(() ->
            auditService.findByEventAndDocumentIdIncludingRelatedDocuments(
                eventTypes,
                caseDocumentId,
                RELATED_DOCUMENT_EVENT_TYPES,
                findRelatedDocumentIds(caseDocumentId),
                pageable
            ));
    }

    private Set<UUID> findRelatedDocumentIds(UUID caseDocumentId) {
        return caseAuditLogDocumentProviders.stream()
            .flatMap(provider -> provider.findDocumentIds(caseDocumentId).stream())
            .collect(Collectors.toSet());
    }

}