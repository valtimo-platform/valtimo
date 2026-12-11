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

import {BehaviorSubject, of, take, throwError} from 'rxjs';
import {GlobalNotificationService} from '@valtimo/shared';
import {DocumentenApiRelatedFile} from '../../models';
import {DocumentenApiDocumentService} from '../../services';
import {CaseDetailTabDocumentenApiDocumentsComponent} from './documenten-api-documents.component';

describe('CaseDetailTabDocumentenApiDocumentsComponent - upload new version', () => {
  const MAX_FILE_SIZE_MB = 5;
  const existingDocument = {
    fileId: 'file-1',
    pluginConfigurationId: 'plugin-1',
    bestandsnaam: 'besluit.pdf',
    status: 'in_bewerking',
  } as DocumentenApiRelatedFile;

  let component: CaseDetailTabDocumentenApiDocumentsComponent;
  let documentService: jasmine.SpyObj<DocumentenApiDocumentService>;
  let notificationService: jasmine.SpyObj<GlobalNotificationService>;
  let fileInputClick: jasmine.Spy;

  const createFile = (name: string, sizeInBytes: number): File =>
    new File([new Uint8Array(sizeInBytes)], name, {type: 'application/pdf'});

  const selectFile = (file: File | null): void => {
    const input = {files: file ? [file] : [], value: 'C:\\fakepath\\file'};
    component.onNewVersionFileSelected({target: input} as unknown as Event);
  };

  const actionDisabled$ = (file: DocumentenApiRelatedFile) =>
    component.actionItems
      .find(item => item.label === 'document.uploadNewVersion')
      .disabled$(file)
      .pipe(take(1));

  beforeEach(() => {
    documentService = jasmine.createSpyObj('DocumentenApiDocumentService', ['uploadNewVersion']);
    notificationService = jasmine.createSpyObj('GlobalNotificationService', ['showToast']);
    fileInputClick = jasmine.createSpy('click');

    component = new CaseDetailTabDocumentenApiDocumentsComponent(
      {
        config: {valtimoApi: {endpointUri: '/api/'}, caseFileSizeUploadLimitMB: MAX_FILE_SIZE_MB},
        getFeatureToggleObservable: () => of(false),
      } as any,
      {} as any,
      documentService as any,
      {} as any,
      {} as any,
      {} as any,
      {} as any,
      notificationService as any,
      {register: () => {}, registerAll: () => {}} as any,
      {} as any,
      {params: of({documentId: 'case-1', caseDefinitionKey: 'bezwaar'})} as any,
      {} as any,
      {instant: (key: string, params?: object) => `${key} ${JSON.stringify(params ?? {})}`} as any,
      {} as any,
      {} as any,
      null
    );
    component.newVersionInput = {nativeElement: {click: fileInputClick}};
    spyOn(component, 'refetchDocuments');
  });

  it('opens the file chooser for the chosen document', () => {
    component.onUploadNewVersionActionClick(existingDocument);

    expect(fileInputClick).toHaveBeenCalled();
  });

  it('asks for confirmation naming the current and the new file', () => {
    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(createFile('besluit-v2.pdf', 10));

    expect(component.showNewVersionModal$.getValue()).toBeTrue();
    expect(component.newVersionModalContent()).toContain('besluit-v2.pdf');
    expect(component.newVersionModalContent()).toContain('besluit.pdf');
  });

  it('does nothing when the file chooser is closed without a file', () => {
    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(null);

    expect(component.showNewVersionModal$.getValue()).toBeFalse();
    expect(notificationService.showToast).not.toHaveBeenCalled();
  });

  it('rejects a file over the size limit without asking for confirmation', () => {
    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(createFile('huge.pdf', MAX_FILE_SIZE_MB * 1024 * 1024 + 1));

    expect(notificationService.showToast).toHaveBeenCalledWith(
      jasmine.objectContaining({type: 'error'})
    );
    expect(component.showNewVersionModal$.getValue()).toBeFalse();

    component.onNewVersionConfirm();
    expect(documentService.uploadNewVersion).not.toHaveBeenCalled();
  });

  it('accepts a file of exactly the size limit', () => {
    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(createFile('limit.pdf', MAX_FILE_SIZE_MB * 1024 * 1024));

    expect(notificationService.showToast).not.toHaveBeenCalled();
    expect(component.showNewVersionModal$.getValue()).toBeTrue();
  });

  it('uploads the new version for the chosen document and refreshes the list', () => {
    const newFile = createFile('besluit-v2.pdf', 10);
    documentService.uploadNewVersion.and.returnValue(of({...existingDocument, versie: 2}));

    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(newFile);
    component.onNewVersionConfirm();

    expect(documentService.uploadNewVersion).toHaveBeenCalledOnceWith(
      existingDocument,
      newFile,
      'case-1'
    );
    expect(component.refetchDocuments).toHaveBeenCalled();
  });

  it('stops loading and keeps the list when the upload fails', () => {
    documentService.uploadNewVersion.and.returnValue(throwError(() => ({status: 409})));

    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(createFile('besluit-v2.pdf', 10));
    component.onNewVersionConfirm();

    expect(component.refetchDocuments).not.toHaveBeenCalled();
    expect((component as any)._itemsLoading$.getValue()).toBeFalse();
  });

  it('does not upload after the confirmation was cancelled', () => {
    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(createFile('besluit-v2.pdf', 10));
    component.onNewVersionCancel();
    component.onNewVersionConfirm();

    expect(documentService.uploadNewVersion).not.toHaveBeenCalled();
  });

  it('uploads only once when confirm is triggered twice', () => {
    documentService.uploadNewVersion.and.returnValue(of(existingDocument));

    component.onUploadNewVersionActionClick(existingDocument);
    selectFile(createFile('besluit-v2.pdf', 10));
    component.onNewVersionConfirm();
    component.onNewVersionConfirm();

    expect(documentService.uploadNewVersion).toHaveBeenCalledTimes(1);
  });

  describe('action availability', () => {
    const definitiveDocument = {...existingDocument, fileId: 'file-2', status: 'definitief'};

    const setState = (canModify: boolean, supportsUpdatingDefinitiveDocument: boolean | null) => {
      component.filePermissions$.next({
        [existingDocument.fileId]: {canView: true, canModify, canDelete: true},
        [definitiveDocument.fileId]: {canView: true, canModify, canDelete: true},
      });
      (component.supportedDocumentenApiFeatures$ as BehaviorSubject<any>).next(
        supportsUpdatingDefinitiveDocument === null ? null : {supportsUpdatingDefinitiveDocument}
      );
    };

    it('is enabled for a document in editing', done => {
      setState(true, false);
      actionDisabled$(existingDocument).subscribe(disabled => {
        expect(disabled).toBeFalse();
        done();
      });
    });

    it('is disabled without modify permission', done => {
      setState(false, true);
      actionDisabled$(existingDocument).subscribe(disabled => {
        expect(disabled).toBeTrue();
        done();
      });
    });

    it('is disabled for a definitief document when the API version cannot update it', done => {
      setState(true, false);
      actionDisabled$(definitiveDocument).subscribe(disabled => {
        expect(disabled).toBeTrue();
        done();
      });
    });

    it('is enabled for a definitief document when the API version can update it', done => {
      setState(true, true);
      actionDisabled$(definitiveDocument).subscribe(disabled => {
        expect(disabled).toBeFalse();
        done();
      });
    });

    it('does not fail for a definitief document before the API features are loaded', done => {
      setState(true, null);
      actionDisabled$(definitiveDocument).subscribe({
        next: disabled => {
          expect(disabled).toBeTrue();
          done();
        },
        error: error => done.fail(error),
      });
    });
  });
});
