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

import {NO_ERRORS_SCHEMA} from '@angular/core';
import {TestBed} from '@angular/core/testing';
import {ActivatedRoute, convertToParamMap} from '@angular/router';
import {DocumentService} from '@valtimo/document';
import {NgxSpinnerService} from 'ngx-spinner';
import {of} from 'rxjs';
import {CaseDetailTabAuditComponent} from './audit.component';

describe('CaseDetailTabAuditComponent', () => {
  const setup = (auditEventProps: Record<string, unknown>): CaseDetailTabAuditComponent => {
    const page = {
      content: [
        {
          metaData: {user: 'admin', occurredOn: '2026-11-30T10:00:00'},
          auditEvent: {
            className: 'com.ritense.document.event.DocumentAssigneeChangedEvent',
            ...auditEventProps,
          },
        },
      ],
      number: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
    };

    TestBed.configureTestingModule({
      declarations: [CaseDetailTabAuditComponent],
      providers: [
        {
          provide: ActivatedRoute,
          useValue: {snapshot: {paramMap: convertToParamMap({documentId: 'doc-1'})}},
        },
        {provide: DocumentService, useValue: {getAuditLog: () => of(page)}},
        {provide: NgxSpinnerService, useValue: {show: () => {}, hide: () => {}}},
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });

    const component = TestBed.createComponent(CaseDetailTabAuditComponent).componentInstance;
    component.loadAuditPage(0);
    return component;
  };

  it('uses the team translation when a team is assigned', () => {
    const component = setup({assigneeName: null, assignedTeamTitle: 'Team A'});

    expect(component.timelineItems[0].summaryTranslationKey).toBe(
      'events.DocumentTeamAssignedEvent'
    );
  });

  it('uses the assignee translation when a user is assigned', () => {
    const component = setup({assigneeName: 'John Doe', assignedTeamTitle: null});

    expect(component.timelineItems[0].summaryTranslationKey).toBe(
      'events.DocumentAssigneeChangedEvent'
    );
  });

  it('uses the team translation when a team is unassigned', () => {
    const component = setup({
      className: 'com.ritense.document.event.DocumentUnassignedEvent',
      assigneeId: null,
      teamKey: 'team-a',
    });

    expect(component.timelineItems[0].summaryTranslationKey).toBe(
      'events.DocumentTeamUnassignedEvent'
    );
  });
});
