# Athena — Geïntegreerde Master-Agent-Prompts: Veldwerk-Audit, Databasebeheer, Administratie & Coördinator-Totaalkaart

**Gekoppeld aan:** De bestaande codebase (startend vanaf Room **v4**: `StartActivity`, `MainActivity`, `AssignedRouteActivity`, `NavigationActivity`, `MapFragment`, `ObservationsFragment`, `ObservationEditorDialog`, `UserProfileStore`, `FieldSurveyVisitStore`, `AthenaDatabase`, `ProjectDataJsonStore`, `SurveyExportManager`) en `GLASSMORPH-HUISSTIJL.md`.
**Bevat:** Alle opdrachten uit de veldwerk-audit én alle opdrachten uit `docs/ATHENA-AGENT-PROMPTS-DB-ADMIN.md`, samengevoegd in **één enkele conflictvrije uitvoeringsvolgorde (Prompt 1 t/m Prompt 11)** met eenduidige Room-migraties (**v4 → v5 → v6**), zonder dubbele DAO-methodes of overlappende layout-wijzigingen.
**Bedoeld gebruik:** Kopieer per nieuwe chat exact één prompt (strikt in volgorde **1 → 11**) en voer die uit met **Gemini Neon (High)**. Zo blijft de context per chat compact, scherp afgebakend en foutvrij.

**Vaste werk- & bouwregels in elke prompt (conform `GEMINI.md`):**
1. **Nooit unit-tests / test-units** bouwen of toevoegen (`app/src/test` en `app/src/androidTest` ongemoeid laten en geen test-taken draaien).
2. **Na elke succesvolle integratie verplicht `:app:assembleDebug` draaien** en alle eventuele fouten direct oplossen tot de build volledig slaagt.
3. **Glassmorph-huisstijl strikt respecteren (`GLASSMORPH-HUISSTIJL.md`)** voor alle nieuwe/gewijzigde schermen, kaarten, dialogen, knoppen, invoervelden, spinners en popups (geen losse hex-codes, geen standaard witte Android-dropdowns, tekst ≥ 11sp, tikdoelen ≥ 44dp, rekening houden met `NightVisionHelper` op kaart- en navigatieschermen).
4. **Na elke codeaanpassing expliciet vragen** of er een nieuwe *"Wat is nieuw?"*-tekst (`WhatsNewCatalog.kt`) moet worden uitgeschreven.
5. **Zero-regressie:** Bestaande Room-data (v1–v4), UTM/MGRS-berekeningen, OSRM-routering, audio-veldprotocol (`ProtocolAudioService`), SAF-opslag (`AthenaStorage`) en auto-update blijven volledig intact. Room-entiteiten en DAO's blijven in **Java** (`annotationProcessor(libs.androidx.room.compiler)` — géén KSP/KAPT toevoegen).

---

## Voortgangsoverzicht (strikte conflictvrije uitvoeringsvolgorde)

### Deel 1 — Veldwerk-Audit: Startscherm, Losgekoppelde Navigatie, Standplaatsen & Simultane Pijlen
- [ ] **Prompt 1** — Startscherm met extra knoppen & volledige ontkoppeling van Navigatie (min. 1 UTM-hok met 4 kwadranten, louter informatieve routestandplaatsen, terugkeer via *"Navigatie afsluiten"*)
- [ ] **Prompt 2** — *"Start protocol"* vanaf startscherm → roterende veldkaart, eenmalige opslag van exacte GPS-standplaats (`OUTCOME_IN_PROGRESS`), *"verrekijker + pijl"*-marker & groene *"checked-V in een cirkel"* op Overzichtskaart
- [ ] **Prompt 3** — Room-migratie **v4→v5** (`simultaneous_links` / `SimultaneousLinkEntity`), `SimultaneousLinkBuilder` (dichtstbijzijnde exemplaren via MST) & reproduceerbare opslag/export in Room, `ProjectDataJsonStore` en GeoJSON
- [ ] **Prompt 4** — Multi-exemplaar simultane registratieflow (exact aantal > 1 + individuele tijdsregistratie per kaartlocatie) & kaartweergave (standplaats→exemplaar-pijlen + groene *dashed* pijlen `◄- - - -►`)

### Deel 2 — Databasebeheerscherm & Interactieve Kaart-herpositionering
- [ ] **Prompt 5** — Fundament voor Databasebeheer: `ObservationGeometryHelper`, `ObservationDataEvents` (live kaart-sync), atomaire batch-update incl. herberekening van `simultaneous_links` & verbeterd `ObservationsFragment`
- [ ] **Prompt 6** — Volledig Databasebeheerscherm (`ObservationManagerActivity`) in Glassmorph-huisstijl (alle velden van waarnemingen & nulwaarnemingen/standplaatsen bewerken en veilig verwijderen)
- [ ] **Prompt 7** — Interactieve Kaart-editor (`LocationRepositionMapActivity`) voor verplaatsen van één/meerdere roepende exemplaren & afspeelplaats met live groene *dashed* pijlen, automatische link-herberekening & dubbele bevestiging

### Deel 3 — Gebruikersrol, Administratiescherm, E-mailroutine & Coördinator-Totaalkaart
- [ ] **Prompt 8** — Gebruikersrol (`Gewone waarnemer` vs `Projectverantwoordelijke`) & gegevens projectverantwoordelijke in profiel, `StartActivity` en `MainActivity`
- [ ] **Prompt 9** — `AthenaExchangeManager` (volledige & deel-exports incl. `simultaneousLinks` & standplaatsen), `AdministrationActivity` (Glassmorph) & e-mailroutine met `FileProvider`-bijlage
- [ ] **Prompt 10** — Room-migratie **v5→v6** (coördinatortabellen incl. `coordinator_simultaneous_links`), `CoordinatorImportManager` met overschrijf-/updatelogica per waarnemer & geconsolideerde CSV/GeoJSON-export
- [ ] **Prompt 11** — Totaalkaart voor Projectverantwoordelijke (`CoordinatorOverviewMapActivity`) met alle getelde UTM-hokken, groene `✓`-standplaatsen, peilingspijlen, groene *dashed* pijlen, filters & zwevende Glassmorph popup-laag

---

## Deel 1 — Veldwerk-Audit: Startscherm, Losgekoppelde Navigatie, Standplaatsen & Simultane Pijlen

### Prompt 1 — Startscherm met extra knoppen & volledige ontkoppeling van Navigatie

```text
TAAK — Athena Prompt 1/11: Extra knoppen op Startscherm & volledige ontkoppeling van Navigatie

CONTEXT:
Athena is een Android-app (XML/Views, Material 3, ViewBinding, Kotlin + Java Room-laag zonder KSP/KAPT, huidige Room-versie: v4).
Na een audit met de projectverantwoordelijken moet de navigatie **volledig losgekoppeld** worden van de veld- en overzichtskaart:
1. Op het startscherm (`StartActivity`, `activity_start.xml`) komen duidelijke hoofdknoppen: **"Start navigatie"**, **"Start protocol"**, **"Overzichtskaart & waarnemingen"** en **"App afsluiten"**.
2. Vanuit **"Start navigatie"** kiest de waarnemer in `AssignedRouteActivity` welke UTM-hokken hij deze avond wil afwerken (**ALTIJD MINIMUM 1 volledig UTM-hok met 4 kwadranten**). Daarna wordt de route berekend en kan hij op pad.
3. De door de routeplanner automatisch berekende standplaatsen (op de weg gesnapte afspeelpunten) zijn **LOUTER INFORMATIEF** en mogen **NOOIT worden opgeslagen** in `UserProfileStore`, Room of `athena-project-data.json`.
4. Zodra de waarnemer op een geschikte afspeellocatie aangekomen is, keert hij vanuit `NavigationActivity` rechtstreeks terug naar het startscherm via de knop **"Navigatie afsluiten"** — er is geen directe sprong meer van navigatie naar het protocol of van de veldkaart naar de navigatie (en ook geen navigatie-icoon meer in de toolbar van `MainActivity`).

BETROKKEN BESTANDEN:
- app/src/main/res/layout/activity_start.xml
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt
- app/src/main/res/layout/dialog_profile_settings.xml
- app/src/main/res/menu/main_toolbar_menu.xml
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/res/layout/fragment_map.xml
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/layout/activity_assigned_route.xml
- app/src/main/java/be/npmiddenkust/athena/AssignedRouteActivity.kt
- app/src/main/res/layout/activity_navigation.xml
- app/src/main/java/be/npmiddenkust/athena/NavigationActivity.kt
- app/src/main/java/be/npmiddenkust/athena/UserProfileStore.kt
- app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Startscherm (`activity_start.xml` & `StartActivity.kt`):**
   - Verwijder de losse `FloatingActionButton` `start_navigation` rechtsboven in `activity_start.xml` zodat navigatie niet dubbel aanwezig is. (Behoud `welcome_info`, `whats_new_info` + `whats_new_badge`, en `profile_settings`.)
   - Plaats in de hoofd-`MaterialCardView` (`vt5_glass_card_bg`, radius 24dp, `vt5_glass_cyan_stroke`) duidelijke, goed leesbare Glassmorph-knoppen (allemaal `minHeight="52dp"`, tekst ≥ 15sp):
     - **`btn_start_navigation`** (`Widget.VT5.Button.Secondary` met richtingsicoon `@drawable/ic_menu_directions`): tekst **"Start navigatie"**.
       - Controleert of profiel volledig is, thuisadres bekend is en minstens 1 UTM-hok is toegewezen (anders duidelijke Toast + open profielinstellingen).
       - Opent `AssignedRouteActivity`.
     - **`btn_start_protocol`** (`Widget.VT5.Button.Primary`): tekst **"Start protocol"**.
       - Controleert of profiel volledig is en minstens 1 UTM-hok is toegewezen.
       - Opent `MainActivity` met extra `MainActivity.EXTRA_LAUNCH_MODE = MainActivity.LAUNCH_MODE_START_PROTOCOL` (de exacte GPS-standplaats-opslag wordt in Prompt 2 verder afgewerkt; zorg in Prompt 1 al dat `MainActivity` de extra doorgeeft en de kaart in veldwerkmodus opent).
     - **`save_and_continue`** (`Widget.VT5.Button.Secondary`): label **"Overzichtskaart & waarnemingen"** (`R.string.start_open_overview_and_observations`). Opent `MainActivity` met `MainActivity.LAUNCH_MODE_OVERVIEW`.
     - **`exit_app`** (`Widget.VT5.Button.Outlined`): blijft **"App afsluiten"**.
   - Verwijder in `dialog_profile_settings.xml` en `StartActivity.kt` de knop `generate_assigned_route` en `route_generation_status` (profielinstellingen beheren enkel persoonsgegevens, thuisadres en toegewezen UTM-hokken; avond-hokselectie en routeplanning gebeuren uitsluitend via **"Start navigatie"** op het startscherm).
2. **Volledige ontkoppeling uit `MainActivity` en `MapFragment`:**
   - `main_toolbar_menu.xml` & `MainActivity.kt`:
     - Verwijder `R.id.action_navigation` volledig uit menu en listener (geen witte ruit / navigatie-icoon meer in de bovenbalk van de kaarten!).
     - Verwijder `EXTRA_START_PROTOCOL_LAT`, `EXTRA_START_PROTOCOL_LON`, `EXTRA_START_PROTOCOL_LABEL` en `handleStartProtocolIntent(...)` uit `MainActivity.kt`; vervang dit door `EXTRA_LAUNCH_MODE` (`LAUNCH_MODE_START_PROTOCOL` / `LAUNCH_MODE_OVERVIEW`).
   - `fragment_map.xml` & `MapFragment.kt`:
     - Verwijder `btn_navigate_next` volledig uit `fragment_map.xml` (herkoppel de constraints van bovenliggende knoppen netjes op `@id/btn_start_protocol`).
     - Verwijder uit `MapFragment.kt` alle navigatie-koppeling: `navigationRoutePlan`, `pendingNavigationProtocolStart`, `navigationAdvancedForSessionMillis`, `NavigationProtocolStartRequest`, `requestStartProtocolFromNavigation(...)`, `consumeNavigationProtocolStart(...)`, `advanceNavigationOnceForProtocol(...)`, `updateNavigationAfterProtocol(...)`, `displayNavigationButton(...)` en `refreshNavigationRoutePlan()`.
3. **Vrijstaande routeplanner (`AssignedRouteActivity.kt` & `activity_assigned_route.xml`):**
   - **Avond-hokselectie met harde minimum-eis (min. 1 UTM-hok = 4 kwadranten):**
     - Laad alle toegewezen UTM-hokken uit het profiel en toon ze direct op de kaart en in `route_blocks_group`, met duidelijke instructie *"Kies de UTM-hokken voor deze avond (min. 1 hok = 4 kwadranten) en tik op 'Route berekenen'"*. Bereken de route pas nadat de gebruiker op **"Route berekenen"** tikt (niet blind bij het openen van het scherm).
     - Valideer bij selectie én bij `calculateRoute()`:
       - `selectedBlockCodes.size >= 1`
       - Elk geselecteerd UTM-hok heeft exact 4 kwadranten (`geometry.quadrantCenters.size == 4`), dus totaal geselecteerde kwadranten `>= 4`.
       - Toon in `route_selection_count` expliciet zowel het aantal hokken als kwadranten, bv. `"2 van 5 UTM-hokken geselecteerd (8 kwadranten)"`.
       - Als `selectedBlockCodes.isEmpty()`: blokkeer `recalculateRoute` en `startNavigation` en toon duidelijke melding `"Selecteer minstens 1 UTM-hok (4 kwadranten)."`
   - **Automatisch berekende standplaatsen zijn LOUTER INFORMATIEF (NOOIT opslaan!):**
     - **Verwijder `UserProfileStore.saveAssignedStandplaatsen(...)` volledig** uit `AssignedRouteActivity.calculateRoute()`!
     - **Verwijder `UserProfileStore.saveNavigationRoutePlan(...)` volledig** uit `AssignedRouteActivity.kt`!
     - Verwijder ook `userSelectedStandplaatsen` uit `AssignedRouteActivity` zodat de route altijd netjes vanuit het thuisadres langs de 4 kwadranten van elk gekozen hok berekend wordt en louter informatief op de kaart staat.
     - Voeg in `activity_assigned_route.xml` een compacte, heldere Glassmorph-infotekst toe (≥ 11sp, `vt5_glass_subtitle_text`): *"De weergegeven afspeelpunten langs de route zijn louter informatief en worden niet opgeslagen."*
     - Geef de route bij klikken op **"Start navigatie"** uitsluitend in-memory door via `Intent`-extras naar `NavigationActivity`.
4. **Vrijstaande navigatie (`NavigationActivity.kt` & `activity_navigation.xml`):**
   - Verwijder `btn_start_station_protocol` uit `activity_navigation.xml` en `openProtocolForCurrentTarget()` uit `NavigationActivity.kt`.
   - Hernoem knop `stop_navigation` naar tekst **"Navigatie afsluiten"** (`R.string.nav_close`).
   - Laat `stop_navigation` bij klikken expliciet terugkeren naar `StartActivity`:
     ```kotlin
     val intent = Intent(this, StartActivity::class.java).apply {
         addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
     }
     startActivity(intent)
     finish()
     ```
   - Verwijder het laden/opslaan van `NavigationRoutePlan` uit `UserProfileStore` in `NavigationActivity` (`persistNavigationProgress()` en de `readNavigationRoutePlan`-tak in `onCreate` verwijderen; als `Intent`-extras ontbreken, toon korte melding en `finish()`).
   - Bij aankomst binnen de straal van een informatief richtpunt (`arriveAtTarget`):
     - Laat `btn_skip_to_next_station` (tekst **"Volgend richtpunt"**) zichtbaar zolang er nog een volgend punt is.
     - Toon in `navigation_status`: *"Informatief richtpunt bereikt. Kies een geschikte plek en tik op 'Navigatie afsluiten' om op het startscherm 'Start protocol' te kiezen."*
     - De knop **"Navigatie afsluiten"** blijft altijd prominent bereikbaar onderaan in het Glassmorph-paneel.
5. **Opschoning oude route-standplaatsen (`UserProfileStore.kt` & `ProjectDataJsonStore.kt`):**
   - Filter in `UserProfileStore.decodeAssignedStandplaatsen(...)` alle oude records met `source == "ROUTE"` eruit, zodat eerder opgeslagen automatische route-standplaatsen (rode onbezochte stippen) onmiddellijk van alle kaarten verdwijnen!
   - Schrijf in `ProjectDataJsonStore.kt` geen `source == "ROUTE"` standplaatsen en geen `navigationRoute` meer weg.

WAAROM DIT MOET WIJZIGEN:
- Voorkomt verwarring in het veld tussen navigatie en protocol, en voorkomt vervuiling van kaarten en exports met niet-bezochte OSRM-routepunten.

BEWAKING CORE-FUNCTIONALITEIT:
- OSRM fiets- en autoroutering (`OsrmBikeRouteService`), PNG-route-export, offline kaarttegel-caching (`OfflineMapCacheManager`), spraakbegeleiding (TTS) en roodlicht-nachtzichtmodus (`NightVisionHelper`) in `NavigationActivity` blijven volledig intact.
- Bestaande Room-database (v4) blijft in deze stap ongewijzigd.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (geen losse hex-codes, min. 44dp tikdoelen, tekst ≥ 11sp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 2 — 'Start protocol' → Roterende veldkaart, eenmalige standplaats-opslag & Overzichtskaart-markers

```text
TAAK — Athena Prompt 2/11: 'Start protocol' vanuit Startscherm → Roterende Veldkaart, eenmalige standplaats-opslag & Overzichtskaart-markers

