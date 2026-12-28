# Athena — Agent-Prompts: Databasebeheer, Administratie, E-mailroutine & Coördinator-Overzichtskaart

**Gekoppeld aan:** De bestaande codebase (Room v4, `ObservationEntity`, `StationVisitEntity`, `FieldSurveyVisitEntity`, `UserProfileStore`, `ProjectDataJsonStore`, `SurveyExportManager`, `MapFragment`, `ObservationsFragment`) en `GLASSMORPH-HUISSTIJL.md`.
**Bedoeld gebruik:** Kopieer per nieuwe chat exact één prompt (in onderstaande volgorde) en voer die uit met **Gemini Neon (High)**. Zo blijft de context per chat compact, scherp afgebakend en foutvrij.
**Vaste werk- & bouwregels in elke prompt (conform `GEMINI.md`):**
1. **Nooit unit-tests / test-units** bouwen of toevoegen (`app/src/test` en `app/src/androidTest` ongemoeid laten en geen test-taken draaien).
2. **Na elke succesvolle integratie verplicht `:app:assembleDebug` draaien** en alle eventuele fouten direct oplossen tot de build volledig slaagt.
3. **Glassmorph-huisstijl strikt respecteren (`GLASSMORPH-HUISSTIJL.md`)** voor alle nieuwe/gewijzigde schermen, kaarten, dialogen, knoppen, invoervelden, spinners en popups (geen losse hex-codes, geen standaard witte Android-dropdowns, tekst ≥ 11sp, tikdoelen ≥ 44dp, rekening houden met `NightVisionHelper` op kaartschermen).
4. **Na elke codeaanpassing expliciet vragen** of er een nieuwe *"Wat is nieuw?"*-tekst (`WhatsNewCatalog.kt`) moet worden uitgeschreven.
5. **Zero-regressie:** Bestaande Room-data (v1–v4), UTM/MGRS-berekeningen, OSRM-routering, navigatie, veldprotocol, SAF-opslag en auto-update blijven volledig intact. Room-entiteiten en DAO's blijven in **Java** (`annotationProcessor(libs.androidx.room.compiler)` — géén KSP/KAPT toevoegen).

---

## Voortgangsoverzicht (uitvoeringsvolgorde)

- [ ] **Prompt A.1** — Database-DAO uitbreiding, `ObservationGeometryHelper`, herlaad-signaal & toegang vanuit `ObservationsFragment` / `MapFragment`
- [ ] **Prompt A.2** — Volledig Databasebeheerscherm (`ObservationManagerActivity`) in Glassmorph-huisstijl (waarnemingen & nulwaarnemingen)
- [ ] **Prompt A.3** — Interactieve Kaart-editor (`LocationRepositionMapActivity`) voor verplaatsen van één/meerdere roepende exemplaren & afspeelplaats met dubbele bevestiging
- [ ] **Prompt B.1** — Gebruikersrol (`Gewone waarnemer` vs `Projectverantwoordelijke`) & gegevens projectverantwoordelijke in profiel, `StartActivity` en `MainActivity`
- [ ] **Prompt B.2** — `AthenaExchangeManager` (volledige & deel-exports), `AdministrationActivity` (Glassmorph) & e-mailroutine met `FileProvider`-bijlage
- [ ] **Prompt C.1** — Room-migratie v4→v5 (coördinatortabellen), `CoordinatorImportManager` met overschrijf-/updatelogica per waarnemer & geconsolideerde export
- [ ] **Prompt C.2** — Overzichtskaart voor projectverantwoordelijke (`CoordinatorOverviewMapActivity`) met alle getelde UTM-hokken, filters & zwevende Glassmorph popup-laag

---

## Fase A — Databasebeheerscherm & Kaart-herpositionering

### Prompt A.1 — Database-DAO uitbreiding, `ObservationGeometryHelper`, herlaad-signaal & toegang vanuit `ObservationsFragment` / `MapFragment`

