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

import {BehaviorSubject, firstValueFrom, of} from 'rxjs';
import {GroupListColumnsComponent} from './group-list-columns.component';

describe('GroupListColumnsComponent', () => {
  const create = (columns: any[]): GroupListColumnsComponent => {
    const translateService = {stream: () => of(''), instant: (key: string) => key};
    const component = new GroupListColumnsComponent(
      {group$: new BehaviorSubject(null), currentGroup: {key: 'g'}} as any,
      {} as any,
      translateService as any,
      {} as any,
      {registerAll: () => {}} as any
    );
    (component as any)._columns$.next(columns);
    return component;
  };

  it('shows the translated display type of a column', async () => {
    const component = create([{key: 'a', displayType: {type: 'date'}, sortable: true}]);

    const rows = await firstValueFrom(component.filteredColumns$);

    expect(rows[0].displayTypeText).toBe('listColumnDisplayType.date');
  });
});