CONTEXT:
In Prompt 1 is de navigatie volledig losgekoppeld en heeft het startscherm de knoppen **"Start navigatie"**, **"Start protocol"** en **"Overzichtskaart & waarnemingen"**.
Nu werken we de volledige standplaats-levenscyclus en kaartmarkers uit volgens de afspraken van de projectverantwoordelijken:
1. Zodra de gebruiker op zijn gekozen afspeellocatie in het startscherm op **"Start protocol"** tikt, komt hij direct in de **roterende veldkaart** (`MapFragment`, `isOverviewMode = false`).
2. Zijn **precieze GPS-locatie** wordt **de allereerste keer meteen opgeslagen** als standplaats en op de roterende veldkaart getoond met de **'verrekijker + pijl'-marker** (`ic_bird_hide` + rode/nachtzicht-pijl).
3. Op de **Overzichtskaart** (`isOverviewMode = true` in `MapFragment`) worden alle opgeslagen standplaatsen weergegeven met de **groene 'checked-V in een cirkel'-markering** (`#43A047` groene cirkel met witte rand en wit vinkje `✓`).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/data/StationVisitEntity.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDao.java
- app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt
- app/src/main/java/be/npmiddenkust/athena/ProtocolState.kt
- app/src/main/java/be/npmiddenkust/athena/ProtocolAudioService.kt
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/layout/fragment_map.xml
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Directe eenmalige opslag van de standplaats in Room (`StationVisitEntity.java`, `SurveyDao.java`, `FieldSurveyVisitStore.kt`):**
   - Voeg in `StationVisitEntity.java` (blijft Java!) de constante toe:
     - `public static final String OUTCOME_IN_PROGRESS = "IN_PROGRESS";`
   - Voeg in `SurveyDao.java` (blijft Java!) deze exacte methodes toe (worden in latere prompts hergebruikt — geen duplicaten aanmaken):
     - `@Update(onConflict = OnConflictStrategy.ABORT) int updateStationVisit(StationVisitEntity visit);`
     - `@Query("SELECT * FROM station_visits WHERE id = :stationVisitId LIMIT 1") StationVisitEntity findStationVisit(String stationVisitId);`
     - `@Query("DELETE FROM station_visits WHERE id = :stationVisitId") int deleteStationVisit(String stationVisitId);`
     - `@Query("SELECT * FROM field_survey_visits WHERE id = :visitId LIMIT 1") FieldSurveyVisitEntity findFieldSurveyVisitById(String visitId);`
   - Voeg in `FieldSurveyVisitStore.kt` toe:
     - `startStationVisit(context, utmCode, quadrant, latitude, longitude, startedAtMillis): StationVisitEntity`:
       - Garandeert atomair in `database.runInTransaction` een `FieldSurveyVisitEntity` (ronde 1/2/3 via `proposeWithDao`) en maakt direct een `StationVisitEntity` aan met de **exacte initiële GPS-coördinaten** (`latitude`, `longitude`), `utmCode`, `quadrant`, `startedAtMillis` en `outcome = StationVisitEntity.OUTCOME_IN_PROGRESS`.
     - `finalizeStationVisit(context, stationVisitId, endedAtMillis, playbackDurationSeconds, outcome, weather, notes): StationVisitEntity`:
       - Werkt het bestaande `StationVisitEntity` bij (`outcome`, `endedAtMillis`, `playbackDurationSeconds`, weer, notities) **zonder** `latitude` en `longitude` te overschrijven (de eenmaal vastgelegde standplaats blijft exact behouden!).
       - Wanneer tijdens een protocol een waarneming wordt opgeslagen, wordt de actieve `StationVisitEntity` automatisch geüpdatet naar `OUTCOME_OBSERVATION`.
     - `deleteStationVisitIfEmpty(context, stationVisitId)` voor het geval de gebruiker een `IN_PROGRESS` protocol direct afbreekt zonder waarnemingen (na bevestiging).
2. **`ProtocolState.kt` & `ProtocolAudioService.kt`:**
   - Voeg `val stationVisitId: String = ""` toe aan `ProtocolUiState` en laat `ProtocolSessionController.startProtocol(...)` / `ProtocolAudioService` deze `stationVisitId` bewaren gedurende de volledige sessie (en leegmaken bij `resetToIdle()`).
3. **Naadloze start vanuit `StartActivity` → `MainActivity` → `MapFragment`:**
   - In `MainActivity.kt`:
     - Werk `EXTRA_LAUNCH_MODE` volledig uit:
       - `LAUNCH_MODE_START_PROTOCOL`: schakel naar `MapFragment`, forceer roterende veldkaart (`isOverviewMode = false`) en roep `mapFragment.requestStartProtocolFromStartScreen()` aan.
       - `LAUNCH_MODE_OVERVIEW`: schakel naar `MapFragment` in Overzichtskaart-modus (`isOverviewMode = true`) zodat de waarnemer meteen zijn volledige Overzichtskaart met groene `✓`-standplaatsen en waarnemingen ziet!
   - In `MapFragment.kt`:
     - **`requestStartProtocolFromStartScreen()`:**
       - Zorgt dat `isOverviewMode = false` (roterende veldkaart + kompas-rotatie + GPS aan).
       - Als een protocol al loopt: toon gewoon de lopende protocol-overlay op de veldkaart (nooit dubbel starten!).
       - Als GPS-positie (`locationOverlay?.myLocation`) direct beschikbaar is: sla de standplaats meteen **de allereerste keer** op via `FieldSurveyVisitStore.startStationVisit(...)` en start het protocol met de verkregen `stationVisitId`.
       - Als GPS nog aan het locken is: zet `pendingAutoStartProtocolOnFirstGpsFix = true`, toon een duidelijke Glassmorph-statusmelding (*"GPS-positie bepalen om standplaats vast te leggen..."* met annuleerknop) en start het protocol automatisch zodra de allereerste GPS-fix binnenkomt!
       - Verwijder `btn_pick_playback_point` ("Afspeelpunt op kaart kiezen") uit `fragment_map.xml` (herkoppel constraints netjes op `btn_start_protocol`), omdat standplaatsen voortaan altijd op de exacte GPS-locatie van de waarnemer worden vastgelegd.
4. **Markers op Veldkaart vs. Overzichtskaart (`MapFragment.kt`):**
   - **Roterende Veldkaart (`isOverviewMode == false`):**
     - De live positie én de vastgelegde protocol-standplaats van de waarnemer worden getoond met de **'verrekijker + pijl'-marker** (`HeadingArrowOverlay` met `ic_bird_hide` + richtingspijl).
     - **Belangrijk:** Zodra het protocol gestart is op de eenmaal opgeslagen precieze locatie `(state.stationLatitude, state.stationLongitude)`, veranker de 'verrekijker + pijl'-marker tijdens het actieve protocol op die exacte opgeslagen standplaatslocatie (met nog steeds live roterende kompasrichting!), zodat GPS-drift tijdens het luisteren het vertrekpunt van de peilingspijlen en de zichtbare standplaats niet verschuift.
     - Zodra de standplaats opgeslagen is, triggert `ProjectDataJsonStore.syncAsync(context)` direct.
   - **Overzichtskaart (`isOverviewMode == true`):**
     - Laad in `MapFragment.loadRoomObservations()` **ALLE opgeslagen `StationVisitEntity`-records** via `dao.getAllStationVisits()` (vervang `todayStationVisits` door `allStationVisits: List<StationVisitEntity>`).
     - Verzamel voor de Overzichtskaart alle unieke echte standplaatsen uit:
       1. `allStationVisits` (met geldige lat/lon);
       2. Eventuele oudere `loadedObservations` met `hasObserverCoordinates == true` waarvoor nog geen `StationVisitEntity` in de buurt (< 25 m op dezelfde datum/UTM) bestaat.
     - Teken in `AssignedQuadrantPointsOverlay` op de **Overzichtskaart** (`isOverviewMode == true`) al deze opgeslagen standplaatsen met de **groene 'checked-V in een cirkel'-markering** (`map_station_visited_observation` `#43A047`, witte rand, wit vinkje `✓`; in roodlicht-modus aangepast zonder fel groen). Verwijder het tekenen van rode onbezochte route-standplaatsen (`StationNightStatus.UNVISITED`) en `source == "ROUTE"` volledig!
     - Zorg dat `fitOverviewToObservations(...)` op de Overzichtskaart zowel `loadedObservations` als `allStationVisits` meeneemt in de bounding box, zodat ook standplaatsen zonder uilenwaarneming (nulwaarnemingen) netjes in beeld komen.

WAAROM DIT MOET WIJZIGEN:
- Elke standplaats wordt nu exact op het moment van aankomst en protocolstart één keer nauwkeurig vastgelegd, met de vertrouwde verrekijker+pijl op de roterende veldkaart en blijvend zichtbaar als groene `✓`-cirkel op de Overzichtskaart (zonder rode spookstippen).

