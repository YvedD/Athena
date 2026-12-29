# Athena — Master-Stappenplan & Agent-Prompts: Refactoring naar KMP + Jetpack Compose Multiplatform + Modulaire Opsplitsing (incl. iOS / Codemagic.io)

**Doel:** De volledige Android XML/Views-app **Athena** (`be.npmiddenkust.athena`, ~43.000 regels code, 37 XML-layouts, Room v7) veilig, gecontroleerd en met **100% behoud van look-and-feel, Glassmorph-huisstijl, flow en functionaliteit** ombouwen op een aparte Git-branch (`feat/kmp-compose`) naar:
1. Een **modulaire Kotlin Multiplatform (KMP)** architectuur zonder God-bestanden (bestanden van ~150–350 regels per verantwoordelijkheid).
2. **Compose Multiplatform** voor de volledige UI (100% conform `GLASSMORPH-HUISSTIJL.md` en `NightVisionHelper`).
3. **Room KMP (Kotlin + KSP + `SQLiteConnection` + `BundledSQLiteDriver`)** met volledig behoud van schema v7 en alle bestaande Android-migraties `v1 → v7`.
4. Een **iOS-laag (`iosMain` + `iosApp`)** klaar voor geautomatiseerde builds & TestFlight-uitrol via **Codemagic.io**.

**Bedoeld gebruik:**
- Werk **strikt in volgorde** (`0` → `1.1` → `1.2` → ... → `5.2`).
- Start voor **elke stap een gloednieuwe chat** en kopieer exact één promptblok.
- Stel vóór het versturen van elke prompt het **aanbevolen model** in (zie overzichtstabel én hand-off onderaan elke stap) om je Google AI Pro-weeklimiet optimaal te benutten.
- **Git doe je altijd zelf (`commit` & `push`):** De agent voert **géén** Git-commando's uit zodat er nul credits aan Git worden verspild.

---

## Harde werk-, bouw- & creditregels (gelden in ELKE stap)

1. **Nooit unit-tests schrijven:** Raak `src/test/` en `src/androidTest/` nooit aan en voer geen test-taken uit (conform `GEMINI.md`).
2. **Build-check pas helemaal op het einde van de stap:** Voer **géén tussentijdse Gradle-builds** uit tijdens het bewerken. Werk eerst álle bestanden van de stap volledig uit en voer pas als allerlaatste technische actie **éénmaal** `:app:assembleDebug` (of vanaf fase 4 `:androidApp:assembleDebug` indien gescheiden — zolang `:app` de Android-host blijft, gebruik `:app:assembleDebug`) uit. Los eventuele fouten op tot de build groen is.
3. **Glassmorph-huisstijl (`GLASSMORPH-HUISSTIJL.md`) altijd 100% respecteren:** Geen losse hex-codes, geen standaard witte Android-dropdowns, tekst nooit kleiner dan `11sp`, tikdoelen ≥ `44dp`, en op alle kaart-/navigatieschermen volledige ondersteuning voor `NightVisionHelper` (dag / donker / roodlicht).
4. **Geen Git-operaties door de agent:** De agent doet géén `git add`, `git commit`, `git push` of `git checkout` — dat doet de gebruiker zelf na elke stap.
5. **Vaste afsluiting na elke stap (door jou uit te voeren):**
   - Test de debug-APK kort op je toestel/emulator waar relevant.
   - Doe zelf je `git commit` & `git push` op branch `feat/kmp-compose`.
   - Typ **`/usage`** in de chat om je resterende 5-uurs- en weekcredits te controleren.
   - Start een **nieuwe chat** met het voor de eerstvolgende stap aanbevolen model.

---

## Beoogde eindarchitectuur (kleine modules & geen God-bestanden)

```text
Athena/
├── core/
│   ├── domain/          # Pure Kotlin (commonMain): modellen, UTM/MGRS-wiskunde,
│   │                    #   ProtocolState, VoiceObservationParser, SimultaneousLinkBuilder,
│   │                    #   StationAnchorResolver, ObservationGeometryHelper, export/import-regels
│   ├── data/            # KMP (commonMain + androidMain + iosMain):
│   │                    #   Room KMP DB (v7, migraties v1→v7), DAO's (suspend/Flow), repositories,
│   │                    #   Ktor (weer/OSRM/geocoder), DataStore-voorkeuren, storage-abstractie
│   └── designsystem/    # Compose Multiplatform (commonMain):
│                        #   AthenaGlassTheme, kleurtokens, GlassCard, GlassSubCard, GlassButton,
│                        #   GlassDialog, GlassDropdown, GlassChip, NightVisionOverlay, AthenaMapSurface
├── composeApp/          # Gedeelde Compose Multiplatform UI per feature-package:
│   └── src/commonMain/kotlin/be/npmiddenkust/athena/feature/
│       ├── start/           (Splash, Start, WelcomeGuide, WhatsNew)
│       ├── settings/        (Settings, ProfileDialog, HomeLocationPicker, UtmBlockPicker)
│       ├── observations/    (ObservationsList, ObservationManager, ObservationEditor)
│       ├── administration/  (RoleProfile, ExchangeExport, CoordinatorImport)
│       ├── navigation/      (AssignedRoute, Navigation)
│       ├── reposition/      (LocationRepositionMap)
│       ├── coordinator/     (CoordinatorOverviewMap + MarkerPopupSheet)
│       └── fieldmap/        (opgesplitste MapFragment + ProtocolOverlayBar + HUD + Dialogs)
├── app/                 # Bestaande Android-host module (behoudt applicationId & signing/release-flow,
│                        #   OSMDroid-adapter, ProtocolAudioService, SAF, SpeechRecognizer, AppUpdateManager)
└── iosApp/              # Dunne Xcode/SwiftUI-host + codemagic.yaml voor TestFlight / App Store
```

> **Belangrijke keuze voor maximale veiligheid:** De bestaande `:app`-module blijft de Android-applicatiemodule (zodat `applicationId`, keystore-signing, `version.properties`, `uploadReleaseToGitHub` en `:app:assembleDebug` de hele migratie door ongewijzigd blijven werken!).

---

## Voortgangsoverzicht & Modelkeuze per stap

| Status | Stap | Omschrijving | Aanbevolen model |
|---|---|---|---|
| [ ] | **Stap 0** | Handmatige Git-baseline op `master` + branch `feat/kmp-compose` aanmaken | *Geen AI (handmatig, 0 credits)* |
| [ ] | **Stap 1.1** | KMP + Compose Multiplatform Gradle-fundament (`:core:domain`, `:core:data`, `:core:designsystem`, `:composeApp`) | **Gemini Neon – High** |
| [ ] | **Stap 1.2** | Room Entities: 10 Java `@Entity`-bestanden → Kotlin in `:core:data` (`commonMain`) | **Gemini Carbon – Low** |
| [ ] | **Stap 1.3** | Room KMP: `AthenaDatabase`, `SurveyDao`, `CoordinatorDao`, KSP, migraties `v1→v7` (`SQLiteConnection`) & `SurveyDatabaseProvider` | **Gemini Neon – High** |
| [ ] | **Stap 1.4** | JVM-only libraries vervangen (pure-Kotlin UTM, `kotlinx-datetime`, `kotlinx.serialization`, `Ktor`) & domein naar `:core:domain` | **Gemini Neon – Medium** |
| [ ] | **Stap 1.5** | Grote data-/export-/importstores opsplitsen en verhuizen naar `:core:data` / `:core:domain` | **Gemini Neon – Medium** |
| [ ] | **Stap 2.1** | Volledig Glassmorph Design System in Compose Multiplatform (`:core:designsystem`) + `composeResources`-basis | **Gemini Neon – High** |
| [ ] | **Stap 3.1** | Eerste schermen naar Compose: `Splash`, `Start`, `WelcomeGuide` & `WhatsNew` | **Gemini Carbon – Low** |
| [x] | **Stap 3.2** | `Settings` (+ profiel/thuis-dialogen) & `Observations`-lijst naar Compose | **Gemini Carbon – Medium** |
| [ ] | **Stap 3.2b** | **Master-sync (commit `e5e0645`):** `WhatsNewCatalog` (id 10 & 11), `WhatsNewPreferences.reset()`, `HardResetController` (`:core:data`) & nieuwe vector-iconen (`ic_radioactive_warning`, `ic_mic_voice`) | **Gemini Carbon – Low** |
| [ ] | **Stap 3.3** | God-bestand `ObservationManagerActivity` (1.963 r.) + `ObservationEditorDialog` (997 r., incl. handmatig YR.no-weer & 4s wachtlogica) opsplitsen & naar Compose | **Gemini Neon – Medium** |
| [ ] | **Stap 3.4** | God-bestand `AdministrationActivity` (1.836 r.) + coördinator-dialogen + **Harde RESET (3-trapsbevestiging)** opsplitsen & naar Compose | **Gemini Neon – Medium** |
| [ ] | **Stap 4.1** | Gedeelde KMP kaart-abstractie (`AthenaMapSurface`, `UtmGridCalculator`) + OSMDroid Android-adapter + hardware-interfaces | **Gemini Neon – High** |
| [ ] | **Stap 4.2** | 4 kleinere kaartschermen naar Compose: `HomeLocationPicker`, `UtmBlockPicker`, `AssignedRoute` & `Navigation` | **Gemini Carbon – Medium** |
| [ ] | **Stap 4.3** | God-bestand `LocationRepositionMapActivity` (2.696 r.) opsplitsen & naar Compose | **Gemini Neon – High** |
| [ ] | **Stap 4.4** | God-bestand `CoordinatorOverviewMapActivity` (2.962 r.) + marker-popup opsplitsen & naar Compose | **Gemini Neon – High** |
| [ ] | **Stap 4.5** | God-bestand `MapFragment` (6.292 r.) — Deel A: State, ViewModel, Protocol-, Simultaan- & Dialoogcontrollers losknippen | **Gemini Neon – High** |
| [ ] | **Stap 4.6** | God-bestand `MapFragment` — Deel B: Volledige Compose Veldkaart, ProtocolOverlayBar, Single-host Navigatie & XML-opruiming | **Gemini Neon – High** |
| [ ] | **Stap 5.1** | iOS-implementaties in `iosMain` (MapKit/OSM kaart, `AVAudioSession`, `CoreLocation`, `SFSpeechRecognizer`, iOS-opslag) | **Gemini Neon – High** |
| [ ] | **Stap 5.2** | `iosApp` Xcode-wrapper (`Info.plist`, SwiftUI host, iconen) & `codemagic.yaml` voor TestFlight/App Store | **Gemini Carbon – Medium** |

---

## STAP 0 — Handmatige Git-veiligheid (GEEN AI-prompt, 0 credits)

Voer dit **zelf in je lokale terminal** uit vóór je aan Stap 1.1 begint. Op `master` staan momenteel nog niet-gecommitte wijzigingen van recente features — leg die eerst veilig vast:

