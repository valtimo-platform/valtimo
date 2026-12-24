# Playwright Test Coverage Checklist

## Summary

| Category                    | Features | Functions | ✅ Covered | ❌ Not Covered | ⏳ In Progress | `N/A` |
|-----------------------------|----------|-----------|------------|----------------|----------------|-------|
| User Features (ROLE_USER)   | 5        | 38        | 33         | 4              | 0              | 1     |
| Admin Features (ROLE_ADMIN) | 15       | 394       | 381        | 7              | 1              | 5     |
| **Total**                   | **20**   | **432**   | **414**    | **11**         | **1**          | **6** |

**Coverage:** `414 / 432` — `95.8%`

> Counts are one per numbered row (lettered sub-rows such as `4.2a` count as their own row). Functions = ✅ + ❌ + ⏳ + `N/A`.

---

## Legend

| Symbol | Meaning               |
|:------:|:----------------------|
|   ✅   | Covered by Playwright |
|   ❌   | Not covered           |
|   ⏳   | In progress           |
| `N/A`  | Not applicable        |

---

## User Features (`ROLE_USER`)

---

### Feature 1 — Dashboard

| #   | Function                             | Test Scenarios                                                                                       | Coverage | Notes                                                                                                                                                                    |
|:----|:-------------------------------------|:-----------------------------------------------------------------------------------------------------|:--------:|:-------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1.1 | Display widget-based dashboard       | Load dashboard with multiple widgets · Render each widget's display title · Display empty dashboard   |    ✅    | user-dashboard.spec.ts                                                                                                                                                   |
| 1.2 | Configure widgets per user/role      | Add widget to dashboard · Remove widget from dashboard · Dashboard without a view permission is hidden |    ✅    | user-dashboard.spec.ts (dashboard visibility is role-scoped by an access-control permission on the dashboard key)                                                          |
| 1.3 | Real-time data updates (SSE)         | Receive SSE update and refresh widget                                                                |   `N/A`  | The widget dashboard does not subscribe to SSE — `@valtimo/dashboard` has no SSE usage, and `/api/v1/dashboard/{key}/data` is verified not to be re-requested after a case is created. Refresh is covered by 1.4 |
| 1.4 | Refresh widget data on open          | Widget data is re-fetched on open and reflects newly created cases                                   |    ✅    | user-dashboard.spec.ts                                                                                                                                                   |
| 1.5 | Navigate from widget to linked route | Clicking a widget with a configured URL navigates to that route                                      |    ✅    | user-dashboard.spec.ts                                                                                                                                                   |
| 1.6 | Skip unsupported widget display type | Widget with an unregistered display type is skipped and the dashboard still renders                  |    ✅    | user-dashboard.spec.ts (failure scenario)                                                                                                                                |

---

### Feature 2 — Cases (User)