BEWAKING CORE-FUNCTIONALITEIT:
- Kompas-rotatie (`HeadingArrowOverlay`), `ProtocolAudioService` (acclimatiseren, 3x afspelen, 5 min naluisteren, noodstop, bosuil-noodstop), afstandscirkels (`ProtocolDistanceRingsOverlay`), spraakinvoer en roodlicht-nachtzichtmodus blijven 100% intact.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 3 — Room-migratie v4→v5 (`simultaneous_links`), `SimultaneousLinkBuilder` & Reproduceerbare opslag/export

```text
TAAK — Athena Prompt 3/11: Room-migratie v4→v5 (`simultaneous_links`), `SimultaneousLinkBuilder` (dichtstbijzijnde exemplaren) & reproduceerbare JSON/GeoJSON-opslag

CONTEXT:
Athena gebruikt momenteel Room **v4** (`AthenaDatabase.java`, Java-entiteiten & DAO's met `annotationProcessor(libs.androidx.room.compiler)` — géén KSP/KAPT!).
Volgens de audit met de projectverantwoordelijken moeten bij simultaan meerdere roepende exemplaren op een standplaats:
1. Alle afzonderlijke roepende exemplaren met eigen locatie én eigen tijdsregistratie opgeslagen worden;
2. Vanuit de standplaats naar elk exemplaar een richtingspijl vertrekken;
3. Tussen **elk DICHTSTBIJZIJNDE exemplaar afzonderlijk** een **groene 'dashed' pijl** getekend én **reproduceerbaar opgeslagen** worden (zowel in Room als in JSON/GeoJSON) voor de Overzichtskaart én later voor de totaalkaart van de projectverantwoordelijke.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/data/SimultaneousLinkEntity.java (nieuw, Java!)
- app/src/main/java/be/npmiddenkust/athena/data/SimultaneousLinkBuilder.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDao.java
- app/src/main/java/be/npmiddenkust/athena/data/AthenaDatabase.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDatabaseProvider.kt
- app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt
- app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt
- app/src/main/java/be/npmiddenkust/athena/SurveyExportManager.kt

WAT ER MOET WIJZIGEN:
1. **Nieuwe Java Room-entiteit `SimultaneousLinkEntity.java` (`tableName = "simultaneous_links"`):**
   - `@Entity` met:
     - `foreignKeys`:
       - `fromObservationId` → `ObservationEntity.id` (`onDelete = ForeignKey.CASCADE`)
       - `toObservationId` → `ObservationEntity.id` (`onDelete = ForeignKey.CASCADE`)
     - `indices`:
       - `@Index("simultaneousGroupId")`
       - `@Index("fromObservationId")`
       - `@Index("toObservationId")`
       - `@Index("visitId")`
   - Velden:
     - `@PrimaryKey @NonNull public String id = "";`
     - `@NonNull public String simultaneousGroupId = "";`
     - `@Nullable public String visitId;`
     - `@NonNull public String fromObservationId = "";`
     - `@NonNull public String toObservationId = "";`
     - `public double fromLatitude;`
     - `public double fromLongitude;`
     - `public double toLatitude;`
     - `public double toLongitude;`
     - `public double distanceMeters;`
     - `@NonNull public String linkStyle = STYLE_GREEN_DASHED_ARROW;` (constante `public static final String STYLE_GREEN_DASHED_ARROW = "GREEN_DASHED_ARROW";`)
     - `public long createdAtMillis;`
2. **DAO, Database & Migratie v4→v5 (`SurveyDao.java`, `AthenaDatabase.java`, `SurveyDatabaseProvider.kt`):**
   - Voeg `SimultaneousLinkEntity.class` toe aan `AthenaDatabase.java`, verhoog `version` van `4` naar `5` (`exportSchema = true`).
   - Voeg in `SurveyDao.java` (blijft Java!) toe:
     - `@Insert(onConflict = OnConflictStrategy.REPLACE) void insertSimultaneousLinks(List<SimultaneousLinkEntity> links);`
     - `@Query("DELETE FROM simultaneous_links WHERE simultaneousGroupId = :groupId") void deleteSimultaneousLinksForGroup(String groupId);`
     - `@Query("DELETE FROM simultaneous_links WHERE fromObservationId = :observationId OR toObservationId = :observationId") void deleteSimultaneousLinksForObservation(String observationId);`
     - `@Query("SELECT * FROM simultaneous_links WHERE simultaneousGroupId = :groupId ORDER BY createdAtMillis") List<SimultaneousLinkEntity> getSimultaneousLinksForGroup(String groupId);`
     - `@Query("SELECT * FROM simultaneous_links ORDER BY createdAtMillis") List<SimultaneousLinkEntity> getAllSimultaneousLinks();`
     - `@Query("SELECT * FROM observations WHERE simultaneousGroupId = :groupId ORDER BY createdAtMillis") List<ObservationEntity> getObservationsInSimultaneousGroup(String groupId);`
   - Voeg in `SurveyDatabaseProvider.kt` `migration4To5` toe (`CREATE TABLE IF NOT EXISTS simultaneous_links (...)` + alle 4 `CREATE INDEX IF NOT EXISTS ...`) en registreer deze in `.addMigrations(migration1To2, migration2To3, migration3To4, migration4To5)`. Controleer na `:app:assembleDebug` dat `migration4To5` 1-op-1 overeenkomt met `app/schemas/be.npmiddenkust.athena.data.AthenaDatabase/5.json`!
3. **Nieuw `SimultaneousLinkBuilder.kt` (dichtstbijzijnde exemplaren via Minimum Spanning Tree):**
   - Definieer:
     - `data class SimultaneousNode(val id: String, val latitude: Double, val longitude: Double)`
     - `data class ComputedSimultaneousEdge(val fromId: String, val toId: String, val fromLatitude: Double, val fromLongitude: Double, val toLatitude: Double, val toLongitude: Double, val distanceMeters: Double)`
   - Implementeer `computeNearestEdges(nodes: List<SimultaneousNode>): List<ComputedSimultaneousEdge>`:
     - Filter op geldige coördinaten (`isFinite()`, lat `-90..90`, lon `-180..180`) en unieke `id`'s.
     - Als `size < 2`: retourneer `emptyList()`.
     - Bereken voor elk paar `(i, j)` de exacte geografische afstand in meters (`android.location.Location.distanceBetween`).
     - Bouw deterministisch de **Minimum Spanning Tree (Kruskal of Prim)** met tie-break op `(distanceMeters, min(idA, idB), max(idA, idB))`:
       - 2 exemplaren (A, B) → exact 1 pijl `A ↔ B`.
       - 3 exemplaren (A, B, C) → exact de 2 kortste verbindingen tussen dichtstbijzijnde exemplaren (nooit het lange spinnenweb).
       - $N$ exemplaren → exact $N - 1$ kortste verbindingen tussen elk dichtstbijzijnd exemplaar afzonderlijk.
   - Voeg gemaksmethode `buildEntities(groupId: String, visitId: String?, observations: List<ObservationEntity>, createdAtMillis: Long): List<SimultaneousLinkEntity>` toe.
4. **Atomaire opslag, ontkoppeling & herberekening in `FieldSurveyVisitStore.kt`:**
   - Voeg `saveSimultaneousObservationsBatch(...)` toe:
     - Parameters: `context`, `year`, `utmCode`, `surveyDate`, `stationLatitude`, `stationLongitude`, `startedAtMillis`, `stationVisitId: String?`, `observations: List<ObservationEntity>`.
     - Voert in één atomaire `database.runInTransaction` uit:
       1. Zorgt voor `FieldSurveyVisitEntity` en `SurveyRoundEntity`.
       2. Genereert één gezamenlijke `groupId = UUID.randomUUID().toString()`.
       3. Kent elke waarneming een unieke, opeenvolgende `observationCode` (`A`, `B`, `C`, ...) toe, zet `individualCount = 1`, `simultaneous = true`, `simultaneousGroupId = groupId`, `stationUtmCode = utmCode`, `visitId = visit.id`, `roundNumber = visit.roundNumber`, `roundId = surveyRound.id`, en `dao.insertObservation(obs)`.
       4. Genereert via `SimultaneousLinkBuilder.buildEntities(groupId, visit.id, observations, now)` alle onderlinge pijlen en slaat ze op met `dao.insertSimultaneousLinks(links)`.
       5. Werkt een meegegeven `stationVisitId` (indien niet leeg) bij naar `StationVisitEntity.OUTCOME_OBSERVATION`.
     - Retourneert `SavedSimultaneousBatch(observations: List<ObservationEntity>, links: List<SimultaneousLinkEntity>)`.
   - Voeg een centrale helper `rebuildSimultaneousLinksInTransaction(dao, groupId)` toe en gebruik deze in:
     - `applySimultaneousLinksInTransaction(...)`: ondersteun nu ook het **ontkoppelen** van simultane partners wanneer `simultaneous == false` of een gewijzigde `linkedSimultaneousIds`-lijst wordt doorgegeven (zodat wees-partners nooit op `simultaneous = true` blijven hangen) en herbouw de `simultaneous_links` voor alle betrokken groepen!
     - Nieuwe atomaire functie `deleteObservationSafely(context: Context, observationId: String)`: verwijdert de waarneming, controleert of er in de oude `simultaneousGroupId` nog maar 1 lid overblijft (zet daar dan `simultaneous = false` en `simultaneousGroupId = ""`), en herbouwt via `rebuildSimultaneousLinksInTransaction` de links voor overblijvende leden (≥ 2).
5. **Reproduceerbare JSON-opslag & GeoJSON-export (`ProjectDataJsonStore.kt` & `SurveyExportManager.kt`):**
   - **`ProjectDataJsonStore.kt`:**
     - Lees in `syncIfAccessible` ook `val simultaneousLinks = dao.getAllSimultaneousLinks()` uit Room.
     - Voeg onder `survey` een array `"simultaneousLinks"` toe waarin elke `SimultaneousLinkEntity` volledig wordt weggeschreven (`id`, `simultaneousGroupId`, `visitId`, `fromObservationId`, `toObservationId`, `fromLocation`, `toLocation`, `distanceMeters`, `linkStyle`, `createdAt`).
     - Neem `simultaneousLinks` mee in de `contentHash`-berekening.
   - **`SurveyExportManager.kt`:**
     - Laad in `ExportSourceData` ook `simultaneousLinks: List<SimultaneousLinkEntity>`.
     - Gebruik in `buildGeoJson` de opgeslagen `simultaneousLinks` uit Room (met fallback op `SimultaneousLinkBuilder.computeNearestEdges(...)` alleen voor oudere records zonder links) met extra properties `"link_style": "GREEN_DASHED_ARROW"` en `"afstand_m"`.

WAAROM DIT MOET WIJZIGEN:
- Maakt alle onderlinge pijlen tussen dichtstbijzijnde simultane exemplaren 100% deterministisch en blijvend reproduceerbaar in Room, JSON-backups, GeoJSON-exports, de Overzichtskaart en de coördinator-totaalkaart.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande v1–v4 tabellen en gebruikersdata blijven 100% behouden bij de migratie naar v5.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 4 — Multi-exemplaar simultane registratieflow (met tijdsregistratie) & Groene 'dashed' pijlen op kaart

```text
TAAK — Athena Prompt 4/11: Multi-exemplaar simultane registratieflow (met tijdsregistratie per kaartlocatie) & groene 'dashed' pijlen op de kaart

CONTEXT:
In Prompt 3 zijn `SimultaneousLinkEntity` (Room v5), `SimultaneousLinkBuilder` en `FieldSurveyVisitStore.saveSimultaneousObservationsBatch(...)` gebouwd.
Nu bouwen we de volledige veld-UX en kaartweergave:
1. Wanneer de gebruiker op een standplaats (afspeelpunt) in de waarneming aanduidt dat hij **méér dan 1 exemplaar simultaan** hoort roepen (bv. 2, 3, 4, ...), moet hij **evenveel locaties op de kaart plaatsen** als er roepende exemplaren aanwezig zijn — **elk met eigen tijdsregistratie**!
2. Vanuit de standplaats (afspeelpunt) vertrekt een **volle richtingspijl naar elk van deze punten** op de kaart.
3. Tussen **elk dichtstbijzijnd exemplaar afzonderlijk** wordt een **pijl in groene 'dashed'-stijl** (`◄- - - -►`) getekend (zowel als live preview tijdens het plaatsen, als blijvend op de veldkaart én de Overzichtskaart vanuit `simultaneous_links`).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/ObservationEditorDialog.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/layout/view_protocol_overlay.xml
- app/src/main/res/layout/dialog_simultaneous_point_confirm.xml (nieuw, Glassmorph)
- app/src/main/res/layout/dialog_manual_observation.xml
- app/src/main/res/values/colors.xml
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Exact aantal simultaan roepende exemplaren in `ObservationEditorDialog.kt` (en `dialog_manual_observation.xml`):**
   - Vervang in `ObservationEditorDialog.kt` de onprecieze `3+`-chip door een exacte keuze:
     - Chips **`1`**, **`2`**, **`3`**, **`4`** + een compacte Glassmorph stepper **`-` / aantal / `+`** (min. 44dp tikdoelen) zodat ook `5`, `6`, ... exact gekozen kan worden!
   - Voeg bij aantal `> 1` een duidelijke Glassmorph-melding toe (`vt5_glass_subcard_bg` met `vt5_glass_cyan_stroke`) + schakelaar (standaard AAN bij nieuwe veldwaarneming met aantal > 1):
     - *"Simultaan roepend: plaats alle N exemplaren afzonderlijk op de kaart (met tijdsregistratie). Exemplaar 1 van N is al geprikt (HH:mm); na bevestigen plaats je de overige N-1 exemplaren één voor één."*
   - Pas de tekst van de bevestigingsknop dynamisch aan:
     - Aantal `== 1`: **"Opslaan"**
     - Aantal `> 1` (en callback `onStartMultiSimultaneousPlacement` aanwezig): **"Plaats exemplaar 2 van N"**!
   - Ondersteun exact dezelfde multi-exemplaar-keuze ook bij handmatige waarneming (`showManualObservationDialog` in `MapFragment.kt` / `dialog_manual_observation.xml`).