```powershell
# 1. Controleer wat er op master nog openstaat
git status

# 2. Commit en push de huidige werkende XML-versie op master
git add -A
git commit -m "Baseline: werkende XML-versie voor start KMP + Compose migratie"
git tag -a xml-baseline-v7 -m "Stabiele XML-versie (Room v7) voor KMP/Compose refactor"
git push origin master --tags

# 3. Maak de aparte werkbranch aan en schakel over
git checkout -b feat/kmp-compose
git push -u origin feat/kmp-compose
```

> **Volgende stap voorbereiden:** Open een **nieuwe chat** en **voor stap 1.1: zet het model op `Gemini Neon - High`**.

---

# FASE 1 — KMP-Fundament, Room KMP & Platform-onafhankelijke Kern
*(Tijdens heel Fase 1 blijft de bestaande Android XML-UI 100% intact en draait de app exact zoals op `master`.)*

---

## Stap 1.1 — KMP & Compose Multiplatform Gradle-structuur opzetten
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 1.1 (KMP + Compose Multiplatform Gradle-fundament opzetten)

DOEL:
Richt de modulaire Kotlin Multiplatform-projectstructuur in op de huidige branch (`feat/kmp-compose`) zonder enige bestaande functionaliteit of UI van `:app` te breken.

BESTANDEN OM TE LEZEN EN AAN TE PASSEN:
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle.properties`
- `gradle/libs.versions.toml`
- `app/build.gradle.kts`
- `GEMINI.md`

NIEUWE MODULES & BESTANDEN OM AAN TE MAKEN:
- `core/domain/build.gradle.kts` (KMP module: `androidLibrary` of Android target + `iosArm64`, `iosSimulatorArm64`, `commonMain`)
- `core/data/build.gradle.kts` (KMP module met Room KMP, `sqlite-bundled`, KSP, Coroutines, Ktor, `kotlinx-serialization`, `kotlinx-datetime`, DataStore Preferences)
- `core/designsystem/build.gradle.kts` (KMP + Compose Multiplatform module met `compose.runtime`, `compose.foundation`, `compose.material3`, `compose.ui`, `compose.components.resources`, `compose.components.uiToolingPreview`)
- `composeApp/build.gradle.kts` (KMP + Compose Multiplatform module afhankelijk van `:core:domain`, `:core:data`, `:core:designsystem`, met `ComposeApp` iOS framework-export)
- Minimale placeholder-bestanden per module (`commonMain` / `androidMain` / `iosMain`) zodat elke sourceSet geldig is.

UITVOERINGSEISEN:
1. Kies onderling 100% compatibele stabiele versies van Kotlin Multiplatform, Compose Multiplatform, KSP, Room KMP (2.7.x+), `androidx.sqlite:sqlite-bundled`, Ktor 3.x, `kotlinx-serialization`, `kotlinx-datetime` en de huidige AGP/Gradle-stack in `gradle/libs.versions.toml`.
2. Behoud in `app/build.gradle.kts` alle bestaande configuratie ongewijzigd: `applicationId`, `version.properties`, `signingConfigs`, `uploadReleaseToGitHub`, `viewBinding = true`, Room `schemas` export en bestaande dependencies. Schakel daarnaast Compose-interoperabiliteit in op `:app` zodat XML en Compose in Fase 2–4 vloeiend naast elkaar kunnen draaien.
3. Koppel `:app` aan `:core:domain`, `:core:data`, `:core:designsystem` en `:composeApp`.
4. Pas nog GEEN bestaande Java/Kotlin-klassen of XML-layouts in `app/src/main/` aan.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (`src/test` / `src/androidTest` ongemoeid laten).
- Voer GEEN Git-commando's uit (`commit`/`push` doe ik zelf).
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP (nadat alle bestanden zijn aangemaakt en bijgewerkt) ÉÉNMAAL `:app:assembleDebug` uit (en los eventuele Gradle/sync-fouten op tot de build slaagt).
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is (conform `GEMINI.md`).
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 1.2: zet het model op Gemini Carbon - Low**."
```

---

## Stap 1.2 — Room Entities omzetten van Java naar Kotlin (`commonMain`)
**Aanbevolen model:** `Gemini Carbon - Low`

```text
TAAK — STAP 1.2 (10 Java Room Entities mechanisch omzetten naar Kotlin in `:core:data`)

DOEL:
Zet alle 10 bestaande Java `@Entity`-klassen 1-op-1 om naar pure Kotlin-klassen in `:core:data` (`src/commonMain/kotlin/be/npmiddenkust/athena/data/entity/`), met 100% identiek SQLite-schema (versie 7) zodat bestaande Android-databases zonder dataverlies blijven werken.

BESTANDEN OM TE LEZEN (referentie & exacte schema-controle):
- `app/schemas/be.npmiddenkust.athena.data.AthenaDatabase/7.json`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyRoundEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyStationEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/StationVisitEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/ObservationEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/SimultaneousLinkEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/CoordinatorSubmissionEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/CoordinatorObservationEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/CoordinatorStationVisitEntity.java`
- `app/src/main/java/be/npmiddenkust/athena/data/CoordinatorSimultaneousLinkEntity.java`

UITVOERINGSEISEN:
1. Maak voor elke van de 10 entiteiten een eigen Kotlin-bestand aan in `core/data/src/commonMain/kotlin/be/npmiddenkust/athena/data/` (zelfde package `be.npmiddenkust.athena.data` zodat bestaande imports in `:app` naadloos blijven werken!).
2. Bewaar voor elke kolom, tabelnaam, `@PrimaryKey`, `@ForeignKey` (`CASCADE`), `@Index` (`unique`), nullability (`String` vs `String?`) en `@ColumnInfo(defaultValue = ...)` de EXACTE definitie uit `7.json` — geen enkele kolomnaam, type of default mag afwijken!
3. Voorzie voor elke entiteit standaardwaarden op de properties (of `@JvmField`/mutability waar bestaande code in `:app` nog direct velden muteert, bv. `var` properties met default-constructor) zodat alle bestaande aanroepen in `:app` zonder breuk blijven compileren.
4. Verwijder de 10 oude `.java`-entity-bestanden uit `app/src/main/java/be/npmiddenkust/athena/data/` pas zodra alle 10 Kotlin-varianten op hun plek staan.
5. Raak `AthenaDatabase.java`, `SurveyDao.java`, `CoordinatorDao.java` en `SurveyDatabaseProvider.kt` nog NIET aan (die volgen in Stap 1.3), tenzij een import/nullability-kleinigheid nodig is om te compileren.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP (nadat alle 10 entiteiten zijn omgezet) ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 1.3: zet het model op Gemini Neon - High**."
```

---

## Stap 1.3 — Room KMP (`AthenaDatabase`, DAO's, KSP & Migraties v1→v7)
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 1.3 (Room KMP migratie: Database, DAO's, KSP & SQLiteConnection migraties v1→v7)

DOEL:
Zet de overige Room-laag volledig over naar Kotlin Multiplatform (`:core:data`) met KSP, `suspend`/`Flow` DAO-methodes, `@ConstructedBy`, `BundledSQLiteDriver` en alle 6 bestaande migraties (`v1→v7`) overgezet naar `SQLiteConnection`. Alle bestaande call-sites in `:app` blijven 100% functioneel.

BESTANDEN OM TE LEZEN EN TE MIGREREN:
- `core/data/build.gradle.kts`
- `app/build.gradle.kts`
- `app/schemas/be.npmiddenkust.athena.data.AthenaDatabase/7.json`
- `app/src/main/java/be/npmiddenkust/athena/data/AthenaDatabase.java`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyDao.java`
- `app/src/main/java/be/npmiddenkust/athena/data/CoordinatorDao.java`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyDatabaseProvider.kt`

BESTANDEN IN `:app` WAAR DAO-AANROEPEN MOGELIJK `suspend` MOETEN WORDEN AANGEPAST (controleer met find_usages):
- `app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyRoundStore.kt`
- `app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt`
- `app/src/main/java/be/npmiddenkust/athena/AthenaExchangeManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/CoordinatorImportManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/SurveyExportManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/MapFragment.kt`
- `app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt`
- `app/src/main/java/be/npmiddenkust/athena/ObservationManagerActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/LocationRepositionMapActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/CoordinatorOverviewMapActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/StartActivity.kt`

UITVOERINGSEISEN:
1. Maak in `core/data/src/commonMain/kotlin/be/npmiddenkust/athena/data/`:
   - `AthenaDatabase.kt` (`@Database(..., version = 7, exportSchema = true)` + `@ConstructedBy(AthenaDatabaseConstructor::class)`)
   - `AthenaDatabaseConstructor` (`expect object AthenaDatabaseConstructor : RoomDatabaseConstructor<AthenaDatabase>`)
   - `SurveyDao.kt` (alle bestaande queries en writes als `suspend fun`, plus optionele `Flow`-observatiequeries waar nuttig)
   - `CoordinatorDao.kt` (alle bestaande queries en writes als `suspend fun`)
   - `AthenaMigrations.kt` (alle 6 migraties `migration1To2` t.e.m. `migration6To7` in een eigen overzichtelijk bestand, gebruikmakend van `override fun migrate(connection: SQLiteConnection)` + `connection.execSQL(...)` — identieke SQL!)
   - `AthenaDatabaseFactory.kt` (`expect` database builder in `commonMain`, `actual` in `androidMain` met `Context` en `actual` in `iosMain` met `NSFileManager` naar `NSDocumentDirectory/athena-surveys.db`, beide met `BundledSQLiteDriver()`).
2. Configureer KSP voor Room KMP in `core/data/build.gradle.kts` (`room { schemaDirectory("$projectDir/schemas") }`) en verwijder `annotationProcessor(libs.androidx.room.compiler)` en de oude `.java`-bestanden (`AthenaDatabase.java`, `SurveyDao.java`, `CoordinatorDao.java`) uit `:app`.
3. Vergelijk het nieuw gegenereerde schema `7.json` met het bestaande `app/schemas/.../7.json`: er mag GEEN enkel verschil zijn in identity-hash of kolomdefinities!
4. Moderniseer `SurveyDatabaseProvider.kt` zodat het veilig samenwerkt met de KMP `AthenaDatabase` (met behoud van `flushAndClose()`, `ensureOpen()`, `withDb(...)` en Coroutines-transacties via `useWriterConnection` / `immediateTransaction` waar voorheen `runInTransaction` werd gebruikt).
5. Werk alle aanroepende bestanden in `:app` bij naar de `suspend` DAO-methodes zonder enige businesslogica of UI-flow te wijzigen.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP (nadat alle Room-bestanden en call-sites zijn bijgewerkt) ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 1.4: zet het model op Gemini Neon - Medium**."
```

---

## Stap 1.4 — JVM-only libraries vervangen & Pure Domeinlaag naar `:core:domain`
**Aanbevolen model:** `Gemini Neon - Medium`