| #      | Function                                 | Test Scenarios                                        | Coverage | Notes                                           |
|:-------|:-----------------------------------------|:------------------------------------------------------|:--------:|:------------------------------------------------|
| 2.1    | View cases overview per definition       | Display cases overview for specific definition        |    ✅    | user-cases.spec.ts                              |
| 2.2    | View case details (tabs)                 | Navigate and view case details with tabs              |    ✅    | user-cases.spec.ts                              |
| 2.3    | Search/filter cases                      | Search cases by criteria · Filter cases using filters |    ✅    | user-cases.spec.ts                              |
| 2.4    | View case documents                      | Display list of case documents                        |    ✅    | user-cases.spec.ts                              |
| 2.5    | View case progress/status                | View current case progress and status                 |    ✅    | user-cases.spec.ts                              |
| 2.6    | Execute tasks within case                | Execute task from case detail view                    |    ✅    | user-cases.spec.ts                              |
| 2.7    | Cases overview                           | Sections + counts · search by group title / case type name · empty states · links · pin info dismissal |    ✅    | cases-overview.spec.ts                           |
| 2.8    | Pin and unpin case groups and case types | Pin/unpin with toast · pinned first · failed pin rolls back · API 409/404 |    ✅    | cases-overview.spec.ts                           |
| 2.9    | Pinned items in the sidebar              | Placeholder · Cases title opens overview · chevron toggles · alphabetical · highlight + auto-expand on Cases routes · deleted group disappears |    ✅    | cases-overview.spec.ts                           |
| 2.10   | Group case list columns and toolbar      | Group title · configured columns, no assignee column · assignee tabs · start button opens member case-type picker · no export · rows from every member |    ✅    | group-case-list.spec.ts                          |
| 2.11   | Group case list sorting                  | Default sort from column · header flips order · document-path columns not sortable |    ✅    | group-case-list.spec.ts                          |
| 2.12   | Group case list search and quick search  | Field mapped for one member · save/reopen/delete quick search · no matches |    ✅    | group-case-list.spec.ts                          |
| 2.13   | Group case list navigation and settings  | Row opens case in its own definition · page size remembered per group  |    ✅    | group-case-list.spec.ts |
| 2.14   | Group status filter across members       | Shared status offered once · deselecting hides cases                   |    ✅    | group-case-list.spec.ts                          |
| 2.15   | Group case list edge cases               | Group without columns renders · failed search shows error, clears rows, next search still runs · unknown group shows 'Case group not available' and loads nothing else · not-found title translated in Dutch on a full page load |    ✅    | group-case-list.spec.ts — backend 404 for unknown group is not asserted (the frontend handles it) |
| 2.16   | In-panel form persistence | Start form and task form in side panel survive tab switches (incl. task-hiding tabs) · closes via header button, confirming unsaved changes |    ✅    | user-cases.spec.ts |
| 2.17   | Cases overview colors and menu           | Group tile color without pinning, grey fallback · sidebar dot updates without reload (case type, group) · direct load expands Cases · show-all mode shows dots on tiles, rows and menu items |    ✅    | cases-overview.spec.ts                           |
| 2.18   | Edit action on ZGW documents             | Edit enabled for in_bewerking documents · enabled for definitief documents when the API version supports updating them · disabled for definitief documents otherwise |    ✅    | user-cases.spec.ts (Documenten API responses stubbed; regression for gzac-issues#1022) |

---

### Feature 3 — Tasks

| #   | Function                 | Test Scenarios                                  | Coverage | Notes                                           |
|:----|:-------------------------|:------------------------------------------------|:--------:|:------------------------------------------------|
| 3.1 | View all open tasks      | Display list of all open tasks                  |    ✅    | task-list.spec.ts                               |
| 3.2 | Filter/sort tasks        | Filter tasks by criteria · Sort tasks by column |    ✅    | task-list.spec.ts                               |
| 3.3 | View task details        | Open and view task details                      |    ✅    | task-list.spec.ts                               |
| 3.4 | Claim task               | Claim an unassigned task                        |    ✅    | task-list.spec.ts                               |
| 3.5 | Execute task (fill form) | Fill in task form fields                        |    ✅    | task-list.spec.ts                               |
| 3.6 | Complete task            | Submit and complete task                        |    ✅    | task-list.spec.ts                               |
| 3.7 | Auto refresh per user    | Manual: no reload on task change, Refresh tasks reloads · Button disabled while refreshing · Last updated time · Turn automatic refresh on/off via More menu · Choice kept after reload · Deprecated toggle copied for users without a choice |    ✅    | task-list.spec.ts                               |

---

### Feature 4 — Objects

| #    | Function              | Test Scenarios                                                                          | Coverage | Notes                                                                                                                                                                                                                          |
|:-----|:----------------------|:-----------------------------------------------------------------------------------------|:--------:|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 4.1  | View objects per type | Lists the objects of one type · Columns match the API · List is scoped to the type        |    ✅    | user-objects.spec.ts — read-only against the seeded type. With no list columns configured the component falls back to `Record index` / `Object URL`; while loading it renders a **second** `valtimo-carbon-list`, so waits must be for that placeholder to go |
| 4.2  | View object details   | Row click opens the object · Direct URL works · Summary form with edit/delete actions     |    ✅    | user-objects.spec.ts — the row navigates on the plain object id, not the full Objecten API URL                                                                                                                                  |
| 4.2a | Handle unknown object | An unknown object id renders no summary form                                              |    ✅    | user-objects.spec.ts (failure scenario)                                                                                                                                                                                        |
| 4.3  | Search/filter objects | Search objects by criteria · Filter objects using filters                                 |    ❌    | **Blocked.** The search panel is only wired when the type has *list columns* configured (`columnType === CUSTOM`); otherwise the component issues a GET that ignores the filters. With a list column configured, `POST /api/v1/object-management/configuration/{id}/object` returns **400 with an empty body** — even for an empty `{}` filter body — and `catchError` turns it into an empty list, so the UI silently shows "no results". Needs a backend look before it can be tested |

---

### Feature 5 — Views / Images (IKO User)

| #   | Function                | Test Scenarios                                | Coverage | Notes                                           |
|:----|:------------------------|:----------------------------------------------|:--------:|:------------------------------------------------|
| 5.1 | Search IKO objects      | Search for IKO objects using search criteria  |    ❌    |                                                 |
| 5.2 | View search results     | Display IKO search results list               |    ❌    |                                                 |
| 5.3 | View IKO object details | Open and view detailed IKO object information |    ❌    |                                                 |

---

## 🔧 Admin Features (`ROLE_ADMIN`)

---

### Feature 6 — Case Definition Management

#### 6A · General

| #   | Function                       | Test Scenarios                                   | Coverage | Notes                                           |
|:----|:-------------------------------|:-------------------------------------------------|:--------:|:------------------------------------------------|
| 6.1 | Link upload process to case    | Link upload process to case definition           |    ✅    | case-details-management.spec.ts                 |
| 6.2 | Set case handler toggle        | Enable/disable case handler                      |    ✅    | case-details-management.spec.ts                 |
| 6.3 | Set auto-assign tasks toggle   | Enable/disable auto-assign tasks to case handler |    ✅    | case-details-management.spec.ts                 |
| 6.4 | Set external start form toggle | Enable/disable external start form               |    ✅    | case-details-management.spec.ts                 |
| 6.5 | Enter external start form URL  | Configure external start form URL                |    ✅    | case-details-management.spec.ts                 |
| 6.112 | Set case color                 | Swatch saves color · survives reload · read-only on final version · confirmation toast · Remove color clears it (PATCH color null, also after reload) · settings change without color keeps color |    ✅    | case-details-management.spec.ts                 |

#### 6B · Processes

| #    | Function                     | Test Scenarios                                                | Coverage | Notes                                           |
|:-----|:-----------------------------|:--------------------------------------------------------------|:--------:|:------------------------------------------------|
| 6.6  | View linked processes        | Display list of linked processes                              |    ✅    | case-details-management-processes.spec.ts       |
| 6.7  | Create new process           | Create new BPMN process                                       |    ✅    | case-details-management-processes.spec.ts       |
| 6.8  | Open process in BPMN modeler | Open process in BPMN editor                                   |    ✅    | case-details-management-processes.spec.ts       |
| 6.9  | Add BPMN elements            | Add BPMN elements via drag-drop                               |    ✅    | case-details-management-processes.spec.ts       |
| 6.10 | Set process properties       | Configure process properties (Starts case, Startable by user) |    ✅    | case-details-management-processes.spec.ts       |
| 6.11 | Save process                 | Save process definition                                       |    ✅    | case-details-management-processes.spec.ts       |

#### 6C · Process Links

| #    | Function                         | Test Scenarios                                   | Coverage | Notes                                           |
|:-----|:---------------------------------|:-------------------------------------------------|:--------:|:------------------------------------------------|
| 6.12 | Create process link              | Create process link via wizard                   |    ✅    | case-details-management-process-links.spec.ts   |
| 6.13 | Configure Form link type         | Configure Form link type                         |    ✅    | case-details-management-process-links.spec.ts   |
| 6.14 | Configure FormFlow link type     | Configure FormFlow link type                     |    ⏳    | case-details-management-process-links.spec.ts (step visible; no seeded case-scoped flow) |
| 6.15 | Configure Plugin link type       | Configure Plugin link type                       |    ✅    | case-details-management-process-links.spec.ts   |
| 6.16 | Configure plugin action          | Configure plugin action                          |    ✅    | case-details-management-process-links.spec.ts   |
| 6.17 | Configure Building block link    | Configure Building block link type               |    ✅    | case-details-management-process-links.spec.ts   |
| 6.18 | Select building block            | Select building block from available list        |    ✅    | case-details-management-process-links.spec.ts   |
| 6.19 | View building block descriptions | View building block descriptions with artwork    |    ✅    | case-details-management-process-links.spec.ts   |
| 6.20 | Select building block version    | Select building block version                    |    ✅    | case-details-management-process-links.spec.ts   |
| 6.21 | Configure plugin mapping         | Configure plugin mapping for building block      |    ✅    | case-details-management-process-links.spec.ts   |
| 6.22 | Configure input mapping          | Configure input mapping (building block → case)  |    ✅    | case-details-management-process-links.spec.ts   |
| 6.23 | Add input field mapping          | Add input field mapping                          |    ✅    | case-details-management-process-links.spec.ts   |
| 6.24 | Select source path               | Select source path from building block document  |    ✅    | case-details-management-process-links.spec.ts   |
| 6.25 | Map to target case field         | Map to target case field via dropdown            |    ✅    | case-details-management-process-links.spec.ts   |
| 6.26 | Toggle mapping input mode        | Toggle between dropdown/manual input for mapping |    ✅    | case-details-management-process-links.spec.ts   |
| 6.26a | Map to array-item target manually | Target toggle defaults to dropdown and switches to a `doc:/` manual input · array-item target (`applicants/0/bsn`) is saved as `doc:/applicants/0/bsn` · reopened link shows it in manual mode and can be saved again |    ✅    | case-details-management-process-links.spec.ts — version change keeping the mapping is unit-tested only (one seeded BB version) |
| 6.26b | Reject invalid manual target | `pv:` / empty segment / surrounding space / trailing slash / bare `doc:/` marked invalid · empty or duplicate target keeps Complete disabled · switching back to dropdown clears an unlisted target |    ✅    | case-details-management-process-links.spec.ts (failure scenario) |
| 6.27 | Mark fields as required          | Mark input fields as required                    |    ✅    | case-details-management-process-links.spec.ts   |
| 6.28 | Configure sync mapping           | Configure sync mapping (case → building block)   |    ✅    | case-details-management-process-links.spec.ts   |
| 6.29 | Add sync field mapping           | Add sync field mapping                           |    ✅    | case-details-management-process-links.spec.ts   |
| 6.30 | Select source field from case    | Select source field from case                    |    ✅    | case-details-management-process-links.spec.ts   |
| 6.31 | Map to building block field      | Map to target building block field               |    ✅    | case-details-management-process-links.spec.ts   |
| 6.32 | Delete mappings                  | Delete input/sync mappings                       |    ✅    | case-details-management-process-links.spec.ts   |
| 6.33 | View dependency warnings         | View dependency warnings (push config needed)    |    ✅    | case-details-management-process-links.spec.ts   |
| 6.34 | Complete building block config   | Complete building block configuration            |    ✅    | case-details-management-process-links.spec.ts   |
| 6.35 | Save process link                | Save process link configuration                  |    ✅    | case-details-management-process-links.spec.ts   |
| 6.36 | Configure Documenten API delete informatie object action | Action offered on service task · `documentUrl` defaults to `pv:documentUrl` · Complete saves action key + URL · Saved process persists the link (verified via API) · Reopened link shows stored URL · Empty / whitespace / non-URL / path-less resolver expression keeps Complete disabled |    ✅    | case-details-management-process-links.spec.ts   |

#### 6D · Version Management

| #    | Function          | Test Scenarios               | Coverage | Notes                                           |
|:-----|:------------------|:-----------------------------|:--------:|:------------------------------------------------|
| 6.36 | Select version    | Select version from dropdown |    ✅    | case-details-management.spec.ts                 |
| 6.37 | View all versions | View all versions            |    ✅    | case-details-management.spec.ts                 |
| 6.38 | Manage version    | Manage version               |    ✅    | case-details-management.spec.ts                 |

#### 6E · Decision Tables

| #    | Function                    | Test Scenarios                         | Coverage | Notes                                           |
|:-----|:----------------------------|:---------------------------------------|:--------:|:------------------------------------------------|
| 6.39 | View linked decision tables | Display list of linked decision tables |    ✅    | case-details-management-decisions.spec.ts       |
| 6.40 | Upload decision table       | Upload decision table (.dmn file)      |    ✅    | case-details-management-decisions.spec.ts       |
| 6.41 | Open decision table editor  | Open decision table in DMN editor      |    ✅    | case-details-management-decisions.spec.ts       |
| 6.42 | Set DMN Hit policy          | Set DMN Hit policy                     |    ✅    | case-details-management-decisions.spec.ts       |
| 6.43 | Manage DMN columns          | Manage DMN input/output columns        |    ✅    | case-details-management-decisions.spec.ts       |
| 6.44 | Manage DMN rules            | Add/edit/delete DMN rules              |    ✅    | case-details-management-decisions.spec.ts       |
| 6.45 | Save decision table         | Save decision table                    |    ✅    | case-details-management-decisions.spec.ts       |

#### 6F · Document

| #    | Function             | Test Scenarios              | Coverage | Notes                                           |
|:-----|:---------------------|:----------------------------|:--------:|:------------------------------------------------|
| 6.46 | View JSON Schema     | View JSON Schema definition |    ✅    | case-details-management-document.spec.ts        |
| 6.47 | Download JSON Schema | Download JSON Schema        |    ✅    | case-details-management-document.spec.ts        |
| 6.48 | Edit JSON Schema     | Edit JSON Schema            |    ✅    | case-details-management-document.spec.ts        |
| 6.49 | Save JSON Schema     | Save JSON Schema changes    |    ✅    | case-details-management-document.spec.ts        |

#### 6G · Forms

| #    | Function            | Test Scenarios                                   | Coverage | Notes                                           |
|:-----|:--------------------|:-------------------------------------------------|:--------:|:------------------------------------------------|
| 6.50 | View forms list     | Display list of forms                            |    ✅    | form-management.spec.ts                         |
| 6.51 | Search/filter forms | Search and filter forms                          |    ✅    | form-management.spec.ts                         |
| 6.52 | Create form         | Create new form                                  |    ✅    | case-details-management-forms.spec.ts           |
| 6.53 | Add form components | Form.io builder — add components via drag-drop   |    ✅    | case-details-management-forms.spec.ts           |
| 6.54 | Configure component | Form.io builder — configure component properties |    ✅    | case-details-management-forms.spec.ts           |
| 6.55 | Use JSON editor     | Use Form.io JSON editor                          |    ✅    | case-details-management-forms.spec.ts           |
| 6.56 | View form preview   | View form preview                                |    ✅    | case-details-management-forms.spec.ts           |
| 6.57 | Save form           | Save form definition                             |    ✅    | case-details-management-forms.spec.ts           |

#### 6H · Form Flows

| #    | Function             | Test Scenarios                 | Coverage | Notes                                           |
|:-----|:---------------------|:-------------------------------|:--------:|:------------------------------------------------|
| 6.58 | View form flows list | Display list of form flows     |    ✅    | case-details-management-form-flows.spec.ts      |
| 6.59 | Create form flow     | Create new form flow           |    ✅    | case-details-management-form-flows.spec.ts      |
| 6.60 | Edit form flow JSON  | Edit form flow JSON definition |    ✅    | case-details-management-form-flows.spec.ts      |
| 6.61 | Save form flow       | Save form flow, invalid JSON   |    ✅    | case-details-management-form-flows.spec.ts      |

#### 6I · Tasks

| #    | Function                    | Test Scenarios                       | Coverage | Notes                                           |
|:-----|:----------------------------|:-------------------------------------|:--------:|:------------------------------------------------|
| 6.62 | View task list columns      | View task list columns configuration |    ✅    | case-details-management-tasks.spec.ts           |
| 6.63 | Add task list column        | Add column to task list              |    ✅    | case-details-management-tasks.spec.ts           |
| 6.64 | Rearrange task list columns | Rearrange task list columns          |    ✅    | case-details-management-tasks.spec.ts           |
| 6.65 | View task search fields     | View task list search fields         |    ✅    | case-details-management-tasks.spec.ts           |
| 6.66 | Add task search field       | Add task list search field           |    ✅    | case-details-management-tasks.spec.ts           |
| 6.67 | Toggle JSON/table view      | Toggle task list JSON/table view     |   `N/A`  | The Tasks tab has no JSON view — neither `valtimo-task-management-columns` nor `-search-fields` renders a switch-view control or JSON editor. Only the Case list and Search fields tabs offer one |

#### 6J · Case List

| #    | Function                    | Test Scenarios                       | Coverage | Notes                                           |
|:-----|:----------------------------|:-------------------------------------|:--------:|:------------------------------------------------|
| 6.68 | View case list columns      | View case list columns configuration |    ✅    | case-details-management-case-list.spec.ts       |
| 6.69 | Add case list column        | Add column to case list              |    ✅    | case-details-management-case-list.spec.ts       |
| 6.70 | Rearrange case list columns | Rearrange case list columns          |    ✅    | case-details-management-case-list.spec.ts       |
| 6.71 | View case search fields     | View case list search fields         |    ✅    | case-details-management-search-fields.spec.ts   |
| 6.72 | Add case search field       | Add case list search field           |    ✅    | case-details-management-search-fields.spec.ts   |
| 6.73 | Download case list config   | Download case list configuration     |    ✅    | case-details-management-case-list.spec.ts       |

#### 6K · Case Details — Tabs

| #    | Function       | Test Scenarios                                 | Coverage | Notes                                           |
|:-----|:---------------|:-----------------------------------------------|:--------:|:------------------------------------------------|
| 6.74 | View tabs      | View tabs configuration                        |    ✅    | case-details-management-tabs.spec.ts            |
| 6.75 | Add tab        | Add tab (Standard / FormIO / Custom / Widgets) |    ✅    | case-details-management-tabs.spec.ts            |
| 6.76 | Rearrange tabs | Rearrange tabs order                           |    ✅    | case-details-management-tabs.spec.ts            |

#### 6L · Case Details — Statuses

| #    | Function              | Test Scenarios              | Coverage | Notes                                           |
|:-----|:----------------------|:----------------------------|:--------:|:------------------------------------------------|
| 6.77 | View statuses         | View statuses configuration |    ✅    | case-details-config.spec.ts                     |
| 6.78 | Add status            | Add new status              |    ✅    | case-details-config.spec.ts                     |
| 6.79 | Set status color      | Set status color            |    ✅    | case-details-config.spec.ts                     |
| 6.80 | Set status visibility | Set status visibility       |    ✅    | case-details-config.spec.ts                     |
| 6.81 | Rearrange statuses    | Rearrange statuses order    |    ✅    | case-details-config.spec.ts                     |

#### 6M · Case Details — Tags

| #    | Function      | Test Scenarios          | Coverage | Notes                                           |
|:-----|:--------------|:------------------------|:--------:|:------------------------------------------------|
| 6.82 | View tags     | View tags configuration |    ✅    | case-details-config.spec.ts                     |
| 6.83 | Add tag       | Add new tag             |    ✅    | case-details-config.spec.ts                     |
| 6.84 | Set tag color | Set tag color, change color |    ✅    | case-details-config.spec.ts                     |

#### 6N · Case Details — Header

| #    | Function            | Test Scenarios                    | Coverage | Notes                                           |
|:-----|:--------------------|:----------------------------------|:--------:|:------------------------------------------------|
| 6.85 | View header widgets | View header widgets configuration |    ✅    | case-details-management-header.spec.ts          |
| 6.86 | Add header widget   | Add header widget                 |    ✅    | case-details-management-header.spec.ts          |

#### 6O · Case Details — Widgets

| #    | Function                 | Test Scenarios                                                            | Coverage | Notes                                           |
|:-----|:-------------------------|:--------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 6.87 | View widgets list        | View widgets list                                                         |    ✅    | case-details-management-widgets.spec.ts         |
| 6.88 | Add widget               | Add widget via 6-step wizard                                              |    ✅    | case-details-management-widgets.spec.ts         |
| 6.89 | Select widget type       | Select widget type (Fields / Custom / Form.io / Table / Collection / Map) |    ✅    | case-details-management-widgets.spec.ts         |
| 6.90 | Set widget width         | Set widget width                                                          |    ✅    | case-details-management-widgets.spec.ts         |
| 6.91 | Set widget density       | Set widget density                                                        |    ✅    | case-details-management-widgets.spec.ts         |
| 6.92 | Set widget style         | Set widget style                                                          |    ✅    | case-details-management-widgets.spec.ts         |
| 6.93 | Configure widget content | Configure widget content                                                  |    ✅    | case-details-management-widgets.spec.ts         |
| 6.94 | Set widget conditions    | Add a display condition in the wizard's last step · Condition round-trips when reopened |    ✅    | case-details-management-widgets.spec.ts (path entered in manual mode; the "Equal to" label is stored as `==`) |
| 6.94a | Reject incomplete condition | Save disabled while a condition row is empty; removing the row re-enables it |    ✅    | case-details-management-widgets.spec.ts (failure scenario) |
| 6.95 | Add widget separator     | Add widget separator                                                      |    ✅    | case-details-management-widgets.spec.ts         |
| 6.96 | Rearrange widgets        | Rearrange widgets order                                                   |    ✅    | case-details-management-widgets.spec.ts         |
| 6.97 | Use widget JSON editor   | Use widget JSON editor                                                    |    ✅    | case-details-management-widgets.spec.ts         |

#### 6P · ZGW — General

| #     | Function            | Test Scenarios                         | Coverage | Notes                                           |
|:------|:--------------------|:---------------------------------------|:--------:|:------------------------------------------------|
| 6.98  | Configure case sync | Configure case details synchronization |    ✅    | case-details-management-zgw-general.spec.ts     |
| 6.99  | Link case type      | Link case type                         |    ✅    | case-details-management-zgw-general.spec.ts     |
| 6.100 | Edit case type      | Edit case type                         |    ✅    | case-details-management-zgw-general.spec.ts     |
| 6.101 | Delete case type    | Delete case type                       |    ✅    | case-details-management-zgw-general.spec.ts     |

#### 6Q · ZGW — Document Columns

| #     | Function              | Test Scenarios               | Coverage | Notes                                           |
|:------|:----------------------|:-----------------------------|:--------:|:------------------------------------------------|
| 6.102 | View document columns | View document columns        |    ✅    | case-details-management-zgw.spec.ts             |
| 6.103 | Add document column   | Add document column          |    ✅    | case-details-management-zgw.spec.ts             |
| 6.104 | Set column sorting    | Set document column sorting  |    ✅    | case-details-management-zgw.spec.ts             |
| 6.105 | Rearrange doc columns | Rearrange document columns   |    ✅    | case-details-management-zgw.spec.ts             |

#### 6R · ZGW — Upload Fields

| #     | Function                | Test Scenarios                 | Coverage | Notes                                           |
|:------|:------------------------|:-------------------------------|:--------:|:------------------------------------------------|
| 6.106 | View upload fields      | View upload fields             |    ✅    | case-details-management-zgw.spec.ts             |
| 6.107 | Set field visibility    | Set upload field visibility    |    ✅    | case-details-management-zgw.spec.ts             |
| 6.108 | Set field default value | Set upload field default value |    ✅    | case-details-management-zgw.spec.ts             |

#### 6S · ZGW — Keywords

| #     | Function        | Test Scenarios  | Coverage | Notes                                           |
|:------|:----------------|:----------------|:--------:|:------------------------------------------------|
| 6.109 | View keywords   | View keywords   |    ✅    | case-details-management-zgw-keywords.spec.ts    |
| 6.110 | Add keyword     | Add keyword     |    ✅    | case-details-management-zgw-keywords.spec.ts    |
| 6.111 | Search keywords | Search keywords |    ✅    | case-details-management-zgw-keywords.spec.ts    |

#### 6T · Case Groups

| #     | Function                                 | Test Scenarios                                                         | Coverage | Notes                                            |
|:------|:-----------------------------------------|:-----------------------------------------------------------------------|:--------:|:-------------------------------------------------|
| 6.113 | Case groups tab                          | Switch tabs (?tab=groups) · direct link selects tab                    |    ✅    | case-management-groups.spec.ts                   |
| 6.114 | Create case group                        | Create from modal · suffixed key on duplicate title · empty / whitespace name · cancel |    ✅    | case-management-groups.spec.ts                   |
| 6.115 | Group detail and edit                    | Row opens Config · root redirect · tabs · breadcrumb · edit title/description |    ✅    | case-management-groups.spec.ts                   |
| 6.116 | Manage group members                     | Empty state · add two members · select hides members · search · remove |    ✅    | case-management-groups.spec.ts                   |
| 6.117 | Set group color                          | Swatch saves color · survives reload · replace · confirmation toast · Remove color clears it (PUT color null, also after reload) |    ✅    | case-management-groups.spec.ts                   |
| 6.118 | Import / export case group (API)         | Export zip path · import restores · idempotent · invalid file 400      |    ✅    | case-management-groups.spec.ts (API only, no UI) |
| 6.129 | Import / export case group (UI)          | Export downloads zip · import restores deleted group · Import disabled without file · overwrite confirm required · invalid file error |    ✅    | case-management-groups.spec.ts                   |
| 6.130 | Delete case group                        | Cancel keeps group · pinned group removed from list, sidebar and pins + toast · failing delete keeps user on detail page |    ✅    | case-management-groups.spec.ts                   |
| 6.131 | Group config Dutch labels                | Member table header and import modal use "Sleutel" |    ✅    | case-management-groups.spec.ts                   |

#### 6U · Case Groups — List Columns

| #     | Function                                 | Test Scenarios                                                         | Coverage | Notes                                            |
|:------|:-----------------------------------------|:-----------------------------------------------------------------------|:--------:|:-------------------------------------------------|
| 6.119 | View list columns                        | Empty state                                                            |    ✅    | case-management-group-list-columns.spec.ts       |
| 6.120 | Add list column                          | Per-case paths · sortable rule + default sort · empty/duplicate key · mixed paths · one default sort · cancel · API 400 |    ✅    | case-management-group-list-columns.spec.ts       |
| 6.121 | Column display types                     | Options · tags forces sorting off · enum/boolean mapping               |    ✅    | case-management-group-list-columns.spec.ts       |
| 6.122 | Per-case path filtering                  | Show only empty · search case types · no matches                       |    ✅    | case-management-group-list-columns.spec.ts       |
| 6.123 | Inspect and edit list columns            | Expand paths · edit with read-only key · toolbar search                |    ✅    | case-management-group-list-columns.spec.ts       |
| 6.124 | Reorder and delete list columns          | Drag saves order · delete without confirmation                         |    ✅    | case-management-group-list-columns.spec.ts       |
| 6.132 | List column modal Dutch labels           | Key label "Sleutel" and placeholder "Voer een unieke sleutel in" |    ✅    | case-management-group-list-columns.spec.ts       |

#### 6V · Case Groups — Search Fields

| #     | Function                                 | Test Scenarios                                                         | Coverage | Notes                                            |
|:------|:-----------------------------------------|:-----------------------------------------------------------------------|:--------:|:-------------------------------------------------|
| 6.125 | View search fields                       | Empty state                                                            |    ✅    | case-management-group-search-fields.spec.ts      |
| 6.126 | Add search field                         | Text/like + date range · required types · duplicate key · cancel       |    ✅    | case-management-group-search-fields.spec.ts      |
| 6.127 | Search field conditional inputs          | Type options · match type only for single text · dropdown data provider |    ✅    | case-management-group-search-fields.spec.ts      |
| 6.128 | Manage search fields                     | Expand paths · edit · search · drag · delete                           |    ✅    | case-management-group-search-fields.spec.ts      |
| 6.133 | Search field Dutch labels and match type default | Key label "Sleutel" and placeholder · text field saved without a match type shows Exact |    ✅    | case-management-group-search-fields.spec.ts — "save disabled while match type is empty" is not tested: the match type dropdown cannot be cleared in the UI |

---

### Feature 7 — Process Management

Covers the standalone `/processes` admin page (the *independent* process context — process definitions not linked to a case). The case-scoped equivalent is Feature 6B.

| #    | Function                     | Test Scenarios                                                                     | Coverage | Notes                                                                        |
|:-----|:-----------------------------|:-----------------------------------------------------------------------------------|:--------:|:-----------------------------------------------------------------------------|
| 7.1  | View process overview        | Display process overview list · Name/Key/Status columns · List matches the API     |    ✅    | process-management.spec.ts                                                   |
| 7.2  | Create new process           | Create new BPMN process from the empty diagram and deploy it                       |    ✅    | process-management.spec.ts                                                   |
| 7.3  | Edit BPMN process            | Edit existing BPMN process in the modeler (append element)                         |    ✅    | process-management.spec.ts                                                   |
| 7.4  | Deploy process               | Deploy via BPMN upload · Save an edit as a new version · Deploy a new definition   |    ✅    | process-management.spec.ts                                                   |
| 7.5  | Manage process versions      | View all versions · Switch version · Disabled while only one version exists        |    ✅    | process-management.spec.ts                                                   |
| 7.6  | Delete process               | Delete process definition after confirming                                         |    ✅    | process-management.spec.ts                                                   |
| 7.6a | Reject upload without file   | Upload stays disabled until a BPMN file is selected                                |    ✅    | process-management.spec.ts (failure scenario)                                |
| 7.6b | Handle duplicate process key | Re-upload of the same key returns 409 and offers replace · cancel deploys nothing  |    ✅    | process-management.spec.ts (failure scenario)                                |
| 7.6c | Block invalid process deploy | Non-draft deploy is validated first; errors are highlighted and nothing deploys    |    ✅    | process-management.spec.ts (failure scenario)                                |

---

### Feature 8 — Decision Table Management

| #   | Function                      | Test Scenarios                        | Coverage | Notes                                           |
|:----|:------------------------------|:--------------------------------------|:--------:|:------------------------------------------------|
| 8.1 | View decision tables overview | Overview list visible · Key/Name/Version columns · List matches the API (latest version per key) |    ✅    | decision-table-management.spec.ts               |
| 8.2 | Create decision table         | Name + input variables, then land in the DMN modeler |    ✅    | decision-table-management.spec.ts — deliberately stops short of Deploy: a deployed standalone table cannot be removed again (see 8.4c), so deploying would leak state on every run. Deployment is covered case-scoped in 6.40 |
| 8.3 | Edit decision table           | Open an existing table in the DMN modeler (editable, content loaded) |    ✅    | decision-table-management.spec.ts               |
| 8.4 | Test decision table           | Test decision table execution         |   `N/A`  | No evaluate/test UI exists — the DMN modeler route has no such control or copy |
| 8.4a | Reject unnamed decision table | Create submit stays disabled while the name is empty |    ✅    | decision-table-management.spec.ts (failure scenario) |
| 8.4b | Reject upload without file    | Upload submit stays disabled until a DMN file is chosen |    ✅    | decision-table-management.spec.ts (failure scenario) |
| 8.4c | Delete unavailable standalone | Delete row action is present but **disabled** outside a case context |    ✅    | decision-table-management.spec.ts (failure scenario) — delete is only implemented for case-scoped tables |

---

### Feature 9 — Plugin Management

#### 9A · Plugin Overview

| #   | Function                            | Test Scenarios                                                                             | Coverage | Notes                                           |
|:----|:------------------------------------|:-------------------------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 9.1 | View plugin configurations list     | Display list of all plugin configurations · Display empty state when no plugins configured |    ✅    | plugin.spec.ts                                  |
| 9.2 | View plugin configuration name      | Display configuration name in list view                                                    |    ✅    | plugin.spec.ts                                  |
| 9.3 | View plugin name (API type)         | Display plugin API type in list                                                            |    ✅    | plugin.spec.ts                                  |
| 9.4 | View plugin identifier              | Display UUID identifier in list                                                            |    ✅    | plugin.spec.ts                                  |
| 9.5 | Browse available plugins            | Navigate through plugin catalog · View plugin details in catalog                           |    ✅    | plugin.spec.ts                                  |
| 9.6 | View plugin categories              | Display categorized plugin list                                                            |   `N/A`  | No category grouping in UI                      |
| 9.7 | View plugin descriptions with logos | Display plugin with logo and description                                                   |    ✅    | plugin.spec.ts                                  |
| 9.8 | Filter/search plugins               | Search plugins by name · Filter plugins by type                                            |   `N/A`  | No search/filter in plugin overview              |

#### 9B · Create Plugin Config

| #    | Function                         | Test Scenarios                                                                                                    | Coverage | Notes                                           |
|:-----|:---------------------------------|:------------------------------------------------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 9.9  | Configure plugin (2-step wizard) | Complete 2-step wizard flow                                                                                       |    ✅    | plugin.spec.ts                                  |
| 9.10 | Choose plugin type from catalog  | Select plugin type in step 1                                                                                      |    ✅    | plugin.spec.ts                                  |
| 9.11 | Enter plugin data (step 2)       | Fill in all required fields in step 2                                                                             |    ✅    | plugin.spec.ts                                  |
| 9.12 | Auto-generate configuration ID   | Configuration ID is optional with a UUID placeholder · Saving it blank generates a UUID                            |    ✅    | plugin.spec.ts (the field is not prefilled; the backend assigns the UUID on save) |
| 9.13 | Enter configuration name         | Enter and validate required configuration name · Cannot save without configuration name                           |    ✅    | plugin.spec.ts                                  |
| 9.14 | Enter RSIN                       | Enter RSIN for plugins that require it                                                                            |    ✅    | plugin.spec.ts                                  |
| 9.15 | Enter plugin API URL             | Enter and validate required API URL · Cannot save without API URL · Show validation error for invalid URL format  |    ✅    | plugin.spec.ts                                  |
| 9.16 | Select authentication plugin     | Select required authentication plugin configuration · Cannot save without authentication plugin                   |    ✅    | plugin.spec.ts                                  |
| 9.17 | View authentication options      | Dropdown lists every compatible authentication configuration, labelled `<title> - <plugin>`                       |    ✅    | plugin.spec.ts (creates a second OpenZaak auth config so the dropdown has more than one option) |
| 9.18 | Save plugin configuration        | Successfully save new plugin configuration · Show success message after save · Redirect to plugin list after save |    ✅    | plugin.spec.ts                                  |
| 9.19 | Cancel plugin configuration      | Cancel wizard without saving (closes immediately, nothing persisted)                                              |    ✅    | plugin.spec.ts — there is no "discard changes?" confirmation dialog, so that sub-scenario is `N/A` |

#### 9C · Edit Plugin Config

| #    | Function                           | Test Scenarios                                                                                                             | Coverage | Notes                                           |
|:-----|:-----------------------------------|:---------------------------------------------------------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 9.20 | Open existing plugin configuration | Open plugin configuration for editing                                                                                      |    ✅    | plugin.spec.ts                                  |
| 9.21 | View configuration ID              | Edit modal shows the assigned UUID                                                                                         |    ✅    | plugin.spec.ts — the field is **editable**, not read-only, so the test asserts the value only |
| 9.22 | Edit configuration name            | Update configuration name                                                                                                  |    ✅    | plugin.spec.ts                                  |
| 9.23 | Edit RSIN                          | Update RSIN value (persisted value verified via the API)                                                                   |    ✅    | plugin.spec.ts                                  |
| 9.24 | Edit API URL                       | Update plugin API URL (persisted value verified via the API)                                                               |    ✅    | plugin.spec.ts                                  |
| 9.25 | Change authentication plugin       | Switch to a different authentication configuration (stored UUID verified via the API)                                      |    ✅    | plugin.spec.ts                                  |
| 9.26 | Save configuration changes         | Successfully save changes to existing configuration                                                                        |    ✅    | plugin.spec.ts                                  |
| 9.27 | Delete plugin configuration        | Delete plugin configuration with confirmation · Show confirmation dialog before delete · Show success message after delete |    ✅    | plugin.spec.ts                                  |
| 9.27a | Reject invalid RSIN on edit       | Update with an invalid RSIN returns 500 and the modal stays open                                                            |    ✅    | plugin.spec.ts (failure scenario) — no error toast is shown and the invalid value is still persisted; neither is asserted so a fix won't break the test |
| 9.27b | Reject edit without a name        | Save stays disabled while the configuration name is empty                                                                  |    ✅    | plugin.spec.ts (failure scenario)               |

---

### Feature 10 — Dashboard Management

#### 10A · Dashboard Config

| #    | Function                  | Test Scenarios                                        | Coverage | Notes                                           |
|:-----|:--------------------------|:------------------------------------------------------|:--------:|:------------------------------------------------|
| 10.1 | View dashboard list       | Display list of dashboards                            |    ✅    | dashboard-management.spec.ts                    |
| 10.2 | Create dashboard          | Create new dashboard                                  |    ✅    | dashboard-management.spec.ts                    |
| 10.3 | Edit dashboard            | Edit existing dashboard                               |    ✅    | dashboard-management.spec.ts                    |
| 10.4 | View dashboard metadata   | View metadata (created by, created on, dashboard key) |    ✅    | dashboard-management.spec.ts                    |
| 10.5 | Toggle JSON/visual editor | Toggle between JSON and visual editor                 |    ✅    | dashboard-management.spec.ts                    |
| 10.6 | Edit dashboard JSON       | Edit dashboard JSON directly                          |    ✅    | dashboard-management.spec.ts                    |

#### 10B · Widget Management

| #     | Function                  | Test Scenarios                  | Coverage | Notes                                           |
|:------|:--------------------------|:--------------------------------|:--------:|:------------------------------------------------|
| 10.7  | View widgets list         | Display widgets list            |    ✅    | dashboard-management.spec.ts                    |
| 10.8  | Add new widget            | Add new widget to dashboard     |    ✅    | dashboard-management.spec.ts                    |
| 10.9  | Rearrange widgets         | Rearrange widgets via drag-drop |    ✅    | dashboard-management.spec.ts                    |
| 10.10 | Delete widget             | Delete widget from dashboard    |    ✅    | dashboard-management.spec.ts                    |
| 10.11 | Edit widget configuration | Edit widget configuration       |    ✅    | dashboard-management.spec.ts                    |

#### 10C · Widget Config — Data

| #     | Function                     | Test Scenarios                                                                        | Coverage | Notes                                           |
|:------|:-----------------------------|:--------------------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 10.12 | Select widget type           | Select widget type (Case count / Multiple / Group by / Task count)                    |    ✅    | dashboard-management.spec.ts                    |
| 10.13 | Enter widget title           | Enter widget title                                                                    |    ✅    | dashboard-management.spec.ts                    |
| 10.14 | Select data source           | Select data source (Case count / Case counts / Task count)                            |    ✅    | dashboard-management.spec.ts                    |
| 10.15 | Select case type             | Select case type for case count widgets                                               |    ✅    | dashboard-management.spec.ts                    |
| 10.16 | Add conditions               | Add conditions to filter data                                                         |    ✅    | dashboard-management.spec.ts                    |
| 10.17 | Configure condition path     | Configure condition query path                                                        |    ✅    | dashboard-management.spec.ts                    |
| 10.18 | Configure condition operator | Configure condition query operator                                                    |    ✅    | dashboard-management.spec.ts                    |
| 10.19 | Configure condition value    | Configure condition query value                                                       |    ✅    | dashboard-management.spec.ts                    |
| 10.20 | Use placeholders             | Use placeholders in conditions (`${null}`, `${currentUserId}`, `${currentUserEmail}`) |    ✅    | dashboard-management.spec.ts                    |

#### 10D · Widget Config — Display

| #     | Function                   | Test Scenarios                           | Coverage | Notes                                           |
|:------|:---------------------------|:-----------------------------------------|:--------:|:------------------------------------------------|
| 10.21 | Select display type        | Select display type (Big number / Gauge) |    ✅    | dashboard-management.spec.ts                    |
| 10.22 | Configure display title    | Configure display type title             |    ✅    | dashboard-management.spec.ts                    |
| 10.23 | Configure display subtitle | Configure display type subtitle          |    ✅    | dashboard-management.spec.ts                    |
| 10.24 | Configure display label    | Configure display type label             |    ✅    | dashboard-management.spec.ts                    |
| 10.25 | Toggle KPI usage           | Toggle KPI usage                         |    ✅    | dashboard-management.spec.ts                    |
| 10.26 | Set URL path               | Set URL path for widget click navigation |    ✅    | dashboard-management.spec.ts                    |

#### 10E · Widget Types

| #     | Function                    | Test Scenarios                                       | Coverage | Notes                                           |
|:------|:----------------------------|:-----------------------------------------------------|:--------:|:------------------------------------------------|
| 10.27 | Configure Case count widget | Configure Case count widget (single case type count) |    ✅    | dashboard-management.spec.ts                    |
| 10.28 | Configure Multiple counts   | Configure Multiple case counts widget                |    ✅    | dashboard-management.spec.ts                    |
| 10.29 | Configure Group by widget   | Configure Group by widget                            |    ✅    | dashboard-management.spec.ts                    |
| 10.30 | Configure Task count widget | Configure Task count widget                          |    ✅    | dashboard-management.spec.ts                    |

---

### Feature 11 — Access Control Management

#### 11A · Role Management

| #    | Function                  | Test Scenarios               | Coverage | Notes                                           |
|:-----|:--------------------------|:-----------------------------|:--------:|:------------------------------------------------|
| 11.1 | View roles list           | Display list of roles        |    ✅    | access-control.spec.ts                          |
| 11.2 | Add new role              | Add new role                 |    ✅    | access-control.spec.ts                          |
| 11.3 | Enter role name           | Enter role name              |    ✅    | access-control.spec.ts                          |
| 11.4 | Create role               | Create role                  |    ✅    | access-control.spec.ts                          |
| 11.5 | View role details         | Select and view role details |    ✅    | access-control.spec.ts                          |
| 11.6 | Edit role metadata        | Rename the role via the detail page's "Edit metadata" modal, then rename it back |    ✅    | access-control.spec.ts (a role's only metadata is its name; the detail route is keyed on it) |
| 11.7 | Export role configuration | Export selected role as one JSON file (`combined.permission.json`) · Confirm disabled until an export type is chosen |    ✅    | access-control.spec.ts                          |
| 11.8 | Delete role               | Delete role                  |    ✅    | access-control.spec.ts                          |

