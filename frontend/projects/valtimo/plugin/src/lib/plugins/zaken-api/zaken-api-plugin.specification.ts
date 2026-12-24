/*
 * Copyright 2015-2025 Ritense BV, the Netherlands.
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

import {PluginSpecification} from '../../models';
import {ZAKEN_API_PLUGIN_LOGO_BASE64} from './assets';
import {LinkDocumentToZaakConfigurationComponent} from './components/link-document-to-zaak/link-document-to-zaak-configuration.component';
import {ZakenApiConfigurationComponent} from './components/zaken-api-configuration/zaken-api-configuration.component';
import {LinkUploadedDocumentToZaakConfigurationComponent} from './components/link-uploaded-document-to-zaak/link-uploaded-document-to-zaak-configuration.component';
import {SetZaakStatusConfigurationComponent} from './components/set-zaak-status/set-zaak-status-configuration.component';
import {CreateZaakResultaatConfigurationComponent} from './components/create-zaak-resultaat/create-zaak-resultaat-configuration.component';
import {CreateNatuurlijkPersoonZaakRolComponent} from './components/create-natuurlijk-persoon-zaak-rol/create-natuurlijk-persoon-zaak-rol.component';
import {CreateNietNatuurlijkPersoonZaakRolComponent} from './components/create-niet-natuurlijk-persoon-zaak-rol/create-niet-natuurlijk-persoon-zaak-rol.component';
import {CreateOrganisatorischeEenheidZaakRolComponent} from './components/create-organisatorische-eenheid-zaak-rol/create-organisatorische-eenheid-zaak-rol.component';
import {CreateMedewerkerZaakRolComponent} from './components/create-medewerker-zaak-rol/create-medewerker-zaak-rol.component';
import {CreateVestigingZaakRolComponent} from './components/create-vestiging-zaak-rol/create-vestiging-zaak-rol.component';
import {DeleteZaakRolComponent} from './components/delete-zaak-rol/delete-zaak-rol.component';
import {CreateZaakConfigurationComponent} from './components/create-zaak/create-zaak-configuration.component';
import {PatchZaakConfigurationComponent} from './components/patch-zaak/patch-zaak-configuration.component';
import {SetZaakopschortingComponent} from './components/set-zaakopschorting/set-zaakopschorting.component';
import {StartHersteltermijnConfigurationComponent} from './components/start-hersteltermijn/start-hersteltermijn-configuration.component';
import {EndHersteltermijnComponent} from './components/end-hersteltermijn/end-hersteltermijn.component';
import {CreateZaakeigenschapComponent} from './components/create-zaakeigenschap/create-zaakeigenschap.component';
import {UpdateZaakeigenschapComponent} from './components/update-zaakeigenschap/update-zaakeigenschap.component';
import {DeleteZaakeigenschapComponent} from './components/delete-zaakeigenschap/delete-zaakeigenschap.component';
import {CreateZaakObjectConfigurationComponent} from './components/create-zaak-object/create-zaak-object-configuration.component';
import {RelateerZakenComponent} from './components/relateer-zaken/relateer-zaken.component';
import {GetZaakbesluitenConfigurationComponent} from './components/get-zaakbesluiten/get-zaakbesluiten-configuration.component';
import {GetZaakInformatieobjectenComponent} from './components/get-zaak-informatieobjecten/get-zaak-informatieobjecten.component';
import {CreateZaakNotitieConfigurationComponent} from './components/create-zaaknotitie/create-zaaknotitie-configuration.component';
import {PatchZaakNotitieConfigurationComponent} from './components/patch-zaaknotitie/patch-zaaknotitie-configuration.component';
import {DeleteZaakResultatenConfigurationComponent} from './components/delete-zaak-resultaten/delete-zaak-resultaten-configuration.component';
import {SetZaakSubstatusConfigurationComponent} from './components/set-zaak-substatus/set-zaak-substatus-configuration.component';

const zakenApiPluginSpecification: PluginSpecification = {
  pluginId: 'zakenapi',
  pluginConfigurationComponent: ZakenApiConfigurationComponent,
  pluginLogoBase64: ZAKEN_API_PLUGIN_LOGO_BASE64,
  functionConfigurationComponents: {
    'link-document-to-zaak': LinkDocumentToZaakConfigurationComponent,
    'link-uploaded-document-to-zaak': LinkUploadedDocumentToZaakConfigurationComponent,
    'get-zaak-informatieobjecten': GetZaakInformatieobjectenComponent,
    'set-zaakstatus': SetZaakStatusConfigurationComponent,
    'create-zaakresultaat': CreateZaakResultaatConfigurationComponent,
    'delete-zaakresultaten': DeleteZaakResultatenConfigurationComponent,
    'create-zaak': CreateZaakConfigurationComponent,
    'patch-zaak': PatchZaakConfigurationComponent,
    'create-natuurlijk-persoon-zaak-rol': CreateNatuurlijkPersoonZaakRolComponent,
    'create-niet-natuurlijk-persoon-zaak-rol': CreateNietNatuurlijkPersoonZaakRolComponent,
    'create-medewerker-zaak-rol': CreateMedewerkerZaakRolComponent,
    'create-organisatorische-eenheid-zaak-rol': CreateOrganisatorischeEenheidZaakRolComponent,
    'create-vestiging-zaak-rol': CreateVestigingZaakRolComponent,
    'delete-zaak-rol': DeleteZaakRolComponent,
    'set-zaakopschorting': SetZaakopschortingComponent,
    'start-hersteltermijn': StartHersteltermijnConfigurationComponent,
    'end-hersteltermijn': EndHersteltermijnComponent,
    'create-zaakeigenschap': CreateZaakeigenschapComponent,
    'update-zaakeigenschap': UpdateZaakeigenschapComponent,
    'delete-zaakeigenschap': DeleteZaakeigenschapComponent,
    'create-zaak-object': CreateZaakObjectConfigurationComponent,
    'relateer-zaken': RelateerZakenComponent,
    'get-zaakbesluiten': GetZaakbesluitenConfigurationComponent,
    'create-zaaknotitie': CreateZaakNotitieConfigurationComponent,
    'patch-zaaknotitie': PatchZaakNotitieConfigurationComponent,
    'set-zaak-substatus': SetZaakSubstatusConfigurationComponent,
  },
  pluginTranslations: {
    nl: {
      title: 'Zaken API',
      url: 'Zaken API URL',
      urlTooltip:
        'In dit veld moet de verwijzing komen naar de REST API van Open Zaak. Deze URL moet dus eindigen op /zaken/api/v1/',
      description:
        'De API ondersteunt het opslaan en het naar andere applicaties ontsluiten van gegevens over alle gemeentelijke zaken, van elk type.',
      'link-document-to-zaak': 'Document aan zaak koppelen',
      'link-uploaded-document-to-zaak': 'Geüpload document aan zaak koppelen',
      linkUploadedDocumentToZaakMessage:
        'Het koppelen van een geüpload document aan een zaak heeft geen configuratie nodig.',
      configurationTitle: 'Configuratienaam',
      configurationTitleTooltip:
        'Onder deze naam zal de plugin te herkennen zijn in de rest van de applicatie',
      documentUrl: 'URL naar het document',
      documentUrlTooltip:
        "Dit veld ondersteunt URL's en procesvariabelen. Gebruik pv:variable om een procesvariabele uit te lezen",
      titel: 'Documenttitel',
      titelTooltip:
        '(Optioneel) Vult het titelveld in de metadata van de koppeling tussen de zaak en het document',
      beschrijving: 'Documentbeschrijving',
      beschrijvingTooltip:
        '(Optioneel) Vult het beschrijvingsveld in de metadata van de koppeling tussen de zaak en het document',
      vernietigingsdatum: 'Vernietigingsdatum',
      vernietigingsdatumTooltip:
        '(Optioneel) De datum waarop het document van de zaak verwijderd moet worden. Dit veld ondersteunt datum/tijd in ISO 8601-formaat en procesvariabelen.',
      documentStatusUrl: 'Status-URL',
      documentStatusUrlTooltip:
        "(Optioneel) De referentie naar de bij de zaak behorende status waarvoor het document relevant is (geweest). Dit veld ondersteunt URL's en procesvariabelen.",
      authenticationPluginConfiguration: 'Configuratie authenticatieplugin',
      authenticationPluginConfigurationTooltip:
        'Selecteer de plugin die de authenticatie kan afhandelen. Als het selectievak leeg blijft, moet de authenticatieplugin (bv. OpenZaak) eerst worden aangemaakt',
      linkDocumentInformation:
        'Deze actie koppelt een document uit de Documenten API aan de zaak die bij het dossier hoort.',
      'create-zaak': 'Zaak aanmaken',
      'create-zaak-object': 'Zaakobject aanmaken',
      createZaakInformation:
        'Deze actie maakt een zaak aan in de Zaken API en koppelt de nieuwe zaak aan het dossier.',
      rsin: 'RSIN',
      rsinTooltip: 'Rechtspersonen en Samenwerkingsverbanden Informatienummer',
      verlengingsduur: 'Aantal dagen dat de einddatum wordt verlengd (in cijfers)',
      toelichtingVerlenging: 'Reden voor verlenging',
      toelichtingOpschorting: 'Reden voor opschorting',
      zaakType: 'Zaaktype',
      zaakTypeUrl: 'Zaaktype-URL',
      zaakTypeTooltip: 'In dit veld moet de verwijzing komen naar het zaaktype.',
      zaakTypeSelectTooltip:
        'In dit veld moet de verwijzing komen naar het zaaktype. Als er slechts één zaaktype beschikbaar is, wordt dit standaard geselecteerd.',
      inputTypeZaakTypeToggle: 'Invoertype Zaaktype-URL',
      now: 'Huidige datum/tijd gebruiken',
      text: 'Tekst',
      selection: 'Selectie',
      datetime: 'Datum/tijd',
      'create-natuurlijk-persoon-zaak-rol': 'Zaakrol aanmaken - Natuurlijk persoon',
      'create-niet-natuurlijk-persoon-zaak-rol': 'Zaakrol aanmaken - Niet-natuurlijk persoon',
      'create-medewerker-zaak-rol': 'Zaakrol aanmaken - Medewerker',
      'create-organisatorische-eenheid-zaak-rol': 'Zaakrol aanmaken - Organisatorische eenheid',
      'create-vestiging-zaak-rol': 'Zaakrol aanmaken - Vestiging',
      'delete-zaak-rol': 'Zaakrol verwijderen',
      'set-zaakopschorting': 'Zaak opschorten',
      'start-hersteltermijn': 'Hersteltermijn starten',
      startHersteltermijnInformation:
        'Deze actie start een hersteltermijn voor de zaak die aan dit proces is gekoppeld.',
      maxDurationInDays: 'Maximale duur in dagen',
      maxDurationInDaysTooltip:
        'De ingevoerde waarde is de maximale duur van de hersteltermijn in dagen.',
      'end-hersteltermijn': 'Hersteltermijn beëindigen',
      endHersteltermijnInformation: 'Beëindigt de momenteel lopende hersteltermijn van de Zaak',
      'create-zaakeigenschap': 'Zaakeigenschap aanmaken',
      'update-zaakeigenschap': 'Zaakeigenschap bijwerken',
      'delete-zaakeigenschap': 'Zaakeigenschap verwijderen',
      eigenschapUrl: 'Eigenschap-URL',
      eigenschapUrlTooltip: 'URL-referentie naar de eigenschap.',
      eigenschapValue: 'Eigenschapswaarde',
      eigenschapValueTooltip: 'De waarde van de zaakeigenschap',
      eigenschapUrlSelect: 'Eigenschap',
      eigenschapUrlSelectTooltip: 'Selecteer een eigenschap.',
      inputTypeEigenschapToggle: 'Invoertype eigenschap-URL',
      caseDefinitionTooltipEigenschap:
        'Selecteer de dossierdefinitie waarvan je een eigenschap wilt selecteren. Als er slechts één eigenschap beschikbaar is, wordt deze standaard geselecteerd.',
      roltypeUrl: 'Roltype-URL',
      rolToelichting: 'Roltoelichting',
      inpBsn: 'Initiator BSN',
      anpIdentificatie: 'Identificatie ander natuurlijk persoon',
      annIdentificatie: 'Identificatie ander niet-natuurlijk persoon',
      annIdentificatieTooltip:
        'Het door de gemeente uitgegeven unieke nummer voor een ander niet-natuurlijk persoon (annIdentificatie). (Max. 17 tekens)',
      inpA_nummer: 'Administratienummer persoon',
      innNnpId: 'Nummer niet-natuurlijk persoon',
      innNnpIdTooltip:
        'Het door een kamer toegekend uniek nummer voor de ingeschreven niet-natuurlijk persoon (innNnpId). (Max. 9 tekens)',
      roltypeUrlTooltip: 'URL naar een roltype binnen het Zaaktype van een Zaak',
      rolToelichtingTooltip: 'Omschrijving van de aard van de rol',
      inpBsnTooltip: 'Het burgerservicenummer van de initiator (Numeriek, max 9 tekens)',
      anpIdentificatieTooltip:
        'Het door de gemeente uitgegeven unieke nummer voor een ander natuurlijk persoon. (Max. 17 tekens)',
      inpA_nummerTooltip:
        'Het administratienummer van de persoon, bedoeld in de Wet BRP. (Numeriek, max. 10 tekens)',
      'set-zaakstatus': 'Zaakstatus aanmaken',
      statustypeUrl: 'Zaakstatustype-URL',
      statustypeUrlTooltip: 'URL-referentie naar het statustype.',
      datumStatusGezet: 'Datum status gezet.',
      datumStatusGezetTooltip: 'Datum/tijd-waarde van de zaakstatus.',
      datumStatusGezetInvalidText: 'Datum en tijd mogen niet in de toekomst liggen.',
      statustoelichting: 'Toelichting zaakstatus',
      statustoelichtingTooltip:
        'Een, voor de initiator van de zaak relevante, toelichting op de status van een zaak.',
      'create-zaakresultaat': 'Zaakresultaat aanmaken',
      'delete-zaakresultaten': 'Zaakresultaten verwijderen',
      deleteZaakResultatenMessage: 'Zaakresultaten verwijderen heeft geen configuratie nodig.',
      resultaattypeUrl: 'Zaakresultaattype-URL',
      resultaattypeUrlTooltip: 'URL-referentie naar het resultaattype.',
      resultaattoelichting: 'Toelichting zaakresultaat',
      resultaattoelichtingTooltip: 'Een toelichting op wat het resultaat van de zaak inhoudt.',
      caseDefinition: 'Dossierdefinitie',
      caseDefinitionTooltip:
        'Selecteer de dossierdefinitie waarvan je een zaakstatustype wilt selecteren. Als er slechts één statustype beschikbaar is, wordt dit standaard geselecteerd.',
      caseDefinitionTooltipResultaat:
        'Selecteer de dossierdefinitie waarvan je een zaakresultaattype wilt selecteren. Als er slechts één resultaattype beschikbaar is, wordt dit standaard geselecteerd.',
      statustypeUrlSelect: 'Zaakstatus',
      statustypeUrlSelectTooltip: 'Selecteer het statustype.',
      resultaattypeUrlSelect: 'Zaakresultaat',
      resultaattypeUrlSelectTooltip: 'Selecteer het resultaattype.',
      inputTypeZaakStatusToggle: 'Invoertype Zaakstatus-URL',
      inputDatumStatusGezetToggle: 'Invoertype datum status gezet',
      inputTypeZaakResultaatToggle: 'Invoertype Zaakresultaat-URL',
      addZaakProperty: 'Nieuwe eigenschap toevoegen',
      'relateer-zaken': 'Zaken relateren',
      teRelaterenZaakUri: 'URL naar de te relateren zaak',
      aardRelatie: 'Aard van de relatie',
      'option-vervolg': 'De andere zaak gaf aanleiding tot het starten van de onderhanden zaak.',
      'option-onderwerp':
        'De andere zaak is relevant voor cq. is onderwerp van de onderhanden zaak.',
      'option-bijdrage':
        'Aan het bereiken van de uitkomst van de andere zaak levert de onderhanden zaak een bijdrage.',
      identificatie: 'Identificatie',
      identificatieMedewerkerTooltip:
        'Een korte unieke aanduiding van de medewerker. (Max. 24 tekens)',
      identificatieOrganisatorischeEenheidTooltip:
        'Een korte identificatie van de organisatorische eenheid. (Max. 24 tekens)',
      voorletters: 'Voorletters',
      voorlettersTooltip:
        'De verzameling letters die gevormd wordt door de eerste letter van alle in volgorde voorkomende voornamen. (Max. 20 tekens)',
      achternaam: 'Achternaam',
      achternaamTooltip:
        'De achternaam zoals de medewerker die in het dagelijkse verkeer gebruikt. (Max. 200 tekens)',
      voorvoegselAchternaam: 'Voorvoegsel achternaam',
      voorvoegselAchternaamTooltip:
        'Deel van de geslachtsnaam dat voorkomt in Tabel 36 (GBA), voorvoegseltabel, en door een spatie van de geslachtsnaam is gescheiden. (Max. 10 tekens)',
      afwijkendeNaamBetrokkene: 'Afwijkende naam betrokkene',
      afwijkendeNaamBetrokkeneTooltip:
        'De naam van de betrokkene waaronder deze in relatie tot de zaak aangesproken wil worden. (Max. 625 tekens)',
      indicatieMachtiging: 'Indicatie machtiging',
      indicatieMachtigingTooltip: 'Het type machtiging.',
      nvt: 'N.v.t.',
      gemachtigde: 'Gemachtigde',
      machtiginggever: 'Machtiginggever',
      naam: 'Naam',
      naamTooltip: 'De feitelijke naam van de organisatorische eenheid.',
      isGehuisvestIn: 'Is gehuisvest in',
      isGehuisvestInTooltip:
        'Locatie waar de organisatorische eenheid gehuisvest is. (Max. 24 tekens)',
      handelsnaam: 'Handelsnaam',
      handelsnaamTooltip: 'De naam van de vestiging waaronder gehandeld wordt. (Max. 625 tekens)',
      kvkNummer: 'KVK-nummer',
      kvkNummerTooltip: 'Een uniek nummer toegekend door de Kamer van Koophandel. (Max. 8 tekens)',
      vestigingsNummer: 'Vestigingsnummer',
      vestigingsNummerTooltip: 'Een korte unieke aanduiding van de vestiging. (Max. 24 tekens)',
      'get-zaakbesluiten': 'Zaakbesluiten ophalen',
      'patch-zaak': 'Zaak bijwerken',
      patchZaakInformation:
        'Deze actie maakt het mogelijk eigenschappen van de Zaak in de Zaken API gekoppeld aan het dossier bij te werken.',
      addPatchZaakProperty: 'Eigenschap toevoegen',
      dateformatTooltip:
        'Een datum in het formaat yyyy-mm-dd. Kan ook een verwijzing zijn naar het document of proces, bijvoorbeeld doc:customer/startDatum of pv:startDatum',
      omschrijving: 'Omschrijving',
      explanation: 'Toelichting',
      startDate: 'Startdatum',
      plannedEndDate: 'Geplande einddatum',
      finalDeliveryDate: 'Laatste opleveringsdatum',
      publicationDate: 'Publicatiedatum',
      communicationChannel: 'Communicatiekanaal (URL)',
      communicationChannelName: 'Naam communicatiekanaal',
      paymentIndication: 'Betalingsindicatie',
      lastPaymentDate: 'Laatste betaaldatum',
      caseGeometry: 'Zaakgeometrie',
      caseGeometryType: 'Type zaakgeometrie',
      caseGeometryCoordinates: 'Coördinaten zaakgeometrie',
      caseGeometryCoordinatesTooltip: 'Lijst van punten, bv. [0.0, 1.0]',
      mainCase: 'Hoofdzaak',
      archiveActionDate: 'Archiefactiedatum',
      startDateRetentionPeriod: 'Startdatum bewaartermijn',
      identification: 'Identificatie (zaak)',
      registrationDate: 'Registratiedatum',
      confidentiality: 'Vertrouwelijkheid',
      productsAndServices: 'Producten of diensten (JSON)',
      selectionListClass: 'Selectielijstklasse',
      verlenging: 'Verlenging',
      extensionReason: 'Verlengingsreden',
      extensionDuration: 'Verlengingsduur',
      opschorting: 'Opschorting',
      suspensionIndication: 'Indicatie opschorting',
      suspensionReason: 'Reden opschorting',
      relevantOtherCases: 'Relevante andere zaken (JSON)',
      relatedCases: 'Gerelateerde zaken (JSON)',
      characteristics: 'Kenmerken (JSON)',
      archiveNomination: 'Archiefnominatie',
      archiveStatus: 'Archiefstatus',
      commissioningOrganisation: 'Opdrachtgevende organisatie',
      processObjectCategory: 'Procesobjectaard',
      processObject: 'Procesobject',
      processObjectDateAttribute: 'Datumkenmerk procesobject',
      processObjectIdentification: 'Identificatie procesobject',
      processObjectObjectType: 'Objecttype procesobject',
      processObjectRegistration: 'Registratie procesobject',
      lastOpenedDate: 'Datum laatst geopend',
      zaakObjectObjectUrl: 'Object-URL',
      zaakObjectObjectUrlTooltip: 'URL-referentie naar de resource die het OBJECT beschrijft.',
      objectType: 'Objecttype',
      objectTypeTooltip:
        'Beschrijft het type OBJECT gerelateerd aan de ZAAK. Als er geen passend type is, dan moet het type worden opgegeven onder objectTypeOverige.',
      relatieomschrijving: 'Relatieomschrijving',
      relatieomschrijvingTooltip: 'Omschrijving van de betrekking tussen de ZAAK en het OBJECT.',
      zakelijkRechtIdentificatie: 'Identificatie zakelijk recht',
      zakelijkRechtIdentificatieTooltip: 'De unieke identificatie van het OBJECT',
      zakelijkRechtAvgAard: 'AVG-aard zakelijk recht',
      zakelijkRechtAvgAardTooltip: 'Aanduiding voor de aard van het recht',
      objectTypeOverige: 'Objecttype overige',
      objectTypeOverigeTooltip:
        'Beschrijft het type OBJECT als objectType de waarde "overige" heeft.',
      objectTypeOverigeDefinitie: 'Definitie objecttype overige',
      objectTypeOverigeDefinitieUrl: 'URL',
      objectTypeOverigeDefinitieUrlTooltip:
        'URL-referentie naar de resource van het objecttype in een API. Deze resource moet de JSON-schema-definitie van het objecttype bevatten.',
      objectTypeOverigeDefinitieSchema: 'Schema',
      objectTypeOverigeDefinitieSchemaTooltip:
        'Een geldige jq-expressie. Deze wordt gecombineerd met de resource uit het url-attribuut om het schema van het objecttype uit te lezen. Bijvoorbeeld: .jsonSchema.',
      objectTypeOverigeDefinitieObjectData: 'Objectgegevens',
      objectTypeOverigeDefinitieObjectDataTooltip:
        'Een geldige jq-expressie. Deze wordt gecombineerd met de JSON-data uit de OBJECT-URL om de objectgegevens uit te lezen en de vorm van de gegevens tegen het schema te valideren. Bijvoorbeeld: .record.data.',
      objectIdentificatie: 'Objectidentificatie',
      'get-zaak-informatieobjecten': 'Zaakinformatieobjecten ophalen',
      resultProcessVariable: 'Procesvariabele voor resultaat',
      resultProcessVariableTooltip:
        'De naam van de procesvariabele waarin het resultaat wordt opgeslagen.',
      rolUuid: 'Rol-UUID',
      rolUuidTooltip: 'De UUID van de rol',
      createZaakrolNietNatuurlijkPersoonIdentifierFieldsInformation:
        'Minimaal &eacute;&eacute;n van de volgende velden moet worden ingevuld als identificatie voor de niet-natuurlijke persoon:<br/>- Nummer niet-natuurlijk persoon<br/>- Identificatie ander niet-natuurlijk persoon<br/>- KVK-nummer<br/>- Vestigingsnummer',
      'create-zaaknotitie': 'Zaak-notitie aanmaken',
      createZaakNotitieInformation:
        'Deze actie maakt het mogelijk een Zaak-notitie aan de Zaak in de Zaken API toe te voegen.',
      'patch-zaaknotitie': 'Zaak-notitie bijwerken',
      patchZaakNotitieInformation:
        'Deze actie maakt het mogelijk eigenschappen van de Zaak-notitie gekoppeld aan de Zaak in de Zaken API bij te werken.',
      addPatchZaakNotitieProperty: 'Eigenschap toevoegen',
      zaakNotitieUrl: 'Zaak-notitie-URL',
      zaakNotitieUrlTooltip: 'De URL-referentie naar de Zaak-notitie in de Zaken API.',
      onderwerp: 'Onderwerp',
      tekst: 'Tekst',
      aangemaaktDoor: 'Aangemaakt door',
      notitieType: 'Notitietype',
      status: 'Status',
      createZaakrolMedewerkerIdentifierFieldsInformation:
        'Minimaal &eacute;&eacute;n van de volgende velden moet worden ingevuld als identificatie voor de medewerker:<br/>- Identificatie<br/>- Achternaam',
      createZaakrolOrganisatorischeEenheidIdentifierFieldsInformation:
        'Minimaal &eacute;&eacute;n van de volgende velden moet worden ingevuld als identificatie voor de organisatorische eenheid:<br/>- Identificatie<br/>- Naam',
      createZaakrolVestigingIdentifierFieldsInformation:
        'Minimaal &eacute;&eacute;n van de volgende velden moet worden ingevuld als identificatie voor de vestiging:<br/>- Vestigingsnummer<br/>- Handelsnaam<br/>- KVK-nummer',
      'set-zaak-substatus': 'Sub status zetten',
      substatusOmschrijvingTooltip:
        'Toelichting op de substatus (maximaal 80 tekens). Dit veld ondersteunt procesvariabelen en documentwaarden, bijvoorbeeld pv:variabele of doc:/pad/naar/veld.',
      doelgroep: 'Doelgroep',
      doelgroepTooltip:
        '(Optioneel) Voor wie de substatus zichtbaar is: betrokkenen of intern. Standaard: betrokkenen.',
      tijdstip: 'Tijdstip',
      tijdstipInputType: 'Invoertype tijdstip',
      tijdstipTooltip:
        '(Optioneel) Het tijdstip waarop de substatus is verkregen, in ISO 8601-formaat. Dit veld ondersteunt ook procesvariabelen. Standaard: het huidige tijdstip.',
      tijdstipInFutureError:
        'Het opgegeven tijdstip ligt in de toekomst. Kies een tijdstip dat niet in de toekomst ligt.',
      tijdstipInPastWarning:
        'Het opgegeven tijdstip ligt in het verleden. Controleer of dit de bedoeling is.',
      substatusStatusUrl: 'Status-URL',
      substatusStatusUrlTooltip:
        '(Optioneel) URL-referentie naar de hoofdstatus waaronder de substatus wordt aangemaakt. Standaard: de huidige status van de zaak.',
    },
    en: {
      title: 'Zaken API',
      url: 'URL',
      urlTooltip:
        'This field must contain the URL to the rest API of Open Zaak, therefore this URL should end with /zaken/api/v1/',
      description:
        'The API supports the storage and disclosure of data on all municipal matters to other applications, of all types.',
      'link-document-to-zaak': 'Link document to zaak',
      'link-uploaded-document-to-zaak': 'Link uploaded document to zaak',
      linkUploadedDocumentToZaakMessage:
        'Linking an uploaded document to a zaak requires no configuration.',
      configurationTitle: 'Configuration name',
      configurationTitleTooltip:
        'With this name the plugin will be recognizable in the rest of the application',
      documentUrl: 'URL to the document',
      documentUrlTooltip:
        'This field supports URLs and process variables. Use pv:variable to read a process variable',
      titel: 'Document title',
      titelTooltip:
        '(Optional) Fills the title field in the metadata of the link between the Zaak and the Document',
      beschrijving: 'Document description',
      beschrijvingTooltip:
        '(Optional) Fills the description field in the metadata of the link between the Zaak and the Document',
      vernietigingsdatum: 'Destruction date',
      vernietigingsdatumTooltip:
        '(Optional) The date on which the document should be removed from the zaak. This field supports date/time in ISO 8601 format and process variables.',
      documentStatusUrl: 'Status URL',
      documentStatusUrlTooltip:
        '(Optional) The reference to the Status associated with the Zaak for which the document is (or was) relevant. This field supports URLs and process variables.',
      authenticationPluginConfiguration: 'Authentication plugin configuration',
      authenticationPluginConfigurationTooltip:
        'Select the plugin that can handle the authentication. If the selection box remains empty, the authentication plugin (e.g. OpenZaak) will have to be created first',
      linkDocumentInformation:
        'This action links a document from the Documents API to the zaak associated with the case.',
      'create-zaak': 'Create zaak',
      'create-zaak-object': 'Create zaak object',
      createZaakInformation:
        'This action creates a zaak in the Zaken API and links the new zaak with the case.',
      rsin: 'RSIN',
      rsinTooltip: 'Legal Entities and Partnerships Information Number',
      verlengingsduur: 'Amount of days to prolong (in numbers)',
      toelichtingVerlenging: 'Reason for prolonging',
      toelichtingOpschorting: 'Reason for suspending',
      zaakType: 'Zaaktype',
      zaakTypeUrl: 'Zaaktype URL',
      zaakTypeTooltip: 'In this field the reference must be made to the type of the zaak.',
      zaakTypeSelectTooltip:
        'In this field the reference must be made to the type of the zaak. If only one zaaktype is available, it will be selected by default.',
      inputTypeZaakTypeToggle: 'Input type Zaaktype-URL',
      now: 'Use current date/time',
      text: 'Text',
      selection: 'Selection',
      datetime: 'Date/time',
      'create-natuurlijk-persoon-zaak-rol': 'Create Zaakrol - natural person',
      'create-niet-natuurlijk-persoon-zaak-rol': 'Create Zaakrol - not a natural person',
      'create-medewerker-zaak-rol': 'Create Zaakrol - Employee',
      'create-organisatorische-eenheid-zaak-rol': 'Create Zaakrol - Organizational unit',
      'create-vestiging-zaak-rol': 'Create Zaakrol - Branch',
      'delete-zaak-rol': 'Removing Zaakrol',
      'set-zaakopschorting': 'Suspend case',
      'start-hersteltermijn': 'Start recovery period',
      startHersteltermijnInformation:
        'This action initiates a recovery period for the case associated with this process.',
      maxDurationInDays: 'Maximum duration in days',
      maxDurationInDaysTooltip:
        'The entered value represents the maximum duration of the recovery period in days.',
      'end-hersteltermijn': 'End recovery period',
      endHersteltermijnInformation: 'Ends the currently running recovery period of the Zaak',
      'create-zaakeigenschap': 'Create zaakeigenschap',
      'update-zaakeigenschap': 'Update zaakeigenschap',
      'delete-zaakeigenschap': 'Delete zaakeigenschap',
      eigenschapUrl: 'Property URL',
      eigenschapUrlTooltip: 'URL reference to the eigenschap.',
      eigenschapValue: 'Eigenschap value',
      eigenschapValueTooltip: 'The value of the zaakeigenschap',
      eigenschapUrlSelect: 'Eigenschap',
      eigenschapUrlSelectTooltip: 'Select a eigenschap.',
      inputTypeEigenschapToggle: 'Input type eigenschap-URL',
      caseDefinitionTooltipEigenschap:
        'Select the case definition from which you want to select an eigenschap. If only one eigenschap is available, it will be selected by default.',
      roltypeUrl: 'Role type URL',
      rolToelichting: 'Role explanation',
      inpBsn: 'Initiator BSN',
      anpIdentificatie: 'Other natural person identification',
      annIdentificatie: 'Other not natural person identification',
      annIdentificatieTooltip:
        'The unique number issued by the municipality for another non-natural person (annIdentificatie). (Max. 17 characters)',
      inpA_nummer: 'Administration number person',
      innNnpId: 'Not a natural personal number',
      innNnpIdTooltip:
        'The unique number assigned by the government for the registered non-natural person (innNnpId). (Max. 9 characters)',
      roltypeUrlTooltip: 'URL to a role type within the Zaaktype of a Zaak',
      rolToelichtingTooltip: 'Description of the nature of the role',
      inpBsnTooltip: "The initiator's social security number",
      anpIdentificatieTooltip:
        'The unique number issued by the municipality for another natural person. (Max. 17 characters)',
      inpA_nummerTooltip:
        'The administration number of the person, as referred to in the Wet BRP. (Numeric, max. 10 characters)',
      'set-zaakstatus': 'Create zaakstatus',
      statustypeUrl: 'Zaakstatus type URL',
      statustypeUrlTooltip: 'URL reference to the status type.',
      datumStatusGezet: 'Date status set.',
      datumStatusGezetTooltip: 'Date/time value of the zaakstatus.',
      datumStatusGezetInvalidText: 'Date and time may not be in the future.',
      statustoelichting: 'Zaakstatus explanation',
      statustoelichtingTooltip:
        'An explanation of the status of a zaak that is relevant to the initiator of the zaak.',
      'create-zaakresultaat': 'Create Zaakresultaat',
      'delete-zaakresultaten': 'Delete Zaakresultaten',
      deleteZaakResultatenMessage: 'Delete Zaakresultaten does not require any configuration.',
      resultaattypeUrl: 'Zaakresultaat type URL',
      resultaattypeUrlTooltip: 'URL reference to the resultaat type.',
      resultaattoelichting: 'Zaakresultaat explanation',
      resultaattoelichtingTooltip: 'An explanation of what the result of the zaak means.',
      caseDefinition: 'Case definition',
      caseDefinitionTooltip:
        'Select the case definition from which you want to select a Zaakstatus type. If only one status type is available, it will be selected by default.',
      caseDefinitionTooltipResultaat:
        'Select the case definition from which you want to select a Resultaat type. If only one resultaat type is available, it will be selected by default.',
      statustypeUrlSelect: 'Zaakstatus',
      statustypeUrlSelectTooltip: 'Select the status type.',
      resultaattypeUrlSelect: 'Zaakresultaat',
      resultaattypeUrlSelectTooltip: 'Select the resultaat type.',
      inputTypeZaakStatusToggle: 'Input type Zaakstatus-URL',
      inputDatumStatusGezetToggle: 'Input type datum status gezet',
      inputTypeZaakResultaatToggle: 'Input type Zaakresultaat-URL',
      addZaakProperty: 'Add new case property',
      'relateer-zaken': 'Add relation between two Zaken',
      teRelaterenZaakUri: 'URL to the Zaak to be related',
      aardRelatie: 'Nature of the relationship',
      'option-vervolg': 'The other Zaak prompted the start of the current Zaak.',
      'option-onderwerp': 'The other Zaak is relevant to or the subject of the current Zaak.',
      'option-bijdrage': 'The current Zaak contributes to the outcome of the other Zaak.',
      identificatie: 'Identification',
      identificatieMedewerkerTooltip:
        'A short unique designation of the employee. (Max. 24 characters)',
      identificatieOrganisatorischeEenheidTooltip:
        'A short identification of the organizational unit. (Max. 24 characters)',
      voorletters: 'Initials',
      voorlettersTooltip:
        'The collection of letters formed by the first letter of all forenames in order. (Max. 20 characters)',
      achternaam: 'Last name',
      achternaamTooltip:
        'The last name as used by the employee in daily life. (Max. 200 characters)',
      voorvoegselAchternaam: 'Prefix to last name',
      voorvoegselAchternaamTooltip:
        'Part of the genus name that appears in Table 36 (GBA), prefix table, and is separated from the genus name by a space. (Max. 10 characters)',
      afwijkendeNaamBetrokkene: 'Alternative name of the person involved',
      afwijkendeNaamBetrokkeneTooltip:
        'The name of the person involved under which they wish to be addressed in relation to the case. (Max. 625 characters)',
      indicatieMachtiging: 'Authorization indication',
      indicatieMachtigingTooltip: 'The type that represents the authorization indication',
      nvt: 'N/A',
      gemachtigde: 'Authorized representative',
      machtiginggever: 'Authorizing party',
      naam: 'Name',
      naamTooltip: 'The actual name of the organizational unit.',
      isGehuisvestIn: 'Is housed in',
      isGehuisvestInTooltip:
        'Location where the organizational unit is housed. (Max. 24 characters)',
      handelsnaam: 'Trade name',
      handelsnaamTooltip:
        'The name of the establishment where the business is conducted. (Max. 625 characters)',
      kvkNummer: 'Chamber of Commerce number',
      kvkNummerTooltip: 'A unique number assigned by the Chamber of Commerce. (Max. 8 characters)',
      vestigingsNummer: 'Branch number',
      vestigingsNummerTooltip: 'A short unique designation of the branch. (Max. 24 characters)',
      'get-zaakbesluiten': 'Retrieve zaakbesluiten',
      'patch-zaak': 'Update zaak',
      patchZaakInformation:
        'This action allows you to update properties of a Zaak in the Zaken API which is linked to the case.',
      dateformatTooltip:
        'A date in the format of yyyy-mm-dd. Can also be a reference to the document or process, for example doc:customer/startDate or pv:startDate',
      addPatchZaakProperty: 'Add property',
      omschrijving: 'Description',
      explanation: 'Explanation',
      startDate: 'Start date',
      plannedEndDate: 'Planned end date',
      finalDeliveryDate: 'Final delivery date',
      publicationDate: 'Publication date',
      communicationChannel: 'Communication channel (URL)',
      communicationChannelName: 'Communication channel name',
      paymentIndication: 'Payment indication',
      lastPaymentDate: 'Last payment date',
      caseGeometry: 'Case geometry',
      caseGeometryType: 'Case geometry type',
      caseGeometryCoordinates: 'Case geometry coordinates',
      caseGeometryCoordinatesTooltip: 'List of points, i.e. [0.0, 1.0]',
      mainCase: 'Main case',
      archiveActionDate: 'Archive action date',
      startDateRetentionPeriod: 'Start date of retention period',
      identification: 'Identification (zaak)',
      registrationDate: 'Registration date',
      confidentiality: 'Confidentiality',
      productsAndServices: 'Products and services (JSON)',
      selectionListClass: 'Selection list class',
      verlenging: 'Extension',
      extensionReason: 'Extension reason',
      extensionDuration: 'Extension duration',
      opschorting: 'Suspension',
      suspensionIndication: 'Suspension indication',
      suspensionReason: 'Suspension reason',
      relevantOtherCases: 'Relevant other cases (JSON)',
      relatedCases: 'Related cases (JSON)',
      characteristics: 'Characteristics (JSON)',
      archiveNomination: 'Archive nomination',
      archiveStatus: 'Archive status',
      commissioningOrganisation: 'Commissioning organisation',
      processObjectCategory: 'Process object category',
      processObject: 'Process object',
      processObjectDateAttribute: 'Process object date attribute',
      processObjectIdentification: 'Process object identification',
      processObjectObjectType: 'Process object type',
      processObjectRegistration: 'Process object registration',
      lastOpenedDate: 'Last opened date',
      zaakObjectObjectUrl: 'Object URL',
      zaakObjectObjectUrlTooltip: 'URL reference to the resource that describes the OBJECT.',
      objectType: 'Object Type',
      objectTypeTooltip:
        'Describes the type of OBJECT related to the ZAAK. If there is no suitable type, then the type must be specified under objectTypeOverige.',
      relatieomschrijving: 'Relationship description',
      relatieomschrijvingTooltip:
        'Description of the relationship between the ZAAK and the OBJECT.',
      zakelijkRechtIdentificatie: 'Property right identification',
      zakelijkRechtIdentificatieTooltip: 'The unique identification of the OBJECT',
      zakelijkRechtAvgAard: 'Property right AVG nature',
      zakelijkRechtAvgAardTooltip: 'Indication of the nature of the right',
      objectTypeOverige: 'Object type other',
      objectTypeOverigeTooltip:
        "Describes the type of OBJECT when objectType has the value 'overige'.",
      objectTypeOverigeDefinitie: 'Object type other definition',
      objectTypeOverigeDefinitieUrl: 'URL',
      objectTypeOverigeDefinitieUrlTooltip:
        'URL reference to the object type resource in an API. This resource must contain the JSON schema definition of the object type.',
      objectTypeOverigeDefinitieSchema: 'Schema',
      objectTypeOverigeDefinitieSchemaTooltip:
        'A valid jq expression. This is combined with the resource from the url attribute to read the schema of the object type. Example: .jsonSchema.',
      objectTypeOverigeDefinitieObjectData: 'Object data',
      objectTypeOverigeDefinitieObjectDataTooltip:
        'A valid jq expression. This is combined with the JSON data from the OBJECT url to read the object data and validate the data structure against the schema. Example: .record.data.',
      objectIdentificatie: 'Object identification',
      resultProcessVariable: 'Result process variable',
      rolUuid: 'Rol UUID',
      rolUuidTooltip: 'The UUID of the rol',
      createZaakrolNietNatuurlijkPersoonIdentifierFieldsInformation:
        'At least one of the following fields must be completed to identify the non-natural person:<br/>- Not a natural person identification<br/>- Other not natural person number<br/>- Chamber of Commerce number<br/>- Branch number',
      'get-zaak-informatieobjecten': 'Get zaak informatieobjecten',
      resultProcessVariableTooltip:
        'The name of the process variable in which the result is stored.',
      'create-zaaknotitie': 'Create Zaak-notitie',
      createZaakNotitieInformation:
        'This action allows you to add a Zaak-notitie to the Zaak in the Zaken API.',
      'patch-zaaknotitie': 'Update Zaak-notitie',
      patchZaakNotitieInformation:
        'This action allows you to update properties of the Zaak-notitie linked to the Zaak in the Zaken API.',
      addPatchZaakNotitieProperty: 'Add property',
      zaakNotitieUrl: 'Zaak-notitie URL',
      zaakNotitieUrlTooltip: 'The reference URL to the Zaak-notitie in the Zaken API',
      onderwerp: 'Subject',
      tekst: 'Text',
      aangemaaktDoor: 'Created by',
      notitieType: 'Note type',
      status: 'Status',
      createZaakrolMedewerkerIdentifierFieldsInformation:
        'At least one of the following fields must be completed to identify the employee:<br/>- Identification<br/>- Last name',
      createZaakrolOrganisatorischeEenheidIdentifierFieldsInformation:
        'At least one of the following fields must be completed to identify the organizational unit:<br/>- Identification<br/>- Name',
      createZaakrolVestigingIdentifierFieldsInformation:
        'At least one of the following fields must be completed to identify the branch:<br/>- Branch number<br/>- Trade name<br/>- Chamber of Commerce number',
      'set-zaak-substatus': 'Set zaak substatus',
      substatusOmschrijvingTooltip:
        'Explanation of the substatus (maximum 80 characters). This field supports process variables and document values, for example pv:variable or doc:/path/to/field.',
      doelgroep: 'Target audience',
      doelgroepTooltip:
        '(Optional) Who can see the substatus: betrokkenen (involved parties) or intern. Default: betrokkenen.',
      tijdstip: 'Timestamp',
      tijdstipInputType: 'Input type timestamp',
      tijdstipTooltip:
        '(Optional) The moment the substatus was acquired, in ISO 8601 format. This field also supports process variables. Default: the current moment.',
      tijdstipInFutureError:
        'The given timestamp is in the future. Choose a timestamp that is not in the future.',
      tijdstipInPastWarning: 'The given timestamp is in the past. Check whether this is intended.',
      substatusStatusUrl: 'Status URL',
      substatusStatusUrlTooltip:
        '(Optional) URL reference to the main status under which the substatus is created. Default: the current status of the zaak.',
    },
  },
};

export {zakenApiPluginSpecification};