```text
TAAK — STAP 1.4 (JVM-only afhankelijkheden KMP-proof maken & domeinlogica verhuizen naar `:core:domain`)

DOEL:
Vervang alle niet-KMP libraries (`mil.nga:mgrs`, `okhttp3`, `org.json`, `java.time.*`) in de herbruikbare kern door KMP-equivalenten (`pure-Kotlin UTM/MGRS`, `Ktor`, `kotlinx.serialization`, `kotlinx-datetime`) en verhuis alle pure domeinbestanden naar `:core:domain` (`commonMain`).

BESTANDEN OM TE LEZEN EN TE MIGREREN NAAR `:core:domain` (`commonMain`) OF `:core:data`:
- `app/src/main/java/be/npmiddenkust/athena/UtmUtil.kt` (vervang `mil.nga:mgrs` door nauwkeurige pure-Kotlin WGS84 ↔ UTM/MGRS conversie; verifieer zone 31U / België, 1 km-hokcode zoals `DS9876` en 500 m-kwadranten 1..4!)
- `app/src/main/java/be/npmiddenkust/athena/AssignedRouteGeometry.kt` (gebruik pure-Kotlin `GeoCoordinate(lat, lon)` i.p.v. `org.osmdroid.util.GeoPoint`, met simpele Android-extensie voor `GeoPoint`)
- `app/src/main/java/be/npmiddenkust/athena/ProtocolState.kt`
- `app/src/main/java/be/npmiddenkust/athena/VoiceObservationParser.kt`
- `app/src/main/java/be/npmiddenkust/athena/WhatsNewCatalog.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/ObservationCodes.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/ObservationDataEvents.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/ObservationGeometryHelper.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/SimultaneousLinkBuilder.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/StationAnchorResolver.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyNightClock.kt` (omzetten van `java.time.*` naar `kotlinx-datetime`)
- `app/src/main/java/be/npmiddenkust/athena/AthenaHttpClient.kt` (omzetten naar Ktor `HttpClient` met OkHttp-engine in `androidMain` en Darwin-engine in `iosMain`)
- `app/src/main/java/be/npmiddenkust/athena/data/WeatherService.kt` (Ktor + `kotlinx.serialization`)
- `app/src/main/java/be/npmiddenkust/athena/OsrmBikeRouteService.kt` (Ktor + `kotlinx.serialization` + `GeoCoordinate`)
- `app/src/main/java/be/npmiddenkust/athena/HomeAddressGeocoder.kt` (Ktor + `kotlinx.serialization`)

BESTANDEN OM AAN TE PASSEN VOOR IMPORTS / CALL-SITES:
- Alle verwijzingen naar `mil.nga.*` in `MapFragment.kt`, `LocationRepositionMapActivity.kt`, `UtmBlockPickerMapActivity.kt`, `AssignedRouteActivity.kt` (gebruik nu de pure-Kotlin `UtmUtil` uit `:core:domain`).
- `app/build.gradle.kts` (verwijder `mil.nga:mgrs:2.1.0` zodra alle verwijzingen zijn omgezet; behoud `okhttp3` enkel indien `OfflineMapCacheManager` of `AppUpdateManager` het op Android nog gebruikt).

UITVOERINGSEISEN:
1. Introduceer een lichtgewicht `GeoCoordinate(val latitude: Double, val longitude: Double)` in `:core:domain` zodat domein- en netwerkklassen volledig vrij zijn van `org.osmdroid.util.GeoPoint`.
2. Zorg dat de pure-Kotlin WGS84 ↔ UTM/MGRS implementatie in `UtmUtil.kt` (WGS84-ellipsoïde met Transverse Mercator-formules + MGRS 100 km-vierkantletters) exact dezelfde hokcodes (`DS9876`), kwadranten (`1=NW, 2=NO, 3=ZW, 4=ZO`) en hoekcoördinaten oplevert als voorheen.
3. Houd elk bestand compact en overzichtelijk (~150–350 regels).
4. Zorg dat geen enkel bestand in `:core:domain` nog `android.*`, `java.time.*`, `org.json.*`, `org.osmdroid.*` of `mil.nga.*` importeert.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 1.5: zet het model op Gemini Neon - Medium**."
```

---

## Stap 1.5 — Grote Data-, Export- & Importstores opsplitsen en naar `:core:data` verhuizen
**Aanbevolen model:** `Gemini Neon - Medium`

```text
TAAK — STAP 1.5 (Grote data-, export- & importstores opsplitsen in kleine KMP-bestanden)

DOEL:
Breek de grote data-/uitwisselingsbestanden (600–1.500 regels elk) op in overzichtelijke, herbruikbare KMP-bestanden in `:core:data` (`commonMain`), vervang `org.json` door `kotlinx.serialization` en `SharedPreferences` door multiplatform `DataStore`, en abstraheer bestandsopslag (`AthenaFileStorage`) zodat Android SAF en iOS Documents achter één interface zitten.

BESTANDEN OM TE LEZEN, OP TE SPLITSEN EN TE MIGREREN:
- `app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt` (1.004 r.) → opsplitsen in bv. `FieldSurveyVisitRepository.kt`, `StationVisitRepository.kt`, `ObservationBatchRepository.kt`
- `app/src/main/java/be/npmiddenkust/athena/data/SurveyRoundStore.kt` (180 r.) → `SurveyRoundRepository.kt`
- `app/src/main/java/be/npmiddenkust/athena/UserProfileStore.kt` (371 r.) → `UserProfileRepository.kt` (op KMP `DataStore<Preferences>`, met eenmalige Android-migratie van bestaande `SharedPreferences` zodat bestaande gebruikers hun profiel NIET verliezen!)
- `app/src/main/java/be/npmiddenkust/athena/WhatsNewPreferences.kt` (68 r.) → KMP `DataStore`
- `app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt` (635 r.) → opsplitsen in `ProjectDataJsonSerializer.kt` (`commonMain`, `kotlinx.serialization`) + `ProjectDataSyncManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/AthenaExchangeManager.kt` (1.045 r.) → opsplitsen in `ExchangeModels.kt`, `ExchangeFilterEngine.kt`, `ExchangePackageBuilder.kt`
- `app/src/main/java/be/npmiddenkust/athena/SurveyExportManager.kt` (1.510 r.) → opsplitsen in `CsvSurveyExporter.kt`, `GeoJsonSurveyExporter.kt`, `SurveyExportCoordinator.kt`
- `app/src/main/java/be/npmiddenkust/athena/CoordinatorImportManager.kt` (1.384 r.) → opsplitsen in `CoordinatorImportParser.kt`, `CoordinatorImportMatcher.kt`, `CoordinatorImportRepository.kt`
- `app/src/main/java/be/npmiddenkust/athena/AthenaStorage.kt` (122 r.) → interface `AthenaFileStorage` in `:core:data` (`commonMain`) + `AndroidSafFileStorage` in `androidMain` (behoudt bestaande SAF-structuur `Documents/Athena/{sounds,maps,logs,imports,exports,errors,assets,results}`) + placeholder/basis `IosFileStorage` in `iosMain`.

UITVOERINGSEISEN:
1. Het JSON-uitwisselingsformaat (`schema == "be.npmiddenkust.athena.project-data"`, `schemaVersion` 2 en 3), CSV-kolommen en GeoJSON-structuur moeten 100% achterwaarts compatibel blijven met bestaande exportbestanden.
2. Zorg voor een eenmalige, stille migratie van Android `SharedPreferences` (`UserProfileStore`, `WhatsNewPreferences`, `NightVisionHelper`) naar `DataStore` zodat bestaande gebruikers na een update al hun instellingen behouden.
3. Laat bestaande Android Activities/Fragments via dunne facades of rechtstreeks op de nieuwe repositories doorwerken zodat de hele app blijft werken.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 2.1: zet het model op Gemini Neon - High**."
```

---

# FASE 2 — Glassmorph Design System in Compose Multiplatform

---

## Stap 2.1 — Volledige `:core:designsystem` Glassmorph-bibliotheek & `composeResources`
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 2.1 (Athena Glassmorph Design System in Compose Multiplatform)

DOEL:
Bouw in `:core:designsystem` (`commonMain`) de volledige, herbruikbare Glassmorph UI-componentenbibliotheek die de huidige XML-huisstijl 1-op-1 nabootst — zodat alle schermen in Fase 3 en 4 er exact hetzelfde uitzien, zonder gedupliceerde stijlen of witte standaard-dropdowns.

BESTANDEN OM TE LEZEN (exacte bron van waarheid):
- `GLASSMORPH-HUISSTIJL.md`
- `app/src/main/res/values/colors_vt5_glass.xml`
- `app/src/main/res/values/colors.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/drawable/bg_vt5_backdrop.xml`
- `app/src/main/res/drawable/bg_vt5_glass_panel.xml`
- `app/src/main/res/drawable/bg_vt5_glass_subpanel.xml`
- `app/src/main/res/drawable/bg_vt5_glass_dialog.xml`
- `app/src/main/res/drawable/bg_vt5_glass_dropdown.xml`
- `app/src/main/res/drawable/bg_vt5_glass_spinner.xml`
- `app/src/main/res/drawable/bg_vt5_glass_top_highlight.xml`
- `app/src/main/res/drawable/bg_vt5_glass_badge_new.xml`
- `app/src/main/res/drawable/bg_vt5_glass_badge_improved.xml`
- `app/src/main/res/drawable/bg_vt5_glass_badge_base.xml`
- `app/src/main/res/drawable/bg_vt5_glass_example.xml`
- `app/src/main/res/drawable/vt5_btn_glass_primary.xml`
- `app/src/main/res/drawable/vt5_btn_glass_secondary.xml`
- `app/src/main/res/drawable/vt5_btn_glass_pause.xml`
- `app/src/main/res/drawable/vt5_btn_glass_emergency.xml`
- `app/src/main/res/layout/dialog_glass_confirm.xml`
- `app/src/main/res/layout/item_glass_dropdown.xml`
- `app/src/main/res/layout/view_chip.xml`
- `app/src/main/res/layout/view_field.xml`
- `app/src/main/java/be/npmiddenkust/athena/NightVisionHelper.kt`
- `app/src/main/java/be/npmiddenkust/athena/ProgressDialogHelper.kt`