#### 11B · Permissions

| #     | Function                       | Test Scenarios                               | Coverage | Notes                                           |
|:------|:-------------------------------|:---------------------------------------------|:--------:|:------------------------------------------------|
| 11.9  | View role permissions          | Editor / Summary / JSON editor tabs · toggle to Monaco and back |    ✅    | access-control.spec.ts                          |
| 11.10 | Edit permissions JSON          | Write a permission array in the JSON editor and save it |    ✅    | access-control.spec.ts                          |
| 11.11 | Configure resource permissions | Pick a resource type and tick an allowed action |    ✅    | access-control.spec.ts (actions are a checkbox grid, not a dropdown) |
| 11.12 | Set permission conditions      | Add a field/operator/value condition to a permission |    ✅    | access-control.spec.ts (the "equals" label is stored as `==`) |
| 11.13 | Save role permissions          | Save from both the JSON editor and the form editor; verified via the API |    ✅    | access-control.spec.ts                          |

---

### Feature 12 — Object Management

| #     | Function                       | Test Scenarios                                                                              | Coverage | Notes                                                                                                                                                                                                              |
|:------|:-------------------------------|:----------------------------------------------------------------------------------------------|:--------:|:-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 12.1  | Manage object types            | Overview lists every configuration · Create one through the modal · It is persisted             |    ✅    | object-management.spec.ts — `objecttype_id` is **unique** across configurations, so each run generates its own id rather than reusing a seeded one                                                                   |
| 12.2  | Edit object type configuration | Detail page with its tabs and actions · Edit the configuration · The change survives a reload   |    ✅    | object-management.spec.ts — the List tab renders even without list columns (its `*ngIf` gets an empty array, which is truthy). "Show in menu" is a Carbon checkbox: the real input is hidden, so its label is clicked |
| 12.1a | Reject incomplete object type  | Save stays disabled until every required field is filled, and again when one is cleared         |    ✅    | object-management.spec.ts (failure scenario)                                                                                                                                                                       |
| 12.1b | Reject duplicate objecttype ID | A taken objecttype ID returns 500, the modal stays open, nothing is created                     |    ✅    | object-management.spec.ts (failure scenario) — no error is surfaced to the user today; that is deliberately not asserted, so a fix adding one will not break the test                                                |