2. **Begeleide multi-locatie plaatsingsflow met tijdsregistratie (`SimultaneousPlacementSession` in `MapFragment.kt`):**
   - Voeg `SimultaneousPlacementSession` toe in `MapFragment.kt`:
     - Bevat: `stationPoint`, `stationUtmCode`, `stationQuadrant`, `stationVisitId`, `protocolStartedAtMillis`, `isProtocolObservation`, `totalExpectedCount` (≥ 2), `templateObservation` (soort, gedrag, type, weer, triggerPhase, notitie) en `placedObservations: MutableList<ObservationEntity>` (bevat bij start al exemplaar 1 met eigen `latitude`, `longitude`, `observedAtMillis` en `observationTime`).
   - **Flow voor exemplaar 2 t/m N:**
     - Toon een prominente Glassmorph prik-banner bovenaan de kaart (hergebruik/verruim `layout_protocol_pick_banner` zodat deze zowel tijdens als buiten een actief protocol werkt!):
       - *"Plaats simultaan exemplaar 2 van 3 op de kaart — tik waar je dit exemplaar hoort roepen"*
       - Knoppen (≥ 44dp): **"Vorige ongedaan"** (indien ≥ 2 geplaatst) en **"Annuleren"**.
     - **Live kaartpreview:** Teken tijdens de sessie direct op de kaart:
       - Preview-markers voor elk al geplaatst exemplaar (`Ex. 1`, `Ex. 2`, ...);
       - Gele richtingspijlen vanaf `stationPoint` naar elk geplaatst exemplaar;
       - **Groene dashed pijlen (`◄- - - -►`)** tussen de dichtstbijzijnde al geplaatste exemplaren (via `SimultaneousLinkBuilder.computeNearestEdges(...)`).
     - **Bij tik op de kaart voor exemplaar k (`k = placedObservations.size + 1`):**
       - Leg **direct de exacte tijdsregistratie** vast (`tapMillis = System.currentTimeMillis()`, `tapTime = HH:mm`, `responseLatencySeconds`).
       - Open een zwevende **Glassmorph bevestigingsdialoog (`dialog_simultaneous_point_confirm.xml`)**:
         - Transparant venster + `MaterialCardView` (`vt5_glass_card_bg`, radius 20dp, `vt5_glass_cyan_stroke` 1.5dp, `bg_vt5_glass_top_highlight`).
         - Header: **"Simultaan exemplaar k van N"** + soort.
         - Locatie-info: `UTM-hok • Kwadrant`, richting in graden en afstand in meters vanaf standplaats.
         - **Tijdsregistratie-veld** (`Widget.VT5.TextInputLayout.Glass`): vooraf ingevuld met `HH:mm` van het tikmoment (plus exacte secondetijd `HH:mm:ss` als subtitel), aanpasbaar met `HH:mm`-validatie.
         - Optioneel kort opmerkingenveld voor dit exemplaar.
         - Knoppen (≥ 44dp):
           - **"Opnieuw prikken"** (`Widget.VT5.Button.Outlined`): sluit dialoog om opnieuw op de kaart te tikken.
           - **"Bevestig & plaats k+1/N"** (`Widget.VT5.Button.Primary`, als `k < N`) óf **"Alle N exemplaren opslaan"** (`Widget.VT5.Button.Primary`, als `k == N`).
     - **Definitief opslaan bij exemplaar N:**
       - Roep op `Dispatchers.IO` `FieldSurveyVisitStore.saveSimultaneousObservationsBatch(...)` aan met alle $N$ `ObservationEntity`-records (`individualCount = 1`, eigen tijd & locatie, gedeelde standplaats).
       - Synchroniseer `ProjectDataJsonStore.syncAsync(context)`.
       - Ruim de preview-sessie op, herlaad `loadedObservations`, `allStationVisits` en `loadedSimultaneousLinks`, werk `protocolSessionObservationCount += N` bij en toon duidelijke Toast (*"N simultane exemplaren + onderlinge pijlen opgeslagen"*).
3. **Kleurtokens & Groene 'dashed' pijlen op de kaart (`colors.xml` & `MapFragment.kt`):**
   - In `colors.xml`:
     - Wijzig `map_simultaneous_line` van `#FF6B6B` naar helder, hoog-contrast **groen** (`#22C55E`).
     - Voeg `map_simultaneous_line_red_light` (`#D98C3B1E`) toe zodat de roodlicht-nachtzichtmodus (`NightVisionHelper`) nachtzicht niet verstoort.
   - In `MapFragment.kt`:
     - Bewaar `loadedSimultaneousLinks: List<SimultaneousLinkEntity>` geladen in `loadRoomObservations()` via `dao.getAllSimultaneousLinks()`.
     - Verwijder de oude volledige-graaf ($K_n$) dubbele lus uit `syncObservationConnectionsOverlay()`.
     - Voed `observationConnectionsOverlay.setSimultaneousLinks(...)` rechtstreeks vanuit `loadedSimultaneousLinks` (met fallback op `SimultaneousLinkBuilder.computeNearestEdges(...)` alleen voor oudere `simultaneousGroupId`-groepen zonder tabelrijen) PLUS eventuele live preview-links!
     - **Tekenen in `ObservationConnectionsOverlay`:**
       - **1. Standplaats → exemplaar:** volle gele richtingspijl met pijlpunt bij het exemplaar (in roodlicht-modus aangepast).
       - **2. Groene 'dashed' pijl tussen dichtstbijzijnde exemplaren:**
         - Teken eerst de donkere casing-stippellijn en daarover de **groene dashed lijn** (`map_simultaneous_line` of `map_simultaneous_line_red_light`).
         - **Teken groene pijlpunten aan beide uiteinden (`◄- - - -►`)** (ca. `10dp` teruggetrokken vanaf het middelpunt van beide uilenmarkers zodat de rode stip vrij en leesbaar blijft, met dunne donkere omtrek voor contrast op satellietbeelden).
     - Gebruik in `confirmDeleteObservation(...)` voortaan `FieldSurveyVisitStore.deleteObservationSafely(...)` en herlaad daarna ook `loadedSimultaneousLinks`.

WAAROM DIT MOET WIJZIGEN:
- Simultaan roepende steenuilen zijn cruciaal voor territoriumbepaling; elke roepende vogel staat nu afzonderlijk met tijdstempel op de kaart, verbonden vanaf de standplaats én onderling met groene dashed pijlen tussen dichtstbijzijnde buren.

BEWAKING CORE-FUNCTIONALITEIT:
- Enkelvoudige waarnemingen (aantal = 1) blijven een snelle 1-klik workflow.
- Spraakinvoer (`VoiceObservationParser`): als 2+ exemplaren herkend worden (bv. duet), opent `ObservationEditorDialog` direct met het juiste aantal voorgeselecteerd.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (zwevende Glassmorph-dialoog met transparant venster, tekst ≥ 11sp, tikdoelen ≥ 44dp, `NightVisionHelper`).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

## Deel 2 — Databasebeheerscherm & Interactieve Kaart-herpositionering

### Prompt 5 — Fundament voor Databasebeheer: `ObservationGeometryHelper`, `ObservationDataEvents` & verbeterd Waarnemingenscherm

```text
TAAK — Athena Prompt 5/11: Fundament voor Databasebeheer — geometrie-herberekening, live kaart-sync, batch-updates incl. `simultaneous_links` & verbeterd Waarnemingenscherm

CONTEXT:
In Prompts 1–4 zijn de nieuwe veldwerkflow, `StationVisitEntity`-opslag (met `updateStationVisit`/`findStationVisit`/`deleteStationVisit` al in `SurveyDao.java`), `SimultaneousLinkEntity` (Room v5), `SimultaneousLinkBuilder` en `deleteObservationSafely` al aanwezig.
Momenteel toont `ObservationsFragment.kt` enkel `ObservationEntity`-records en opent "Bewerken" nog een eenvoudige `ObservationEditorDialog` (zonder datumkeuze, zonder kaart-herpositionering van uil of afspeelplaats, en zonder weergave/beheer van `StationVisitEntity`-nulwaarnemingen/standplaatsen).
Bovendien houdt `MainActivity` `MapFragment` via `hide`/`show` in leven: wijzigingen buiten `MapFragment` moeten bij terugkeer direct op de kaart zichtbaar zijn.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/data/ObservationGeometryHelper.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/ObservationDataEvents.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/res/layout/fragment_observations.xml
- app/src/main/res/layout/item_observation.xml
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Nieuw `ObservationGeometryHelper.kt`:**
   - Pure hulpfunctie `applyTargetLocation(observation: ObservationEntity, latitude: Double, longitude: Double, coordinateSource: String = "MANUAL_MAP")`:
     - Vult `hasCoordinates = true`, `latitude`, `longitude`, `coordinateSource` in;
     - Werkt via `UtmUtil.cellFor(latitude, longitude)` `utmCode`, `utmQuadrant`, `mgrs`, `utmEasting`, `utmNorthing` bij;
     - Herberekent bij geldige `hasObserverCoordinates` automatisch `headingDegrees`, `distanceMeters`, `hasDistance = true` en `directionAndDistance` (bv. `"215° / 185 m"`).
   - `applyObserverLocation(observation: ObservationEntity, observerLatitude: Double, observerLongitude: Double)`:
     - Vult `hasObserverCoordinates = true`, `observerLatitude`, `observerLongitude` en `stationUtmCode` bij en herberekent `headingDegrees`, `distanceMeters`, `hasDistance`, `directionAndDistance`.
   - `clearTargetLocation(observation: ObservationEntity)` en `distanceMeters(lat1, lon1, lat2, lon2): Double`.
2. **Atomaire batch-update in `FieldSurveyVisitStore.kt`:**
   - Voeg `updateObservationsBatch(context: Context, observations: List<ObservationEntity>, updatedFieldVisit: FieldSurveyVisitEntity? = null, updatedStationVisits: List<StationVisitEntity> = emptyList())` toe in één Room-transactie:
     - Werkt alle meegegeven `observations`, `updatedFieldVisit` en `updatedStationVisits` bij;
     - **Belangrijk:** Herberekent voor elke unieke niet-lege `simultaneousGroupId` uit `observations` direct de opgeslagen pijlen in `simultaneous_links` via `rebuildSimultaneousLinksInTransaction(dao, groupId)` (`SimultaneousLinkBuilder`), zodat verplaatste uilen altijd kloppende groene *dashed* pijlen en afstanden behouden!
3. **Nieuw `ObservationDataEvents.kt` & live kaart-sync:**
   - Thread-safe `MutableStateFlow<Long>(0L)` `dataVersion` met `notifyChanged()`.
   - Roep `ObservationDataEvents.notifyChanged()` aan na elke mutatie in `FieldSurveyVisitStore` / `ObservationsFragment` / `MapFragment`.
   - Laat `MapFragment` in `onHiddenChanged(hidden: Boolean)` en `onResume()` controleren of `ObservationDataEvents.dataVersion.value != lastLoadedDataVersion`; zo ja, roep `loadRoomObservations()` aan (die al observaties, `allStationVisits` én `loadedSimultaneousLinks` samen herlaadt!).
4. **`ObservationsFragment.kt`, `fragment_observations.xml` & `item_observation.xml`:**
   - Maak de volledige kaart in `item_observation.xml` klikbaar (`android:clickable="true"`, `android:focusable="true"`, `android:foreground="?attr/selectableItemBackground"`) met subtiele hint *"Tik om te beheren →"* in `vt5_glass_cyan_bright`.
   - Voeg bovenaan `fragment_observations.xml` (strikte Glassmorph-stijl) een filterbalk toe:
     - `ChipGroup` (singleSelection): **"Waarnemingen"** vs **"Nulwaarnemingen / Standplaatsen"** (`StationVisitEntity`-records).
     - Compacte zoek-/filterbalk (filteren op UTM-hok, soort of opmerking).
   - Gebruik `FieldSurveyVisitStore.deleteObservationSafely` bij verwijderen van een waarneming en `dao.deleteStationVisit` bij een standplaatsbezoek, gevolgd door `ProjectDataJsonStore.syncAsync` + `ObservationDataEvents.notifyChanged()`.
   - Zet de klik-handler op de kaarten alvast klaar voor `ObservationManagerActivity` (in Prompt 5 opent tikken tijdelijk nog de bestaande editor/melding; in Prompt 6 wordt die omgezet naar `ObservationManagerActivity`).

WAAROM DIT MOET WIJZIGEN:
- Legt een schone, herbruikbare datalaag aan zonder duplicatie van bestaande DAO-methodes en garandeert directe synchronisatie tussen databasebeheer en kaart.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `SurveyDao`-methodes en `simultaneous_links`-integriteit uit Prompts 2–3 blijven 100% behouden.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 6 — Volledig Databasebeheerscherm (`ObservationManagerActivity`) in Glassmorph-huisstijl

```text
TAAK — Athena Prompt 6/11: Volledig Databasebeheerscherm (`ObservationManagerActivity`) in Glassmorph-huisstijl