BESTANDEN OM AAN TE MAKEN IN `core/designsystem/src/commonMain/kotlin/be/npmiddenkust/athena/designsystem/`:
1. `GlassTokens.kt` — Alle exacte kleurtokens (`GlassColors`), radiussen, randbreedtes en typografie (nooit < 11sp).
2. `AthenaGlassTheme.kt` — Material 3 donker thema + `LocalGlassColors` + `LocalNightVisionMode` (ondersteunt `DAY`, `DARK`, `RED_LIGHT`).
3. `GlassBackdropScaffold.kt` — 3-laags achtergrondstructuur (achtergrondafbeelding + scrim `overlay_bg` / `overlay_bg_strong` + header met terugknop, titel, badge en `vt5_glass_divider`), inclusief `NightVisionRedScrim` wanneer `RED_LIGHT` actief is.
4. `GlassCards.kt` — `GlassCard`, `GlassSubCard`, `GlassTile` (standaard / geselecteerd / recent / pending), `GlassTopHighlight`, `GlassSectionHeader`, `GlassDivider`.
5. `GlassButtons.kt` — `GlassPrimaryButton`, `GlassSecondaryButton`, `GlassOutlinedButton`, `GlassPauseButton`, `GlassEmergencyButton`, `GlassDestructiveButton` (allemaal ≥ 44dp tikhoogte, exacte rand/achtergrond/ripple).
6. `GlassInputs.kt` — `GlassTextField`, `GlassDropdown<T>` (donkere `#EB121A24` popup met cyaan rand 1.5dp, hoekradius 12dp, items ≥ 44dp — NOOIT wit!), `GlassChip` (incl. roodlicht-variant), `GlassBadge` (`NEW`, `IMPROVED`, `BASE`, `OK`, `ERROR`).
7. `GlassDialogs.kt` — `GlassFloatingDialog` (transparant venster, `card_bg`, radius 20dp, `cyan_stroke` 1.5dp, top-highlight), `GlassConfirmDialog`, `GlassProgressDialog`.
8. `composeResources/` in `:core:designsystem` / `:composeApp`: kopieer gedeelde vector-iconen (`ic_arrow_back`, `ic_dropdown_arrow`, `ic_home`, `ic_settings`, `ic_welcome_info`, `ic_whats_new`, `ic_protocol_pdf`, `ic_round_status_ok`, `ic_round_status_missing`) en achtergrondafbeeldingen (`steenuil.webp`, `ic_bird_hide.webp`, `smartphone_gps_calibratie.webp`) zodat Compose Multiplatform ze op zowel Android als iOS kan renderen.
9. Voeg in `androidMain` een paar `@Preview`-functies toe (o.a. kaarten, knoppen, dropdown, dialoog, roodlicht) zodat ik het design system visueel kan keuren in Android Studio!

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) keur de Glassmorph Compose Previews visueel, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 3.1: zet het model op Gemini Carbon - Low**."
```

---

# FASE 3 — Niet-Kaartschermen & Dialogen ombouwen naar Compose Multiplatform
*(In deze fase worden de XML-schermen één voor één vervangen door Compose Multiplatform-schermen die vanuit de bestaande Android Activities worden gehost via `setContent { AthenaGlassTheme { ... } }`.)*

---

## Stap 3.1 — `Splash`, `Start`, `WelcomeGuide` & `WhatsNew` naar Compose Multiplatform
**Aanbevolen model:** `Gemini Carbon - Low`

```text
TAAK — STAP 3.1 (`Splash`, `Start`, `WelcomeGuide` & `WhatsNew` naar Compose Multiplatform)

DOEL:
Zet de opstart- en welkomstschermen met 100% identieke look-and-feel en flow om naar Compose Multiplatform in `composeApp/src/commonMain/kotlin/be/npmiddenkust/athena/feature/start/`.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/SplashActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/StartActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/WhatsNewDialogHelper.kt`
- `app/src/main/java/be/npmiddenkust/athena/AppUpdateManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/ProtocolDocumentOpener.kt`
- `app/src/main/res/layout/activity_splash.xml`
- `app/src/main/res/layout/activity_start.xml`
- `app/src/main/res/layout/dialog_welcome_guide.xml`
- `app/src/main/res/layout/dialog_whats_new.xml`
- `app/src/main/res/layout/item_whats_new_feature.xml`
- `app/src/main/res/layout/item_whats_new_spinner.xml`
- `app/src/main/res/layout/item_whats_new_spinner_dropdown.xml`
- `app/src/main/res/values/start_screen_strings.xml`
- `app/src/main/res/values/strings.xml`

NIEUWE BESTANDEN IN `composeApp/.../feature/start/`:
- `SplashScreen.kt` (achtergrondfoto `steenuil.webp` met blur-effect)
- `StartUiState.kt` & `StartViewModel.kt` (profielsamenvatting, gebruikersrol, opslagstatus, ongelezen "Wat is nieuw?"-badge, update-badge — waarbij update-knop optioneel/uitzetbaar is op iOS!)
- `StartScreen.kt` (exacte knoppenvolgorde, badges, profielsamenvatting, rol-afhankelijke knoppen en top-actie-iconen: Welkom-info, Wat is nieuw, Protocol-PDF, Instellingen)
- `WelcomeGuideDialog.kt` (1-op-1 opbouw uit `dialog_welcome_guide.xml`)
- `WhatsNewDialog.kt` (zwevende `GlassFloatingDialog` met donkere `GlassDropdown` voor release-historie, `NEW`/`IMPROVED`/`BASE`-badges, praktijkvoorbeelden, *"Niet meer tonen"*-checkbox en `earlierHighlights`).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- `SplashActivity.kt` en `StartActivity.kt`: host de nieuwe Compose-schermen via `setContent { AthenaGlassTheme { ... } }` en verbind de Android-navigatiecallbacks (`MainActivity`, `AssignedRouteActivity`, `ObservationsActivity`, `AdministrationActivity`, `CoordinatorOverviewMapActivity`, `SettingsActivity`, `AppUpdateManager`, `ProtocolDocumentOpener`, `AthenaStorage`-picker, en `SurveyDatabaseProvider.flushAndClose()` bij afsluiten).

UITVOERINGSEISEN:
1. Gebruik uitsluitend componenten uit `:core:designsystem` (`GlassCard`, `GlassPrimaryButton`, `GlassSecondaryButton`, `GlassOutlinedButton`, `GlassDialog`, `GlassDropdown`).
2. Alle bestaande knoppen, rollen (`Gewone waarnemer` vs `Projectverantwoordelijke`), badges en afsluitgedrag blijven 100% identiek.
3. Laat de oude XML-bestanden voor deze schermen pas weg zodra `SplashActivity` en `StartActivity` volledig op Compose draaien (geen ongebruikte ViewBinding-resten).

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) vergelijk Start/WhatsNew/Welcome op je toestel met `master`, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 3.2: zet het model op Gemini Carbon - Medium**."
```

---

## Stap 3.2 — `Settings` & `Observations`-lijst naar Compose Multiplatform
**Aanbevolen model:** `Gemini Carbon - Medium`

```text
TAAK — STAP 3.2 (`Settings` + profiel/thuis-dialogen & `Observations`-lijst naar Compose Multiplatform)

DOEL:
Zet het instellingenscherm (incl. profiel- en thuislocatie-dialogen) en de waarnemingenlijst (`ObservationsActivity` / `ObservationsFragment`) met 100% identieke validaties en flow om naar kleine, schone Compose Multiplatform-bestanden.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/SettingsActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/ObservationsActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt`
- `app/src/main/java/be/npmiddenkust/athena/OfflineMapCacheManager.kt`
- `app/src/main/res/layout/activity_settings.xml`
- `app/src/main/res/layout/dialog_profile_settings.xml`
- `app/src/main/res/layout/dialog_home_location_options.xml`
- `app/src/main/res/layout/activity_observations.xml`
- `app/src/main/res/layout/fragment_observations.xml`
- `app/src/main/res/layout/item_observation.xml`

NIEUWE BESTANDEN IN `composeApp/.../feature/`:
- `settings/SettingsUiState.kt` & `SettingsViewModel.kt`
- `settings/SettingsScreen.kt` (persoonlijke gegevens — enkel naam & e-mail verplicht, rol verplicht, overige optioneel — UTM-hokken beheren + knop naar visuele kaartkiezer, thuislocatie, offline kaartcache-beheer, opslagmap)
- `settings/ProfileSettingsDialog.kt` & `settings/HomeLocationOptionsDialog.kt`
- `observations/list/ObservationsListUiState.kt` & `ObservationsListViewModel.kt` (filter op jaar/ronde/UTM, lijst van waarnemingen + nulwaarnemingen/standplaatsen, live updates via `ObservationDataEvents`)
- `observations/list/ObservationsListScreen.kt` & `observations/list/ObservationListItemCard.kt`

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- `SettingsActivity.kt`, `ObservationsActivity.kt` en `ObservationsFragment.kt` (via `ComposeView` zolang `MainActivity` nog fragments host): koppel aan de nieuwe Compose-schermen en behoud alle launchers (`UtmBlockPickerMapActivity`, `HomeLocationPickerMapActivity`, `ObservationManagerActivity`, `OfflineMapCacheManager`, `AthenaStorage`).

UITVOERINGSEISEN:
1. Alle validatieregels uit `SettingsActivity` (verplichte vs. optionele velden, UTM-validatie, geocoding thuisadres) en filter-/sorteerlogica uit `ObservationsFragment` blijven 100% gelijk.
2. Alle kaarten, invoervelden, chips, dropdowns en dialogen gebruiken uitsluitend `:core:designsystem`.
3. Elk nieuw bestand blijft compact (~150–350 regels).

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) test Instellingen & Waarnemingenlijst op je toestel, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 3.3: zet het model op Gemini Neon - Medium**."
```
## TOT HIER AFGEWERKT - einde reguliere credits !! In de week van 01-02-2027 verder doen !!
---

## Stap 3.2b — Master-sync (`e5e0645`): `WhatsNew` (id 10 & 11), `HardResetController` & nieuwe iconen
**Aanbevolen model:** `Gemini Carbon - Low`

*(Kleine inhaalstap om de nieuwe functionaliteiten uit `master`-commit `e5e0645` door te voeren in de reeds afgeronde modules `:core:domain`, `:core:data` en `:core:designsystem`, vóór we verdergaan met Stap 3.3.)*

```text
TAAK — STAP 3.2b (Master-sync `e5e0645` in `:core:domain`, `:core:data` & `:core:designsystem`)

DOEL:
Breng de al gemigreerde KMP-kernmodules (`:core:domain`, `:core:data`, `:core:designsystem`) 100% in lijn met de nieuwe functionaliteit uit `master` (commit `e5e0645`), zonder de UI van Stap 3.3–4.6 al te bouwen (die volgt in de respectievelijke stappen).

REFERENTIE OP `master` (raadpleeg via `git show e5e0645:<pad>` indien nodig, zonder git-status te wijzigen):
- `app/src/main/java/be/npmiddenkust/athena/AthenaHardResetManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/WhatsNewCatalog.kt` (releases `id = 10` en `id = 11`)
- `app/src/main/java/be/npmiddenkust/athena/WhatsNewPreferences.kt` (`reset(...)`)
- `app/src/main/res/drawable/ic_radioactive_warning.xml`
- `app/src/main/res/drawable/ic_mic_voice.xml`

BESTANDEN OM BIJ TE WERKEN / AAN TE MAKEN:
1. `core/domain/.../WhatsNewCatalog.kt`:
   - Voeg bovenaan `releases` de twee nieuwe edities uit `master` toe:
     - `id = 11`: *"v1.3.0 — Harde RESET in Administratie"*
     - `id = 10`: *"v1.3.0 — Snelkeuze-knop op de veldwerkkaart"*
   - Behoud alle oudere edities (`id = 1..9`) volledig intact.