---

### Feature 13 — Building Block Management

#### 13A · BB Overview

| #     | Function                      | Test Scenarios                                                     | Coverage | Notes                                           |
|:------|:------------------------------|:-------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 13.1  | View building blocks list     | Display list of building blocks                                    |    ✅    | building-block-management.spec.ts               |
| 13.2  | View BB metadata              | View building block name, key, and version                         |    ✅    | building-block-management.spec.ts               |
| 13.3  | Upload BB definition          | Upload building block definition (ZIP, max 500 kb)                 |    ✅    | building-block-management.spec.ts               |
| 13.4  | Acknowledge overwrite warning | Acknowledge overwrite warning for existing blocks                  |    ✅    | building-block-management.spec.ts               |
| 13.5  | Create new building block     | Create new building block                                          |    ✅    | building-block-management.spec.ts               |
| 13.6  | Enter BB name                 | Enter building block name                                          |    ✅    | building-block-management.spec.ts               |
| 13.7  | Auto-generate BB key          | Auto-generate building block key                                   |    ✅    | building-block-management.spec.ts               |
| 13.8  | Enter BB version              | Enter building block version                                       |    ✅    | building-block-management.spec.ts               |
| 13.9  | Enter BB description          | Enter building block description                                   |    ✅    | building-block-management.spec.ts               |
| 13.9a | Reject invalid BB key         | Duplicate key blocked · Key with invalid characters blocked        |    ✅    | building-block-management.spec.ts               |
| 13.9b | Reject incomplete BB form     | Save disabled while name or version is missing                     |    ✅    | building-block-management.spec.ts               |
| 13.9c | Block unacknowledged upload   | Upload disabled until overwrite warning is acknowledged            |    ✅    | building-block-management.spec.ts               |
| 13.9d | Reject invalid BB archive     | Archive without a BB definition shows the import error             |    ✅    | building-block-management.spec.ts               |