```text
TAAK — Athena Fase A.1: Fundament voor Databasebeheer — DAO-uitbreiding, geometrie-herberekening, live kaart-sync & verbeterd Waarnemingenscherm

CONTEXT:
Athena is een Android-app (XML/Views, Material 3, ViewBinding, Kotlin + Java Room-laag zonder KSP/KAPT).
Momenteel toont `ObservationsFragment.kt` enkel `ObservationEntity`-records en opent de knop "Bewerken" een eenvoudige `ObservationEditorDialog` (zonder datumkeuze, zonder kaart-herpositionering van uil of afspeelplaats, en zonder weergave/beheer van `StationVisitEntity`-nulwaarnemingen).
Bovendien houdt `MainActivity` het kaarttabblad (`MapFragment`) via Fragment `hide`/`show` in leven: wanneer een record buiten `MapFragment` gewijzigd of verwijderd wordt, herlaadt de kaart de markers niet automatisch bij terugkeer.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDao.java
- app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt
- app/src/main/java/be/npmiddenkust/athena/data/ObservationGeometryHelper.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/ObservationDataEvents.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/res/layout/fragment_observations.xml
- app/src/main/res/layout/item_observation.xml
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. `SurveyDao.java` (blijft Java!):
   - Voeg toe voor `StationVisitEntity`:
     - `@Update(onConflict = OnConflictStrategy.ABORT) int updateStationVisit(StationVisitEntity visit);`
     - `@Query("DELETE FROM station_visits WHERE id = :stationVisitId") int deleteStationVisit(String stationVisitId);`
     - `@Query("SELECT * FROM station_visits WHERE id = :stationVisitId LIMIT 1") StationVisitEntity findStationVisit(String stationVisitId);`
   - Voeg toe voor `FieldSurveyVisitEntity`:
     - `@Query("SELECT * FROM field_survey_visits WHERE id = :visitId LIMIT 1") FieldSurveyVisitEntity findFieldSurveyVisitById(String visitId);`
   - Voeg toe voor `ObservationEntity`:
     - `@Query("SELECT * FROM observations WHERE simultaneousGroupId = :groupId ORDER BY createdAtMillis") List<ObservationEntity> getObservationsInSimultaneousGroup(String groupId);`
     - `@Query("SELECT * FROM observations WHERE visitId = :visitId ORDER BY createdAtMillis") List<ObservationEntity> getObservationsByVisitId(String visitId);` (indien `getObservationsForVisit` al bestaat, hergebruik die en voeg geen duplicaat toe).
2. Nieuw `ObservationGeometryHelper.kt`:
   - Bied een centrale, pure hulpfunctie `applyTargetLocation(observation: ObservationEntity, latitude: Double, longitude: Double, coordinateSource: String = "MANUAL_MAP")` die:
     - `hasCoordinates = true`, `latitude`, `longitude`, `coordinateSource` invult;
     - via `UtmUtil.cellFor(latitude, longitude)` `utmCode`, `utmQuadrant`, `mgrs`, `utmEasting`, `utmNorthing` bijwerkt;
     - indien `observation.hasObserverCoordinates` geldig is, automatisch `headingDegrees`, `distanceMeters`, `hasDistance = true` en `directionAndDistance` (zelfde formaat als `MapFragment`, bv. `"215° / 185 m"`) herberekent met `android.location.Location.distanceBetween` / `GeoPoint`.
   - Bied `applyObserverLocation(observation: ObservationEntity, observerLatitude: Double, observerLongitude: Double)` die:
     - `hasObserverCoordinates = true`, `observerLatitude`, `observerLongitude` invult;
     - `stationUtmCode` bijwerkt via `UtmUtil.cellFor(observerLatitude, observerLongitude)?.hok` (indien geldig);
     - indien `observation.hasCoordinates` geldig is, automatisch `headingDegrees`, `distanceMeters`, `hasDistance = true` en `directionAndDistance` herberekent!
   - Bied `clearTargetLocation(observation: ObservationEntity)` die coördinaten + afgeleide afstands-/UTM-velden netjes leegmaakt.
   - Bied `distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double`.
3. `FieldSurveyVisitStore.kt`:
   - Voeg een veilige atomaire functie `deleteObservationSafely(context: Context, observationId: String)` toe die in één transactie:
     - de waarneming ophaalt en verwijdert;
     - indien `simultaneousGroupId` niet leeg was, alle overblijvende leden in die groep controleert: als er nog slechts 1 lid overblijft, zet daar `simultaneous = false` en `simultaneousGroupId = ""` en update die partner.
   - Zorg dat `updateObservation(...)` ook het **ontkoppelen** van simultane partners ondersteunt: wanneer een waarneming eerder in een `simultaneousGroupId` zat en nu `simultaneous = false` of een lege/gewijzigde `linkedSimultaneousIds`-lijst krijgt, werk de oude groep netjes bij zodat wees-partners niet op `simultaneous = true` blijven hangen!
   - Voeg `updateObservationsBatch(context: Context, observations: List<ObservationEntity>, updatedFieldVisit: FieldSurveyVisitEntity? = null, updatedStationVisits: List<StationVisitEntity> = emptyList())` toe om meerdere herpositioneerde exemplaren en/of een verplaatste afspeelplaats atomair in één Room-transactie op te slaan.
4. Nieuw `ObservationDataEvents.kt`:
   - Eenvoudige thread-safe `MutableStateFlow<Long>(0L)` (of `AtomicLong` + `StateFlow`) `dataVersion` met `notifyChanged()`.
   - Roep `ObservationDataEvents.notifyChanged()` aan na elke mutatie in `FieldSurveyVisitStore` / `ObservationsFragment` / `MapFragment`.
   - Laat `MapFragment` in `onHiddenChanged(hidden: Boolean)` en `onResume()` controleren of `ObservationDataEvents.dataVersion.value != lastLoadedDataVersion`; zo ja, roep `loadRoomObservations()` en `loadTodayStationVisits()` aan zodat wijzigingen uit het Databasebeheerscherm direct op de veldkaart verschijnen!
5. `ObservationsFragment.kt`, `fragment_observations.xml` & `item_observation.xml`:
   - Maak de volledige kaart in `item_observation.xml` klikbaar (`android:clickable="true"`, `android:focusable="true"`, `android:foreground="?attr/selectableItemBackground"`) met een subtiele hint/badge *"Tik om te beheren →"* in `vt5_glass_cyan_bright`.
   - Voeg bovenaan `fragment_observations.xml` (in strikte VT5 Glassmorph-stijl) een compacte filterbalk toe:
     - Segmented/Chip-keuze: **"Waarnemingen"** vs **"Nulwaarnemingen / Bezoeken"** (toont respectievelijk `ObservationEntity`-lijst of `StationVisitEntity`-lijst met `outcome != OBSERVATION`, of alle bezoeken).
     - Compacte zoek-/filterrij op UTM-hok of soort (`Widget.VT5.TextInputLayout.Glass` compact) zodat veldmedewerkers snel een record vinden.
   - Voor nu (tot Prompt A.2 `ObservationManagerActivity` toevoegt): koppel de kaart-klik op een waarneming alvast aan een duidelijke helper `openObservationManager(observation)` die tijdelijk terugvalt op `editObservation(observation)` (en voor nulwaarnemingen een basis-verwijder/bewerk-actie voorbereidt), zodat de app 100% werkend en compileerbaar blijft.
   - Vervang in `ObservationsFragment` en `MapFragment` het directe `dao.deleteObservation(...)` door `FieldSurveyVisitStore.deleteObservationSafely(...)` + `ObservationDataEvents.notifyChanged()`.

WAAROM DIT MOET WIJZIGEN:
- Voorkomt dataverlies en "wees"-simultane koppelingen bij bewerken/verwijderen.
- Garandeert dat peilingen, afstanden en UTM-codes altijd 100% wiskundig consistent blijven na verplaatsen van een uil of afspeelplaats.
- Zorgt dat `MapFragment` (dat verborgen in het geheugen blijft) altijd synchroon blijft met het Databasebeheerscherm.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `ObservationsFragment` CSV- en GeoJSON-exportknoppen blijven werken.
- Bestaande `MapFragment` protocol-registratie, spraakinvoer en kaart-markers blijven ongewijzigd werken.
- Bestaande Room v4 databaseversie wordt in deze stap NIET verhoogd (geen schemawijziging nodig in A.1).

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` voor alle XML/UI-aanpassingen (geen losse hex-codes, min. 44dp tikdoelen, tekst ≥ 11sp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt A.2 — Volledig Databasebeheerscherm (`ObservationManagerActivity`) in Glassmorph-huisstijl

```text
TAAK — Athena Fase A.2: Volledig Databasebeheerscherm (`ObservationManagerActivity`) vanuit Waarnemingenscherm & Veldkaart

CONTEXT:
In Fase A.1 zijn `SurveyDao`, `FieldSurveyVisitStore`, `ObservationGeometryHelper` en `ObservationDataEvents` voorbereid en is elke kaart in `ObservationsFragment` klikbaar gemaakt.
Nu bouwen we het echte, volwaardige **Databasebeheerscherm (`ObservationManagerActivity`)** dat opent zodra een gebruiker in het `ObservationsFragment` op een eerdere waarneming (of een nulwaarneming/standplaatsbezoek) tikt, én dat ook bereikbaar is via een marker op de veldkaart (`MapFragment`).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/ObservationManagerActivity.kt (nieuw)
- app/src/main/res/layout/activity_observation_manager.xml (nieuw)
- app/src/main/res/layout/item_glass_dropdown.xml (nieuw, of hergebruik bestaande `item_whats_new_spinner_dropdown.xml` / eigen algemene glass-spinner layouts)
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw scherm `ObservationManagerActivity` + `activity_observation_manager.xml` (geregistreerd in `AndroidManifest.xml`, `exported="false"`, `screenOrientation="portrait"`, `windowSoftInputMode="adjustResize"`):
   - **Strikte VT5 Glassmorph-schermstructuur** (`GLASSMORPH-HUISSTIJL.md`):
     - Root `FrameLayout` met `steenuil`-backdrop + blur (`applyBackdropBlur`) + `vt5_glass_overlay_bg_strong` scrim + `WindowInsetsCompat` padding.
     - Eigen header: terugknop (`Widget.VT5.Button.Outlined`), titel (*"Databasebeheer"* + subtitel met code/soort of nulwaarneming), statusbadge (`bg_vt5_glass_badge_base`), 1dp `vt5_glass_divider`.
     - Scrollbare inhoud met strakke `MaterialCardView`-sectiekaarten (`vt5_glass_card_bg`, radius 16dp, stroke `vt5_glass_cyan_stroke` 1.2dp, `bg_vt5_glass_top_highlight`):
       1. **Sectie 1 — Tijdstip, Ronde & Identiteit:**
          - Waarnemingscode (`A`, `B`, ...) in `Widget.VT5.TextInputLayout.Glass`.
          - **Datum-knop + Uur-knop** (beide ≥ 44dp, tonen datum `dd/MM/yyyy` + uur `HH:mm`, openen respectievelijk `DatePickerDialog` en `TimePickerDialog` en werken `observedAtMillis` én `observationTime` consistent bij!).
          - Telronde (`ChipGroup` 1, 2, 3) met duidelijke waarschuwing als het wijzigen van ronde/datum conflicteert met `FieldSurveyVisit` van dat UTM-hok (en nette afhandeling bij opslaan).
       2. **Sectie 2 — Soort, Aantal & Gedrag (bij waarneming):**
          - 1-tap `ChipGroup` voor soort (Steenuil, Bosuil, Kerkuil, Ransuil, Velduil, Andere + vrij invoerveld indien "Andere").
          - Aantal exemplaren (`-` / getal / `+` stepper met min. 1, knoppen ≥ 44dp).
          - Gedragstype (`ChipGroup`: Territoriale roep, Duet/paar, Alarm/contact, Zichtwaarneming) — synchroniseert `behaviorType` en `observationType`.
          - Reactiefase (`Spinner` met `bg_vt5_glass_spinner` + `bg_vt5_glass_dropdown` + aangepaste donkere item-layout ≥ 44dp, géén witte standaard-dropdown!) + Latentietijd in seconden (`EditText` numeriek, optioneel).
       3. **Sectie 3 — Locaties & Kaartbeheer (kernfunctie!):**
          - Subkaart **Roepend exemplaar (uil)**: toont huidige coördinaten, UTM-hok + kwadrant, MGRS, richting & afstand vanaf afspeelplaats (`headingDegrees`, `distanceMeters`), plus schakelaar *"Heeft locatie"* en (uitklapbaar) handmatige lat/lon-velden.
          - Subkaart **Afspeelplaats (standplaats)**: toont huidige standplaats-coördinaten en `stationUtmCode`.
          - Toon ook eventuele **overige roepende exemplaren van hetzelfde bezoek / dezelfde standplaats** als informatieve chips (`Ex. A`, `Ex. B`, ...).
          - Twee prominente knoppen (≥ 48dp):
            - **`btn_reposition_owls_on_map`** (`Widget.VT5.Button.Primary`): **"Roepend(e) exempla(a)r(en) verplaatsen op kaart"**
            - **`btn_reposition_station_on_map`** (`Widget.VT5.Button.Outlined`): **"Afspeelplaats wijzigen op kaart"**
          - (In Prompt A.3 worden deze twee knoppen aan `LocationRepositionMapActivity` gekoppeld; voorzie in A.2 alvast de nette launcher-structuur met duidelijke melding als A.3 nog niet gekoppeld is, óf implementeer de Activity-contract interface alvast klaar voor A.3.)
       4. **Sectie 4 — Simultane waarnemingen (`A ---- B`):**
          - Checkbox *"Simultaan met ander exemplaar"* + dynamische `ChipGroup` van alle andere waarnemingen uit dezelfde inventarisatienacht (`FieldSurveyVisitStore.recentNightObservations`), waarbij bestaande gekoppelde partners vooraf aangevinkt zijn en ook weer uitgevinkt kunnen worden.
       5. **Sectie 5 — Weer & Opmerkingen:**
          - Temperatuur (°C), Neerslag, Bewolking, Wind, Windkracht (Beaufort 0–12), Windsnelheid (m/s), Maanstand, plus meeregelige Opmerkingen (`Widget.VT5.TextInputLayout.Glass`).
       6. **Onderste vaste Glassmorph-actiebalk** (`vt5_glass_subcard_bg` met top-divider):
          - **`btn_delete_record`** (`Widget.VT5.Button.Outlined`, `textColor=vt5_red`, `strokeColor=vt5_red`): **"Verwijderen"**
          - **`btn_save_record`** (`Widget.VT5.Button.Primary`): **"Wijzigingen opslaan"**
   - **Ondersteuning voor Nulwaarneming / Standplaatsbezoek (`EXTRA_STATION_VISIT_ID`):**
     - Wanneer geopend voor een `StationVisitEntity` (vanuit het nulwaarnemingen-filter in `ObservationsFragment`), verbergt de Activity de soort-/gedrag-/simultaan-secties en toont de relevante velden van het standplaatsbezoek: uitkomst (`NO_RESPONSE`, `ABORTED_TAWNY_OWL`, `ABORTED_WEATHER`, `OBSERVATION`), datum/tijdstip, afspeelduur (sec), standplaats-locatie (met kaartknop voor afspeelplaats), weer en opmerkingen — met volledig werkend opslaan en verwijderen!
   - **Validatie, onopgeslagen-wijzigingen-beveiliging & veilig verwijderen:**
     - Bij tikken op Terug terwijl er onopgeslagen wijzigingen zijn: toon een Glassmorph bevestigingsdialoog (*"Wijzigingen verwerpen?"*).
     - Bij tikken op **Verwijderen**: toon een Glassmorph waarschuwingsdialoog (vermeld expliciet als het record deel uitmaakt van een simultane groep!), verwijder atomair via `FieldSurveyVisitStore.deleteObservationSafely` (of `dao.deleteStationVisit`), roep `ProjectDataJsonStore.syncAsync` én `ObservationDataEvents.notifyChanged()` aan en sluit de Activity met `RESULT_OK`.
     - Bij tikken op **Opslaan**: valideer alle verplichte velden (tijdstip, coördinaten, aantallen ≥ 1), herbereken geometrie via `ObservationGeometryHelper` indien handmatige coördinaten zijn gewijzigd, sla atomair op in Room, roep `ProjectDataJsonStore.syncAsync` en `ObservationDataEvents.notifyChanged()` aan en geef duidelijke feedback.
2. **Toegangspunten in de app koppelen:**
   - `ObservationsFragment.kt`: tikken op een waarnemingskaart én tikken op de knop *"Beheren / Bewerken"* opent `ObservationManagerActivity` via een `ActivityResultLauncher` (en herlaadt de lijst bij `RESULT_OK`). Tikken op een nulwaarneming opent `ObservationManagerActivity` met `EXTRA_STATION_VISIT_ID`.
   - `MapFragment.kt`: voeg in `showObservationActions(observation)` als eerste optie **"Open in databasebeheer"** toe die `ObservationManagerActivity` start voor die waarneming (de snelle verwijderoptie kan blijven als tweede keuze).

WAAROM DIT MOET WIJZIGEN:
- Geeft veldmedewerkers één centraal, overzichtelijk, volledig Glassmorph-databasebeheerscherm waarin werkelijk elk veld van een waarneming of nulbezoek veilig aangepast, opgeslagen of verwijderd kan worden.
- Vervangt de beperkte programmatische `AlertDialog` voor beheer van bestaande records zonder de snelle veld-registratie tijdens het nachtelijke protocol te vertragen.

BEWAKING CORE-FUNCTIONALITEIT:
- `ObservationEditorDialog` blijft beschikbaar voor snelle nieuwe veldregistratie in `MapFragment` tijdens een lopend protocol (zodat de nachtelijke workflow niet vertraagt).
- Alle bestaande Room-relaties (`roundId`, `visitId`, `simultaneousGroupId`) blijven integer.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (geen witte spinners/dropdowns, geen losse hex-codes, min. 44dp tikdoelen, tekst ≥ 11sp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt A.3 — Interactieve Kaart-editor (`LocationRepositionMapActivity`) voor verplaatsen van één/meerdere roepende exemplaren & afspeelplaats met dubbele bevestiging

```text
TAAK — Athena Fase A.3: Interactieve Kaart-editor (`LocationRepositionMapActivity`) voor verplaatsen van roepende exemplaren & afspeelplaats met dubbele bevestiging

CONTEXT:
In Fase A.2 is `ObservationManagerActivity` gebouwd met de knoppen `btn_reposition_owls_on_map` en `btn_reposition_station_on_map`.
De gebruiker vereist expliciet:
- De juiste locatie van **één of meerdere roepende exemplaren** kunnen verplaatsen via de kaartweergave, met **dubbele bevestiging** nadien.
- De **afspeelplaats (standplaats)** kunnen wijzigen via de kaartweergave (met herberekening van richting/afstand/UTM en dubbele bevestiging).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/LocationRepositionMapActivity.kt (nieuw)
- app/src/main/res/layout/activity_location_reposition_map.xml (nieuw)
- app/src/main/res/layout/dialog_reposition_confirm.xml (nieuw — zwevende Glassmorph bevestigingsdialoog)
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/ObservationManagerActivity.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw scherm `LocationRepositionMapActivity` + `activity_location_reposition_map.xml` (geregistreerd in `AndroidManifest.xml`, `exported="false"`, `screenOrientation="portrait"`):
   - Accepteert intent-extras:
     - `EXTRA_MODE`: `MODE_REPOSITION_OWLS` of `MODE_REPOSITION_STATION`
     - `EXTRA_OBSERVATION_ID`: ID van de primaire waarneming (of `EXTRA_STATION_VISIT_ID` voor een nulwaarneming)
   - **Kaartweergave (OSMDroid + `OfflineMapCacheManager.configure`):**
     - Ondersteunt schakelen tussen **Topografisch** (`AthenaMapTileSources.openTopoMap`), **Donker** (`TileSourceFactory.MAPNIK` met nachtfilter) en **Satelliet** (`AthenaMapTileSources.satellite`) + optioneel `NightVisionHelper` roodlicht-ondersteuning.
     - Tekent een eigen lichtgewicht Canvas-overlay met:
       - **1×1 km UTM-grid + 500 m subgrid** rond het werkgebied (hergebruik `UtmUtil` / `AssignedRouteGeometry` logica, berekend op `Dispatchers.Default`).
       - **Afstandscirkels** (100 m, 200 m, 300 m, 500 m) rond de (actieve of verplaatste) afspeelplaats.
       - **Oude positie (ghost-marker met stippellijn naar nieuwe positie)** zodat de gebruiker exact de verschuiving in meters ziet!
       - **Peilingspijlen** (afspeelplaats → elk roepend exemplaar) die live meebewegen bij elke kaart-tik.
       - **Simultane stippellijnen (`A ---- B`)** tussen simultaan gekoppelde exemplaren.
   - **Modus 1 — `MODE_REPOSITION_OWLS` (één of meerdere roepende exemplaren verplaatsen):**
     - Laadt op `Dispatchers.IO` de geselecteerde waarneming én alle overige waarnemingen met dezelfde `visitId` (of dezelfde standplaats binnen dezelfde inventarisatienacht, of dezelfde `simultaneousGroupId`).
     - Biedt in het bovenste/onderste glazen paneel een horizontale `ChipGroup` met alle betrokken exemplaren (bv. `Ex. A (Steenuil)`, `Ex. B (Steenuil)`, ...), waarbij het initieel gekozen exemplaar direct geselecteerd is.
     - Een gewijzigd exemplaar krijgt een duidelijke status-indicator (bv. `Ex. A • verplaatst`) en kan met één tik op **"Herstel"** op de originele positie worden teruggezet.
     - Tikken op een marker op de kaart selecteert dat exemplaar (of tikken op de chip); **tikken op een nieuwe plek op de kaart** verplaatst het actief geselecteerde exemplaar naar dat punt (en berekent direct de nieuwe afstand vanaf afspeelplaats, peiling in graden, verschuiving in meters en nieuw UTM-hok + kwadrant).
     - De gebruiker kan zo achtereenvolgens **één of meerdere exemplaren** nauwkeurig op de juiste plek zetten vóór hij bevestigt.
   - **Modus 2 — `MODE_REPOSITION_STATION` (afspeelplaats / standplaats wijzigen):**
     - Toont de huidige afspeelplaats (vogelhut/standplaats-icoon) plus alle gekoppelde roepende exemplaren uit dat bezoek (vast op de kaart).
     - Tikken op de kaart verplaatst de voorlopige afspeelplaats; alle afstandscirkels en peilingspijlen naar alle uilen bewegen direct mee en de delta-afstand (in meters) + nieuw UTM-hok/kwadrant worden live getoond.
   - **VERPLICHTE DUBBELE BEVESTIGING (2 expliciete stappen):**
     - **Stap 1 (Kaart-actiebalk in Glassmorph):**
       - Knop **"Voorlopig bevestigen"** (alleen actief als minstens 1 positie daadwerkelijk is gewijzigd!) toont het aantal gewijzigde items (bv. *"Bevestig 2 verplaatsingen"*).
       - Daarnaast knoppen **"Herstel wijzigingen"** en **"Annuleren"**.
     - **Stap 2 (Zwevende Glassmorph-dialoog `dialog_reposition_confirm.xml`):**
       - Transparant venster + `MaterialCardView` (`vt5_glass_card_bg`, radius 20dp, `vt5_glass_cyan_stroke` 1.5dp, `bg_vt5_glass_top_highlight`).
       - Toont per gewijzigd item een heldere samenvatting:
         - Voor elk roepend exemplaar: Code + soort, **Oud** (UTM-hok/kw. + coördinaten) → **Nieuw** (UTM-hok/kw. + coördinaten), verschuiving in meters (bv. `48 m`), en nieuwe peiling/afstand vanaf afspeelplaats.
         - Voor afspeelplaats: **Oud** → **Nieuw** UTM-hok/kwadrant + verschuiving in meters. Indien er meerdere waarnemingen (of een `FieldSurveyVisit` / `StationVisit`) bij dezelfde standplaats horen, toon een duidelijke Glassmorph `RadioGroup`-keuze:
           - *"Alle X waarnemingen & het bezoek op deze standplaats bijwerken (aanbevolen)"*
           - *"Alleen deze ene waarneming bijwerken"*
       - Twee knoppen: **"Terug naar kaart"** (terug naar Stap 1) en **"Definitief toepassen"** (`Widget.VT5.Button.Primary`).
     - Pas na klik op **"Definitief toepassen"**:
       - Pas `ObservationGeometryHelper.applyTargetLocation` of `applyObserverLocation` toe op alle betrokken records;
       - Sla alles atomair op via `FieldSurveyVisitStore.updateObservationsBatch(...)`;
       - Roep `ProjectDataJsonStore.syncAsync` en `ObservationDataEvents.notifyChanged()` aan;
       - Sluit `LocationRepositionMapActivity` met `RESULT_OK`.
2. `ObservationManagerActivity.kt`:
   - Koppel `btn_reposition_owls_on_map` en `btn_reposition_station_on_map` via een `ActivityResultLauncher` aan `LocationRepositionMapActivity`.
   - Belangrijk: als er in `ObservationManagerActivity` nog onopgeslagen tekstwijzigingen zijn wanneer de gebruiker op een kaartknop tikt, waarschuw of sla eerst op zodat tekstbewerkingen niet verloren gaan bij herladen na `RESULT_OK`!
   - Herlaad na `RESULT_OK` het actuele record uit Room en werk de UI direct bij.

WAAROM DIT MOET WIJZIGEN:
- In het veld (in het donker) wordt een roepende steenuil of een standplaats soms net op de verkeerde boomgaard of perceelsrand gezet. Met satellietbeeld + UTM-grid + live delta + dubbele bevestiging kunnen vrijwilligers hun tellingen achteraf thuis tot op de meter nauwkeurig corrigeren zonder risico op per ongeluk verschuiven.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `MapFragment`-kaart blijft volledig onaangetast.
- Atomaire Room-transactie voorkomt half-opgeslagen staten als meerdere exemplaren tegelijk verplaatst worden.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt voor kaartpanelen, chips en de zwevende dubbele-bevestigingsdialoog.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

## Fase B — Gebruikersrol, Administratiescherm & E-mailroutine

### Prompt B.1 — Gebruikersrol (`Gewone waarnemer` vs `Projectverantwoordelijke`) & gegevens projectverantwoordelijke

```text
TAAK — Athena Fase B.1: Gebruikersrol (Waarnemer vs Projectverantwoordelijke), coördinatorgegevens & toegang tot Administratie

CONTEXT:
Athena slaat gebruikersgegevens op via `UserProfileStore.kt` (DataStore `user_profile`) en toont het profiel via `StartActivity.kt` / `dialog_profile_settings.xml`.
Nu moet elke gebruiker kunnen instellen of hij een **gewone waarnemer** of de **projectverantwoordelijke** is.
Als de gebruiker **niet zelf** de projectverantwoordelijke is, moet de app de **naam** en het **e-mailadres** van de projectverantwoordelijke vragen en opslaan, zodat verzamelde data rechtstreeks per e-mail naar de projectverantwoordelijke verstuurd kan worden.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/UserProfileStore.kt
- app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt
- app/src/main/res/layout/dialog_profile_settings.xml
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt
- app/src/main/res/layout/activity_start.xml
- app/src/main/res/menu/main_toolbar_menu.xml
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/res/values/strings.xml
- app/src/main/res/values/start_screen_strings.xml

WAT ER MOET WIJZIGEN:
1. `UserProfileStore.kt`:
   - Voeg een enum toe:
     ```kotlin
     internal enum class UserRole {
         OBSERVER,
         PROJECT_COORDINATOR
     }
     ```
   - Breid `UserProfile` uit met (met veilige defaults voor bestaande gebruikers!):
     - `val role: UserRole = UserRole.OBSERVER`
     - `val coordinatorName: String = ""`
     - `val coordinatorEmail: String = ""`
   - Voeg DataStore-keys toe: `user_role`, `coordinator_name`, `coordinator_email`.
   - Lees/schrijf deze velden netjes in `UserProfileStore.read(...)` en `UserProfileStore.save(...)`, en voeg een handige helper `updateRoleAndCoordinator(context, role, coordinatorName, coordinatorEmail)` toe zodat het Administratiescherm (Prompt B.2) dit direct kan bijwerken zonder het hele profiel te overschrijven.
   - Zorg voor 100% backward-compatibility: bestaande profielen zonder `user_role` worden standaard als `UserRole.OBSERVER` ingelezen.
2. `ProjectDataJsonStore.kt`:
   - Neem in het `user`-JSON-object ook `"role"` (`profile.role.name`) en `"coordinator"` (`name`, `email`) op, zodat elke export exact vastlegt door wie en voor welke projectverantwoordelijke de dataset is gemaakt.
3. `dialog_profile_settings.xml` & `StartActivity.kt`:
   - Voeg in `dialog_profile_settings.xml` (in strikte VT5 Glassmorph-stijl) een duidelijke sectie **"Rol binnen het project"** toe:
     - `ChipGroup` (singleSelection, selectionRequired) met twee `view_chip`-chips (≥ 44dp):
       - **"Gewone waarnemer"**
       - **"Projectverantwoordelijke"**
     - Een conditionele container (`coordinator_fields_container`) die zichtbaar is zodra **"Gewone waarnemer"** geselecteerd is (en `View.GONE` bij **"Projectverantwoordelijke"**):
       - `coordinator_name_layout` / `coordinator_name_input` (`Widget.VT5.TextInputLayout.Glass`): *"Naam projectverantwoordelijke"*
       - `coordinator_email_layout` / `coordinator_email_input` (`Widget.VT5.TextInputLayout.Glass`, `textEmailAddress`): *"E-mailadres projectverantwoordelijke"*
       - Korte uitlegtekst (`vt5_glass_subtitle_text`, ≥ 12sp): *"Naar dit e-mailadres worden je steenuilwaarnemingen doorgestuurd."*
   - In `StartActivity.kt`:
     - Valideer bij opslaan van profielinstellingen: indien `role == UserRole.OBSERVER` én e-mail ingevuld is, controleer `Patterns.EMAIL_ADDRESS` (en wanneer men probeert op te slaan als gewone waarnemer: vraag duidelijk naar naam & geldig e-mailadres van de projectverantwoordelijke, of maak ze verplicht zodra een rol gekozen is — met heldere foutmelding op het betreffende `TextInputLayout`).
     - Werk `updateProfileSummary()` bij zodat op het startscherm direct de rol zichtbaar is (bv. *"Rol: Projectverantwoordelijke"* of *"Waarnemer • Verantwoordelijke: Jan Peeters"*).
4. `activity_start.xml`, `main_toolbar_menu.xml` & `MainActivity.kt`:
   - Voeg in `activity_start.xml` in de centrale kaart (tussen `save_and_continue` en `exit_app`) een duidelijke knop toe:
     - **`btn_open_administration`** (`Widget.VT5.Button.Secondary` of `Widget.VT5.Button.Outlined`, ≥ 48dp): **"Administratie & Export"** (met dynamische subtekst of label *"Administratie & Overzichtskaart"* indien `role == PROJECT_COORDINATOR`).
   - Voeg in `main_toolbar_menu.xml` een menu-item `action_administration` (*"Administratie"*) toe en verwerk dat in `MainActivity.kt`.
   - Koppel beide knoppen aan een centrale helper die in Prompt B.2 `AdministrationActivity` opent (toon in B.1 tijdelijk een nette melding of open het profiel indien `AdministrationActivity` pas in B.2 aangemaakt wordt, zodat B.1 direct foutloos compileert).

WAAROM DIT MOET WIJZIGEN:
- Legt het rolmodel vast waarop zowel de e-mailroutine (waarnemer → projectverantwoordelijke) als het coördinator-beheersysteem en de overzichtskaart draaien.
- Voorkomt dat bestaande gebruikers door een update hun opgeslagen profiel, adres of toegewezen UTM-hokken verliezen.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `StartActivity`-flow (`saveAndContinue`, geocoding thuisadres, UTM-blokken kiezen, route genereren, auto-update, Welkom- en Wat-is-nieuw-dialogen) blijft 100% werken.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt B.2 — `AthenaExchangeManager` (volledige & deel-exports), `AdministrationActivity` & E-mailroutine

```text
TAAK — Athena Fase B.2: Administratiescherm (`AdministrationActivity`), uitwisselingspakket (volledig/deel) & e-mailroutine naar projectverantwoordelijke

CONTEXT:
In Fase B.1 is het rolmodel (`UserRole.OBSERVER` vs `UserRole.PROJECT_COORDINATOR`) met `coordinatorName` en `coordinatorEmail` toegevoegd, plus de navigatieknoppen naar Administratie op `StartActivity` en in `MainActivity`.
Nu bouwen we:
1. Het **Administratiescherm (`AdministrationActivity`)** waarin alle data-export en e-mailverzending centraal geregeld wordt.
2. De **uitwisselings- en e-mailroutine (`AthenaExchangeManager`)** waarmee een waarnemer zowel zijn **volledige dataset** (aanbevolen voor update bij de projectverantwoordelijke) als **deelgegevens** (gefilterd op jaar, telronde of specifieke UTM-hokken) als gestructureerd JSON-pakket kan opslaan én rechtstreeks per e-mail naar de projectverantwoordelijke kan sturen.

BETROKKEN BESTANDEN:
- app/src/main/res/xml/file_provider_paths.xml
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/AthenaExchangeManager.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/AdministrationActivity.kt (nieuw)
- app/src/main/res/layout/activity_administration.xml (nieuw)
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/res/layout/fragment_observations.xml
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. `res/xml/file_provider_paths.xml` & `AndroidManifest.xml`:
   - Voeg `<cache-path name="shared_exports" path="exports/" />` toe aan `file_provider_paths.xml`.
   - Voeg in `AndroidManifest.xml` onder `<queries>` een `mailto:` en `ACTION_SEND` intent-query toe, en registreer `AdministrationActivity` (`exported="false"`, `screenOrientation="portrait"`, `windowSoftInputMode="adjustResize"`).
2. Nieuw `AthenaExchangeManager.kt`:
   - Definieer:
     - `enum class ExportScope { FULL, PARTIAL }`
     - `data class ExchangeFilter(val scope: ExportScope = ExportScope.FULL, val surveyYear: Int? = null, val roundNumbers: Set<Int> = emptySet(), val utmCodes: Set<String> = emptySet())`
     - `data class ExchangePackageResult(val file: File, val uri: Uri, val fileName: String, val scope: ExportScope, val observationCount: Int, val nullVisitCount: Int, val countedUtmCodes: Set<String>, val summaryText: String)`
   - **JSON-schema (`schema = "be.npmiddenkust.athena.project-data"`, `schemaVersion = 3`):**
     - Hergebruik exact dezelfde JSON-structuur als `ProjectDataJsonStore` (`dataSetId`, `createdAt`, `updatedAt`, `user`, `survey`), uitgebreid met een top-level `exchange`-blok:
       ```json
       "exchange": {
         "exportScope": "FULL" | "PARTIAL",
         "exportedAt": "...",
         "filter": {
           "surveyYear": 2026,
           "roundNumbers": [1, 2],
           "utmCodes": ["DS9876"]
         },
         "observerName": "...",
         "observerEmail": "...",
         "coordinatorName": "...",
         "coordinatorEmail": "...",
         "countedUtmCodes": ["DS9876", "DS9877"]
       }
       ```
     - Filter bij `PARTIAL` op `Dispatchers.IO` nauwkeurig alle `observations`, `stationVisits`, `fieldVisits` en `rounds` op basis van `ExchangeFilter`, en bereken `countedUtmCodes` uit zowel `observations` (`stationUtmCode`/`utmCode`) als `stationVisits` (`utmCode`).
     - Schrijf het resultaat naar `File(appContext.cacheDir, "exports/$safeFileName")` (bv. `athena-inzending-jan-peeters-volledig-20260415-2130.json` of `...-deel-...json`), ruim bestanden in `cacheDir/exports/` ouder dan 7 dagen op, en schrijf indien SAF beschikbaar is optioneel ook een archiefkopie naar `Documents/Athena/exports/`.
     - Maak een `FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)` aan.
   - **Betrouwbare Android e-mailroutine (`createEmailIntent(context, profile, pkg)`):**
     - **BELANGRIJKE ANDROID-VALSTRIK VERMIJDEN:** Gebruik `Intent(Intent.ACTION_SEND)` (NOOIT `ACTION_SENDTO` met `EXTRA_STREAM`, want Gmail/Outlook droppen bijlagen bij `ACTION_SENDTO`!):
       - Stel `type = "application/json"`, `EXTRA_EMAIL = arrayOf(profile.coordinatorEmail.trim())`, `EXTRA_SUBJECT` (bv. `"Athena steenuilgegevens — ${profile.fullName} (${scopeLabel})"`), `EXTRA_TEXT` (duidelijk leesbaar overzicht: naam waarnemer, datum, volledig/deel-scope, getelde UTM-hokken, aantal waarnemingen, aantal nulwaarnemingen, instructie voor import in Athena), `EXTRA_STREAM = pkg.uri`, `clipData = ClipData.newRawUri(pkg.fileName, pkg.uri)` en `addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)`.
       - Probeer eerst te filteren op e-mailapps via `selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))`; controleer of er een handler beschikbaar is (`resolveActivity(packageManager) != null`), en val bij gebrek aan match (of `ActivityNotFoundException`) automatisch terug op een algemene `Intent.createChooser(...)` zonder `selector` zodat de gebruiker het pakket altijd via zijn mail- of deelapp kan versturen!
3. Nieuw `AdministrationActivity` + `activity_administration.xml` (strikte VT5 Glassmorph-huisstijl):
   - Eigen Glassmorph-header (terugknop, titel *"Administratie"*, rol-badge, divider).
   - **Kaart 1 — Rol & Projectverantwoordelijke:**
     - Directe rolkeuze (`ChipGroup`: **Gewone waarnemer** | **Projectverantwoordelijke**).
     - Indien **Gewone waarnemer**: invoervelden voor **Naam projectverantwoordelijke** en **E-mailadres projectverantwoordelijke** + knop **"Rol & gegevens opslaan"**.
     - Indien **Projectverantwoordelijke**: statusbadge *"U bent ingesteld als projectverantwoordelijke"* + korte uitleg.
   - **Kaart 2 — Gegevens doorsturen per e-mail (zichtbaar voor Gewone waarnemer; optioneel uitklapbaar of met e-mailveld als back-up voor coördinator):**
     - Keuze tussen:
       - **"Volledige dataset (aanbevolen)"** — met korte uitleg: *"Bij een nieuwe verzending werkt de projectverantwoordelijke uw vorige gegevens automatisch bij met uw nieuwste tellingen en correcties."*
       - **"Deelgegevens selecteren"** — toont dynamische Glassmorph-filters (Jaar-spinner met `bg_vt5_glass_spinner`/`bg_vt5_glass_dropdown`, Ronde-chips `R1`/`R2`/`R3`, en UTM-hok-chips van alle hokken in de lokale database).
     - Live teller: bv. *"Geselecteerd: 12 waarnemingen, 5 nulbezoeken in 3 UTM-hokken"*.
     - Primaire knop **`btn_email_to_coordinator`** (`Widget.VT5.Button.Primary`, ≥ 52dp): **"Verstuur naar [Naam projectverantwoordelijke]"** (controleert eerst of naam & geldig e-mailadres zijn ingevuld; zo niet, focus en foutmelding!).
     - Secundaire knop **`btn_save_exchange_json`** (`Widget.VT5.Button.Outlined`): **"Uitwisselingsbestand (.json) opslaan"**.
   - **Kaart 3 — Wetenschappelijke export (CSV & GeoJSON):**
     - Hergebruikt `SurveyExportManager` voor **Export CSV (Excel/Waarnemingen.be)** en **Export GeoJSON (QGIS/Kaart)** met dezelfde SAF + handmatige `CreateDocument`-fallback.
   - **Kaart 4 — Beheer Projectverantwoordelijke (`card_coordinator_section`, `visibility = View.VISIBLE` uitsluitend wanneer `role == UserRole.PROJECT_COORDINATOR`):**
     - Duidelijke sectiekaart met knoppen die in Fase C.1 en C.2 gevuld worden:
       - **"Inzending(en) importeren"**
       - **"Overzichtskaart openen"**
       - **"Geconsolideerde export (alle waarnemers)"**
       - Status-placeholder voor geïmporteerde waarnemerslijst (in B.2 alvast netjes in layout opgenomen).
4. **Koppelingen afmaken:**
   - `StartActivity.kt` (`btn_open_administration`) en `MainActivity.kt` (`action_administration`) starten nu direct `AdministrationActivity`.
   - Voeg in `ObservationsFragment.kt` / `fragment_observations.xml` een compacte snelknop **"Administratie & Mailen"** toe (de bestaande CSV/GeoJSON knoppen kunnen blijven of plaatsmaken voor één nette actieknop naar Administratie; houd de UI overzichtelijk en binnen Glassmorph).

WAAROM DIT MOET WIJZIGEN:
- Centraliseert alle administratie, rolinstellingen, exports en e-mailverzending op één intuïtieve plek.
- Zorgt dat elke vrijwilliger zonder technisch gedoe zijn (deel)tellingen als direct importeerbare bijlage naar de projectverantwoordelijke kan mailen.

BEWAKING CORE-FUNCTIONALITEIT:
- `ProjectDataJsonStore` (`Documents/Athena/results/athena-project-data.json`) blijft ongewijzigd en automatisch doorwerken.
- Bestaande `SurveyExportManager` CSV/GeoJSON-opmaak blijft ongewijzigd.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (geen witte spinners/dropdowns, geen losse hex-codes, min. 44dp tikdoelen, tekst ≥ 11sp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

## Fase C — Projectverantwoordelijke: Importbeheer & Overzichtskaart

### Prompt C.1 — Room-migratie v4→v5 (coördinatortabellen), `CoordinatorImportManager` met overschrijflogica per waarnemer & geconsolideerde export

```text
TAAK — Athena Fase C.1: Coördinator-database (Room v4→v5), importbeheer met overschrijflogica per waarnemer & geconsolideerde export

CONTEXT:
In Fase B.2 kunnen waarnemers hun (deel)gegevens als gestructureerd JSON-uitwisselingsbestand (`be.npmiddenkust.athena.project-data`, v2 of v3) naar de projectverantwoordelijke mailen.
Nu bouwen we het **eigen beheerssysteem van de projectverantwoordelijke** om deze gemailde bestanden veilig te importeren, te beheren en geconsolideerd te exporteren.

KRITIEKE ARCHITECTUURREGELS:
1. **Strikte scheiding van tabellen:** Bewaar geïmporteerde waarnemersdata in aparte Room-tabellen (`coordinator_submissions`, `coordinator_observations`, `coordinator_station_visits`), NOOIT gemengd in de lokale veldtabellen (`observations`, `field_survey_visits`, `survey_rounds`). Zo botsen unieke indexen (`surveyYear+roundNumber`, `surveyYear+utmCode+surveyDate`) nooit tussen verschillende waarnemers en blijft de eigen velddata van de projectverantwoordelijke 100% schoon.
2. **Overschrijflogica per waarnemer (updatesituatie):** Wanneer dezelfde waarnemer opnieuw een bestand instuurt met nieuwe tellingen of aangepaste gegevens, **overschrijft** de import atomair de vorige gegevens van die waarnemer zonder andere waarnemers te raken.
3. **Beveiliging tegen per ongeluk wissen bij deel-import (`PARTIAL`):** Als een geïmporteerd bestand gemarkeerd is als `exportScope == "PARTIAL"`, waarschuw de projectverantwoordelijke expliciet in de importbevestiging en geef keuze tussen *alleen de betrokken records/scope bijwerken (merge)* of *alle oude gegevens van deze waarnemer vervangen*.
4. **Java Room-entiteiten & DAO's:** Houd alle nieuwe Room-entiteiten en `CoordinatorDao` in **Java** (consistent met `AthenaDatabase.java` en `annotationProcessor(libs.androidx.room.compiler)` — geen KSP/KAPT!).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorSubmissionEntity.java (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorObservationEntity.java (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorStationVisitEntity.java (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorDao.java (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/AthenaDatabase.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDatabaseProvider.kt
- app/src/main/java/be/npmiddenkust/athena/CoordinatorImportManager.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/SurveyExportManager.kt
- app/src/main/java/be/npmiddenkust/athena/AdministrationActivity.kt
- app/src/main/res/layout/activity_administration.xml
- app/src/main/res/layout/item_coordinator_submission.xml (nieuw)
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Nieuwe Java Room-entiteiten + `CoordinatorDao.java` + Migratie v4→v5:**
   - `CoordinatorSubmissionEntity` (`tableName = "coordinator_submissions"`):
     - `@PrimaryKey @NonNull String observerKey` (stabiele sleutel: primair `dataSetId`, fallback genormaliseerd e-mailadres of genormaliseerde naam)
     - `dataSetId`, `observerName`, `observerEmail`, `observerPhone`, `municipality`
     - `exportScope` (`"FULL"` / `"PARTIAL"`), `exportedAtMillis`, `importedAtMillis`, `sourceFileName`
     - `assignedUtmBlocksJson`, `countedUtmBlocksJson`, `observationCount`, `nullVisitCount`
   - `CoordinatorObservationEntity` (`tableName = "coordinator_observations"`, FK `CASCADE` op `observerKey` → `coordinator_submissions.observerKey`, indexen op `observerKey`, `stationUtmCode`, `surveyYear`):
     - `@PrimaryKey @NonNull String id` (formaat `"$observerKey::$originalObservationId"` om UUID-botsingen uit te sluiten)
     - `observerKey`, `originalObservationId`, `observerName`, `observerEmail`
     - `surveyYear`, `roundNumber`, `surveyDate`, `observationCode`, `observationTime`, `observedAtMillis`
     - `species`, `individualCount`, `observationType`, `behaviorType`, `triggerPhase`, `responseLatencySeconds`
     - `simultaneous`, `simultaneousGroupId`
     - `hasCoordinates`, `latitude`, `longitude`, `hasObserverCoordinates`, `observerLatitude`, `observerLongitude`
     - `utmCode`, `utmQuadrant`, `stationUtmCode`, `headingDegrees`, `distanceMeters`, `directionAndDistance`
     - `temperatureC`, `precipitation`, `cloudCover`, `wind`, `windBeaufort`, `moonPhase`, `notes`
   - `CoordinatorStationVisitEntity` (`tableName = "coordinator_station_visits"`, FK `CASCADE` op `observerKey`, indexen op `observerKey`, `utmCode`, `surveyYear`):
     - `@PrimaryKey @NonNull String id` (`"$observerKey::$originalVisitId"`)
     - `observerKey`, `observerName`, `surveyYear`, `roundNumber`, `utmCode`, `quadrant`, `surveyDate`, `latitude`, `longitude`, `startedAtMillis`, `endedAtMillis`, `playbackDurationSeconds`, `outcome`, `notes`
   - `CoordinatorDao.java`:
     - Queries voor opslaan/vervangen/verwijderen van submissions, observations en station_visits (per `observerKey` én alle samen, plus filterqueries op jaar/ronde/waarnemer).
   - `AthenaDatabase.java`: verhoog `version = 5`, registreer de 3 nieuwe entiteiten, exposeer `public abstract CoordinatorDao coordinatorDao();`.
   - `SurveyDatabaseProvider.kt`: voeg `migration4To5` toe (met exacte `CREATE TABLE` en `CREATE INDEX` statements die 1-op-1 overeenkomen met de Room-schema-export in `app/schemas/`) en registreer in `.addMigrations(..., migration4To5)`.
2. Nieuw `CoordinatorImportManager.kt`:
   - `suspend fun previewImport(context: Context, uri: Uri): ImportPreview`:
     - Leest en valideert het JSON-bestand op `Dispatchers.IO` (max. 25 MB, checkt `schema == "be.npmiddenkust.athena.project-data"`, ondersteunt `schemaVersion` 2 én 3).
     - Reconstrueert alle waarnemingen (incl. `surveyYear` en `surveyDate` uit `fieldVisits` / `observedAt` via `SurveyNightClock`) en alle `stationVisits` (incl. `fieldVisits` als fallback voor oudere v2-bestanden zonder `stationVisits` zodat getelde UTM-hokken altijd compleet zijn!).
     - Zoekt in `coordinator_submissions` of deze waarnemer al bestaat:
       1. Exacte match op `dataSetId` → **Update-situatie (overschrijven)**.
       2. Geen `dataSetId`-match maar wel match op genormaliseerd `observerEmail` (of niet-lege `observerName`) → **Mogelijke toestelwissel / herinstallatie**: markeer `matchedExistingByIdentity` zodat de UI expliciet vraagt of de oude inzending van die waarnemer overschreven moet worden.
     - Retourneert een duidelijke `ImportPreview` (waarnemernaam, e-mail, scope `FULL`/`PARTIAL`, nieuw aantal waarnemingen/nulbezoeken/UTM-hokken, en indien update: oude aantallen ter vergelijking!).
   - `suspend fun commitImport(context: Context, preview: ImportPreview, strategy: ImportStrategy)`:
     - `ImportStrategy.REPLACE_OBSERVER`: atomair in `database.runInTransaction`: verwijder oude `CoordinatorSubmissionEntity` (CASCADE wist oude observaties & station_visits van die waarnemer) → insert nieuwe submission + alle nieuwe observations + alle nieuwe station_visits.
     - `ImportStrategy.MERGE_PARTIAL`: atomair in `database.runInTransaction`: upsert nieuwe/aangepaste records op `originalObservationId` / `stationVisit.id`, herbereken `countedUtmBlocksJson`, `observationCount` en `nullVisitCount` op de submission.
     - Ondersteunt ook het scannen van `Documents/Athena/imports/` via `AthenaStorage.folder(context, "imports")` voor directe batch-import.
3. **Geconsolideerde export in `SurveyExportManager.kt`:**
   - Voeg `exportCoordinatorDataset(context, format, includeOwnData: Boolean)` toe waarmee de projectverantwoordelijke alle geïmporteerde data (optioneel aangevuld met zijn eigen lokale velddata) kan exporteren naar één totaal-CSV (`waarnemer_naam` als extra kolom!) en één totaal-GeoJSON.
4. **UI in `AdministrationActivity.kt` & `activity_administration.xml`:**
   - Activeer in `card_coordinator_section` (zichtbaar wanneer `role == PROJECT_COORDINATOR`):
     - Knop **"Inzending(en) importeren"** (`ActivityResultContracts.OpenMultipleDocuments` met `arrayOf("application/json", "text/plain", "application/octet-stream")` — belangrijk voor bijlagen uit Gmail/Outlook!).
     - Knop **"Map Athena/imports scannen"** (indien SAF actief).
     - Bij elk gekozen bestand: toon een **Glassmorph Import-bevestigingsdialoog** met samenvatting:
       - Nieuwe waarnemer vs **Update van bestaande waarnemer** (*"Oude gegevens van Jan Peeters (14 waarnemingen) worden overschreven door nieuwe inzending (19 waarnemingen)"*).
       - Bij `PARTIAL` of `matchedExistingByIdentity`: heldere keuzeopties.
     - **Lijst met geïmporteerde waarnemers (`RecyclerView` + `item_coordinator_submission.xml`):** toont per waarnemer naam, laatste update-datum, aantal getelde UTM-hokken, aantal waarnemingen & nulbezoeken, en een destructieve knop om die waarnemer-inzending te verwijderen (met bevestiging).
     - Knop **"Geconsolideerde CSV / GeoJSON exporteren"** (met schakelaar *"Eigen tellingen mee opnemen"*).
     - Knop **"Overzichtskaart openen"** (klaargezet voor Prompt C.2).

WAAROM DIT MOET WIJZIGEN:
- Geeft de projectverantwoordelijke een waterdicht, multi-waarnemer beheerssysteem zonder risico op Room-constraint-crashes of vervuiling van de eigen lokale tellingen.
- Maakt de gewenste update-workflow (opnieuw mailen van dezelfde waarnemer overschrijft diens oude gegevens) 100% transparant, atomair en veilig.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande v4-tabellen (`survey_rounds`, `survey_stations`, `field_survey_visits`, `station_visits`, `observations`) blijven volledig ongewijzigd qua structuur en inhoud.
- Controleer zorgvuldig dat `migration4To5` exact overeenkomt met het door Room gegenereerde schema (`app/schemas/be.npmiddenkust.athena.data.AthenaDatabase/5.json`).

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt C.2 — Overzichtskaart voor Projectverantwoordelijke (`CoordinatorOverviewMapActivity`) met getelde UTM-hokken & Glassmorph Popup-laag

```text
TAAK — Athena Fase C.2: Overzichtskaart voor Projectverantwoordelijke (`CoordinatorOverviewMapActivity`) met alle getelde UTM-hokken, filters & zwevende Glassmorph Popup-laag

CONTEXT:
In Fase C.1 zijn de coördinatortabellen (Room v5) en `CoordinatorImportManager` gebouwd, zodat de projectverantwoordelijke inzendingen van alle vrijwilligers kan importeren en bijwerken.
Nu bouwen we de eigen **Overzichtskaart voor de projectverantwoordelijke (`CoordinatorOverviewMapActivity`)**, waarin:
1. **ALLE reeds getelde UTM-hokken** visueel worden weergegeven op de kaart (met duidelijke kleurcodering voor hokken met waarnemingen vs nulwaarnemingen).
2. **ALLE ingezonden waarnemingen** (en optioneel eigen lokale tellingen) gevisualiseerd zijn als interactieve markers op de kaart.
3. Het **aantikken van een marker op de kaart** resulteert in een fraaie **zwevende Glassmorph popup-laag** op de kaart met alle belangrijke gegevens: **aantal exemplaren, datum + uur van de waarneming, naam van de waarnemer**, soort, gedrag, ronde, UTM-hok/kwadrant, richting/afstand, weer en opmerkingen!

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/CoordinatorOverviewMapActivity.kt (nieuw)
- app/src/main/res/layout/activity_coordinator_overview_map.xml (nieuw)
- app/src/main/res/layout/view_coordinator_marker_popup.xml (nieuw)
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/AdministrationActivity.kt
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt (optionele snelkoppeling voor projectverantwoordelijke)
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw scherm `CoordinatorOverviewMapActivity` + `activity_coordinator_overview_map.xml` (geregistreerd in `AndroidManifest.xml`, `exported="false"`, `screenOrientation="portrait"`):
   - **OSMDroid kaart (`OfflineMapCacheManager.configure` op `Dispatchers.IO`)** met schakelbare kaartlagen in een glazen bovenbalk:
     - **Topografisch** (`AthenaMapTileSources.openTopoMap`), **Donker** (`MAPNIK` met nachtfilter), **Satelliet** (`AthenaMapTileSources.satellite`) + knop **"Passend zoomen"** (zoomt via `zoomToBoundingBox` op alle zichtbare getelde UTM-hokken & markers).
   - **Gecombineerde datalaag (`OverviewDataset`, geladen op `Dispatchers.IO`):**
     - Laadt alle `CoordinatorSubmissionEntity`, `CoordinatorObservationEntity` en `CoordinatorStationVisitEntity`.
     - Bevat een schakelaar **"Inclusief eigen tellingen"** (standaard AAN als de projectverantwoordelijke zelf lokale waarnemingen/bezoeken heeft): voegt lokale `ObservationEntity` en `StationVisitEntity` toe met waarnemernaam = `profile.fullName` (of *"Eigen telling"*) en een duidelijke badge `"Eigen telling"`.
   - **Visuele weergave van ALLE getelde UTM-hokken (snelle Canvas-overlay `CountedUtmBlocksOverlay`):**
     - Berekent op `Dispatchers.Default` voor elk uniek geteld UTM-hok de 4 WGS84-hoekpunten via `AssignedRouteGeometry` / `UtmUtil.parseAssignedBlock`.
     - Kleurcodering (met compacte, uitklapbare Glassmorph legenda):
       - **Groen gevuld (transparant) + heldere groene rand (`vt5_green`):** Geteld UTM-hok mét minstens één waarneming. Label in het midden van het hok: bijv. `DS9876` + `3 ex. • R1,R2`.
       - **Cyaan gevuld (transparant) + cyaan rand (`vt5_glass_cyan_bright`):** Geteld UTM-hok met enkel nulwaarneming(en) (`NO_RESPONSE` / `ABORTED_*`). Label: `DS9877 • 0 ex.`.
       - **Optioneel oranje stippelrand (`vt5_orange`):** Toegewezen maar nog niet getelde UTM-hokken uit de inzendingen (togglebaar).
     - Tekent alles direct op de `Canvas` met hergebruikte `Point`-instanties (geen zware per-hok `Polygon`-overlays, dus vlot bij 50+ UTM-hokken!).
   - **Visuele weergave van ALLE ingezonden waarnemingen (`OverviewMarkersOverlay`):**
     - Tekent voor elke zichtbare waarneming met geldige coördinaten een duidelijke, goed zichtbare marker (met consistente kleur per waarnemer óf per soort — bijv. kleur per waarnemer uit een goed leesbaar palet, en een duidelijk cijferbadge indien `individualCount > 1`).
     - Tekent tevens subtiele **simultane stippellijnen (`A ---- B`)** voor waarnemingen met dezelfde `observerKey + simultaneousGroupId`, en een opvallende **cyaan highlight-ring** rond de momenteel geselecteerde marker!
     - Tekent (indien filter *"Toon nulwaarnemingen"* aan staat) kleine cyaan puntjes voor bezochte nul-standplaatsen.
   - **Interactieve Glassmorph Popup-laag (`view_coordinator_marker_popup.xml`):**
     - **GEEN standaard witte osmdroid `InfoWindow`!** Gebruik een echte zwevende Glassmorph `MaterialCardView`-overlay onderaan op de kaart (`vt5_glass_card_bg`, radius 20dp, `vt5_glass_cyan_stroke` 1.5dp, `bg_vt5_glass_top_highlight`, zichtbaarheid met nette fade/slide animatie).
     - **Hit-testing bij tikken op de kaart:**
       1. Zoek alle zichtbare waarnemingsmarkers binnen `36dp` van het tikpunt (gesorteerd op afstand).
       2. Als er één of meer markers gevonden zijn: open de popup-laag met alle belangrijke gegevens:
          - **Header:** Soort + prominente **Aantal-badge** (bv. `Steenuil • 2 ex.`), gedragstype (bv. `Duet / paar`), en sluitknop `×` (≥ 44dp).
          - **Kernrij 1 (Datum + Uur + Ronde):** bv. `14/04/2026 om 21:42 • Ronde 2 (code A)`
          - **Kernrij 2 (Naam waarnemer):** bv. `Waarnemer: Jan Peeters` (+ badge `"Eigen telling"` indien lokaal, of e-mailadres in subtitel).
          - **Kernrij 3 (Locatie & peiling):** UTM-hok + kwadrant (`DS9876 • Kwadrant 2`), richting/afstand indien aanwezig.
          - **Kernrij 4 (Protocol, Weer & Opmerkingen):** reactiefase/latentie, simultaan-status, compacte weersamenvatting, en opmerkingen (indien ingevuld).
          - **Overlappende markers (cruciaal!):** Als er meerdere markers binnen `36dp` lagen (bv. Ronde 1 en Ronde 2 op dezelfde boomgaard), toon bovenaan de popup een compacte pagineringsbalk `◀  1 / 3  ▶` (knoppen ≥ 44dp) zodat de projectverantwoordelijke moeiteloos door alle waarnemingen op die plek bladert!
       3. Als er géén marker binnen `36dp` lag maar de gebruiker op een **geteld UTM-hok** tikte: toon in dezelfde Glassmorph popup-laag een **UTM-hok samenvatting** (UTM-code, getelde rondes, namen van waarnemer(s), totaal aantal exemplaren, aantal waarnemingen en aantal nulbezoeken).
       4. Tikken buiten hokken/markers sluit de popup-laag netjes.
   - **Glassmorph Filter- & Samenvattingsbalk bovenaan:**
     - Live teller: bv. `18 hokken geteld • 42 waarnemingen (51 ex.) • 6 waarnemers`.
     - Uitklapbaar/compact filterpaneel met:
       - **Jaar-spinner** (`Alle jaren`, `2026`, ...) — met `bg_vt5_glass_spinner` + `bg_vt5_glass_dropdown` (NOOIT wit!).
       - **Waarnemer-spinner** (`Alle waarnemers`, `Eigen tellingen`, `Jan Peeters`, ...) — eveneens donkere glass-dropdown.
       - **Ronde-chips** (`Alle`, `R1`, `R2`, `R3`).
       - **Toggles:** `"Eigen tellingen"` en `"Nulwaarnemingen"`.
2. **Toegang koppelen:**
   - Koppel de knop **"Overzichtskaart openen"** in `AdministrationActivity.kt` aan `CoordinatorOverviewMapActivity`.
   - Voeg (optioneel en zeer handig) in `StartActivity.kt` voor gebruikers met `role == PROJECT_COORDINATOR` ook een duidelijke verwijzing/knop toe naar de Overzichtskaart (of direct via de Administratie-knop).

WAAROM DIT MOET WIJZIGEN:
- Biedt de projectverantwoordelijke in één oogopslag een compleet geografisch totaaloverzicht van het hele telgebied: welke UTM-hokken zijn al geteld, waar zitten de territoria/waarnemingen, en wie heeft wat wanneer geteld.
- De zwevende Glassmorph popup-laag met overlap-paginering voorkomt onleesbare standaard-ballonnetjes en garandeert dat elke afzonderlijke waarneming inspecteerbaar blijft.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `MapFragment` voor veldwerk en `NavigationActivity` blijven 100% onaangetast.
- Alle zware berekeningen (DB-queries, UTM-polygonen, filteren) gebeuren off-main op `Dispatchers.IO` / `Dispatchers.Default`.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (donkere glass-dropdowns, zwevende Glassmorph popup-kaart, tekst ≥ 11sp, tikdoelen ≥ 44dp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven (nu een grote feature-oplevering klaar is, is een nieuwe release-editie in `WhatsNewCatalog.kt` zeer zinvol!).
```