2. `core/data/.../` (preferences/DataStore voor "Wat is nieuw?"):
   - Voeg `suspend fun reset()` toe die `lastDismissedId`, `lastSeenId` en eventuele legacy welcome-flag wist zodat "Wat is nieuw?" bij de volgende start opnieuw verschijnt.
3. `core/data/src/commonMain/.../platform/HardResetController.kt` + `androidMain` implementatie (`AndroidHardResetController.kt`):
   - Interface met `fun isProtocolActive(): Boolean`, `suspend fun performHardReset(): Boolean` en `fun restartApp()`.
   - Android-implementatie (1-op-1 gebaseerd op `AthenaHardResetManager.kt` op `master`):
     - Geblokkeerd als protocol actief is (`isProtocolActive()`).
     - Leegt de Room KMP database (`clearAllTables()`).
     - Wist veldwerk- en projectdataset-voorkeuren (`survey_state`, `project_data_json` / overeenkomstige DataStore-keys), met **volledig behoud** van profielgegevens, thuislocatie, permissies, app-updates en offline kaarten (`maps`, `osmdroid`, `updates`).
     - Zet kaartthema terug op `DAY` (`Dagweergave`) en roept `WhatsNewPreferences.reset()` aan.
     - Ruimt tijdelijke cache en alle Athena-submappen op behalve `maps`, en herstelt ontbrekende submappen (`ensureStructure`).
     - Herstart de Android-app schoon naar `StartActivity`.
4. `core/designsystem` / `composeApp` `composeResources/drawable/`:
   - Voeg de vector-iconen `ic_radioactive_warning.xml` en `ic_mic_voice.xml` toe (uit `master`) zodat Stap 3.4 en Stap 4.6 ze rechtstreeks in Compose Multiplatform kunnen gebruiken.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit (geen commit/checkout/merge).
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 3.3: zet het model op Gemini Neon - Medium**."
```

---

## Stap 3.3 — God-bestand `ObservationManagerActivity` (1.963 r.) + `ObservationEditorDialog` (997 r.) opsplitsen & naar Compose
**Aanbevolen model:** `Gemini Neon - Medium`

```text
TAAK — STAP 3.3 (God-bestand `ObservationManagerActivity` + `ObservationEditorDialog` opsplitsen & naar Compose Multiplatform)

DOEL:
Breek het God-bestand `ObservationManagerActivity.kt` (1.963 regels) en `ObservationEditorDialog.kt` (997 regels) op in overzichtelijke, kleine KMP + Compose-bestanden met 100% behoud van alle databasebeheer-functionaliteit (waarnemingen én nulwaarnemingen/standplaatsen bewerken, simultane partners, herberekening `simultaneous_links`, dirty-check bij teruggaan en veilig verwijderen).

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/ObservationManagerActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/ObservationEditorDialog.kt`
- `app/src/main/res/layout/activity_observation_manager.xml`
- `app/src/main/res/layout/dialog_manual_observation.xml`
- `core/data/src/commonMain/kotlin/be/npmiddenkust/athena/data/` (nieuwe repositories uit Stap 1.5)
- `core/domain/src/commonMain/kotlin/be/npmiddenkust/athena/` (`ObservationGeometryHelper`, `SimultaneousLinkBuilder`, `SurveyNightClock`, `ObservationCodes`)

NIEUWE BESTANDEN IN `composeApp/.../feature/observations/`:
- `manager/ObservationManagerUiState.kt` (state voor `OBSERVATION` én `STATION_VISIT` modus, datum/tijd, ronde, soort, gedrag, aantal, coördinaten, simultane partners, weer, notities, dirty-flag, validatiefouten)
- `manager/ObservationManagerViewModel.kt` (laden, nachtcontext verversen, validatie, atomaire opslag incl. `simultaneous_links`-herberekening, veilig verwijderen, `ObservationDataEvents` triggeren)
- `manager/ObservationManagerScreen.kt` (overzichtelijke schermopbouw in Glass-sectiekaarten)
- `manager/ObservationLocationSection.kt` (samenvatting + knop naar kaart-herpositionering + uitklapbare manuele coördinaten)
- `manager/SimultaneousPartnersSection.kt` (gerelateerde exemplaren + simultane partnerselectie)
- `editor/ManualObservationEditorDialog.kt` & `editor/ManualObservationEditorState.kt` (vervangt `ObservationEditorDialog.kt` + `dialog_manual_observation.xml` in Compose Multiplatform — **incl. `master`-commit `e5e0645`:** knop *"Actueel weer ophalen (YR.no)"* met foutmelding bij ontbrekende GPS-/kaartlocatie, én bij tikken op *Opslaan* tot max. 4 seconden wachten op een lopende automatische weer-fetch voordat wordt opgeslagen).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- `ObservationManagerActivity.kt`: reduceer tot een dunne Android-host (~80 regels) met `setContent` + `repositionMapLauncher` naar `LocationRepositionMapActivity`.
- Waar `MapFragment.kt` nog tijdelijk `ObservationEditorDialog` aanroept (tot Stap 4.6), bied een dunne bridge-functie aan die de nieuwe Compose `ManualObservationEditorDialog` toont of laat de bestaande aanroep schoon samenwerken tot Stap 4.6.

UITVOERINGSEISEN:
1. Alle validaties, herberekening van peiling/afstand/UTM-hok/kwadrant, simultane koppelingen en bevestigingsdialogen bij onopgeslagen wijzigingen of verwijderen blijven 100% gelijk.
2. Elk nieuw bestand blijft onder ~350 regels.
3. Geen standaard witte dropdowns of ongestylede date/time-pickers: gebruik `GlassDropdown` en donkere Glassmorph date/time-selectie.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) test waarneming + standplaats bewerken/verwijderen op je toestel, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 3.4: zet het model op Gemini Neon - Medium**."
```

---

## Stap 3.4 — God-bestand `AdministrationActivity` (1.836 r.) opsplitsen & naar Compose
**Aanbevolen model:** `Gemini Neon - Medium`

```text
TAAK — STAP 3.4 (God-bestand `AdministrationActivity` + coördinator-dialogen opsplitsen & naar Compose Multiplatform)

DOEL:
Breek het God-bestand `AdministrationActivity.kt` (1.836 regels) op in kleine, modulaire Compose Multiplatform-bestanden met 100% behoud van gebruikersrollen, uitwisselingsexport (JSON/e-mail), wetenschappelijke export (CSV/GeoJSON), SAF-scan en coördinator-importwachtrij.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/AdministrationActivity.kt`
- `app/src/main/res/layout/activity_administration.xml`
- `app/src/main/res/layout/dialog_coordinator_import_confirm.xml`
- `app/src/main/res/layout/dialog_coordinator_delete_confirm.xml`
- `app/src/main/res/layout/item_coordinator_submission.xml`
- De uitwisselings-/export-/import-repositories uit Stap 1.5 (`:core:data`)

NIEUWE BESTANDEN IN `composeApp/.../feature/administration/`:
- `AdministrationUiState.kt` (profiel/rol, export-scope, jaar/ronde/UTM-filters, live export-preview, lijst van ingelezen waarnemers, actieve import-wachtrij & dialoogstatus)
- `AdministrationViewModel.kt` (laden, rol opslaan, live preview herberekenen, export-/import-orkestratie)
- `AdministrationScreen.kt` (hoofdscherm dat de 3 secties combineert)
- `RoleProfileSection.kt` (rolkeuze Gewone waarnemer / Projectverantwoordelijke + velden projectverantwoordelijke)
- `ExchangeAndExportSection.kt` (scope, jaar-`GlassDropdown`, ronde/UTM-`GlassChip`s, e-mailen naar coördinator, JSON opslaan, CSV/GeoJSON exporteren)
- `CoordinatorImportSection.kt` (lijst van submissions met `SubmissionCard`, imports-map scannen, bestanden kiezen, geconsolideerde CSV/GeoJSON-export, knop naar Totaalkaart)
- `CoordinatorDialogs.kt` (`CoordinatorImportConfirmDialog` met overschrijf-/samenvoegkeuze + `CoordinatorDeleteConfirmDialog`).
- `HardResetSection.kt` & `HardResetConfirmDialog.kt` (**nieuw uit `master`-commit `e5e0645`:** sectie *"Harde RESET (opnieuw beginnen)"* onderaan `AdministrationScreen`, geblokkeerd met melding wanneer een protocol actief is, plus een 3-traps `GlassFloatingDialog` met oranje rand `vt5_orange`, `ic_radioactive_warning`, stappenteller *"Stap 1/2/3 van 3"* en aanroep van `HardResetController.performHardReset()` + `restartApp()`).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- `AdministrationActivity.kt`: reduceer tot een dunne Android-host (~120 regels) die de Compose-UI rendert en de Android-specifieke intents/launchers afhandelt (`ACTION_OPEN_DOCUMENT`, `ACTION_CREATE_DOCUMENT`, e-mail met `FileProvider`-bijlage, navigatie naar `CoordinatorOverviewMapActivity`).

UITVOERINGSEISEN:
1. Alle filters, live tellers, import-wachtrij voor meerdere bestanden en overschrijf-/merge-bevestigingen werken 100% identiek.
2. Elk nieuw bestand blijft compact (~150–350 regels).
3. Verwijder na volledige conversie de overbodige XML-layouts van dit scherm (`activity_administration.xml`, `dialog_coordinator_*`, `item_coordinator_submission.xml`).

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) test rolwisseling, export, e-mail en coördinator-import op je toestel, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 4.1: zet het model op Gemini Neon - High**."
```

---

# FASE 4 — Gedeelde Kaart-abstractie & Opsplitsen van alle 7 Kaartschermen
*(Strategie: op Android houden we OSMDroid via `AndroidView` achter een schone KMP `AthenaMapSurface`-interface voor 100% identieke kaartweergave, offline caching en peilingspijlen, terwijl alle overlays/UI/state in `commonMain` zitten en klaarstaan voor de iOS-kaartadapter in Fase 5.)*

---

## Stap 4.1 — Gedeelde KMP Kaart-abstractie, `UtmGridCalculator` & Hardware-interfaces
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 4.1 (Gedeelde KMP Kaart-abstractie `AthenaMapSurface`, `UtmGridCalculator` & Platform-hardware-interfaces)

DOEL:
Bouw het gedeelde fundament voor alle 7 kaartschermen zodat er geen enkele duplicatie meer bestaat van UTM-grid berekeningen, kaartlagen, pijlen of sensoren, en zodat Android (OSMDroid) én straks iOS (MapKit/MapLibre) via dezelfde Compose Multiplatform-interface werken.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/AthenaMapTileSources.kt`
- `app/src/main/java/be/npmiddenkust/athena/NightVisionHelper.kt`
- `app/src/main/java/be/npmiddenkust/athena/DeviceLocationHelper.kt`
- `app/src/main/java/be/npmiddenkust/athena/OfflineMapCacheManager.kt`
- `app/src/main/java/be/npmiddenkust/athena/ProtocolAudioService.kt`
- `app/src/main/java/be/npmiddenkust/athena/MapFragment.kt` (enkel de UTM-grid, overlay-definities, kompas- en spraakherkenningssecties!)
- `app/src/main/java/be/npmiddenkust/athena/LocationRepositionMapActivity.kt` (enkel de gedupliceerde `UtmGridRenderData`-sectie!)