#### 13B · BB Details

| #      | Function                          | Test Scenarios                                                          | Coverage | Notes                                             |
|:-------|:----------------------------------|:------------------------------------------------------------------------|:--------:|:--------------------------------------------------|
| 13.10  | View BB general info              | View building block general information                                 |    ✅    | building-block-details-management.spec.ts         |
| 13.11  | View BB document tab              | View building block document tab                                        |    ✅    | building-block-details-management.spec.ts         |
| 13.12  | View BB processes tab             | View building block processes tab                                       |    ✅    | building-block-details-management.spec.ts         |
| 13.13  | View plugin configuration         | Plugins used listed · Empty message when none are used                  |    ✅    | building-block-details-management.spec.ts         |
| 13.14  | Upload/update BB artwork          | Upload building block artwork                                           |    ✅    | building-block-details-management.spec.ts         |
| 13.15  | Delete BB artwork                 | Delete artwork after confirming                                         |    ✅    | building-block-details-management.spec.ts         |
| 13.16  | Save BB metadata                  | Save building block name and description                                |    ✅    | building-block-details-management.spec.ts         |
| 13.17  | Export BB as ZIP                  | Export building block as ZIP                                            |    ✅    | building-block-details-management.spec.ts         |
| 13.18  | Create draft version              | Create draft version from a finalized version                           |    ✅    | building-block-details-management.spec.ts         |
| 13.19  | Enter version tag                 | Enter new version tag for draft                                         |    ✅    | building-block-details-management.spec.ts         |
| 13.20  | View version status badge         | Draft badged `DRAFT: <tag>` · final badged `<tag>` (no `RELEASE` label) |    ✅    | building-block-details-management.spec.ts         |
| 13.21  | Switch versions                   | Switch between versions via dropdown                                    |    ✅    | building-block-details-management.spec.ts         |
| 13.22  | Finalize draft version            | Finalize draft version, which becomes read-only                         |    ✅    | building-block-details-management.spec.ts         |
| 13.22a | Reject incomplete BB metadata     | Save disabled while pristine or with an empty name                      |    ✅    | building-block-details-management.spec.ts         |
| 13.22b | Reject artwork upload without file | Upload disabled until a file is selected                               |    ✅    | building-block-details-management.spec.ts         |
| 13.22c | Reject draft without version tag  | Create draft disabled while the version tag is empty                    |    ✅    | building-block-details-management.spec.ts         |