CONTEXT:
In Prompt 5 zijn `ObservationGeometryHelper`, `ObservationDataEvents`, `FieldSurveyVisitStore.updateObservationsBatch` en de filterbare lijst in `ObservationsFragment` gebouwd.
Nu bouwen we het volwaardige **Databasebeheerscherm (`ObservationManagerActivity`)** dat opent zodra een gebruiker in `ObservationsFragment` op een waarneming of nulwaarneming/standplaatsbezoek tikt, én dat ook bereikbaar is via een marker op de kaart (`MapFragment`).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/ObservationManagerActivity.kt (nieuw)
- app/src/main/res/layout/activity_observation_manager.xml (nieuw)
- app/src/main/res/layout/item_glass_dropdown.xml (nieuw, of hergebruik `item_whats_new_spinner_dropdown.xml`)
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Nieuw scherm `ObservationManagerActivity` + `activity_observation_manager.xml`** (registreer in `AndroidManifest.xml`, `exported="false"`, `screenOrientation="portrait"`, `windowSoftInputMode="adjustResize"`):
   - **Strikte VT5 Glassmorph-schermstructuur** (`GLASSMORPH-HUISSTIJL.md`):
     - Root `FrameLayout` met `steenuil`-backdrop + blur (`applyBackdropBlur`) + `vt5_glass_overlay_bg_strong` scrim + `WindowInsetsCompat` padding.
     - Eigen header: terugknop (`Widget.VT5.Button.Outlined`), titel (*"Databasebeheer"* + subtitel met code/soort of standplaatsbezoek), statusbadge (`bg_vt5_glass_badge_base`), 1dp `vt5_glass_divider`.
     - Scrollbare `MaterialCardView`-sectiekaarten (`vt5_glass_card_bg`, radius 16dp, stroke `vt5_glass_cyan_stroke` 1.2dp, `bg_vt5_glass_top_highlight`):
       1. **Sectie 1 — Tijdstip, Ronde & Identiteit:**
          - Waarnemingscode (`A`, `B`, ...) in `Widget.VT5.TextInputLayout.Glass`.
          - **Datum-knop + Uur-knop** (beide ≥ 44dp, tonen `dd/MM/yyyy` + `HH:mm`, openen `DatePickerDialog` en `TimePickerDialog` en werken `observedAtMillis` én `observationTime` consistent bij!).
          - Telronde (`ChipGroup` 1, 2, 3) met nette afhandeling bij eventueel conflict met `FieldSurveyVisit`.
       2. **Sectie 2 — Soort, Aantal & Gedrag (bij waarneming):**
          - 1-tap `ChipGroup` voor soort (Steenuil, Bosuil, Kerkuil, Ransuil, Velduil, Andere + vrij invoerveld).
          - Aantal exemplaren (`-` / getal / `+` stepper, min. 1, knoppen ≥ 44dp).
          - Gedragstype (`ChipGroup`: Territoriale roep, Duet/paar, Alarm/contact, Zichtwaarneming) — synchroniseert `behaviorType` en `observationType`.
          - Reactiefase (`Spinner` met `bg_vt5_glass_spinner` + `bg_vt5_glass_dropdown` + donkere item-layout ≥ 44dp, NOOIT een witte standaard-dropdown!) + Latentietijd in seconden (numeriek, optioneel).
       3. **Sectie 3 — Locaties & Kaartbeheer:**
          - Subkaart **Roepend exemplaar (uil)**: huidige coördinaten, UTM-hok + kwadrant, MGRS, richting & afstand vanaf afspeelplaats (`headingDegrees`, `distanceMeters`), plus schakelaar *"Heeft locatie"* en (uitklapbaar) handmatige lat/lon-velden.
          - Subkaart **Afspeelplaats (standplaats)**: huidige standplaats-coördinaten en `stationUtmCode`.
          - Toon eventuele **overige roepende exemplaren van hetzelfde bezoek / dezelfde simultane groep** als informatieve chips (`Ex. A`, `Ex. B`, ...).
          - Twee prominente knoppen (≥ 48dp):
            - **`btn_reposition_owls_on_map`** (`Widget.VT5.Button.Primary`): **"Roepend(e) exempla(a)r(en) verplaatsen op kaart"**
            - **`btn_reposition_station_on_map`** (`Widget.VT5.Button.Outlined`): **"Afspeelplaats wijzigen op kaart"**
          - (In Prompt 7 worden deze aan `LocationRepositionMapActivity` gekoppeld; voorzie in Prompt 6 alvast de knop-handlers met nette melding zodat Prompt 6 foutloos compileert.)
       4. **Sectie 4 — Simultane waarnemingen (`◄- - - -►`):**
          - Checkbox *"Simultaan met ander exemplaar"* + dynamische `ChipGroup` van alle andere waarnemingen uit dezelfde inventarisatienacht (`FieldSurveyVisitStore.recentNightObservations`), waarbij bestaande gekoppelde partners vooraf aangevinkt zijn en ook uitgevinkt kunnen worden (met automatische `simultaneous_links`-herberekening bij opslaan!).
       5. **Sectie 5 — Weer & Opmerkingen:**
          - Temperatuur (°C), Neerslag, Bewolking, Wind, Windkracht (Beaufort 0–12), Windsnelheid (m/s), Maanstand, plus meeregelige Opmerkingen (`Widget.VT5.TextInputLayout.Glass`).
       6. **Onderste vaste Glassmorph-actiebalk** (`vt5_glass_subcard_bg` met top-divider):
          - **`btn_delete_record`** (`Widget.VT5.Button.Outlined`, `textColor=vt5_red`, `strokeColor=vt5_red`): **"Verwijderen"**
          - **`btn_save_record`** (`Widget.VT5.Button.Primary`): **"Wijzigingen opslaan"**
   - **Ondersteuning voor Nulwaarneming / Standplaatsbezoek (`EXTRA_STATION_VISIT_ID`):**
     - Verbergt de soort-/gedrag-/simultaan-secties en toont de velden van het standplaatsbezoek: uitkomst (`OBSERVATION`, `NO_RESPONSE`, `ABORTED_TAWNY_OWL`, `ABORTED_WEATHER`, `IN_PROGRESS`), datum/tijdstip, afspeelduur (sec), standplaats-locatie (met kaartknop voor afspeelplaats), weer en opmerkingen — met opslaan en verwijderen!
   - **Validatie, onopgeslagen-wijzigingen-beveiliging & veilig verwijderen:**
     - Bij teruggaan met onopgeslagen wijzigingen: Glassmorph bevestigingsdialoog (*"Wijzigingen verwerpen?"*).
     - Bij **Verwijderen**: Glassmorph waarschuwingsdialoog (vermeld expliciet indien onderdeel van een simultane groep!), verwijder atomair via `FieldSurveyVisitStore.deleteObservationSafely` (of `dao.deleteStationVisit`), roep `ProjectDataJsonStore.syncAsync` + `ObservationDataEvents.notifyChanged()` aan en sluit met `RESULT_OK`.
     - Bij **Opslaan**: valideer, herbereken geometrie via `ObservationGeometryHelper` indien coördinaten gewijzigd zijn, sla atomair op via `FieldSurveyVisitStore.updateObservation` (of `dao.updateStationVisit`), roep `ProjectDataJsonStore.syncAsync` + `ObservationDataEvents.notifyChanged()` aan en geef duidelijke feedback.
2. **Toegangspunten koppelen:**
   - `ObservationsFragment.kt`: tikken op een waarnemingskaart (of knop *"Beheren"*) opent `ObservationManagerActivity` via een `ActivityResultLauncher` (herlaadt de lijst bij `RESULT_OK`). Tikken op een nulwaarneming/standplaatsbezoek opent `ObservationManagerActivity` met `EXTRA_STATION_VISIT_ID`.
   - `MapFragment.kt`: voeg in `showObservationActions(observation)` als eerste optie **"Open in databasebeheer"** toe die `ObservationManagerActivity` start voor die waarneming.

WAAROM DIT MOET WIJZIGEN:
- Geeft veldmedewerkers één compleet Glassmorph-databasebeheerscherm voor alle waarnemingen én standplaatsbezoeken zonder de snelle veldregistratie tijdens het protocol te vertragen.