NIEUWE BESTANDEN IN `:core:domain` EN `:core:designsystem`:
1. `core/domain/.../map/UtmGridCalculator.kt` — Eén centrale, pure-Kotlin berekening voor zichtbare 1 km UTM-cellen, 500 m-kwadrantlijnen en labelposities (vervangt alle gedupliceerde grid-berekeningen uit `MapFragment`, `LocationRepositionMapActivity`, `UtmBlockPickerMapActivity` en `CoordinatorOverviewMapActivity`).
2. `core/designsystem/.../map/AthenaMapModels.kt` — Platform-onafhankelijke render-modellen:
   - `AthenaMapLayer` (`TOPO`, `DARK`, `SATELLITE`, `RED_LIGHT`)
   - `MapCameraSpec` (center, zoom, orientationDegrees, boundingBox-request)
   - `MapMarkerModel` (standaard, waarneming met code/aantal/kleur, groene `✓`-standplaats, verrekijker+pijl-marker met heading)
   - `MapPolylineModel` (route, peilingspijl standplaats→exemplaar, groene *dashed* simultaanpijl `◄- - - -►`)
   - `MapPolygonModel` (toegewezen UTM-hok, geteld UTM-hok, afgewerkt kwadrant)
   - `MapCircleModel` (protocol-afstandsringen)
   - `AthenaMapScene` (immutable snapshot van alle zichtbare kaartlagen + `UtmGridRenderData`).
3. `core/designsystem/.../map/AthenaMapSurface.kt` — `expect @Composable fun AthenaMapSurface(scene: AthenaMapScene, camera: MapCameraSpec, onTap: (GeoCoordinate) -> Unit, onLongPress: (GeoCoordinate) -> Unit, onCameraChanged: (GeoCoordinate, Double, BoundingBoxData) -> Unit, modifier: Modifier)`.
4. `core/designsystem/src/androidMain/.../map/AndroidOsmMapSurface.kt` (+ modulaire helperbestanden voor `OsmUtmGridOverlay.kt`, `OsmMarkersAndArrowsOverlay.kt`, `OsmNightVisionApplier.kt`):
   - Rendert `AthenaMapScene` 1-op-1 op OSMDroid `MapView` binnen `AndroidView` met exact dezelfde tile sources (`AthenaMapTileSources`), offline cache, `ColorMatrixColorFilter` voor `RED_LIGHT`, peilingspijlen, groene *dashed* pijlen, groene `✓`-standplaatsen en verrekijker+pijl-marker.
5. `core/designsystem/src/iosMain/.../map/IosMapSurfaceStub.kt` — Nette compilabele placeholder die in Stap 5.1 door de volledige iOS-kaartengine wordt vervangen.
6. `core/data/.../platform/HardwareControllers.kt` — Schone KMP-interfaces in `commonMain` + Android-implementaties in `androidMain`:
   - `LocationAndCompassProvider` (wikkelt `DeviceLocationHelper` + `SensorManager`)
   - `VoiceCaptureController` (wikkelt Android `SpeechRecognizer`)
   - `TtsSpeakerController` (wikkelt Android `TextToSpeech`)
   - `ProtocolAudioController` (stuurt `ProtocolAudioService` aan en exposeert `StateFlow<ProtocolSnapshot>`).

UITVOERINGSEISEN:
1. Raak de 7 bestaande kaart-Activities/Fragments in `:app` nog NIET aan; bouw en verifieer eerst dit gedeelde fundament schoon en foutloos.
2. Elk bestand blijft onder ~350 regels.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 4.2: zet het model op Gemini Carbon - Medium**."
```

---

## Stap 4.2 — 4 Kleinere Kaartschermen naar Compose Multiplatform
**Aanbevolen model:** `Gemini Carbon - Medium`

```text
TAAK — STAP 4.2 (`HomeLocationPicker`, `UtmBlockPicker`, `AssignedRoute` & `Navigation` naar Compose Multiplatform)

DOEL:
Zet de 4 kleinere kaartschermen om naar Compose Multiplatform bovenop de gedeelde `AthenaMapSurface` uit Stap 4.1, met 100% behoud van visuele stijl, kaartinteracties, TTS-navigatie en roodlicht-nachtzicht.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/HomeLocationPickerMapActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/UtmBlockPickerMapActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/AssignedRouteActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/NavigationActivity.kt`
- `app/src/main/res/layout/activity_home_location_picker_map.xml`
- `app/src/main/res/layout/activity_utm_block_picker_map.xml`
- `app/src/main/res/layout/activity_assigned_route.xml`
- `app/src/main/res/layout/activity_navigation.xml`

NIEUWE BESTANDEN IN `composeApp/.../feature/`:
- `settings/HomeLocationPickerViewModel.kt` & `settings/HomeLocationPickerScreen.kt`
- `settings/UtmBlockPickerViewModel.kt` & `settings/UtmBlockPickerScreen.kt` (zonder 500x500m kwadranten, met Glassmorph-popup *"Dit UTM-hok toevoegen aan de reeks"* `[Annuleren][OK]`)
- `navigation/AssignedRouteViewModel.kt` & `navigation/AssignedRouteScreen.kt` (OSRM fietsroute, min. 1 UTM-hok met 4 kwadranten, routestandplaatsen louter informatief)
- `navigation/NavigationViewModel.kt` & `navigation/NavigationScreen.kt` (turn-by-turn met `TtsSpeakerController`, nachtzicht/roodlicht, terugkeer via *"Navigatie afsluiten"*).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- Reduceer `HomeLocationPickerMapActivity.kt`, `UtmBlockPickerMapActivity.kt`, `AssignedRouteActivity.kt` en `NavigationActivity.kt` tot dunne Android-hosts (~50–80 regels elk) die de Compose-schermen renderen en Activity-resultaten/navigatie doorgeven.
- Verwijder de 4 vervangen XML-layouts zodra ze niet meer gebruikt worden.

UITVOERINGSEISEN:
1. Alle 4 schermen hergebruiken `AthenaMapSurface` en `UtmGridCalculator` (geen eigen losse OSMDroid-overlays meer!).
2. Controleer dat roodlicht-nachtzicht (`NightVisionHelper`) en TTS-begeleiding in `NavigationScreen` identiek blijven werken.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) test de 4 kaartschermen op je toestel (incl. UTM-hokkiezer en route-navigatie), 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 4.3: zet het model op Gemini Neon - High**."
```

---

## Stap 4.3 — God-bestand `LocationRepositionMapActivity` (2.696 r.) opsplitsen & naar Compose
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 4.3 (God-bestand `LocationRepositionMapActivity` opsplitsen & omzetten naar Compose Multiplatform)

DOEL:
Breek het God-bestand `LocationRepositionMapActivity.kt` (2.696 regels) op in kleine, heldere KMP + Compose-bestanden bovenop `AthenaMapSurface` en `UtmGridCalculator`, met 100% behoud van het interactief verplaatsen van één/meerdere roepende exemplaren én afspeelplaatsen, live groene *dashed* pijlen, automatische link-herberekening en dubbele bevestiging.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/LocationRepositionMapActivity.kt`
- `app/src/main/res/layout/activity_location_reposition_map.xml`
- `app/src/main/res/layout/dialog_reposition_confirm.xml`
- `core/designsystem/.../map/AthenaMapSurface.kt` & `AthenaMapModels.kt`
- `core/domain/.../map/UtmGridCalculator.kt`

NIEUWE BESTANDEN IN `composeApp/.../feature/reposition/`:
- `RepositionModels.kt` (`RepositionMode`, `EditableOwl`, `RepositionSummary`, `shiftMeters`)
- `RepositionUiState.kt` & `RepositionViewModel.kt` (laden, selecteren van uilen-chips, tap-to-move, live herberekening van `SimultaneousLinkBuilder` & peiling/afstand, atomaire opslag in Room + `ObservationDataEvents`)
- `RepositionMapScreen.kt` (kaart via `AthenaMapSurface`, laag-chips `TOPO`/`DARK`/`SATELLITE` + roodlicht, exemplaar-chips, schuifafstand-samenvatting, opslaan/resetten)
- `RepositionConfirmDialog.kt` (vervangt `dialog_reposition_confirm.xml` via `GlassFloatingDialog`).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- Reduceer `LocationRepositionMapActivity.kt` tot een dunne Android-host (~70 regels) met behoud van alle companion intent-factory methodes (`createRepositionOwlsIntent`, `createRepositionStationForObservationIntent`, `createRepositionStationForVisitIntent`).
- Verwijder `activity_location_reposition_map.xml` en `dialog_reposition_confirm.xml`.

UITVOERINGSEISEN:
1. Alle gedupliceerde UTM-grid klassen (`UtmCellQuad`, `EditorUtmGridOverlay`, enz.) verdwijnen volledig ten gunste van `UtmGridCalculator` en `AthenaMapSurface`.
2. Alle visuele details (stippellijn van oude naar nieuwe positie, verschuiving in meters, live groene *dashed* pijlen, dubbele bevestiging) blijven 100% behouden.
3. Elk nieuw bestand blijft onder ~350 regels.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) test herpositioneren van uil + afspeelplaats op je toestel, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 4.4: zet het model op Gemini Neon - High**."
```

---

## Stap 4.4 — God-bestand `CoordinatorOverviewMapActivity` (2.962 r.) opsplitsen & naar Compose
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 4.4 (God-bestand `CoordinatorOverviewMapActivity` opsplitsen & omzetten naar Compose Multiplatform)