#### 13C · BB Document

| #      | Function                          | Test Scenarios                                                              | Coverage | Notes                                             |
|:-------|:----------------------------------|:----------------------------------------------------------------------------|:--------:|:--------------------------------------------------|
| 13.23  | View BB document structure        | View building block document structure (JSON)                               |    ✅    | building-block-document.spec.ts                   |
| 13.24  | Edit document structure           | Edit document structure in the JSON editor                                  |    ✅    | building-block-document.spec.ts                   |
| 13.25  | Manage required fields            | Panel grouped per object level · Mark and unmark required                   |    ✅    | building-block-document.spec.ts                   |
| 13.26  | View field types                  | View field types (`string`, `integer`, `boolean`, `object`, `array`)        |    ✅    | building-block-document.spec.ts                   |
| 13.27  | View field descriptions           | View field descriptions                                                     |    ✅    | building-block-document.spec.ts                   |
| 13.28  | Search/filter fields              | Search highlights matches and reports the match count                       |    ✅    | building-block-document.spec.ts                   |
| 13.29  | Save document config              | Save document configuration (edit and required-field changes)               |    ✅    | building-block-document.spec.ts                   |
| 13.29a | Reject unchanged document save    | Save disabled until the document is changed                                 |    ✅    | building-block-document.spec.ts                   |
| 13.29b | Reject invalid document JSON      | Parse error shown · Save disabled · document untouched                      |    ✅    | building-block-document.spec.ts                   |
| 13.29c | Block edits on finalized version  | Document readable but Save and required checkboxes disabled                 |    ✅    | building-block-document.spec.ts                   |

#### 13D · BB Processes

| #      | Function                     | Test Scenarios                                                                                | Coverage | Notes                                                                                                                                                                                                            |
|:-------|:-----------------------------|:----------------------------------------------------------------------------------------------|:--------:|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 13.30  | View processes list          | Name/Key/Status columns · List matches the API                                                 |    ✅    | building-block-processes.spec.ts                                                                                                                                                                                 |
| 13.31  | View process metadata        | View process name and key · Main-process and Draft status tags                                 |    ✅    | building-block-processes.spec.ts — creating a building block generates a main process definition whose key *and* name are those of the building block itself                                                        |
| 13.32  | Manage process definitions   | Upload a BPMN · Mark a process as main · Delete a process after confirming · Create from the empty diagram |    ✅    | building-block-processes.spec.ts — a process created from the empty diagram always lands under the fixed key `Process_1` with an empty Name cell, so rows are located by key                                        |
| 13.33  | View process diagram         | Row click opens the process in the BPMN modeler                                                |    ✅    | building-block-processes.spec.ts — the row navigates to `.../process-definition/{processDefinitionId}`; the building-block context omits the version dropdown and the Back button the case context shows            |
| 13.34  | Select process step          | Clicking a shape switches the properties panel to that element                                 |    ✅    | building-block-processes.spec.ts — selection is confirmed through the panel's ID entry; the panel *header* renders the element name and falls back to the id only while it is unnamed                              |
| 13.35  | View step properties         | Panel offers General / Process link / Documentation · ID and Name entries                      |    ✅    | building-block-processes.spec.ts — panel groups start collapsed and keep their entries in the DOM but hidden, so they must be expanded before they can be read                                                     |
| 13.36  | Configure step settings      | Rename a step through the properties panel                                                     |    ✅    | building-block-processes.spec.ts                                                                                                                                                                                 |
| 13.37  | Link steps to actions        | Panel's "Create process link" opens the wizard, which offers the available link types           |    ✅    | building-block-processes.spec.ts — inside a building block a start event may be linked to **Form / FormFlow / UI Component**; there is deliberately no "Building block" link type. Panel buttons carry `PROCESS_LINK_PANEL_TEST_IDS` |
| 13.38  | Save process config          | Saving deploys a new version of the definition, and the change survives a reload                |    ✅    | building-block-processes.spec.ts — saved as a *draft*: a non-draft save is validated first and, because the seeded diagram has an unlinked start event, waits on a "Process has warnings" confirmation instead of deploying |
| 13.38a | Reject upload without file   | Upload stays disabled until a BPMN file is selected; cancelling persists nothing                |    ✅    | building-block-processes.spec.ts (failure scenario)                                                                                                                                                              |
| 13.38b | Protect the only process     | Delete and "Make main process" are both disabled while one definition exists                    |    ✅    | building-block-processes.spec.ts (failure scenario) — a building block must keep exactly one main process                                                                                                          |
| 13.38c | Block edits on final version | Upload and Create are disabled on a finalized version                                          |    ✅    | building-block-processes.spec.ts (failure scenario) — uses a second, finalized building block so the shared one stays a draft and its processes can still be cleaned up                                             |

#### 13E · BB Plugin Integration