BEWAKING CORE-FUNCTIONALITEIT:
- `ObservationEditorDialog` blijft beschikbaar voor snelle nieuwe veldregistratie in `MapFragment`.
- Alle `simultaneous_links` blijven automatisch gesynchroniseerd via `FieldSurveyVisitStore`.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (donkere glass-spinners/dropdowns, geen losse hex-codes, min. 44dp tikdoelen, tekst ≥ 11sp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 7 — Interactieve Kaart-editor (`LocationRepositionMapActivity`) met live groene *dashed* pijlen & dubbele bevestiging

```text
TAAK — Athena Prompt 7/11: Interactieve Kaart-editor (`LocationRepositionMapActivity`) voor verplaatsen van roepende exemplaren & afspeelplaats met dubbele bevestiging

CONTEXT:
In Prompt 6 is `ObservationManagerActivity` gebouwd met de knoppen `btn_reposition_owls_on_map` en `btn_reposition_station_on_map`.
De gebruiker vereist expliciet:
- De juiste locatie van **één of meerdere roepende exemplaren** kunnen verplaatsen via de kaartweergave, met **dubbele bevestiging** nadien (en live herberekening van peilingspijlen én groene *dashed* pijlen tussen dichtstbijzijnde exemplaren!).
- De **afspeelplaats (standplaats)** kunnen wijzigen via de kaartweergave (met herberekening van richting/afstand/UTM en dubbele bevestiging).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/LocationRepositionMapActivity.kt (nieuw)
- app/src/main/res/layout/activity_location_reposition_map.xml (nieuw)
- app/src/main/res/layout/dialog_reposition_confirm.xml (nieuw — zwevende Glassmorph bevestigingsdialoog)
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/ObservationManagerActivity.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Nieuw scherm `LocationRepositionMapActivity` + `activity_location_reposition_map.xml`** (registreer in `AndroidManifest.xml`, `exported="false"`, `screenOrientation="portrait"`):
   - Accepteert intent-extras:
     - `EXTRA_MODE`: `MODE_REPOSITION_OWLS` of `MODE_REPOSITION_STATION`
     - `EXTRA_OBSERVATION_ID`: ID van de primaire waarneming (of `EXTRA_STATION_VISIT_ID` voor een standplaatsbezoek)
   - **Kaartweergave (OSMDroid + `OfflineMapCacheManager.configure` op `Dispatchers.IO`):**
     - Schakelen tussen **Topografisch** (`AthenaMapTileSources.openTopoMap`), **Donker** (`TileSourceFactory.MAPNIK` met nachtfilter) en **Satelliet** (`AthenaMapTileSources.satellite`) + `NightVisionHelper` roodlicht-ondersteuning.
     - Eigen lichtgewicht Canvas-overlay met:
       - **1×1 km UTM-grid + 500 m subgrid** rond het werkgebied (berekend op `Dispatchers.Default`);
       - **Afstandscirkels** (100 m, 250 m, 500 m) rond de (actieve of verplaatste) afspeelplaats;
       - **Oude positie (ghost-marker met stippellijn naar nieuwe positie)** zodat de gebruiker exact de verschuiving in meters ziet;
       - **Peilingspijlen** (afspeelplaats → elk roepend exemplaar) die live meebewegen bij elke kaart-tik;
       - **Groene 'dashed' pijlen (`◄- - - -►`)** tussen dichtstbijzijnde simultane exemplaren (`SimultaneousLinkBuilder.computeNearestEdges(...)` met kleur `R.color.map_simultaneous_line`) die **live herberekenen** zodra een exemplaar verplaatst wordt!
   - **Modus 1 — `MODE_REPOSITION_OWLS` (één of meerdere roepende exemplaren verplaatsen):**
     - Laadt op `Dispatchers.IO` de geselecteerde waarneming én alle overige waarnemingen met dezelfde `visitId` (of dezelfde standplaats binnen dezelfde inventarisatienacht, of dezelfde `simultaneousGroupId`).
     - Horizontale `ChipGroup` in het glazen paneel met alle betrokken exemplaren (`Ex. A (Steenuil)`, `Ex. B (Steenuil)`, ...), waarbij het initieel gekozen exemplaar direct geselecteerd is.
     - Gewijzigd exemplaar krijgt status `Ex. A • verplaatst` + knop **"Herstel"** om op de originele positie terug te zetten.
     - Tikken op een marker selecteert dat exemplaar; **tikken op een nieuwe plek op de kaart** verplaatst het actief geselecteerde exemplaar (met live afstand, peiling, verschuiving in meters, nieuw UTM-hok/kwadrant én herberekende groene *dashed* pijlen).
   - **Modus 2 — `MODE_REPOSITION_STATION` (afspeelplaats / standplaats wijzigen):**
     - Toont de huidige afspeelplaats (groene `✓`-cirkel / standplaats-icoon) plus alle gekoppelde roepende exemplaren uit dat bezoek (vast op de kaart).
     - Tikken op de kaart verplaatst de voorlopige afspeelplaats; alle afstandscirkels en peilingspijlen bewegen direct mee met live delta-afstand en nieuw UTM-hok/kwadrant.
   - **VERPLICHTE DUBBELE BEVESTIGING (2 expliciete stappen):**
     - **Stap 1 (Kaart-actiebalk in Glassmorph):**
       - Knop **"Voorlopig bevestigen"** (alleen actief als minstens 1 positie gewijzigd is) toont het aantal gewijzigde items (*"Bevestig 2 verplaatsingen"*).
       - Knoppen **"Herstel wijzigingen"** en **"Annuleren"**.
     - **Stap 2 (Zwevende Glassmorph-dialoog `dialog_reposition_confirm.xml`):**
       - Transparant venster + `MaterialCardView` (`vt5_glass_card_bg`, radius 20dp, `vt5_glass_cyan_stroke` 1.5dp, `bg_vt5_glass_top_highlight`).
       - Toont per gewijzigd item een heldere samenvatting:
         - Voor elk roepend exemplaar: Code + soort, **Oud** (UTM-hok/kw. + coördinaten) → **Nieuw** (UTM-hok/kw. + coördinaten), verschuiving in meters, en nieuwe peiling/afstand vanaf afspeelplaats.
         - Voor afspeelplaats: **Oud** → **Nieuw** UTM-hok/kwadrant + verschuiving in meters. Indien er meerdere waarnemingen (of een `FieldSurveyVisit` / `StationVisit`) bij dezelfde standplaats horen, toon een Glassmorph `RadioGroup`-keuze:
           - *"Alle X waarnemingen & het bezoek op deze standplaats bijwerken (aanbevolen)"*
           - *"Alleen deze ene waarneming bijwerken"*
       - Twee knoppen: **"Terug naar kaart"** en **"Definitief toepassen"** (`Widget.VT5.Button.Primary`).
     - Pas na klik op **"Definitief toepassen"**:
       - Pas `ObservationGeometryHelper.applyTargetLocation` of `applyObserverLocation` toe op alle betrokken records;
       - Sla alles atomair op via `FieldSurveyVisitStore.updateObservationsBatch(...)` (die automatisch ook de betrokken `simultaneous_links` in Room herberekent via `SimultaneousLinkBuilder`!);
       - Roep `ProjectDataJsonStore.syncAsync` en `ObservationDataEvents.notifyChanged()` aan;
       - Sluit `LocationRepositionMapActivity` met `RESULT_OK`.
2. **`ObservationManagerActivity.kt`:**
   - Koppel `btn_reposition_owls_on_map` en `btn_reposition_station_on_map` via een `ActivityResultLauncher` aan `LocationRepositionMapActivity`.
   - Waarschuw (of sla eerst op) indien er nog onopgeslagen tekstwijzigingen openstaan vóór het openen van de kaart-editor zodat tekstbewerkingen niet verloren gaan bij herladen na `RESULT_OK`.
   - Herlaad na `RESULT_OK` het actuele record uit Room en werk de UI direct bij.

WAAROM DIT MOET WIJZIGEN:
- Laat vrijwilligers achteraf thuis op satellietbeeld + UTM-grid tot op de meter nauwkeurig uilen en standplaatsen corrigeren zonder risico op per ongeluk verschuiven, met volledig synchrone peilingspijlen en groene *dashed* pijlen.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `MapFragment`-kaart blijft onaangetast; atomaire transactie voorkomt half-opgeslagen staten.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt voor kaartpanelen, chips en de zwevende dubbele-bevestigingsdialoog.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

## Deel 3 — Gebruikersrol, Administratiescherm, E-mailroutine & Coördinator-Totaalkaart

### Prompt 8 — Gebruikersrol (`Gewone waarnemer` vs `Projectverantwoordelijke`) & gegevens projectverantwoordelijke

```text
TAAK — Athena Prompt 8/11: Gebruikersrol (Waarnemer vs Projectverantwoordelijke), coördinatorgegevens & toegang tot Administratie

CONTEXT:
Athena slaat gebruikersgegevens op via `UserProfileStore.kt` (DataStore `user_profile`). In Prompt 1 zijn het startscherm (`activity_start.xml`), `dialog_profile_settings.xml` en `main_toolbar_menu.xml` al opgeschoond (losgekoppelde navigatie, geen `action_navigation` in toolbar en geen route-knop meer in profielinstellingen).
Nu moet elke gebruiker kunnen instellen of hij een **gewone waarnemer** of de **projectverantwoordelijke** is. Als de gebruiker een gewone waarnemer is, vraagt en bewaart de app de **naam** en het **e-mailadres** van de projectverantwoordelijke.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/UserProfileStore.kt
- app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt
- app/src/main/res/layout/dialog_profile_settings.xml
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt
- app/src/main/res/layout/activity_start.xml
- app/src/main/res/menu/main_toolbar_menu.xml
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **`UserProfileStore.kt`:**
   - Voeg enum toe:
     ```kotlin
     internal enum class UserRole {
         OBSERVER,
         PROJECT_COORDINATOR
     }
     ```
   - Breid `UserProfile` uit met veilige defaults:
     - `val role: UserRole = UserRole.OBSERVER`
     - `val coordinatorName: String = ""`
     - `val coordinatorEmail: String = ""`
   - Voeg DataStore-keys `user_role`, `coordinator_name`, `coordinator_email` toe in `read(...)` en `save(...)`, plus helper `updateRoleAndCoordinator(context, role, coordinatorName, coordinatorEmail)` zodat `AdministrationActivity` (Prompt 9) dit rechtstreeks kan bijwerken.
   - Bestaande profielen zonder `user_role` worden standaard als `UserRole.OBSERVER` ingelezen.
2. **`ProjectDataJsonStore.kt`:**
   - Neem in het `user`-JSON-object ook `"role"` (`profile.role.name`) en `"coordinator"` (`name`, `email`) op.
3. **`dialog_profile_settings.xml` & `StartActivity.kt`:**
   - Voeg in `dialog_profile_settings.xml` (strikte VT5 Glassmorph-stijl) een sectie **"Rol binnen het project"** toe:
     - `ChipGroup` (singleSelection, selectionRequired) met twee chips (≥ 44dp):
       - **"Gewone waarnemer"**
       - **"Projectverantwoordelijke"**
     - Conditionele container (`coordinator_fields_container`, zichtbaar bij **"Gewone waarnemer"**, `View.GONE` bij **"Projectverantwoordelijke"**):
       - `coordinator_name_layout` / `coordinator_name_input` (`Widget.VT5.TextInputLayout.Glass`): *"Naam projectverantwoordelijke"*
       - `coordinator_email_layout` / `coordinator_email_input` (`Widget.VT5.TextInputLayout.Glass`, `textEmailAddress`): *"E-mailadres projectverantwoordelijke"*
       - Uitlegtekst (`vt5_glass_subtitle_text`, ≥ 12sp): *"Naar dit e-mailadres worden je steenuilwaarnemingen doorgestuurd."*
   - In `StartActivity.kt`:
     - Valideer bij opslaan: indien `role == UserRole.OBSERVER`, controleer dat naam en een geldig e-mailadres (`Patterns.EMAIL_ADDRESS`) van de projectverantwoordelijke zijn ingevuld (met heldere foutmelding op het betreffende `TextInputLayout`).
     - Werk `updateProfileSummary()` bij zodat op het startscherm direct de rol zichtbaar is (bv. *"Rol: Projectverantwoordelijke"* of *"Waarnemer • Verantwoordelijke: Jan Peeters"*).
4. **`activity_start.xml`, `main_toolbar_menu.xml` & `MainActivity.kt`:**
   - Voeg in `activity_start.xml` in de centrale Glassmorph-kaart — **tussen `save_and_continue` ("Overzichtskaart & waarnemingen") en `exit_app` ("App afsluiten")** — een duidelijke knop toe (behoud `btn_start_navigation` en `btn_start_protocol` exact zoals in Prompt 1!):
     - **`btn_open_administration`** (`Widget.VT5.Button.Secondary` of `Widget.VT5.Button.Outlined`, ≥ 48dp): **"Administratie & Export"** (dynamisch label *"Administratie & Totaalkaart"* indien `role == PROJECT_COORDINATOR`).
   - Voeg in `main_toolbar_menu.xml` een menu-item `action_administration` (*"Administratie"*) toe (zonder `action_navigation` terug te brengen!) en verwerk dat in `MainActivity.kt`.
   - Laat beide knoppen in Prompt 8 alvast een nette melding tonen of profiel openen totdat Prompt 9 `AdministrationActivity` koppelt, zodat Prompt 8 direct foutloos compileert.

WAAROM DIT MOET WIJZIGEN:
- Legt het rolmodel vast waarop de e-mailroutine en het coördinator-beheersysteem met totaalkaart draaien, zonder botsingen met de nieuwe startschermknoppen uit Prompt 1.

BEWAKING CORE-FUNCTIONALITEIT:
- Alle startschermknoppen uit Prompt 1 (`btn_start_navigation`, `btn_start_protocol`, `save_and_continue`, `exit_app`), auto-update, Welkom- en Wat-is-nieuw-dialogen blijven 100% werken.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 9 — `AthenaExchangeManager` (incl. `simultaneousLinks` & standplaatsen), `AdministrationActivity` & E-mailroutine

```text
TAAK — Athena Prompt 9/11: Administratiescherm (`AdministrationActivity`), uitwisselingspakket (volledig/deel incl. simultane pijlen) & e-mailroutine

CONTEXT:
In Prompt 8 is het rolmodel (`UserRole.OBSERVER` vs `UserRole.PROJECT_COORDINATOR`) met `coordinatorName` en `coordinatorEmail` toegevoegd, plus de Administratie-knoppen op `StartActivity` en in `MainActivity`.
In Prompt 3 zijn `SimultaneousLinkEntity` (`simultaneous_links`) en `survey.simultaneousLinks` in `ProjectDataJsonStore` al geïmplementeerd.
Nu bouwen we:
1. Het **Administratiescherm (`AdministrationActivity`)** waarin alle data-export en e-mailverzending centraal geregeld wordt.
2. **`AthenaExchangeManager`** waarmee een waarnemer zijn **volledige dataset** of **deelgegevens** (gefilterd op jaar, telronde of UTM-hokken) — inclusief alle waarnemingen, echte standplaatsen (`stationVisits`) én alle onderlinge groene *dashed* pijlen (`simultaneousLinks`) — als gestructureerd JSON-pakket kan opslaan én rechtstreeks per e-mail naar de projectverantwoordelijke kan sturen.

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
1. **`res/xml/file_provider_paths.xml` & `AndroidManifest.xml`:**
   - Voeg `<cache-path name="shared_exports" path="exports/" />` toe aan `file_provider_paths.xml`.
   - Voeg in `AndroidManifest.xml` onder `<queries>` een `mailto:` en `ACTION_SEND` intent-query toe, en registreer `AdministrationActivity` (`exported="false"`, `screenOrientation="portrait"`, `windowSoftInputMode="adjustResize"`).
2. **Nieuw `AthenaExchangeManager.kt`:**
   - Definieer:
     - `enum class ExportScope { FULL, PARTIAL }`
     - `data class ExchangeFilter(val scope: ExportScope = ExportScope.FULL, val surveyYear: Int? = null, val roundNumbers: Set<Int> = emptySet(), val utmCodes: Set<String> = emptySet())`
     - `data class ExchangePackageResult(val file: File, val uri: Uri, val fileName: String, val scope: ExportScope, val observationCount: Int, val nullVisitCount: Int, val simultaneousLinkCount: Int, val countedUtmCodes: Set<String>, val summaryText: String)`
   - **JSON-schema (`schema = "be.npmiddenkust.athena.project-data"`, `schemaVersion = 3`):**
     - Hergebruik exact dezelfde JSON-structuur als `ProjectDataJsonStore` (`dataSetId`, `createdAt`, `updatedAt`, `user`, `survey` met `observations`, `stationVisits`, `fieldVisits`, `surveyRounds`, **`simultaneousLinks`**, en géén `ROUTE`-standplaatsen!), uitgebreid met een top-level `exchange`-blok:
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
     - Filter bij `PARTIAL` op `Dispatchers.IO` nauwkeurig alle `observations`, `stationVisits`, `fieldVisits`, `rounds` én **`simultaneousLinks`** (neem alle `SimultaneousLinkEntity`-records op waarvan zowel `fromObservationId` als `toObservationId` binnen de geëxporteerde `observations` vallen!), en bereken `countedUtmCodes` uit zowel `observations` als `stationVisits`.
     - Schrijf naar `File(appContext.cacheDir, "exports/$safeFileName")` (bv. `athena-inzending-jan-peeters-volledig-20260415-2130.json`), ruim bestanden in `cacheDir/exports/` ouder dan 7 dagen op, en schrijf indien SAF beschikbaar is een archiefkopie naar `Documents/Athena/exports/`.
     - Maak een `FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)` aan.
   - **Betrouwbare Android e-mailroutine (`createEmailIntent(context, profile, pkg)`):**
     - **BELANGRIJKE ANDROID-VALSTRIK VERMIJDEN:** Gebruik `Intent(Intent.ACTION_SEND)` (NOOIT `ACTION_SENDTO` met `EXTRA_STREAM`, want Gmail/Outlook droppen bijlagen bij `ACTION_SENDTO`!):
       - `type = "application/json"`, `EXTRA_EMAIL = arrayOf(profile.coordinatorEmail.trim())`, `EXTRA_SUBJECT`, `EXTRA_TEXT` (leesbaar overzicht met naam waarnemer, datum, scope, getelde UTM-hokken, aantal waarnemingen, aantal nulbezoeken/standplaatsen, aantal simultane pijlen, en import-instructie), `EXTRA_STREAM = pkg.uri`, `clipData = ClipData.newRawUri(pkg.fileName, pkg.uri)` en `addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)`.
       - Probeer eerst `selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))`; als `resolveActivity(packageManager) == null` (of `ActivityNotFoundException`), val automatisch terug op `Intent.createChooser(...)` zonder `selector` zodat de gebruiker altijd kan verzenden!
3. **Nieuw `AdministrationActivity` + `activity_administration.xml` (strikte VT5 Glassmorph-huisstijl):**
   - Eigen Glassmorph-header (terugknop, titel *"Administratie"*, rol-badge, divider).
   - **Kaart 1 — Rol & Projectverantwoordelijke:**
     - Directe rolkeuze (`ChipGroup`: **Gewone waarnemer** | **Projectverantwoordelijke**).
     - Indien **Gewone waarnemer**: invoervelden voor **Naam projectverantwoordelijke** en **E-mailadres projectverantwoordelijke** + knop **"Rol & gegevens opslaan"**.
     - Indien **Projectverantwoordelijke**: statusbadge *"U bent ingesteld als projectverantwoordelijke"*.
   - **Kaart 2 — Gegevens doorsturen per e-mail (voor Gewone waarnemer; optioneel back-up voor coördinator):**
     - Keuze tussen **"Volledige dataset (aanbevolen)"** (met uitleg dat nieuwe verzending eerdere gegevens bij de projectverantwoordelijke automatisch bijwerkt) en **"Deelgegevens selecteren"** (Jaar-spinner met `bg_vt5_glass_spinner`/`bg_vt5_glass_dropdown`, Ronde-chips `R1`/`R2`/`R3`, UTM-hok-chips).
     - Live teller (bv. *"Geselecteerd: 12 waarnemingen, 5 standplaatsen, 4 simultane pijlen in 3 UTM-hokken"*).
     - Primaire knop **`btn_email_to_coordinator`** (`Widget.VT5.Button.Primary`, ≥ 52dp): **"Verstuur naar [Naam projectverantwoordelijke]"**.
     - Secundaire knop **`btn_save_exchange_json`** (`Widget.VT5.Button.Outlined`): **"Uitwisselingsbestand (.json) opslaan"**.
   - **Kaart 3 — Wetenschappelijke export (CSV & GeoJSON):**
     - Hergebruikt `SurveyExportManager` voor **Export CSV** en **Export GeoJSON** (met SAF + `CreateDocument`-fallback).
   - **Kaart 4 — Beheer Projectverantwoordelijke (`card_coordinator_section`, `View.VISIBLE` uitsluitend wanneer `role == UserRole.PROJECT_COORDINATOR`):**
     - Sectiekaart met knoppen die in Prompts 10 en 11 worden gekoppeld: **"Inzending(en) importeren"**, **"Totaalkaart openen"**, **"Geconsolideerde export (alle waarnemers)"** + container voor geïmporteerde waarnemerslijst.
4. **Koppelingen afmaken:**
   - `StartActivity.kt` (`btn_open_administration`) en `MainActivity.kt` (`action_administration`) starten nu direct `AdministrationActivity`.
   - Voeg in `ObservationsFragment.kt` / `fragment_observations.xml` een compacte Glassmorph snelknop **"Administratie & Mailen"** toe.

WAAROM DIT MOET WIJZIGEN:
- Centraliseert administratie, exports en e-mailverzending, en verpakt elke waarneming, echte standplaats en opgeslagen simultane pijl volledig reproduceerbaar voor de projectverantwoordelijke.

BEWAKING CORE-FUNCTIONALITEIT:
- `ProjectDataJsonStore` en `SurveyExportManager` blijven ongewijzigd doorwerken.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (donkere glass-spinners/dropdowns, geen losse hex-codes, min. 44dp tikdoelen, tekst ≥ 11sp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 10 — Room-migratie v5→v6 (coördinatortabellen incl. `coordinator_simultaneous_links`), `CoordinatorImportManager` & geconsolideerde export

```text
TAAK — Athena Prompt 10/11: Coördinator-database (Room v5→v6 incl. simultane pijlen), importbeheer met overschrijflogica per waarnemer & geconsolideerde export