DOEL:
Breek het God-bestand `CoordinatorOverviewMapActivity.kt` (2.962 regels) op in kleine, modulaire Compose Multiplatform-bestanden met 100% behoud van de Coördinator-Totaalkaart: alle getelde UTM-hokken, groene `✓`-standplaatsen, peilingspijlen, groene *dashed* pijlen, filters (jaar, waarnemer, ronde, toggles) en de zwevende Glassmorph popup-laag met paginering bij overlappende markers.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/CoordinatorOverviewMapActivity.kt`
- `app/src/main/res/layout/activity_coordinator_overview_map.xml`
- `app/src/main/res/layout/view_coordinator_marker_popup.xml`
- `core/designsystem/.../map/AthenaMapSurface.kt` & `AthenaMapModels.kt`
- `core/domain/.../map/UtmGridCalculator.kt`

NIEUWE BESTANDEN IN `composeApp/.../feature/coordinator/`:
- `CoordinatorOverviewModels.kt` (`OverviewObserverInfo`, `OverviewObservation`, `OverviewStationVisit`, `OverviewSimultaneousLink`, `PopupSelection`, kleurenpalet)
- `CoordinatorOverviewUiState.kt` & `CoordinatorOverviewViewModel.kt` (laden van coördinator- + eigen tellingen op `Dispatchers.IO`, station-deduplicatie, filterlogica, hit-testing binnen 36dp en UTM-hok samenvatting)
- `CoordinatorOverviewScreen.kt` (kaart via `AthenaMapSurface`, live samenvattingsbalk bovenaan, fit-to-bounds knop)
- `CoordinatorFilterPanel.kt` (uitklapbaar Glass-filterpaneel met donkere `GlassDropdown` voor jaar & waarnemer, ronde-chips, toggles *"Eigen tellingen"*, *"Standplaatsen (✓)"*, *"Pijlen"*, kaartlaag-chips)
- `CoordinatorMarkerPopupSheet.kt` (zwevende Glassmorph popup onderaan met `◀ 1 / 3 ▶` paginering, soort+aantalbadge, datum/uur/ronde, waarnemer, UTM/kwadrant, simultane koppelingen, protocol, weer, opmerkingen én UTM-hok samenvattingsmodus).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- Reduceer `CoordinatorOverviewMapActivity.kt` tot een dunne Android-host (~50 regels).
- Verwijder `activity_coordinator_overview_map.xml` en `view_coordinator_marker_popup.xml`.

UITVOERINGSEISEN:
1. Alle visuele lagen (gekleurde markers per waarnemer, cijferbadges bij `individualCount > 1`, cyaan selectiering, groene `✓`-standplaatsen, peilingspijlen, groene *dashed* pijlen) worden via `AthenaMapScene` opgebouwd en blijven 100% gelijk.
2. Elk nieuw bestand blijft onder ~350 regels.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) test de Coördinator-Totaalkaart (filters, pijlen, popup-paginering) op je toestel, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 4.5: zet het model op Gemini Neon - High**."
```

---

## Stap 4.5 — God-bestand `MapFragment` (6.292 r.) — Deel A: Logica, State & Controllers losknippen
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 4.5 (God-bestand `MapFragment.kt` — Deel A: State, ViewModel & Domeincontrollers extraheren naar `commonMain`)

DOEL:
Splits het grootste God-bestand van Athena (`MapFragment.kt`, 6.292 regels) veilig in twee stappen op. In dit **Deel A** tillen we alle state, businesslogica, protocolcoördinatie, simultaan-plaatsingsflow, spraak-/kompas-verwerking en kaart-scene-opbouw uit `MapFragment.kt` naar schone, kleine KMP-bestanden in `composeApp/.../feature/fieldmap/`, zonder de veldkaart-UI al om te gooien (die volgt in Stap 4.6). Zo blijft elke fout meteen opspoorbaar.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/MapFragment.kt` (volledige analyse van state, protocolstart, simultane plaatsing, spraakverwerking, observatie-opslag, overzichtskaart-modus en kaartdata)
- `app/src/main/java/be/npmiddenkust/athena/ProtocolAudioService.kt`
- `core/data/.../platform/HardwareControllers.kt`
- `core/designsystem/.../map/AthenaMapModels.kt`
- `core/domain/.../map/UtmGridCalculator.kt`

NIEUWE BESTANDEN IN `composeApp/.../feature/fieldmap/`:
1. `FieldMapModels.kt` (`PendingObservationDraft`, `ProtocolOwlPickRequest`, `SimultaneousPlacementSession`, `PendingProtocolStart`, `CompletedQuadrantPolygon`, `FieldMapDialogState`)
2. `FieldMapUiState.kt` (complete immutable UI-state voor roterende veldkaart én overzichtskaart, kaartthema/roodlicht/satelliet, protocolstatus, GPS-lock-banner, simultaan-banner, fout-/statusmeldingen)
3. `FieldMapSceneBuilder.kt` (pure functie die uit `FieldMapUiState` + `UtmGridRenderData` de volledige `AthenaMapScene` bouwt: afgewerkte kwadranten, toegewezen UTM-hokken, protocol-afstandsringen, verrekijker+pijl-marker verankerd op standplaats tijdens actief protocol, groene `✓`-standplaatsen op overzichtskaart, peilingspijlen, groene *dashed* pijlen `◄- - - -►` en preview-markers)
4. `SimultaneousPlacementCoordinator.kt` (alle logica voor multi-exemplaar simultane registratie, exact aantal > 1, individuele tijdsregistratie per tiklocatie, koppeling met `SimultaneousLinkBuilder`)
5. `ProtocolSessionCoordinator.kt` (starten op exacte GPS-standplaats, `OUTCOME_IN_PROGRESS`, automatische start bij eerste GPS-fix, reactiefase/latentie-berekening, noodstop / bosuil-noodstop, synchronisatie met `ProtocolAudioController` en `ProjectDataSyncManager`)
6. `FieldMapViewModel.kt` (orkestreert bovenstaande coordinators, Room-data laden + `ObservationDataEvents`, spraakherkenning via `VoiceCaptureController` + `VoiceObservationParser`, kompas-rotatie via `LocationAndCompassProvider`, handmatige waarneming en standplaats-bevestiging).

BESTANDEN OM BIJ TE WERKEN IN `:app`:
- Laat `MapFragment.kt` voor deze tussenstap al zoveel mogelijk delegeren aan de nieuwe coordinators/ViewModel (of houd `MapFragment.kt` volledig compileerbaar en werkend terwijl de KMP-laag in `feature/fieldmap/` afgerond is voor Stap 4.6).

UITVOERINGSEISEN:
1. Bewaak elke subtiele veldwerk-regel uit `MapFragment.kt` (o.a. verankeren van verrekijker+pijl op opgeslagen standplaats tijdens actief protocol tegen GPS-drift, groene `✓`-standplaatsen op Overzichtskaart inclusief nulwaarnemingen, exacte reactielatentie, spraakinvoer en Bluetooth-knop-trigger).
2. **Neem ook de veldwerkverbeteringen uit `master`-commit `e5e0645` mee:**
   - **Snelkeuze-actie (`quickPickLittleOwl`):** tijdens actief protocol pauzeert dit direct `PLAYBACK` (indien actief), klapt de overlay in en start meteen de prikmodus voor een steenuil-waarneming.
   - **Protocol start-default:** bij het starten van een protocol schakelt het kaartthema standaard naar **Dagweergave (`DAY`)**, met directe Dag/Nacht-toggle in de protocol-overlay.
   - **Protocol info-popups:** state/events voor de info-popups bij *Stoppen (5 min naluisteren gestart)* en *Pauzeren (hervat waar gebleven)*.
3. Elk nieuw bestand blijft overzichtelijk (~200–400 regels).

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 4.6: zet het model op Gemini Neon - High**."
```

---

## Stap 4.6 — God-bestand `MapFragment` — Deel B: Compose Veldkaart, ProtocolOverlayBar, Hoofdnavigatie & XML-opruiming
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 4.6 (God-bestand `MapFragment.kt` — Deel B: Volledige Compose Veldkaart, Protocol-overlay & opruiming resterende XML)

DOEL:
Rond de volledige Jetpack Compose Multiplatform UI-migratie af! Bouw de Compose-UI voor de Veldkaart / Overzichtskaart, de Protocol-overlay, alle 3 resterende veldkaart-dialogen en het gedeelde `AthenaApp`-navigatiekader in `:composeApp`, vervang `MapFragment.kt` + `MainActivity.kt` door Compose en ruim alle niet meer gebruikte XML-layouts op.

BESTANDEN OM TE LEZEN:
- `app/src/main/java/be/npmiddenkust/athena/MainActivity.kt`
- `app/src/main/java/be/npmiddenkust/athena/MapFragment.kt` (resterende UI/interactie- en Bluetooth/permissie-details)
- `app/src/main/res/layout/activity_main.xml`
- `app/src/main/res/layout/fragment_map.xml`
- `app/src/main/res/layout/view_protocol_overlay.xml`
- `app/src/main/res/layout/dialog_new_station_confirm.xml`
- `app/src/main/res/layout/dialog_select_round.xml`
- `app/src/main/res/layout/dialog_simultaneous_point_confirm.xml`
- Alle in Stap 4.5 aangemaakte bestanden in `composeApp/.../feature/fieldmap/`

NIEUWE BESTANDEN IN `composeApp/src/commonMain/kotlin/be/npmiddenkust/athena/`:
- `feature/fieldmap/FieldMapScreen.kt` (hoofdscherm met `AthenaMapSurface`, top-chips voor dag/donker/roodlicht/satelliet/500m-raster/overzicht, actieknoppen voor protocolstart, handmatige waarneming, compacte spraakinvoer-icoonknop `ic_mic_voice` + `?`-helpknop met IDLE/LISTENING/PARSING tint, en centreren)
- `feature/fieldmap/ProtocolOverlayBar.kt` (uitklapbare/inklapbare Glassmorph protocol-overlay met fase-indicator, afteltimer, **altijd zichtbare snelkeuze-knop (`+1`) bovenaan**, Dagweergave/Nachtweergave-chips, spraak-icoonknop + `?`-helpknop, directe uilenknop, pauze, noodstop en bosuil-noodstop — 1-op-1 op basis van `view_protocol_overlay.xml` incl. `master`-commit `e5e0645`)
- `feature/fieldmap/FieldMapBanners.kt` (GPS-lock statusbanner, uilenlocatie-kiezen-banner, simultaan-plaatsingsbanner met teller & annuleren)
- `feature/fieldmap/FieldMapDialogs.kt` (`NewStationConfirmDialog`, `SelectRoundDialog`, `SimultaneousPointConfirmDialog`, `ProtocolInfoDialog` uit `dialog_protocol_info.xml` voor pauze/stop-uitleg + koppeling aan `ManualObservationEditorDialog`)
- `AthenaRootApp.kt` (gedeelde Compose Multiplatform root-navigatie tussen alle schermen `Start`, `FieldMap`, `Observations`, `ObservationManager`, `Administration`, `CoordinatorOverview`, `LocationReposition`, `AssignedRoute`, `Navigation`, `Settings`, `UtmBlockPicker`, `HomeLocationPicker` — zodat zowel Android als iOS exact dezelfde volledige app-flow draaien!).