| #      | Function                       | Test Scenarios                                                                                     | Coverage | Notes                                                                                                                                                                                                                    |
|:-------|:-------------------------------|:----------------------------------------------------------------------------------------------------|:--------:|:---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 13.39  | View available plugins         | Service task lists the plugin definitions it can be linked to · List is a subset of the API          |    ✅    | building-block-plugins.spec.ts — a service task can only carry a plugin link, so the wizard skips the link type chooser. The UI drops definitions without a frontend plugin specification, so it lists 8 of the API's 12    |
| 13.40  | Select plugin for step         | Picking a plugin enables Next and reveals its actions · A call activity reaches it via the chooser   |    ✅    | building-block-plugins.spec.ts — the definitions offered are filtered by activity type: a service task gets 8, a user task only `portaaltaak`                                                                              |
| 13.41  | Configure plugin properties    | Action without properties is completable at once · Action with properties renders its form           |    ✅    | building-block-plugins.spec.ts                                                                                                                                                                                            |
| 13.42  | View plugin requirements       | Logo / name / description columns · Wizard step titles · Action description and required labels      |    ✅    | building-block-plugins.spec.ts — the step names plugin **definitions**, so the column reads "Plugin name" rather than "Configuration name"                                                                                 |
| 13.43  | Link action to plugin          | Complete swaps the panel to Edit/Unlink · Save persists the link · Reopening shows the stored action |    ✅    | building-block-plugins.spec.ts — the link lives in the modeler until the diagram is saved, and saving deploys a **new** definition, so the persisted link must be read with the id the save produced                        |
| 13.44  | Configure execution properties | Properties are filled, stored on the link, and prefilled when reopened                              |    ✅    | building-block-plugins.spec.ts — stored as `actionProperties`; the link carries `pluginConfigurationId: null` and `referenceType: BUILDING_BLOCK`, because the configuration is only bound when a case links the block      |
| 13.45  | View plugin warnings           | View plugin configuration warnings                                                                  |   `N/A`  | No warning UI exists inside a building block — the plugin dependency warning is raised on the **case** side, in the wizard's building block plugins step, and is covered by 6.33                                             |
| 13.45a | Reject incomplete action config | Complete stays disabled until *every* required property is filled, and again when one is cleared     |    ✅    | building-block-plugins.spec.ts (failure scenario)                                                                                                                                                                         |
| 13.45b | Block unsupported link type    | A user task offers `ui-component` but renders it disabled                                           |    ✅    | building-block-plugins.spec.ts (failure scenario) — see `UNSUPPORTED_PROCESS_LINK_TYPES_IN_BUILDING_BLOCK`                                                                                                                 |

#### 13F · BB References

| #      | Function                    | Test Scenarios                                                                                                  | Coverage | Notes                                                                                                                                              |
|:-------|:----------------------------|:----------------------------------------------------------------------------------------------------------------|:--------:|:---------------------------------------------------------------------------------------------------------------------------------------------------|
| 13.46  | View references             | Direct references only · "Go to" opens the referencing building block's process                                  |    ✅    | building-block-details-management-references/building-block-reference-update.spec.ts — the building-block process route takes the process definition id, not the key                             |
| 13.47  | Update references           | Opened from the building block list · Pick source building block and version · Draft chain selected by default · Opt in a finalized chain · Review lists drafts to create/modify and links to re-point · Confirm · Created and modified drafts · Remaining references |    ✅    | building-block-details-management-references/building-block-reference-update.spec.ts — chains are located by their exact top container key (`data-top-container`)                               |
| 13.47a | Refuse a self-calling target | A target with the key of the building block holding the link is not updatable and cannot be selected             |    ✅    | building-block-details-management-references/building-block-reference-update.spec.ts (failure scenario) — asserted on the `SELF_REFERENCE` reason code (`data-reason-code`), not on translated text |
| 13.47b | Reject an unprefixed input path | A required input mapped to a path without `doc:`/`case:` shows an inline error and blocks the Review step     |    ✅    | building-block-details-management-references/building-block-reference-update.spec.ts (failure scenario) — the target version adds a required document field |

---

### Feature 14 — Translation Management

#### 14A · Translations

| #    | Function                  | Test Scenarios                              | Coverage | Notes                                           |
|:-----|:--------------------------|:--------------------------------------------|:--------:|:------------------------------------------------|
| 14.1 | View translations table   | Table lists the configured translations     |    ✅    | translation-management.spec.ts — the dev app seeds **no** localizations, so `beforeAll` merges its own keys in via the API and `afterAll` writes the captured content back |
| 14.2 | View translation keys     | View translation keys column                |    ✅    | translation-management.spec.ts — row order follows the stored JSON object's key order, so rows are resolved by key, never by index |
| 14.3 | View language columns     | View language columns (English, Nederlands) |    ✅    | translation-management.spec.ts — titles render as `cds-label`s on the first row only |
| 14.4 | Add translation row       | Add translation row                         |    ✅    | translation-management.spec.ts                  |
| 14.5 | Enter translation key     | Enter translation key                       |    ✅    | translation-management.spec.ts                  |
| 14.6 | Enter English translation | Enter English translation                   |    ✅    | translation-management.spec.ts                  |
| 14.7 | Enter Dutch translation   | Enter Dutch (Nederlands) translation        |    ✅    | translation-management.spec.ts                  |
| 14.8 | Delete translation row    | Delete a row, then save to remove the translation |    ✅    | translation-management.spec.ts — deleting only removes the row from the form; the removal is persisted by the following save |

#### 14B · Save

| #      | Function                    | Test Scenarios                                                          | Coverage | Notes                                           |
|:-------|:----------------------------|:--------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 14.9   | Save translations           | Save without reloading; persisted value verified via the API               |    ✅    | translation-management.spec.ts — the modal's *optional* button is "Save" |
| 14.10  | Save and reload app         | Save and reload; the value survives the reload and is re-rendered          |    ✅    | translation-management.spec.ts — the modal's *confirm* button is "Save and reload"; the component calls `location.reload()` once the request resolves |
| 14.11  | View save confirmation      | Dialog shows its heading, body, and all three actions                      |    ✅    | translation-management.spec.ts                  |
| 14.12  | Cancel save operation       | Cancel dismisses the dialog, keeps the edit in the form, persists nothing   |    ✅    | translation-management.spec.ts                  |
| 14.12a | Reject unchanged save       | Save stays disabled while the table is pristine                            |    ✅    | translation-management.spec.ts (failure scenario) |
| 14.12b | Reject incomplete row       | Save stays disabled until *every* column of a row is filled                |    ✅    | translation-management.spec.ts (failure scenario) — the multi-input only counts a row as valid when no cell is empty |

---

### Feature 15 — IKO Management

#### 15A · IKO Server

| #     | Function                 | Test Scenarios                          | Coverage | Notes                                           |
|:------|:-------------------------|:----------------------------------------|:--------:|:------------------------------------------------|
| 15.1  | View IKO servers list    | View IKO servers list                   |    ✅    | iko-server.spec.ts                              |
| 15.2  | Configure IKO server     | Configure IKO server                    |    ✅    | iko-server.spec.ts                              |
| 15.3  | Enter server title       | Enter server title                      |    ✅    | iko-server.spec.ts                              |
| 15.4  | Auto-generate server key | Auto-generate server key                |    ✅    | iko-server.spec.ts                              |
| 15.5  | Enter IKO server URL     | Enter IKO server URL                    |    ✅    | iko-server.spec.ts                              |
| 15.6  | Save IKO server config   | Save IKO server configuration           |    ✅    | iko-server.spec.ts                              |
| 15.7  | Edit IKO server          | Edit IKO server                         |    ✅    | iko-server.spec.ts                              |
| 15.8  | Delete IKO server        | Delete IKO server                       |    ✅    | iko-server.spec.ts                              |
| 15.9  | View delete confirmation | View delete confirmation dialog         |    ✅    | iko-server.spec.ts                              |
| 15.10 | Import IKO definition    | Import IKO definition (ZIP, max 500 kb) |    ✅    | iko-server.spec.ts                              |
| 15.11 | Select file for import   | Select file for import                  |    ✅    | iko-server.spec.ts                              |
| 15.12 | Cancel import            | Cancel import                           |    ✅    | iko-server.spec.ts                              |

#### 15B · View Management

| #     | Function                     | Test Scenarios                     | Coverage | Notes                                           |
|:------|:-----------------------------|:-----------------------------------|:--------:|:------------------------------------------------|
| 15.13 | View IKO views list          | View IKO views list                |    ✅    | iko-view.spec.ts                                |
| 15.14 | Add view                     | Add view                           |    ✅    | iko-view.spec.ts                                |
| 15.15 | Enter view title             | Enter view title                   |    ✅    | iko-view.spec.ts                                |
| 15.16 | Auto-generate view key       | Auto-generate view key             |    ✅    | iko-view.spec.ts                                |
| 15.17 | Enter connector reference    | Enter connector reference          |    ✅    | iko-view.spec.ts                                |
| 15.18 | Enter connector instance ref | Enter connector instance reference |    ✅    | iko-view.spec.ts                                |
| 15.19 | Enter endpoint reference     | Enter endpoint reference           |    ✅    | iko-view.spec.ts                                |
| 15.20 | Add key value pairs          | Add key value pairs                |    ✅    | iko-view.spec.ts                                |
| 15.21 | Save view                    | Save view                          |    ✅    | iko-view.spec.ts                                |
| 15.22 | Edit view                    | Edit view                          |    ✅    | iko-view.spec.ts                                |
| 15.23 | Delete view                  | Delete view                        |    ✅    | iko-view.spec.ts                                |

#### 15C · Search Actions

| #     | Function                   | Test Scenarios             | Coverage | Notes                                           |
|:------|:---------------------------|:---------------------------|:--------:|:------------------------------------------------|
| 15.24 | View search actions tab    | View search actions tab    |    ✅    | iko-search-action.spec.ts                       |
| 15.25 | View search actions list   | View search actions list   |    ✅    | iko-search-action.spec.ts                       |
| 15.26 | Add search action          | Add search action          |    ✅    | iko-search-action.spec.ts                       |
| 15.27 | Enter search action title  | Enter search action title  |    ✅    | iko-search-action.spec.ts                       |
| 15.28 | Enter search action key    | Enter search action key    |    ✅    | iko-search-action.spec.ts                       |
| 15.29 | Delete search action       | Delete search action       |    ✅    | iko-search-action.spec.ts                       |
| 15.30 | View search action details | View search action details |    ✅    | iko-search-action.spec.ts                       |