CONTEXT:
Athena draait na Prompt 3 op Room **v5** (`survey_rounds`, `survey_stations`, `field_survey_visits`, `station_visits`, `observations`, `simultaneous_links`).
In Prompt 9 kunnen waarnemers hun (deel)gegevens als gestructureerd JSON-pakket (`be.npmiddenkust.athena.project-data`, v2 of v3, inclusief `simultaneousLinks` en `stationVisits`) naar de projectverantwoordelijke mailen.
Nu bouwen we het **eigen beheerssysteem van de projectverantwoordelijke** om deze gemailde bestanden veilig te importeren, te beheren en geconsolideerd te exporteren.

KRITIEKE ARCHITECTUURREGELS:
1. **Strikte scheiding van tabellen:** Bewaar geïmporteerde waarnemersdata in aparte Room-tabellen (`coordinator_submissions`, `coordinator_observations`, `coordinator_station_visits`, `coordinator_simultaneous_links`), NOOIT gemengd in de lokale veldtabellen (`observations`, `field_survey_visits`, `survey_rounds`, `simultaneous_links`).
2. **Overschrijflogica per waarnemer (updatesituatie):** Wanneer dezelfde waarnemer opnieuw een bestand instuurt met nieuwe tellingen of correcties, **overschrijft** de import atomair de vorige gegevens van die waarnemer (via FK `CASCADE`) zonder andere waarnemers te raken.
3. **Beveiliging bij deel-import (`PARTIAL`):** Waarschuw de projectverantwoordelijke expliciet bij `exportScope == "PARTIAL"` en bied keuze tussen *alleen betrokken records bijwerken (merge)* of *alle oude gegevens van deze waarnemer vervangen*.
4. **Java Room-entiteiten & DAO's:** Houd alle nieuwe Room-entiteiten en `CoordinatorDao` in **Java** (`annotationProcessor(libs.androidx.room.compiler)` — geen KSP/KAPT!).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorSubmissionEntity.java (nieuw, Java!)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorObservationEntity.java (nieuw, Java!)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorStationVisitEntity.java (nieuw, Java!)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorSimultaneousLinkEntity.java (nieuw, Java!)
- app/src/main/java/be/npmiddenkust/athena/data/CoordinatorDao.java (nieuw, Java!)
- app/src/main/java/be/npmiddenkust/athena/data/AthenaDatabase.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDatabaseProvider.kt
- app/src/main/java/be/npmiddenkust/athena/CoordinatorImportManager.kt (nieuw)
- app/src/main/java/be/npmiddenkust/athena/SurveyExportManager.kt
- app/src/main/java/be/npmiddenkust/athena/AdministrationActivity.kt
- app/src/main/res/layout/activity_administration.xml
- app/src/main/res/layout/item_coordinator_submission.xml (nieuw)
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Vier nieuwe Java Room-entiteiten + `CoordinatorDao.java` + Migratie v5→v6:**
   - `CoordinatorSubmissionEntity` (`tableName = "coordinator_submissions"`):
     - `@PrimaryKey @NonNull String observerKey` (primair `dataSetId`, fallback genormaliseerd e-mailadres of genormaliseerde naam)
     - `dataSetId`, `observerName`, `observerEmail`, `observerPhone`, `municipality`
     - `exportScope` (`"FULL"` / `"PARTIAL"`), `exportedAtMillis`, `importedAtMillis`, `sourceFileName`
     - `assignedUtmBlocksJson`, `countedUtmBlocksJson`, `observationCount`, `nullVisitCount`
   - `CoordinatorObservationEntity` (`tableName = "coordinator_observations"`, FK `CASCADE` op `observerKey` → `coordinator_submissions.observerKey`, indexen op `observerKey`, `stationUtmCode`, `surveyYear`):
     - `@PrimaryKey @NonNull String id` (formaat `"$observerKey::$originalObservationId"`)
     - `observerKey`, `originalObservationId`, `observerName`, `surveyYear`, `surveyDate`, `roundNumber`, `observationCode`, `observationTime`, `observedAtMillis`, `species`, `individualCount`, `behaviorType`, `observationType`, `simultaneous`, `simultaneousGroupId`, `triggerPhase`, `responseLatencySeconds`, `hasCoordinates`, `latitude`, `longitude`, `hasObserverCoordinates`, `observerLatitude`, `observerLongitude`, `utmCode`, `utmQuadrant`, `stationUtmCode`, `headingDegrees`, `distanceMeters`, `hasDistance`, `directionAndDistance`, `temperatureC`, `precipitation`, `cloudCover`, `wind`, `windBeaufort`, `windSpeedMs`, `moonPhase`, `notes`.
   - `CoordinatorStationVisitEntity` (`tableName = "coordinator_station_visits"`, FK `CASCADE` op `observerKey` → `coordinator_submissions.observerKey`, indexen op `observerKey`, `utmCode`, `surveyYear`):
     - `@PrimaryKey @NonNull String id` (`"$observerKey::$originalVisitId"`)
     - `observerKey`, `originalVisitId`, `observerName`, `surveyYear`, `roundNumber`, `utmCode`, `quadrant`, `surveyDate`, `latitude`, `longitude`, `startedAtMillis`, `endedAtMillis`, `playbackDurationSeconds`, `outcome`, `temperatureC`, `precipitation`, `cloudCover`, `wind`, `windBeaufort`, `windSpeedMs`, `moonPhase`, `notes`.
   - `CoordinatorSimultaneousLinkEntity` (`tableName = "coordinator_simultaneous_links"`, FK `CASCADE` op `observerKey` → `coordinator_submissions.observerKey`, indexen op `observerKey`, `simultaneousGroupId`):
     - `@PrimaryKey @NonNull String id` (`"$observerKey::$originalLinkId"`)
     - `observerKey`, `originalLinkId`, `simultaneousGroupId`, `fromObservationId` (`"$observerKey::$origFromId"`), `toObservationId` (`"$observerKey::$origToId"`), `fromLatitude`, `fromLongitude`, `toLatitude`, `toLongitude`, `distanceMeters`, `linkStyle`, `createdAtMillis`.
   - `CoordinatorDao.java` (Java!): insert/upsert/delete/query methodes voor alle 4 entiteiten (o.a. `getAllSubmissions`, `findSubmissionByKey`, `deleteSubmissionByKey`, `getAllCoordinatorObservations`, `getAllCoordinatorStationVisits`, `getAllCoordinatorSimultaneousLinks`).
   - Verhoog `AthenaDatabase.java` `version` van `5` naar `6` (`exportSchema = true`) en voeg `migration5To6` toe in `SurveyDatabaseProvider.kt` (`.addMigrations(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6)`). Verifieer 1-op-1 overeenkomst met `app/schemas/be.npmiddenkust.athena.data.AthenaDatabase/6.json`!
2. **Nieuw `CoordinatorImportManager.kt`:**
   - `suspend fun previewImport(context: Context, uri: Uri): ImportPreview`:
     - Leest en valideert JSON op `Dispatchers.IO` (max. 25 MB, checkt `schema == "be.npmiddenkust.athena.project-data"`, ondersteunt `schemaVersion` 2 én 3).
     - Reconstrueert alle waarnemingen (incl. `surveyYear` en `surveyDate` via `SurveyNightClock`), alle `stationVisits` (met `fieldVisits` fallback voor oudere v2-bestanden) én alle `simultaneousLinks`:
       - Leest `survey.simultaneousLinks` indien aanwezig;
       - **Backward-compatibility:** reconstrueert voor oudere v2-bestanden zonder `simultaneousLinks` automatisch exact dezelfde dichtstbijzijnde-buur-pijlen via `SimultaneousLinkBuilder.computeNearestEdges(...)` per `simultaneousGroupId`!
     - Zoekt bestaande waarnemer in `coordinator_submissions`:
       1. Exacte `dataSetId`-match → **Update-situatie (overschrijven)**.
       2. Geen `dataSetId`-match maar match op genormaliseerd `observerEmail` (of niet-lege `observerName`) → markeer `matchedExistingByIdentity` zodat de UI expliciet vraagt of oude gegevens overschreven moeten worden.
   - `suspend fun commitImport(context: Context, preview: ImportPreview, strategy: ImportStrategy)`:
     - `REPLACE_OBSERVER`: atomair in `database.runInTransaction`: verwijder oude submission (CASCADE wist oude observaties, station_visits én simultaneous_links van die waarnemer) → insert nieuwe submission + observations + station_visits + simultaneous_links.
     - `MERGE_PARTIAL`: atomair upsert op ID, herbereken `countedUtmBlocksJson`, aantallen en eventuele `simultaneous_links` voor samengevoegde groepen.
     - Ondersteunt ook batch-scan van `Documents/Athena/imports/` via `AthenaStorage.folder(context, "imports")`.