BESTANDEN OM BIJ TE WERKEN / OP TE RUIMEN IN `:app`:
- `MainActivity.kt`: host de nieuwe Compose Veldkaart/Overzichtskaart (of `AthenaRootApp`) inclusief Android runtime-permissies (`ACCESS_FINE_LOCATION`, `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `BLUETOOTH_CONNECT`) en Bluetooth HID-knop-events.
- Verwijder `MapFragment.kt`, `ObservationsFragment.kt`, `ObservationEditorDialog.kt`, `WhatsNewDialogHelper.kt` en alle niet meer gebruikte XML-layouts onder `app/src/main/res/layout/` (controleer met `find_usages` dat er nul achtergebleven referenties zijn).

UITVOERINGSEISEN:
1. Alle 37 oorspronkelijke XML-schermen en dialogen draaien nu volledig op Compose Multiplatform in `:composeApp`!
2. Controleer extra zorgvuldig:
   - Roodlicht-nachtzichtmodus (`NightVisionHelper`) op kaart + overlay + dialogen.
   - Start protocol vanaf startscherm → roterende veldkaart → GPS-lock → standplaats eenmalig opslaan → `ProtocolAudioService`.
   - Overzichtskaart vanaf startscherm → fit-to-bounds inclusief alle groene `✓`-standplaatsen en waarnemingen.
3. Elk bestand blijft compact (~150–350 regels).

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit en los eventuele fouten op tot de build slaagt.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) doe een uitgebreide praktijktest van heel de Android-app op je toestel en vergelijk 1-op-1 met `master`, 2) voer zelf `git commit` & `git push` uit, 3) vraag je credits op via `/usage`, 4) open een nieuwe chat — **Voor stap 5.1: zet het model op Gemini Neon - High**."
```
##AFGEWERKT TOT HIER 29-12-2026 17:15
---

# FASE 5 — iOS-Implementatie (`iosMain`), `iosApp` & Codemagic.io

---

## Stap 5.1 — iOS Platform-implementaties in `iosMain`
**Aanbevolen model:** `Gemini Neon - High`

```text
TAAK — STAP 5.1 (Volledige iOS platform-implementaties in `iosMain`)

DOEL:
Implementeer alle `actual`/platform-specifieke onderdelen voor iOS zodat de gedeelde KMP-kern (`:core:domain`, `:core:data`, `:core:designsystem`, `:composeApp`) op iOS volledig functioneert.

BESTANDEN OM TE LEZEN (alle interfaces & Android-referenties):
- `core/designsystem/src/commonMain/kotlin/be/npmiddenkust/athena/designsystem/map/AthenaMapSurface.kt`
- `core/designsystem/src/commonMain/kotlin/be/npmiddenkust/athena/designsystem/map/AthenaMapModels.kt`
- `core/designsystem/src/androidMain/kotlin/be/npmiddenkust/athena/designsystem/map/AndroidOsmMapSurface.kt`
- `core/data/src/commonMain/kotlin/be/npmiddenkust/athena/data/platform/HardwareControllers.kt`
- `core/data/src/commonMain/kotlin/be/npmiddenkust/athena/data/AthenaFileStorage.kt`
- `app/src/main/java/be/npmiddenkust/athena/ProtocolAudioService.kt` (referentie voor exacte protocolfasen, timers en audiobestanden)
- `app/src/main/res/raw/volledig_protocol_steenuil.mp3` (kopieer naar `composeResources/files/` of iOS bundle resources zodat iOS hetzelfde geluidsbestand kan afspelen)

NIEUWE BESTANDEN IN `iosMain` (verspreid over `:core:designsystem` en `:core:data`):
1. `core/designsystem/src/iosMain/.../map/IosAthenaMapSurface.kt` (+ kleine helpers `IosOsmTileOverlay.kt`, `IosMapAnnotationsAndOverlays.kt`):
   - Implementeert `AthenaMapSurface` via `UIKitView` met Apple `MKMapView` + custom `MKTileOverlay` voor OSM / donkere / satelliet-tiles (inclusief lokale tile-caching in `NSCachesDirectory`), plus tekenen van UTM-grid, afgewerkte kwadranten, afstandsringen, groene `✓`-standplaatsen, verrekijker+pijl-marker, peilingspijlen, groene *dashed* pijlen `◄- - - -►` en roodlicht-scrim/helderheid (`UIScreen.mainScreen.brightness`).
2. `core/data/src/iosMain/.../platform/IosLocationAndCompassProvider.kt`:
   - `CLLocationManager` voor live GPS + kompasheading (`startUpdatingLocation`, `startUpdatingHeading`).
3. `core/data/src/iosMain/.../platform/IosProtocolAudioController.kt`:
   - Configureert `AVAudioSession` met `AVAudioSessionCategoryPlayback`, speelt `volledig_protocol_steenuil.mp3` af via `AVAudioPlayer`, houdt het protocol betrouwbaar actief met vergrendeld scherm (ook tijdens stille luisterfasen!) en emitteert identieke `StateFlow<ProtocolSnapshot>` updates.
4. `core/data/src/iosMain/.../platform/IosVoiceAndTtsController.kt`:
   - `SFSpeechRecognizer` (Nederlands `nl-BE` / `nl-NL`) voor spraakinvoer + `AVSpeechSynthesizer` voor routenavigatie-TTS.
5. `core/data/src/iosMain/.../platform/IosFileStorageAndShare.kt`:
   - Bestandsstructuur in iOS App `Documents/Athena/{sounds,maps,logs,imports,exports,errors,assets,results}`, export/delen via `UIActivityViewController`, JSON-import via `UIDocumentPickerViewController` en PDF-weergave via `QLPreviewController` / `UIDocumentInteractionController`.
6. `core/data/src/iosMain/.../platform/IosHardResetController.kt`:
   - Implementeert `HardResetController` voor iOS: geblokkeerd tijdens actief protocol, leegt Room KMP DB, wist veldwerk-/projectdataset-keys in DataStore + `WhatsNewPreferences.reset()`, zet kaartthema op `DAY`, ruimt `Documents/Athena` submappen op behalve `maps` (en herstelt ontbrekende submappen), en reset de root Compose-navigatiestate schoon terug naar `Start` (op iOS nooit `exitProcess` aanroepen i.v.m. App Store guidelines).
7. Zorg dat de Android-only GitHub APK-updater (`AppUpdateManager`) op iOS volledig verborgen/uitgeschakeld is (Apple App Store vereiste!).

LET OP (WINDOWS-OMGEVING):
- Omdat we op Windows werken kan de iOS-target hier lokaal niet gelinkt worden (`iosArm64` vereist macOS/Codemagic). Controleer daarom alle Kotlin/Native cinterop-imports (`platform.MapKit.*`, `platform.CoreLocation.*`, `platform.AVFAudio.*`, `platform.Speech.*`, `platform.UIKit.*`, `platform.Foundation.*`, `kotlinx.cinterop.*`) extra nauwkeurig op exacte signatures!

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit (verifieert dat `commonMain` en Android 100% groen blijven) en los eventuele fouten op.
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is.
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) open een nieuwe chat — **Voor stap 5.2: zet het model op Gemini Carbon - Medium**."
```

---

## Stap 5.2 — `iosApp` Xcode-project & `codemagic.yaml` voor iOS TestFlight / App Store
**Aanbevolen model:** `Gemini Carbon - Medium`

```text
TAAK — STAP 5.2 (`iosApp` Xcode-wrapper & `codemagic.yaml` CI/CD-pijplijn voor Codemagic.io)

DOEL:
Maak de complete iOS Xcode-host (`iosApp/`) en een productieklare `codemagic.yaml` aan zodat je via **Codemagic.io** (macOS Apple Silicon runner) vanuit deze repository automatisch een getekende iOS `.ipa` naar **TestFlight** kunt bouwen en uitrollen, zonder zelf een Mac nodig te hebben.

BESTANDEN OM TE LEZEN:
- `composeApp/build.gradle.kts`
- `app/version.properties`
- `app/src/main/AndroidManifest.xml` (voor volledige lijst van gebruikte hardware-permissies)
- `composeApp/src/commonMain/kotlin/be/npmiddenkust/athena/AthenaRootApp.kt`

NIEUWE BESTANDEN OM AAN TE MAKEN:
1. `composeApp/src/iosMain/kotlin/be/npmiddenkust/athena/MainViewController.kt` — `ComposeUIViewController { AthenaRootApp(...) }` entry point voor SwiftUI.
2. `iosApp/iosApp/iOSApp.swift` & `iosApp/iosApp/ContentView.swift` — Dunne SwiftUI-wrapper rond `MainViewControllerKt.MainViewController()` met `.ignoresSafeArea(.keyboard)` en donkere statusbar.
3. `iosApp/iosApp/Info.plist`:
   - `UIBackgroundModes`: `audio` (voor betrouwbaar steenuilprotocol met vergrendeld scherm)
   - `UIFileSharingEnabled` = `true` & `LSSupportsOpeningDocumentsInPlace` = `true` (zodat de Athena-map zichtbaar is in de Apple *Bestanden*-app!)
   - `UISupportedInterfaceOrientations`: `UIInterfaceOrientationPortrait` (conform Android-app)
   - Alle verplichte Apple-privacyteksten in helder Nederlands:
     - `NSLocationWhenInUseUsageDescription`
     - `NSLocationAlwaysAndWhenInUseUsageDescription`
     - `NSMicrophoneUsageDescription`
     - `NSSpeechRecognitionUsageDescription`
   - Versienummer gekoppeld aan `app/version.properties`.
4. `iosApp/iosApp.xcodeproj/project.pbxproj` — Geldig Xcode-project met Gradle build-phase (`./gradlew :composeApp:embedAndSignAppleFrameworkForXcode`), Bundle ID `be.npmiddenkust.athena`, deployment target iOS 16.0+, en `Assets.xcassets` (AppIcon).
5. `codemagic.yaml` in de projectroot:
   - Workflow `ios-testflight`: draait op `mac_mini_m2`, gebruikt App Store Connect API-key integratie (`app_store_signing`), leest `VERSION_NAME` en `BUILD_NUMBER` uit `app/version.properties`, draait `xcode-project use-profiles`, `xcode-project build-ipa`, en publiceert direct naar **TestFlight** (met duidelijke commentaarregels waar je je Apple Team ID / App Store Connect-variabelen in de Codemagic UI invult).
   - Korte handleiding `docs/IOS-CODEMAGIC-SETUP.md` (max. 1 pagina) met de exacte klikstappen in Codemagic.io & App Store Connect voor je eerste TestFlight-build.

STRIKTE BOUW-, TEST- & CREDITREGELS:
- Schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests.
- Voer GEEN Git-commando's uit.
- Voer PAS HELEMAAL OP HET EINDE VAN DEZE STAP ÉÉNMAAL `:app:assembleDebug` uit (om te garanderen dat Android nog steeds 100% groen compileert).
- Vraag aan het einde kort of er een "Wat is nieuw?"-tekst gewenst is (nu de volledige KMP + Compose-migratie klaar is, is een grote *"Wat is nieuw?"*-editie op zijn plaats!).
- Eindig je antwoord met exact deze herinnering voor mij:
  "Laatste acties voor jou: 1) voer zelf `git commit` & `git push` uit, 2) vraag je credits op via `/usage`, 3) start je eerste iOS-build in Codemagic.io via `docs/IOS-CODEMAGIC-SETUP.md`!"
```