#### 15D · Search Fields

| #     | Function                | Test Scenarios                                | Coverage | Notes                                           |
|:------|:------------------------|:----------------------------------------------|:--------:|:------------------------------------------------|
| 15.31 | View search fields list | View search fields list                       |    ✅    | iko-search-field.spec.ts                        |
| 15.32 | Add search field        | Add search field                              |    ✅    | iko-search-field.spec.ts                        |
| 15.33 | Enter field title       | Enter field title (e.g. `BSN`)                |    ✅    | iko-search-field.spec.ts                        |
| 15.34 | Enter field key         | Enter field key (e.g. `bsn`)                  |    ✅    | iko-search-field.spec.ts                        |
| 15.35 | Enter field path        | Enter field path (e.g. `burgerservicenummer`) |    ✅    | iko-search-field.spec.ts                        |
| 15.36 | Select data type        | Select data type dropdown (`Text`)            |    ✅    | iko-search-field.spec.ts                        |
| 15.37 | Select match type       | Select match type (`Exact`)                   |    ✅    | iko-search-field.spec.ts                        |
| 15.38 | Select field type       | Select field type (`Single`)                  |    ✅    | iko-search-field.spec.ts                        |
| 15.39 | Set field as required   | Set field as required (toggle)                |    ✅    | iko-search-field.spec.ts                        |
| 15.40 | Save search field       | Save search field                             |    ✅    | iko-search-field.spec.ts                        |
| 15.41 | Edit search field       | Edit search field                             |    ✅    | iko-search-field.spec.ts                        |
| 15.42 | Delete search field     | Delete search field                           |    ✅    | iko-search-field.spec.ts                        |

#### 15E · List Columns

| #     | Function                 | Test Scenarios                                        | Coverage | Notes                                           |
|:------|:-------------------------|:------------------------------------------------------|:--------:|:------------------------------------------------|
| 15.43 | View list tab            | View list tab                                         |    ✅    | iko-list-column.spec.ts                         |
| 15.44 | View list columns        | View list columns (Title, Key, Path, Display Type, …) |    ✅    | iko-list-column.spec.ts                         |
| 15.45 | Add column               | Add column                                            |    ✅    | iko-list-column.spec.ts                         |
| 15.46 | Enter column title       | Enter column title                                    |    ✅    | iko-list-column.spec.ts                         |
| 15.47 | Auto-generate column key | Auto-generate column key                              |    ✅    | iko-list-column.spec.ts                         |
| 15.48 | Enter column path        | Enter column path (e.g. `/basisgegevens/bsn`)         |    ✅    | iko-list-column.spec.ts                         |
| 15.49 | Toggle sorting enabled   | Toggle sorting enabled                                |    ✅    | iko-list-column.spec.ts                         |
| 15.50 | Select default sort      | Select default sort                                   |    ✅    | iko-list-column.spec.ts                         |
| 15.51 | Select display type      | Select display type (`hidden`, `Text`)                |    ✅    | iko-list-column.spec.ts                         |
| 15.52 | Save column              | Save column                                           |    ✅    | iko-list-column.spec.ts                         |
| 15.53 | Edit column              | Edit column                                           |    ✅    | iko-list-column.spec.ts                         |
| 15.54 | Reorder columns          | Reorder columns (drag handle)                         |    ✅    | iko-list-column.spec.ts                         |

#### 15F · Tabs

| #     | Function                | Test Scenarios                                        | Coverage | Notes                                           |
|:------|:------------------------|:------------------------------------------------------|:--------:|:------------------------------------------------|
| 15.55 | View tabs tab           | View tabs tab                                         |    ✅    | iko-tab.spec.ts                                 |
| 15.56 | View tabs list          | View tabs list (Key, Tab title, Tab type, Properties) |    ✅    | iko-tab.spec.ts                                 |
| 15.57 | Add tab                 | Add tab                                               |    ✅    | iko-tab.spec.ts                                 |
| 15.58 | Enter tab title         | Enter tab title                                       |    ✅    | iko-tab.spec.ts                                 |
| 15.59 | Auto-generate tab key   | Auto-generate tab key                                 |    ✅    | iko-tab.spec.ts                                 |
| 15.60 | Select tab type         | Select tab type dropdown                              |    ✅    | iko-tab.spec.ts                                 |
| 15.61 | Enter data profile name | Enter aggregated data profile name (optional)         |    ✅    | iko-tab.spec.ts                                 |
| 15.62 | Save tab                | Save tab                                              |    ✅    | iko-tab.spec.ts                                 |
| 15.63 | Edit tab                | Edit tab                                              |    ✅    | iko-tab.spec.ts                                 |
| 15.64 | Delete tab              | Delete tab                                            |    ✅    | iko-tab.spec.ts                                 |

#### 15G · IKO Widgets

| #     | Function                  | Test Scenarios                                                             | Coverage | Notes                                           |
|:------|:--------------------------|:---------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 15.65 | View widget details page  | View IKO widget details page                                               |    ✅    | iko-widget.spec.ts                              |
| 15.66 | View widgets list         | View widgets list                                                          |    ✅    | iko-widget.spec.ts                              |
| 15.67 | View widget properties    | View widget properties (Title, Type, Key, Width, Density, High contrast)   |    ✅    | iko-widget.spec.ts                              |
| 15.68 | Toggle visual/JSON editor | Toggle visual/JSON editor                                                  |    ✅    | iko-widget.spec.ts                              |
| 15.69 | Edit widgets JSON         | Edit widgets in JSON editor                                                |    ✅    | iko-widget.spec.ts                              |
| 15.70 | Add widget divider        | Add widget divider                                                         |    ✅    | iko-widget.spec.ts                              |
| 15.71 | Enter divider title       | Enter divider title (optional)                                             |    ✅    | iko-widget.spec.ts                              |
| 15.72 | Auto-generate divider key | Auto-generate divider key                                                  |    ✅    | iko-widget.spec.ts                              |
| 15.73 | Create widget             | Create widget                                                              |    ✅    | iko-widget.spec.ts                              |
| 15.74 | Choose widget type        | Choose widget type (Fields / Table / Interactive table / Collection / Map) |    ✅    | iko-widget.spec.ts (all 5 types created)        |
| 15.75 | Save widget configuration | Save widget configuration                                                  |    ✅    | iko-widget.spec.ts (create + edit + delete all) |

---

### Feature 16 — Choice Fields Management

| #    | Function                        | Test Scenarios                           | Coverage | Notes                                           |
|:-----|:--------------------------------|:-----------------------------------------|:--------:|:------------------------------------------------|
| 16.1 | Manage choice field definitions | Manage choice field definitions          |    ✅    | choice-field-management.spec.ts                 |
| 16.2 | Add/edit/delete choice options  | Add / edit / delete choice field options |    ✅    | choice-field-management.spec.ts                 |

---

### Feature 17 — Failed Notifications

| #    | Function                  | Test Scenarios            | Coverage | Notes                                           |
|:-----|:--------------------------|:--------------------------|:--------:|:------------------------------------------------|
| 17.1 | View failed notifications | View failed notifications |    ❌    |                                                 |
| 17.2 | Retry notification        | Retry failed notification |    ❌    |                                                 |
| 17.3 | Delete notification       | Delete notification       |    ❌    |                                                 |

---

### Feature 18 — Logs

| #     | Function              | Test Scenarios                                                                                   | Coverage | Notes                                           |
|:------|:----------------------|:--------------------------------------------------------------------------------------------------|:--------:|:------------------------------------------------|
| 18.1  | View application logs | List visible with entries · Timestamp/Log level/Message columns · Paginated · Row count matches the API · Open a row to see the details modal |    ✅    | logging.spec.ts — the page is read-only, so there is nothing to clean up. `/api/management/v1/logging` is a **POST** (only POST is granted to ADMIN); a GET on the same path returns 403 |
| 18.2  | Filter/search logs    | Filter by message text · Filter by log level · Clear restores the unfiltered list                  |    ✅    | logging.spec.ts — the panel has no submit button; it re-queries on change (debounced 500ms), so the page object waits on the response and the assertions poll. The level dropdown is a **minimum** level, not an exact match (`LoggingEventService` uses `byMinimumLevel`), so selecting WARN legitimately still lists ERROR rows |
| 18.2a | Handle no matches     | A filter matching nothing empties the list and shows the no-results state, which clears back       |    ✅    | logging.spec.ts (failure scenario) — the empty state is a `<tr data-test-id="carbonListNoResults">` inside the same `tbody`, so use `CarbonList.rows`, which excludes it |

---

### Feature 19 — Case Migration *(Beta)*

| #    | Function              | Test Scenarios                 | Coverage | Notes                                           |
|:-----|:----------------------|:-------------------------------|:--------:|:------------------------------------------------|
| 19.1 | Migrate cases         | Migrate cases between versions |    ❌    |                                                 |
| 19.2 | View migration status | View migration status          |    ❌    |                                                 |

---

### Feature 20 — Process Migration

| #    | Function                  | Test Scenarios            | Coverage | Notes                                           |
|:-----|:--------------------------|:--------------------------|:--------:|:------------------------------------------------|
| 20.1 | Migrate process instances | Migrate process instances |    ❌    |                                                 |
| 20.2 | View migration status     | View migration status     |    ❌    |                                                 |

---

## 📈 Coverage Summary

| Metric                   |  Count  |
|:-------------------------|:-------:|
| Total Features           |   20    |
| Total Functions          |   432   |
| ✅ Covered by Playwright |   414   |
| ❌ Not covered           |   11    |
| ⏳ In progress           |    1    |
| `N/A` Not applicable     |    6    |
| **Coverage %**           | **95.8%** |