3. **Geconsolideerde export in `SurveyExportManager.kt`:**
   - Voeg `exportCoordinatorDataset(context, format, includeOwnData: Boolean)` toe: exporteert alle geïmporteerde data (+ optioneel eigen lokale data) naar één totaal-CSV (`waarnemer_naam` als extra kolom!) en één totaal-GeoJSON (inclusief standplaatsen, peilingspijlen én alle `simultaneous_link`-features met `waarnemer_naam`, `link_style = "GREEN_DASHED_ARROW"` en `afstand_m`!).
4. **UI in `AdministrationActivity.kt` & `activity_administration.xml`:**
   - Activeer in `card_coordinator_section`:
     - Knop **"Inzending(en) importeren"** (`OpenMultipleDocuments` met `arrayOf("application/json", "text/plain", "application/octet-stream")`).
     - Knop **"Map Athena/imports scannen"** (indien SAF actief).
     - **Glassmorph Import-bevestigingsdialoog** met samenvatting: nieuwe waarnemer vs update van bestaande waarnemer (oude vs nieuwe aantallen + keuzeopties bij `PARTIAL` of `matchedExistingByIdentity`).
     - **`RecyclerView` met geïmporteerde waarnemers (`item_coordinator_submission.xml`)**: naam, laatste update-datum, aantal getelde UTM-hokken, waarnemingen, standplaatsen, simultane pijlen, en verwijderknop (met bevestiging).
     - Knop **"Geconsolideerde CSV / GeoJSON exporteren"** (met schakelaar *"Eigen tellingen mee opnemen"*).
     - Knop **"Totaalkaart openen"** (klaargezet voor Prompt 11).

WAAROM DIT MOET WIJZIGEN:
- Geeft de projectverantwoordelijke een waterdicht, multi-waarnemer beheerssysteem waarin herhaalde inzendingen veilig overschrijven en waarin ook alle standplaatsen en simultane pijlen exact bewaard blijven.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande v5-tabellen (`survey_rounds`, `survey_stations`, `field_survey_visits`, `station_visits`, `observations`, `simultaneous_links`) blijven volledig ongewijzigd.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt.
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven.
```

---

### Prompt 11 — Totaalkaart voor Projectverantwoordelijke (`CoordinatorOverviewMapActivity`) met getelde UTM-hokken, groene `✓`-standplaatsen, pijlen & Glassmorph Popup-laag

```text
TAAK — Athena Prompt 11/11: Totaalkaart voor Projectverantwoordelijke (`CoordinatorOverviewMapActivity`) met alle getelde UTM-hokken, standplaatsen, pijlen, filters & zwevende Glassmorph Popup-laag

CONTEXT:
In Prompt 10 zijn alle coördinatortabellen (Room v6, incl. `coordinator_station_visits` en `coordinator_simultaneous_links`) en `CoordinatorImportManager` gebouwd.
Nu bouwen we de eigen **Totaalkaart voor de projectverantwoordelijke (`CoordinatorOverviewMapActivity`)**, waarin:
1. **ALLE reeds getelde UTM-hokken** visueel worden weergegeven op de kaart (met duidelijke kleurcodering voor hokken met waarnemingen vs nulwaarnemingen).
2. **ALLE opgeslagen standplaatsen** van alle waarnemers (en optioneel eigen lokale standplaatsen) worden getoond met de **groene 'checked-V in een cirkel'-markering** (`#43A047` + witte rand + wit vinkje `✓`).
3. **ALLE ingezonden waarnemingen**, **peilingspijlen** (standplaats → elk roepend exemplaar) én de **groene 'dashed' pijlen (`◄- - - -►`)** tussen dichtstbijzijnde simultane exemplaren exact en reproduceerbaar worden weergegeven!
4. Het **aantikken van een marker op de kaart** resulteert in een fraaie **zwevende Glassmorph popup-laag** met alle belangrijke gegevens: **aantal exemplaren, datum + uur (tijdsregistratie), naam van de waarnemer**, soort, gedrag, ronde, UTM-hok/kwadrant, richting/afstand, simultane koppelingen (`Simultaan gekoppeld met B (142 m)`), weer en opmerkingen!

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/CoordinatorOverviewMapActivity.kt (nieuw)
- app/src/main/res/layout/activity_coordinator_overview_map.xml (nieuw)
- app/src/main/res/layout/view_coordinator_marker_popup.xml (nieuw)
- app/src/main/AndroidManifest.xml
- app/src/main/java/be/npmiddenkust/athena/AdministrationActivity.kt
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt (optionele snelkoppeling voor projectverantwoordelijke)
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. **Nieuw scherm `CoordinatorOverviewMapActivity` + `activity_coordinator_overview_map.xml`** (registreer in `AndroidManifest.xml`, `exported="false"`, `screenOrientation="portrait"`):
   - **OSMDroid kaart (`OfflineMapCacheManager.configure` op `Dispatchers.IO`)** met schakelbare kaartlagen in een glazen bovenbalk:
     - **Topografisch** (`AthenaMapTileSources.openTopoMap`), **Donker** (`MAPNIK` met nachtfilter), **Satelliet** (`AthenaMapTileSources.satellite`) + knop **"Passend zoomen"** (zoomt via `zoomToBoundingBox` op alle zichtbare getelde UTM-hokken, standplaatsen en markers).
   - **Gecombineerde datalaag (`OverviewDataset`, geladen op `Dispatchers.IO`):**
     - Laadt alle `CoordinatorSubmissionEntity`, `CoordinatorObservationEntity`, `CoordinatorStationVisitEntity` en `CoordinatorSimultaneousLinkEntity`.
     - Schakelaar **"Inclusief eigen tellingen"** (standaard AAN als de projectverantwoordelijke zelf lokale waarnemingen/bezoeken heeft): voegt lokale `ObservationEntity`, `StationVisitEntity` en `SimultaneousLinkEntity` toe met waarnemernaam = `profile.fullName` (of *"Eigen telling"*) en een duidelijke badge `"Eigen telling"`.
   - **Canvas-overlays (alle geometrie vooraf berekend op `Dispatchers.Default`):**
     1. **`CountedUtmBlocksOverlay` (ALLE getelde UTM-hokken):**
        - Bouwt voor elk geteld UTM-hok via `AssignedRouteGeometry` / `UtmUtil` de exacte 1×1 km hoekpunten en vult elk hok semi-transparant (groenachtig glas voor hokken met waarnemingen, cyaan glas voor hokken met uitsluitend nulbezoeken) met strakke rand en leesbare UTM-code (`DS9876`) in het midden.
     2. **`OverviewConnectionsAndStationsOverlay` (Standplaatsen + Pijlen):**
        - **Standplaatsen:** Tekent (indien filter *"Standplaatsen"* aan staat, standaard AAN) elke opgeslagen standplaats met de **groene 'checked-V in een cirkel'-markering** (`map_station_visited_observation`, witte rand, wit vinkje `✓`).
        - **Richtingspijlen (standplaats → exemplaar):** Tekent (indien filter *"Pijlen"* aan staat, standaard AAN) voor elke zichtbare waarneming met geldige standplaatscoördinaten de volle peilingspijl met pijlpunt naar het exemplaar.
        - **Groene 'dashed' pijlen (`◄- - - -►`):** Tekent vanuit `coordinator_simultaneous_links` (+ eigen `simultaneous_links` indien ingeschakeld, met `SimultaneousLinkBuilder`-fallback voor eventuele ontbrekende rijen) de exacte groene *dashed* pijlen (`R.color.map_simultaneous_line`) met donkere casing en pijlpunten aan beide uiteinden!
     3. **`OverviewMarkersOverlay` (ALLE ingezonden waarnemingen):**
        - Tekent voor elke zichtbare waarneming een duidelijke marker (met consistente kleur per waarnemer, waarnemingscode-label `A`/`B`, cijferbadge indien `individualCount > 1`, en opvallende cyaan highlight-ring rond de geselecteerde marker).
   - **Interactieve zwevende Glassmorph Popup-laag (`view_coordinator_marker_popup.xml`):**
     - **GEEN standaard witte osmdroid `InfoWindow`!** Gebruik een echte zwevende Glassmorph `MaterialCardView`-overlay onderaan op de kaart (`vt5_glass_card_bg`, radius 20dp, `vt5_glass_cyan_stroke` 1.5dp, `bg_vt5_glass_top_highlight`, fade/slide animatie).
     - **Hit-testing bij tikken op de kaart:**
       1. Zoek alle zichtbare waarnemingsmarkers binnen `36dp` van het tikpunt (gesorteerd op afstand).
       2. Indien gevonden, toon in de popup-laag:
          - **Header:** Soort + prominente **Aantal-badge** (bv. `Steenuil • 1 ex.`), gedragstype, en sluitknop `×` (≥ 44dp).
          - **Overlappende markers:** Bij meerdere markers binnen `36dp` toon bovenaan een pagineringsbalk `◀  1 / 3  ▶` (knoppen ≥ 44dp).
          - **Kernrij 1 (Datum + Uur + Ronde):** exacte tijdsregistratie `14/04/2026 om 21:42 • Ronde 2 (code A)`.
          - **Kernrij 2 (Naam waarnemer):** `Waarnemer: Jan Peeters` (+ badge `"Eigen telling"` indien lokaal, of e-mailadres in subtitel).
          - **Kernrij 3 (Locatie & peiling):** UTM-hok + kwadrant (`DS9876 • Kwadrant 2`), richting/afstand vanaf standplaats.
          - **Kernrij 4 (Simultane koppelingen, Protocol, Weer & Opmerkingen):** toon gekoppelde dichtstbijzijnde exemplaren incl. afstand uit `simultaneous_links` (bv. *"Simultaan gekoppeld met B (142 m)"*), reactiefase/latentie, weersamenvatting en opmerkingen.
       3. Indien géén waarnemingsmarker binnen `36dp`, maar wel op een **geteld UTM-hok** getikt: toon in dezelfde Glassmorph popup-laag een **UTM-hok samenvatting** (UTM-code, getelde rondes, waarnemer(s), totaal aantal exemplaren, waarnemingen en bezochte standplaatsen).
       4. Tikken buiten hokken/markers sluit de popup-laag netjes.
   - **Glassmorph Filter- & Samenvattingsbalk bovenaan:**
     - Live teller: bv. `18 hokken geteld • 42 waarnemingen (45 ex.) • 6 waarnemers`.
     - Uitklapbaar filterpaneel met:
       - **Jaar-spinner** (`Alle jaren`, `2026`, ...) — `bg_vt5_glass_spinner` + `bg_vt5_glass_dropdown` (NOOIT wit!).
       - **Waarnemer-spinner** (`Alle waarnemers`, `Eigen tellingen`, `Jan Peeters`, ...) — donkere glass-dropdown.
       - **Ronde-chips** (`Alle`, `R1`, `R2`, `R3`).
       - **Toggles:** `"Eigen tellingen"`, `"Standplaatsen (✓)"`, `"Pijlen"`.
2. **Toegang koppelen:**
   - Koppel de knop **"Totaalkaart openen"** in `AdministrationActivity.kt` aan `CoordinatorOverviewMapActivity`.
   - Voeg in `StartActivity.kt` (zichtbaar uitsluitend als `role == UserRole.PROJECT_COORDINATOR`) optioneel een directe knop of snelkoppeling naar de Totaalkaart toe (of direct via de Administratie-knop).

WAAROM DIT MOET WIJZIGEN:
- Sluit de volledige keten af: alles wat een waarnemer in het veld registreert (precieze standplaats met groene `✓`, tijdsregistratie per exemplaar, peilingspijlen én groene *dashed* pijlen tussen dichtstbijzijnde simultane exemplaren) verschijnt 1-op-1 en zonder gegevensverlies op de totaalkaart van de projectverantwoordelijke.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande `MapFragment` voor veldwerk en `NavigationActivity` blijven 100% onaangetast.
- Alle zware berekeningen (DB-queries, UTM-polygonen, filteren) gebeuren off-main op `Dispatchers.IO` / `Dispatchers.Default`.

VERPLICHTE BOUW-, HUISSTIJL- & TESTREGELS:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`app/src/test` en `app/src/androidTest` niet aanraken).
- Volg `GLASSMORPH-HUISSTIJL.md` strikt (donkere glass-dropdowns, zwevende Glassmorph popup-kaart, tekst ≥ 11sp, tikdoelen ≥ 44dp).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
- Vraag aan het einde expliciet aan de gebruiker of er een nieuwe "Wat is nieuw?"-tekst moet worden uitgeschreven (na voltooiing van dit volledige pakket is een uitgebreide nieuwe *"Wat is nieuw?"*-editie in `WhatsNewCatalog.kt` zeer zinvol!).
```
