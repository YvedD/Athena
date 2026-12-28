# Athena — Agent-Prompts voor Gefaseerde Implementatie

**Gekoppeld aan:** `docs/ATHENA-AUDIT-EN-VERBETERPLAN.md` & de originele brontekst `docs/Protocol-1999-Verwaerde-et-al.-1999.-A-standardized-method-for-the-census-of-Little-Owls-in-w.-European-lowlands.-Oriolus.pdf` (*Oriolus* 65(3): 109–116)  
**Bedoeld gebruik:** Kopieer per nieuwe chat exact één prompt (in onderstaande volgorde) en voer die uit met **Gemini Neon (High)**. Zo blijft de context per chat compact, scherp afgebakend en foutvrij.  
**Vaste werk- & bouwregels in elke prompt (conform `GEMINI.md`):**
1. **Geen unit-tests / test-units** bouwen of toevoegen (`app/src/test` en `app/src/androidTest` ongemoeid laten; stap `0.4` uit het auditplan is daarom bewust overgeslagen).
2. **Na elke succesvolle integratie verplicht `:app:assembleDebug` draaien** en alle eventuele fouten direct oplossen tot de build slaagt.
3. **Glassmorph-huisstijl respecteren (`GLASSMORPH-HUISSTIJL.md`)** voor alle nieuwe/gewijzigde UI, en **na elke codeaanpassing expliciet vragen** of er een nieuwe *"Wat is nieuw?"*-tekst (`WhatsNewCatalog.kt`) moet worden uitgeschreven.
4. **Zero-regressie:** Bestaande Room-data (v1/v2/v3), UTM/MGRS-berekeningen, OSRM-routering, navigatie, SAF-opslag en auto-update blijven intact.

---

## Voortgangsoverzicht (uitvoeringsvolgorde)

- [ ] **Prompt 0.1** — Room `room-ktx` + `exportSchema` & opruimen dode/dubbele code
- [ ] **Prompt 0.2** — Centrale `AthenaHttpClient` (gedeelde OkHttpClient + cache) & met.no-conforme `WeatherService` (incl. Beaufort)
- [ ] **Prompt 1.1** — SAF-opslag volledig off-main (`AthenaStorage` & `MainActivity`)
- [ ] **Prompt 1.2** — Main-safe `UserProfileStore`, Coroutine DB-helpers & opschonen `StartActivity`/`SplashActivity`
- [ ] **Prompt 1.3** — Debounced & gecachete `ProjectDataJsonStore`-synchronisatie
- [ ] **Prompt 1.4** — `MapFragment` Canvas UTM-grid, `GeomagneticField`-cache, `onPause`-cleanup & `MainActivity` Fragment-retentie
- [ ] **Prompt 1.5** — Punt-tot-lijnsegment fix in `NavigationActivity`, `RecyclerView` in `ObservationsFragment` & lichtere PNG-export
- [ ] **Prompt 2.1** — Ornithologische nachtdatum (`SurveyNightClock`), Room-migratie v3→v4 (nulwaarnemingen + Verwaerde-velden) & geïndexeerde SQL
- [ ] **Prompt 2.2** — `ProtocolAudioService` (ForegroundService, `prepareAsync`, AudioFocus, volumecheck, Bosuil-noodstop & trilfeedback)
- [ ] **Prompt 2.3** — Geïntegreerde Protocol-overlay op `MapFragment`, 5 min naluisteren na noodstop, afstandscirkels, simultane stippellijn (`A ---- B`) & niet-blokkerend weer
- [ ] **Prompt 3.1** — Roodlicht-nachtzichtmodus & automatische schemeringsstand
- [ ] **Prompt 3.2** — Kompas-freeze bij spraakinvoer & robuuste Nederlandstalige ASR-parser
- [ ] **Prompt 3.3** — Naadloze brug `NavigationActivity` ↔ Veldprotocol bij aankomst op standplaats
- [ ] **Prompt 3.4** — Offline kaarttegels pre-cachen, offline navigatie-etappes & wetenschappelijke CSV/GeoJSON-export

---

## Fase 0 — Fundament, Netwerkconsolidatie & Opschoning

### Prompt 0.1 — Room `room-ktx` + `exportSchema` & opruimen dode/dubbele code

```text
TAAK — Athena Fase 0.1: Room-configuratie (room-ktx + exportSchema) & opruimen dode/dubbele code

CONTEXT:
Athena is een Android-app (XML/Views, Material 3, ViewBinding, AGP 9.5.3, compileSdk 37, minSdk 26) voor gestandaardiseerde Steenuilinventarisatie volgens Verwaerde et al. (1999).
Let op: de Room-entiteiten en DAO's zijn in Java geschreven en gebruiken `annotationProcessor(libs.androidx.room.compiler)` (géén KSP/KAPT). Behoud die Java-aanpak zodat de build stabiel blijft.

BETROKKEN BESTANDEN:
- gradle/libs.versions.toml
- app/build.gradle.kts
- app/src/main/java/be/npmiddenkust/athena/data/AthenaDatabase.java
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/java/be/npmiddenkust/athena/SessionsFragment.kt (verwijderen)
- app/src/main/res/layout/fragment_sessions.xml (verwijderen)
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. `gradle/libs.versions.toml` & `app/build.gradle.kts`:
   - Voeg `androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }` toe en neem `implementation(libs.androidx.room.ktx)` op in `app/build.gradle.kts`.
   - Voeg in `app/build.gradle.kts` onder `android.defaultConfig.javaCompileOptions.annotationProcessorOptions` het argument `"room.schemaLocation" to "$projectDir/schemas"` toe.
2. `AthenaDatabase.java`:
   - Zet `exportSchema = true` (was `false`). Verander het databaseversienummer (3) nog NIET.
3. `MapFragment.kt`:
   - Verwijder de lokaal gedupliceerde `satelliteTileSource` (ca. regels 103–118) en gebruik `AthenaMapTileSources.satellite`.
   - Verwijder de hardcoded `private val surveyYear = 2027` (ca. regel 448) en bepaal het jaar dynamisch op basis van `Calendar.getInstance().get(Calendar.YEAR)` (of het jaar van het te importeren legacy-record).
4. Dode code opruimen:
   - Controleer eerst met een codebase-zoekopdracht dat `SessionsFragment` en `fragment_sessions.xml` nergens in navigatie of code worden gebruikt.
   - Verwijder `SessionsFragment.kt`, `fragment_sessions.xml` en de exclusief door `SessionsFragment` gebruikte `sessions_*` string-resources uit `strings.xml` (controleer elke string op ander gebruik alvorens te verwijderen).

WAAROM DIT MOET WIJZIGEN:
- `room-ktx` maakt coroutine-vriendelijke transacties (`withTransaction`) mogelijk voor volgende fasen zonder KSP-risico's.
- `exportSchema = true` legt het Room v3-schema vast in JSON voordat we in Fase 2 naar v4 migreren, waardoor dataverlies bij bestaande veldwaarnemingen wordt voorkomen.
- `SessionsFragment.kt` is onbereikbare dode code die bovendien een ernstig ANR-risico (`output.fd.sync()` op de Main Thread in `onPause()`) en een hardcoded jaartal `2027` bevat.
- Dubbele `satelliteTileSource` en hardcoded `2027` in `MapFragment.kt` zorgen voor onderhoudsfouten en verkeerde jaarindeling bij legacy-import.

BEWAKING CORE-FUNCTIONALITEIT:
- Wijzig geen bestaande Room-tabellen, kolommen of migraties (v1→v2, v2→v3).
- Behoud `SurveyRoundStore.kt` en `SurveyRoundEntity.java` volledig werkend (deze worden nog gebruikt door `MapFragment` en `FieldSurveyVisitStore`).

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 0.2 — Centrale `AthenaHttpClient` & met.no-conforme `WeatherService` (incl. Beaufort)

```text
TAAK — Athena Fase 0.2: Centrale OkHttpClient met schijfcache & met.no-conforme WeatherService met Beaufort-schaal

CONTEXT:
Athena gebruikt momenteel 4 aparte netwerkstacks: twee losse `OkHttpClient`-instanties (`OsrmBikeRouteService.kt`, `HomeAddressGeocoder.kt`) en twee ruwe `HttpURLConnection`-implementaties (`WeatherService.kt` met eigen `SingleThreadExecutor`, `AppUpdateManager.kt`). Daarnaast voldoet `WeatherService` niet aan het caching- en User-Agent-beleid van YR.no/met.no en vertaalt het windsnelheden tot 14 m/s (6 Beaufort!) ten onrechte als "Stevige bries" zonder wetenschappelijke Beaufort-controle volgens Verwaerde et al. (1999).

BETROKKEN BESTANDEN:
- Nieuw: app/src/main/java/be/npmiddenkust/athena/AthenaHttpClient.kt
- app/src/main/java/be/npmiddenkust/athena/data/WeatherService.kt
- app/src/main/java/be/npmiddenkust/athena/AppUpdateManager.kt
- app/src/main/java/be/npmiddenkust/athena/HomeAddressGeocoder.kt
- app/src/main/java/be/npmiddenkust/athena/OsrmBikeRouteService.kt
- app/src/main/java/be/npmiddenkust/athena/ObservationEditorDialog.kt

WAT ER MOET WIJZIGEN:
1. Nieuw `AthenaHttpClient.kt`:
   - Maak een centrale singleton met één gedeelde `OkHttpClient` (connection pool + HTTP/2), optioneel geïnitialiseerd met een 10 MB OkHttp `Cache(File(appContext.cacheDir, "http_cache"), 10L * 1024 * 1024)` (veilige fallback zonder cache indien context nog niet is meegegeven).
   - Voorzie een helper `clientFor(context: Context? = null, readTimeoutSeconds: Long = 20L, callTimeoutSeconds: Long = 30L)` die `newBuilder()` gebruikt (deelt automatisch dezelfde thread/connection pool en cache!).
2. `WeatherService.kt`:
   - Verwijder de eigen `Executors.newSingleThreadExecutor()` en `HttpURLConnection`; gebruik `AthenaHttpClient` + Kotlin Coroutines (`withContext(Dispatchers.IO)`).
   - Controleer HTTP `response.isSuccessful` (gooi duidelijke fout bij 4xx/5xx).
   - Gebruik een met.no-conforme `User-Agent` met herkenbare contactreferentie (bv. `"AthenaSteenuil/1.0 (+https://github.com/YvedD/Athena; be.npmiddenkust.athena)"`).
   - Voeg een **in-memory cache van 30 minuten** toe per afgeronde locatie (afgerond op 2 decimalen, ~1 km) zodat opeenvolgende telpunten binnen hetzelfde UTM-hok niet telkens de API belasten.
   - Breid `WeatherSnapshot` uit met:
     - `windSpeedMs: Double?`
     - `windBeaufort: Int?` (correcte WMO/Beaufort-conversie uit m/s: 0 Bft <0.3, 1 Bft <1.6, 2 Bft <3.4, 3 Bft <5.5, 4 Bft <8.0, 5 Bft <10.8, 6 Bft <13.9, enz.)
     - `isSuitableForOwlSurvey: Boolean` (exact conform Verwaerde et al., 1999, p. 113: geen regen/neerslag en `windBeaufort == null || windBeaufort <= 3`, dus ≤ 5,4 m/s)
     - `unsuitableReason: String?` (korte Nederlandse waarschuwing indien ongeschikt, bv. `"Wind 4 Bft (> 3 Bft: te veel wind volgens Verwaerde et al., 1999)"` of `"Regen/neerslag: inventarisatie afgeraden volgens Verwaerde et al., 1999"`; geef bij 3 Bft optioneel een zachte noot dat 0–2 Bft optimaal is).
   - Geef in `wind`-tekst het Beaufort-getal + originele Bijlage 1-benamingen (p. 116) mee (0–1 Bft `(bijna) windstil`, 2 Bft `lichte wind`, 3 Bft `normale wind`, 4–5 Bft `stevige bries`, ≥6 Bft `stormwind`, bv. `"2 Bft · Lichte wind"`).
   - Bied `suspend fun fetchSuspend(context: Context, latitude: Double, longitude: Double): WeatherSnapshot` aan én behoud een compatibele `fetch(context, latitude, longitude, onResult)` (of overlaad de bestaande signature met optionele context) zodat bestaande callers blijven werken.
3. `HomeAddressGeocoder.kt`, `OsrmBikeRouteService.kt`, `AppUpdateManager.kt`:
   - Vervang de eigen `OkHttpClient`-instanties en `HttpURLConnection` door `AthenaHttpClient.clientFor(...)` met behoud van exact dezelfde timeouts, headers (`Accept`, `X-GitHub-Api-Version`, `User-Agent`), streaming APK-download + SHA-256 verificatie en foutafhandeling.
4. `ObservationEditorDialog.kt`:
   - Geef `context` door aan `WeatherService.fetch(...)` als de signature is uitgebreid (houd het dialooggedrag in deze stap verder nog intact).

WAAROM DIT MOET WIJZIGEN:
- Technisch: één gedeelde `OkHttpClient` bespaart threads, sockets, geheugen en TLS-handshakes (merkbaar sneller op zwak mobiel bereik in polders) en elimineert de aparte `WeatherService`-executor.
- Wetenschappelijk (Verwaerde et al., 1999, p. 113 & Bijlage 1 p. 116): regen en wind > 3 Beaufort (> 5,4 m/s) onderdrukken de roepactiviteit en hoorbaarheid van Steenuilen drastisch; zonder exacte Beaufort-waarde registreert de teller ongemerkt onbetrouwbare telomstandigheden. Bovendien eist met.no/YR.no caching + identificeerbare `User-Agent` om IP-blokkering te voorkomen.

BEWAKING CORE-FUNCTIONALITEIT:
- OSRM-routeberekening (`calculate` en `calculateNavigationLeg`), Nominatim-geocoding en GitHub APK-updatecontrole + SHA-256 downloadcontrole moeten exact hetzelfde functioneren.
- Zorg dat `response.use { ... }` overal netjes streams sluit.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

## Fase 1 — Razendsnelle & ANR-vrije Basis (Off-Main, Dispatchers & Rendering)

### Prompt 1.1 — SAF-opslag volledig off-main (`AthenaStorage` & `MainActivity`)

```text
TAAK — Athena Fase 1.1: SAF-opslag (AthenaStorage) volledig off-main uitvoeren in MainActivity

CONTEXT:
Tijdens de ANR-audit is een HIGH ANR-risico aangetoond in `MainActivity.kt` (regels 20 en 91): `AthenaStorage.hasPersistedAccess(this)` en `AthenaStorage.ensureStructure(this)` worden synchroon op de Main Thread uitgevoerd.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/AthenaStorage.kt
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt

WAT ER MOET WIJZIGEN:
1. `AthenaStorage.kt`:
   - Behoud de bestaande methoden voor achterwaartse compatibiliteit (o.a. voor `ProjectDataJsonStore` dat al op `Dispatchers.IO` draait).
   - Voeg main-safe suspend-varianten toe:
     - `suspend fun isStorageReady(context: Context): Boolean = withContext(Dispatchers.IO) { hasPersistedAccess(context) && ensureStructure(context) }`
     - `suspend fun onTreePickedSuspend(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) { onTreePicked(context, uri) }`
   - Optimaliseer `ensureStructure(context)` intern zodat `athenaRoot(context)` één keer wordt opgehaald en `athena.listFiles()` eenmalig de bestaande submapnamen opvraagt (1 `ContentResolver.query` i.p.v. 8 losse `findFile()`-queries!), en maak enkel ontbrekende submappen aan met `createDirectory(name)`.
2. `MainActivity.kt`:
   - Verwijder de synchrone `AthenaStorage.hasPersistedAccess` / `ensureStructure`-check in `onCreate()`.
   - Voer deze check op `savedInstanceState == null` uit via `lifecycleScope.launch`: roep `AthenaStorage.isStorageReady(applicationContext)` aan en start `pickStorage.launch(AthenaStorage.createPickerIntent())` op de Main Thread enkel wanneer het resultaat `false` is (en `!isFinishing && !isDestroyed`).
   - Verwerk in `pickStorage` callback (`ActivityResultContracts.StartActivityForResult`) de `uri` asynchroon via `lifecycleScope.launch { val ok = AthenaStorage.onTreePickedSuspend(applicationContext, uri) ... }` i.p.v. synchroon `AthenaStorage.onTreePicked(...)` op Main.

WAAROM DIT MOET WIJZIGEN:
- Elke `DocumentFile.findFile()` doet een synchrone cross-process Binder IPC `ContentResolver.query()` naar `com.android.externalstorage.documents`. Voor root + 8 submappen zijn dat 12–20+ synchrone opslag-calls op de Main Thread bij elke opstart van `MainActivity` — een bewezen HIGH ANR-risico op toestellen met trage scoped storage of veel bestanden in `Documents/`.
- Eenmalig `listFiles()` binnen `Dispatchers.IO` reduceert de IPC-overhead drastisch én bevrijdt de UI-thread volledig.

BEWAKING CORE-FUNCTIONALITEIT:
- De SAF-mappenstructuur `Documents/Athena/{sounds,maps,logs,imports,exports,errors,assets,results}` moet bij eerste gebruik of ontbrekende rechten nog steeds automatisch opgevraagd en idempotent aangemaakt worden.
- Na het kiezen van de map moet `ProjectDataJsonStore.syncAsync(this)` nog steeds getriggerd worden.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 1.2 — Main-safe `UserProfileStore`, Coroutine DB-helpers & opschonen `StartActivity`/`SplashActivity`

```text
TAAK — Athena Fase 1.2: Main-safe UserProfileStore, Coroutines in SurveyDatabaseProvider & opschonen StartActivity/SplashActivity

CONTEXT:
Momenteel draait alle JSON-decodering/-encodering in `UserProfileStore` op de caller-dispatcher (`Dispatchers.Main` via `lifecycleScope` in `StartActivity` en `MapFragment`), bevat `SurveyRoundStore.ensureRound()` een latent `runBlocking`, gebruikt `StartActivity` een losse `SingleThreadExecutor` plus een ruwe `Thread("athena-safe-exit")` met `Thread.sleep(800)` en `Process.killProcess()`, en houdt `SplashActivity` de app altijd kunstmatig 1.800 ms vast.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/UserProfileStore.kt
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDatabaseProvider.kt
- app/src/main/java/be/npmiddenkust/athena/data/SurveyRoundStore.kt
- app/src/main/java/be/npmiddenkust/athena/StartActivity.kt
- app/src/main/java/be/npmiddenkust/athena/SplashActivity.kt

WAT ER MOET WIJZIGEN:
1. `UserProfileStore.kt`:
   - Maak alle `suspend`-functies (`read`, `save`, `saveAssignedQuadrants`, `saveAssignedStandplaatsen`, `replaceAssignedStandplaatsFromUser`, `saveNavigationRoutePlan`, `readNavigationRoutePlan`, `updateNavigationProgress`, `advanceNavigationAfterProtocol`, `saveHomeLocation`, `flush`) intern **main-safe** door hun lichaam te omwikkelen met `withContext(Dispatchers.IO) { ... }`.
2. `SurveyDatabaseProvider.kt` & `SurveyRoundStore.kt`:
   - Voeg aan `SurveyDatabaseProvider` een coroutine-helper toe: `suspend fun <T> withDb(context: Context, block: (AthenaDatabase) -> T): T` die draait op `Dispatchers.IO` (met check op `!isClosing`), terwijl bestaande `executeIo` / `onMain` tijdelijk behouden blijven voor nog niet gemigreerde callers (zodat niets breekt).
   - Voeg in `SurveyRoundStore` een `suspend fun ensureRoundSuspend(context: Context, year: Int, number: Int): SurveyRoundEntity` toe die `UserProfileStore.read(...)` direct suspends (géén `runBlocking`!) en de Room-operaties op `Dispatchers.IO` uitvoert.
3. `StartActivity.kt`:
   - Verwijder `updateExecutor = Executors.newSingleThreadExecutor()`; voer `checkForAppUpdate()` en `downloadAndInstall()` uit met `lifecycleScope.launch` + `withContext(Dispatchers.IO)` (verwijder handmatige `runOnUiThread`-blokken).
   - Vervang de ruwe `Thread("athena-safe-exit")`, de kunstmatige `Thread.sleep(remainingDialogMs)` (800 ms) en `android.os.Process.killProcess(myPid())` in `closeApplication()` door een schone `lifecycleScope.launch` die op `Dispatchers.IO` wacht op `ProjectDataJsonStore.awaitPendingSync()`, `SurveyDatabaseProvider.flushAndClose()`, `UserProfileStore.flush(context)` en `flushSharedPreferences(context)`, en vervolgens netjes `finishAffinity()` / `finishAndRemoveTask()` aanroept (zonder `killProcess`).
   - Verwijder overbodige `withContext(Dispatchers.IO)`-wrappers rond `UserProfileStore`-calls waar deze nu al main-safe zijn, en zorg dat `isWelcomeDialogHidden()` niet onnodig blokkeert.
4. `SplashActivity.kt`:
   - Verwijder de kunstmatige vertraging van 1.800 ms (`handler.postDelayed(openFirstScreen, 1800)`): start `StartActivity` direct (of met max. een korte overgang van 250 ms voor visuele rust) zodat de veldornitholoog in het donker direct aan de slag kan.

WAAROM DIT MOET WIJZIGEN:
- Main-safe `UserProfileStore` voorkomt JSON-parsing op de Main Thread bij elk scherm dat profiel/UTM-hokken/routeplan leest.
- `lifecycleScope` + `Dispatchers.IO` in `StartActivity` voorkomt thread-leks en onnodige `ExecutorService`-beheerlogica, en schrapt de Android-antipattern `Process.killProcess()` + kunstmatige 800 ms slaap.
- Een 1,8 s geforceerde splash voegt bij elke koude start in het veld pure wachttijd toe zonder functioneel nut.

BEWAKING CORE-FUNCTIONALITEIT:
- Alle instellingen in `StartActivity` (profiel, Thuis-geocoding, UTM-hokken selecteren, route genereren, welkomstdialoog, updatecontrole + APK downloaden/installeren, veilig afsluiten) moeten volledig blijven werken.
- Bestaande Room-callers die nog `SurveyDatabaseProvider.executeIo` gebruiken mogen niet breken.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 1.3 — Debounced & gecachete `ProjectDataJsonStore`-synchronisatie

```text
TAAK — Athena Fase 1.3: Debouncing, conflation en SAF-caching in ProjectDataJsonStore

CONTEXT:
`ProjectDataJsonStore.syncAsync()` wordt momenteel aangeroepen vanuit `MainActivity.onResume()`, `MapFragment.loadRoomObservations()`, na elke waarnemingsopslag, na navigatie-updates en na routeberekening. Bij een schermwissel vuurt dit vaak 2–3× binnen één seconde een volledige SAF-export af (telkens alle 8 submappen controleren, 3 volledige Room-tabellen lezen, pretty-print JSON genereren en 6+ SAF bestandshernoemingen uitvoeren).

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt

WAT ER MOET WIJZIGEN:
1. `ProjectDataJsonStore.kt`:
   - Implementeer **debouncing + conflation** voor `syncAsync(context)`:
     - Houd een `pendingSyncJob: Job?` en een `hasPendingSync` (of een conflated trigger) bij onder een lock/state.
     - Wanneer `syncAsync(context)` herhaaldelijk wordt aangeroepen binnen een venster van **1.500 ms**, bundel die aanroepen tot één enkele achtergrond-sync op `Dispatchers.IO` (zonder lopende schrijfactie halverwege af te breken!).
     - Zorg dat `awaitPendingSync()` (gebruikt bij veilig afsluiten in `StartActivity`) een eventuele wachtende debounce-delay onmiddellijk doorspoelt en wacht tot de uiteindelijke schrijfoperatie volledig is afgerond!
   - Voeg een korte in-memory cache toe voor de `results`-`DocumentFile` (gevalideerd tegen de opgeslagen `tree_uri` en `exists()`), zodat niet bij elke sync opnieuw alle 8 submappen via `AthenaStorage.ensureStructure()` doorlopen hoeven te worden (doe fallback naar `ensureStructure` enkel wanneer de gecachete `results`-map niet meer geldig is).
   - Voeg een content-hashcheck (bv. SHA-256 of hash van de geserialiseerde inhoud zonder `updatedAt`) toe zodat identieke snapshots niet onnodig opnieuw via 6 SAF-calls naar disk geschreven worden!
2. `MainActivity.kt` & `MapFragment.kt`:
   - Verwijder de overbodige dubbele `ProjectDataJsonStore.syncAsync(context)`-aanroep in `MapFragment.loadRoomObservations()` (alleen lezen van Room vereist geen JSON-export; enkel mutaties zoals opslaan/bewerken/verwijderen of legacy-import die effectief iets gemigreerd heeft hoeven te syncen).

WAAROM DIT MOET WIJZIGEN:
- Vermindert achtergrond-I/O, SAF Binder IPC-contentie en batterijverbruik tijdens intensief veldwerk drastisch, terwijl de duurzaamheid van `Documents/Athena/results/athena-project-data.json` en veilig afsluiten volledig gegarandeerd blijven.

BEWAKING CORE-FUNCTIONALITEIT:
- Het atomaire schrijfpatroon (`temp` → `backup` → `rename`) in `writeDocument()` blijft behouden zodat het JSON-bestand nooit half geschreven raakt.
- `awaitPendingSync()` moet garanderen dat de allerlaatste wijziging zeker is weggeschreven vóór `StartActivity` afsluit.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 1.4 — `MapFragment` Canvas UTM-grid, `GeomagneticField`-cache, `onPause`-cleanup & `MainActivity` Fragment-retentie

```text
TAAK — Athena Fase 1.4: MapFragment ultra-snel maken (Canvas UTM-grid off-main, GeomagneticField-cache, onPause-cleanup, gedeelde bitmaps) & MapFragment-retentie in MainActivity

CONTEXT:
`MapFragment.kt` (2.322 regels) bevat de grootste runtime-performance- en batterij-knelpunten van Athena:
1. `drawUtmGridAround()` draait op de Main Thread, berekent tot 1.200 UTM-cellen × 9–13 WGS84↔UTM/MGRS-projecties en alloceert duizenden `Polygon`/`Polyline`-overlays (en wordt 3× uitgevoerd bij openen).
2. `onSensorChanged()` alloceert 15–60×/s een nieuw `GeomagneticField` op Main, roept bij elke micro-trilling `map.invalidate()` aan, en wordt NIET gestopt in `onPause()` (net als `locationOverlay`).
3. `createLocationMarkerBitmap()` alloceert een nieuwe ~113 KB bitmap per waarneming; `HeadingArrowOverlay.draw()` alloceert elke frame een `Point`; `QuadrantLabelsOverlay.draw()` zoekt elke frame kleuren/dimensies op; per observatie wordt een losse `ObservationConnectionOverlay` toegevoegd.
4. `MainActivity.openFragment()` gebruikt `.replace(MapFragment())`, waardoor bij elke tabwissel of terugkeer de hele kaart, GPS, kompas en markers worden vernietigd en heropgebouwd; en `activity_main.xml` tekent continu 2 blurred `steenuil`-ImageViews onder de kaart.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/res/layout/activity_main.xml

WAT ER MOET WIJZIGEN:
1. `MapFragment.kt` — Off-main UTM-grid + één enkele Canvas `UtmGridOverlay`:
   - Vervang de duizenden losse `Polygon`- en `Polyline`-objecten in `utmGridOverlay`, `subGrid500mOverlay` en `assignedBlocksOverlay` door één lichtgewicht custom `Overlay` (`UtmGridCanvasOverlay`) die een onveranderlijke snapshot (`GridRenderData`) met pre-berekende `GeoPoint`-segmenten/cellen direct op de `Canvas` tekent (`projection.toPixels` met hergebruikte `ScreenPoint`-instanties, `canvas.drawLine`/`drawPath`, zonder objectallocaties in `draw()`).
   - Verplaats de volledige UTM/MGRS-berekening (`UTM.from`, `toMGRS`, cel-hoekpunten, 500m-sublijnen, kwadrantlabels, toegewezen blokken) naar `Dispatchers.Default` via een gecancelde `gridJob: Job?` in `viewLifecycleOwner.lifecycleScope`.
   - Dedupliceer herhaalde `drawUtmGridAround`-aanroepen (sla dubbele aanroep over als viewport-bounds + zoom + modus + assignedBlocks ongewijzigd zijn).
   - Cache in `QuadrantLabelsOverlay` de kleuren en `baseUtmTextSize` bij thema-/configuratiewissel i.p.v. `ContextCompat.getColor` en `getDimension` binnen de `draw()`-lus aan te roepen.
2. `MapFragment.kt` — Kompas, `GeomagneticField` & lifecycle:
   - Cache de magnetische declinatie (`cachedDeclination`, `cachedDeclinationLocation`, `cachedDeclinationAtMillis`) en herbereken `GeomagneticField` enkel wanneer de locatie > 5.000 m is verplaatst of nog niet berekend is.
   - Voeg een **deadband** toe in `onSensorChanged()`: update `map.mapOrientation` en `map.invalidate()` enkel als de hoekverandering ≥ 1,2° is én minstens 35 ms verstreken zijn sinds de vorige update (verwijder ook de overbodige `activity?.runOnUiThread` in `HeadingArrowOverlay.onOrientationChanged` als die al vanaf Main wordt aangeroepen).
   - Stop in `onPause()` de kompassensor (`stopHeadingSensor()`) en roep `locationOverlay?.disableMyLocation()` aan; herstart beide keurig in `onResume()` (indien locatierechten aanwezig zijn en niet in overzicht-modus).
3. `MapFragment.kt` — Bitmap- en overlay-pooling:
   - Cache één enkele `BitmapDrawable` voor `createLocationMarkerBitmap()` (hergebruiken voor alle observatiemarkers).
   - Voeg in `HeadingArrowOverlay` een herbruikbare `private val screenPoint = ScreenPoint()` toe i.p.v. `toPixels(me, null)`.
   - Vervang de map van losse `ObservationConnectionOverlay`-instanties door één gezamenlijke `ObservationConnectionsOverlay` die alle verbindingspijlen tekent vanuit een lijst met verbindingen.
4. `MainActivity.kt` & `activity_main.xml`:
   - Houd `MapFragment` in `MainActivity` in leven met `FragmentManager` `add`/`show`/`hide` (tag `"tab_map"`) bij schakelen tussen `nav_map` en `nav_observations` (en bij `completeProtocolObservation` / `cancelFieldProtocol`: pop/remove `ProtocolFragment` en `show` de bestaande `MapFragment` i.p.v. `MapFragment()` opnieuw aan te maken!).
   - Geef de twee decoratieve achtergrond-`ImageView`s (`main_blur` + de `fitCenter` `steenuil`-laag) in `activity_main.xml` een wrapper/ID zodat `MainActivity` ze op `View.GONE` zet zolang de full-screen kaart actief is en op `View.VISIBLE` bij andere schermen (zoals `ObservationsFragment`).

WAAROM DIT MOET WIJZIGEN:
- Verplaatst tot 15.000 UTM/MGRS-projecties van de UI-thread naar `Dispatchers.Default` en elimineert duizenden overlay-allocaties per pan/zoom → zijdezachte 60/120 fps kaartbediening.
- Eliminatie van 30–60×/s `GeomagneticField`-berekeningen + stoppen van GPS/kompas in `onPause()` bespaart massaal batterij tijdens een 4-uur durende nachtelijke steenuiltocht.
- Fragment-retentie voorkomt dat de gebruiker na tabwissel of protocol zijn zoomniveau, kaartstand, nachtmodus en GPS-fix verliest.

BEWAKING CORE-FUNCTIONALITEIT:
- Visuele weergave van het 1×1 km UTM-grid, 500×500 m stippellijnen (volgens `map_subgrid_500m_line_style`), kwadrantcijfers 1–4, UTM-codes, oranje toegewezen UTM-hokken, blauwe kwadrantcentra, rode standplaatsen, Thuis-punt, observatiemarkers, gele richtingspijlen en kompas-rotatie moet volledig behouden blijven (zowel in dag-, nacht- als satellietweergave en in overzichtmodus).
- `MapFragment.PROTOCOL_RESULT_KEY` fragment-result moet nog steeds betrouwbaar aankomen bij terugkeer uit `ProtocolFragment`.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 1.5 — Punt-tot-lijnsegment fix in `NavigationActivity`, `RecyclerView` in `ObservationsFragment` & lichtere PNG-export

```text
TAAK — Athena Fase 1.5: Off-route bugfix in NavigationActivity, RecyclerView in ObservationsFragment & lichtere PNG-export in AssignedRouteActivity

CONTEXT:
1. `NavigationActivity.routeProgress()` berekent enkel afstand tot de losse hoekpunten (`points[index]`) van de OSRM-polyline i.p.v. de loodrechte afstand tot elk lijnsegment, en alloceert bij elke GPS-tick 2× `FloatArray(1)` per punt. Op rechte polderwegen (>150 m tussen 2 vertices) overschrijdt de afstand halverwege het segment de 75 m-grens en triggert de app elke 10 s vals-positief een OSRM-herberekening!
2. `ObservationsFragment` bouwt alle waarnemingskaarten dynamisch op in een `LinearLayout` binnen een `ScrollView` en alloceert per item een nieuwe `SimpleDateFormat`.
3. `AssignedRouteActivity.renderHighResolutionMap()` alloceert tot 12 MP (~48 MB ARGB_8888) synchroon op de Main Thread.

BETROKKEN BESTANDEN:
- gradle/libs.versions.toml
- app/build.gradle.kts
- app/src/main/java/be/npmiddenkust/athena/NavigationActivity.kt
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/res/layout/fragment_observations.xml
- Nieuw: app/src/main/res/layout/item_observation.xml
- app/src/main/java/be/npmiddenkust/athena/AssignedRouteActivity.kt

WAT ER MOET WIJZIGEN:
1. `NavigationActivity.kt`:
   - Hersrijf `routeProgress(location: GeoPoint, points: List<GeoPoint>): RouteProgress` naar een **allocatievrije punt-tot-lijnsegment projectie**:
     - Projecteer voor elk segment `A = points[i]` → `B = points[i+1]` (in lokale metrische equirectangulaire coördinaten t.o.v. `location.latitude`: `metersPerDegLat ≈ 111_320.0`, `metersPerDegLon = 111_320.0 * cos(toRadians(lat))`) het punt `location` op `[A, B]` met `t = ((P-A)·(B-A) / |B-A|²).coerceIn(0.0, 1.0)`.
     - Bereken de exacte loodrechte afstand tot het geprojecteerde punt op het segment én de cumulatieve `distanceAlong` tot aan dat projectiepunt (`accumulated + t * segmentLength`).
     - Elimineer alle `FloatArray(1)`-allocaties binnen de lus (hergebruik desgewenst één member `FloatArray(1)` voor `distanceMeters`).
2. `gradle/libs.versions.toml` & `app/build.gradle.kts`:
   - Voeg expliciet `androidx.recyclerview:recyclerview` toe (stabiele versie, bv. `1.4.0`).
3. `ObservationsFragment.kt`, `fragment_observations.xml` & nieuw `item_observation.xml`:
   - Vervang de `ScrollView` + `LinearLayout` in `fragment_observations.xml` door een `RecyclerView` (`LinearLayoutManager`) met een aparte lege-status `TextView`, volledig in de VT5 Glassmorph-stijl (zie `GLASSMORPH-HUISSTIJL.md`: `vt5_glass_card_bg`, `vt5_glass_cyan_stroke`, `Widget.VT5.Button.Outlined`, geen kale `Button`).
   - Maak een `ListAdapter<ObservationEntity, ObservationViewHolder>` met `DiffUtil.ItemCallback` en één gedeelde thread-safe `java.time.format.DateTimeFormatter` (`dd/MM/yyyy`, `ZoneId.systemDefault()`, `minSdk = 26`).
   - Gebruik `viewLifecycleOwner.lifecycleScope.launch` + `SurveyDatabaseProvider.withDb(...)` i.p.v. losse `executeIo`/`onMain`-callbacks.
4. `AssignedRouteActivity.kt`:
   - Beperk in `renderHighResolutionMap()` de `pixelLimit` tot `6_000_000.0` en de maximale schaal tot `2.0` (halveert heap-piek van ~48 MB naar ~24 MB en halveert Main-Thread renderduur bij PNG-export, nog steeds haarscherp voor afdruk/archief).

WAAROM DIT MOET WIJZIGEN:
- De punt-tot-segment projectie verhelpt hinderlijke, foutieve spraakmeldingen (*"Van de route afgeweken"*) en overbodig mobiel dataverkeer op rechte Vlaamse polderwegen.
- `RecyclerView` + `DiffUtil` houdt het waarnemingenoverzicht razendsnel, ook met honderden waarnemingen over meerdere inventarisatieseizoenen.
- Lagere PNG-exportpiek voorkomt UI-stalls en `OutOfMemoryError` op mid-range veldtoestellen.

BEWAKING CORE-FUNCTIONALITEIT:
- Spraaknavigatie, aankomstdetectie (`ARRIVAL_RADIUS_METERS`), herberekening bij écht afwijken (>75 m van het segment) en navigatievoortgang blijven identiek werken.
- Bewerken en verwijderen van waarnemingen in `ObservationsFragment` (inclusief `ObservationEditorDialog`, bevestigingsdialoog en `ProjectDataJsonStore.syncAsync`) blijven volledig werken.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

## Fase 2 — Wetenschappelijke Upgrade Veldprotocol (*Verwaerde et al., 1999*)

### Prompt 2.1 — Ornithologische nachtdatum (`SurveyNightClock`), Room-migratie v3→v4 & geïndexeerde SQL

```text
TAAK — Athena Fase 2.1: Ornithologische nachtdatum (SurveyNightClock), Room-migratie v3→v4 (nulwaarnemingen + Verwaerde-velden) & O(log N) SQL-queries

CONTEXT:
Twee kritieke wetenschappelijke en technische tekortkomingen in de huidige datalaag:
1. Middernacht-grens: `surveyDate` gebruikt nu de ruwe kalenderdatum (`yyyy-MM-dd`). Een nachtelijke steenuilronde over middernacht (bv. 23:50 → 00:10 in hetzelfde UTM-hok) wordt daardoor foutief opgesplitst in Ronde 1 en Ronde 2!
2. Nulwaarnemingen en cruciale Verwaerde et al. (1999)-velden ontbreken in het schema (reactiefase, latentietijd, roeptype, aantal individuen, simultane groepskoppeling, Beaufort-windsterkte).
3. `FieldSurveyVisitStore.saveObservation()` voert nu 3× een volledige table-scan (`getAllObservations()`) + MGRS-conversie op élke waarneming uit!

BETROKKEN BESTANDEN:
- Nieuw: app/src/main/java/be/npmiddenkust/athena/data/SurveyNightClock.kt
- Nieuw: app/src/main/java/be/npmiddenkust/athena/data/StationVisitEntity.java
- app/src/main/java/be/npmiddenkust/athena/data/ObservationEntity.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyRoundEntity.java
- app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyRoundPolicy.kt
- app/src/main/java/be/npmiddenkust/athena/data/SurveyRoundStore.kt
- app/src/main/java/be/npmiddenkust/athena/data/AthenaDatabase.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDao.java
- app/src/main/java/be/npmiddenkust/athena/data/SurveyDatabaseProvider.kt
- app/src/main/java/be/npmiddenkust/athena/data/FieldSurveyVisitStore.kt
- app/src/main/java/be/npmiddenkust/athena/ProjectDataJsonStore.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt

WAT ER MOET WIJZIGEN:
1. Nieuw `SurveyNightClock.kt`:
   - Bereken de **ornithologische nachtdatum** met `java.time` (`ZoneId.systemDefault()`): tijdstippen vóór **12:00 lokale tijd** behoren tot de inventarisatienacht van de voorgaande kalenderdag (`localDateTime.hour < 12 -> date.minusDays(1)`).
   - Bied helpers: `surveyNightDate(epochMillis: Long): String` (`yyyy-MM-dd`), `surveyNightYear(epochMillis: Long): Int`, `nightWindowMillis(surveyDate: String): Pair<Long, Long>` (van `surveyDate 12:00` tot `surveyDate+1 12:00`, veilig bij zomertijdovergang in maart!), én `isAfterRecommendedEveningCutoff(epochMillis: Long): Boolean` (na 23:00 Belgische wintertijd — conform Verwaerde et al., 1999 p. 113–114: inventariseren tussen 19u00 en 24u00, bij voorkeur niet meer na 23u00).
2. `FieldSurveyRoundPolicy.kt` & `SurveyRoundStore.kt`:
   - Verruim het maximaal aantal bezoeken per UTM-hok per seizoen van `1..3` naar **`1..5`** (Verwaerde et al., 1999 p. 110 & 113: basis-monitoring = 1 bezoek, uitputtend census-protocol = **3 tot 5 bezoeken**).
3. `ObservationEntity.java` & `SurveyRoundEntity.java` (behoud in Java voor `annotationProcessor`):
   - Voeg op `ObservationEntity` velden toe met veilige defaultwaarden (alle bestaande velden ongewijzigd laten!):
     - `@NonNull public String stationUtmCode = "";`
     - `public int stationSequenceNumber = 0;` (uniek afspeelpuntnummer `1..16` binnen de veldnacht, conform Verwaerde p. 114: afspeelpunten = nummers, waarnemingen = letters!)
     - `@NonNull public String triggerPhase = "";` (waarden bv. `SPONTANEOUS`, `SESSION_1`, `INTERVAL_1`, `SESSION_2`, `INTERVAL_2`, `SESSION_3`, `POST_LISTEN`, `MANUAL`, `VOICE`)
     - `public int responseLatencySeconds = -1;` (`-1` = onbekend/n.v.t.)
     - `@NonNull public String behaviorType = "";` (bv. `GHUK_TERRITORIAL`, `MIAUW`, `ALARM`, `PAIR_DUET`, `VISUAL` — sluit direct aan op Tabel 1 p. 110!)
     - `public int individualCount = 1;`
     - `@NonNull public String simultaneousGroupId = "";` (identieke UUID/ID voor uilen die simultaan riepen)
     - `public int windBeaufort = -1;` (`-1` = onbekend)
     - `public double windSpeedMs = -1.0;`
   - Voeg op `SurveyRoundEntity` toe: `@NonNull public String localCoordinator = "";` (veld `LOC` uit Bijlage 1 p. 116; `coObservers` bestaat al!).
   - Voeg een index toe op `stationUtmCode` (`@Index("stationUtmCode")` en `@Index(value = {"stationUtmCode", "observedAtMillis"})`).
4. Nieuw `StationVisitEntity.java` (tabel `station_visits`, ForeignKey naar `field_survey_visits(id)` met `CASCADE` + indexen op `visitId` en `{surveyYear, utmCode, quadrant}`):
   - Velden: `id` (PK), `visitId`, `surveyYear`, `roundNumber`, `stationSequenceNumber` (`1..16`), `utmCode`, `quadrant`, `surveyDate`, `latitude`, `longitude`, `offsetFromQuadrantCenterMeters` (afwijking t.o.v. theoretisch kwadrantcentrum, Fig. 1–2 p. 111–112), `startedAtMillis`, `endedAtMillis`, `playbackDurationSeconds`, `outcome` (`OBSERVATION`, `NO_RESPONSE`, `ABORTED_TAWNY_OWL`, `ABORTED_WEATHER`), `acousticObstruction` (optionele tag p. 115: bebouwing/bos/houtkant/reliëf), `temperatureC`, `precipitation`, `cloudCover`, `wind`, `windBeaufort`, `windSpeedMs`, `moonPhase`, `stronglyChangingWeather` (`boolean`, Bijlage 1 p. 116), `notes`, `createdAtMillis`.
4. `AthenaDatabase.java`, `SurveyDao.java` & `SurveyDatabaseProvider.kt`:
   - Verhoog `version = 4`, registreer `StationVisitEntity.class` in `@Database(entities = ...)`.
   - Schrijf een waterdichte `migration3To4` in `SurveyDatabaseProvider.kt`:
     - `ALTER TABLE observations ADD COLUMN ...` voor alle nieuwe kolommen met exact passende `NOT NULL DEFAULT ...`.
     - Backfill `UPDATE observations SET stationUtmCode = utmCode WHERE stationUtmCode = ''`.
     - Maak de nieuwe indexen op `observations` en maak tabel `station_visits` + indexen aan.
     - Registreer `migration3To4` in `addMigrations(migration1To2, migration2To3, migration3To4)`.
   - Voeg gerichte SQL-queries toe in `SurveyDao.java`:
     - `getObservationsForStationUtm(String utmCode)` (`WHERE stationUtmCode = :utmCode OR (stationUtmCode = '' AND utmCode = :utmCode)`)
     - `getObservationCodesForStationUtmInRange(String utmCode, long startMillis, long endMillis)`
     - `insertStationVisit(StationVisitEntity)`, `getStationVisitsForVisit(String visitId)`, `getStationVisitsForDate(int year, String surveyDate)`, `getAllStationVisits()`.
5. `FieldSurveyVisitStore.kt`:
   - Vervang de 3× volledige `dao.getAllObservations()` + `UtmUtil.cellFor()`-lus door de nieuwe geïndexeerde SQL-queries + `SurveyNightClock`.
   - Vul bij `saveObservation()` automatisch `observation.stationUtmCode = utmCode`.
   - Voeg `recordStationVisit(...)` toe waarmee een **nulwaarneming** (of `ABORTED_TAWNY_OWL` / `OBSERVATION`) atomair in `field_survey_visits` + `station_visits` (binnen dezelfde `SurveyRound`) opgeslagen wordt — inclusief automatische ronde-toekenning via `FieldSurveyRoundPolicy`!
6. `MapFragment.kt`:
   - Gebruik `SurveyNightClock.surveyNightDate(...)` en `SurveyNightClock.surveyNightYear(...)` op de plekken waar nu `SimpleDateFormat("yyyy-MM-dd")` en `Calendar.YEAR` worden gebruikt voor `surveyDate`/`surveyYear`.
7. `ProjectDataJsonStore.kt`:
   - Verhoog `SCHEMA_VERSION = 2` (behoud alle v1-velden ongewijzigd voor achterwaartse compatibiliteit!).
   - Voeg `stationVisits` array (inclusief nulwaarnemingen!) en de nieuwe observatievelden (`stationUtmCode`, `triggerPhase`, `responseLatencySeconds`, `behaviorType`, `individualCount`, `simultaneousGroupId`, `windBeaufort`, `windSpeedMs`) toe aan de JSON-export.

WAAROM DIT MOET WIJZIGEN:
- Wetenschappelijk (Verwaerde et al., 1999): zonder nachtdatum en nulwaarnemingen zijn telrondes over middernacht foutief genummerd en ontbreekt de dekkingsgraad (*occupancy*). De nieuwe kolommen leggen de volledige gedragskontext (spontaan vs. playback-sessie, latentietijd, duet/territoriumroep, simultane territoria, Beaufort) vast.
- Performance: vervangt `O(3 × N)` MGRS-herberekeningen bij elke opslag door een directe SQLite-index-lookup (<1 ms).

BEWAKING CORE-FUNCTIONALITEIT:
- Nooit `fallbackToDestructiveMigration()` gebruiken! Alle bestaande v3-records in `observations`, `field_survey_visits`, `survey_rounds` en `survey_stations` moeten 100% bewaard blijven na de migratie.
- Alle bestaande Room-types en kolomnamen in `migration3To4` exact laten overeenkomen met de Java `@Entity`-annotaties (Room valideert schema-identiteit bij opstart!).

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 2.2 — `ProtocolAudioService` (ForegroundService, `prepareAsync`, AudioFocus, Bosuil-noodstop & trilfeedback)

```text
TAAK — Athena Fase 2.2: Lifecycle-bestendige ProtocolAudioService (ForegroundService, async MediaPlayer, AudioFocus, volumecheck, Bosuil-stop & haptiek)

CONTEXT:
In `ProtocolFragment.kt` wordt `MediaPlayer.create(context, R.raw.steenuil)` nu 3× synchroon op de Main Thread aangeroepen (blocking `prepare()`), ontbreekt `AudioFocus` en volumecontrole, en breekt `onStop()` het hele protocol af zodra het scherm uitgaat of de telefoon in de jaszak gaat. Bovendien ontbreekt een directe ethische Bosuil-stop (*Strix aluco* predatierisico) en het automatisch starten van de 5-minuten naluistertimer na een noodstop.

BETROKKEN BESTANDEN:
- app/src/main/AndroidManifest.xml
- Nieuw: app/src/main/java/be/npmiddenkust/athena/ProtocolState.kt
- Nieuw: app/src/main/java/be/npmiddenkust/athena/ProtocolAudioService.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. `AndroidManifest.xml`:
   - Voeg benodigde permissies toe:
     - `android.permission.FOREGROUND_SERVICE`
     - `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK`
     - `android.permission.POST_NOTIFICATIONS`
     - `android.permission.VIBRATE`
   - Registreer `<service android:name=".ProtocolAudioService" android:exported="false" android:foregroundServiceType="mediaPlayback" />`.
2. Nieuw `ProtocolState.kt`:
   - Definieer een schone `enum class ProtocolPhase` (`IDLE`, `ACCLIMATIZE`, `PLAYBACK_1`, `INTERVAL_1`, `PLAYBACK_2`, `INTERVAL_2`, `PLAYBACK_3`, `POST_LISTEN`, `COMPLETED`, `ABORTED_TAWNY_OWL`, `ERROR`) en immutable `data class ProtocolUiState`:
     - `phase: ProtocolPhase`
     - `stationLatitude: Double`, `stationLongitude: Double`, `stationUtmCode: String`, `stationQuadrant: String`
     - `protocolStartedAtMillis: Long`, `playbackStartedAtMillis: Long`
     - `remainingMillis: Long`, `totalPlaybackSecondsElapsed: Int`
     - `sessionIndex: Int` (0..3), `clipDurationSeconds: Int`
     - `isAudioPlaying: Boolean`, `isVolumeZeroWarning: Boolean`, `isVolumeTooHighHint: Boolean`
     - `lastTriggerPhase: String`, `lastLatencySeconds: Int` (vastgelegd op het moment van Noodstop/Reeds roepend)
     - `errorMessage: String?`
   - Definieer een gedeelde `StateFlow<ProtocolUiState>` (in een `ProtocolSessionController` of op `ProtocolAudioService` companion) zodat de UI (`MapFragment`) reactief en lifecycle-veilig kan observeren zonder binding-leks.
3. Nieuw `ProtocolAudioService.kt`:
   - `Service` met `NotificationChannel` (low-importance/silent zodat meldingen geen nachtgeluid maken!) en permanente notificatie met huidige fase + actieknop **NOODSTOP** (via `PendingIntent` rechtstreeks vanaf lockscreen!).
   - Timing **exact conform Verwaerde et al. (1999), Tabel 1 & Tabel 2 (p. 110–111, p. 114)**:
     - `60 s` acclimatisatie (Stap 1, p. 114) → **`78 s` roepspoor 1 → `60 s` stilte 1 → `78 s` roepspoor 2 → `60 s` stilte 2 → `78 s` roepspoor 3 → `300 s` (5 min) naluisteren** = exact **654 s** sequentie (+ 60 s acclimatisatie = `ESTIMATED_STATION_DURATION_SECONDS = 714` in `ProtocolState.kt`).
     - Timer via coroutine op `Dispatchers.Default` / `SystemClock.elapsedRealtime()` (exact, geen drift).
   - **Audio (`MediaPlayer`) & ondersteuning voor het officiële 78s-roepspoor:**
     - Let op: het ingebouwde `R.raw.steenuil` duurt slechts **18 seconden**, terwijl het officiële Jean Roché / Verwaerde-roepspoor **78 seconden** duurt (`Alarm 0–28 s → Miauw 28–52 s → Ghuk 52–78 s`).
     - Controleer eerst of er een gebruikers-audiobestand aanwezig is in `Documents/Athena/sounds/` (via `AthenaStorage.folder(context, "sounds")` op `Dispatchers.IO`, bv. een `.mp3`/`.wav`/`.ogg` bestand); val anders automatisch terug op `R.raw.steenuil`.
     - Als het geladen bestand **70–85 s** lang is (het officiële 78s-spoor): zet `isLooping = false` en speel het per sessie exact 1× ononderbroken volledig af (zodat het `Ghuk`-slot nooit wordt afgekapt!). Als het korter is (zoals de 18s fallback): zet `isLooping = true` en speel door tot **78 seconden** bereikt zijn.
     - Initialiseer één enkele `MediaPlayer` met `AudioAttributes` (`USAGE_MEDIA`, `CONTENT_TYPE_SONIFICATION`) en **`prepareAsync()`** (nooit blokkerend op Main!).
     - Vraag vóór start `AudioFocusRequest` aan via `AudioManager.requestAudioFocus(...)` (`AUDIOFOCUS_GAIN_TRANSIENT`) en geef focus netjes terug bij pauze/stop (`abandonAudioFocusRequest`).
     - Controleer `AudioManager.getStreamVolume(STREAM_MUSIC)`: zet `isVolumeZeroWarning = true` als het volume 0 (of <15% van max) is, én zet `isVolumeTooHighHint = true` bij >90% (Juillard 1984, geciteerd op p. 111: té luid afspelen doet Steenuilen wegvluchten!).
     - Gebruik tussen sessies `pause()` + `seekTo(0)` (hergebruik dezelfde voorbereide `MediaPlayer` i.p.v. 3× heropenen) en bij natuurlijk einde van een geloopte sessie een korte fade-out (~250 ms) voordat `pause()` wordt aangeroepen.
   - **Acties die de service ondersteunt (via Intent actions of controller-methoden):**
     - `startProtocol(lat, lon, utmCode, quadrant)`: start acclimatisatie + foreground notification.
     - `emergencyStopAndPostListen(skippedPlayback: Boolean)`: stopt `MediaPlayer` **onmiddellijk (0 ms, zonder fade)**, berekent `lastTriggerPhase` (`SPONTANEOUS` bij acclimatisatie/overgeslagen, anders `SESSION_1..3` / `INTERVAL_1..2` / `POST_LISTEN`) + `lastLatencySeconds`, geeft een korte dubbele trilling, en **start onmiddellijk de 300 s (5 min) `POST_LISTEN`-fase**!
     - `abortForTawnyOwl()`: stopt `MediaPlayer` **onmiddellijk**, zet fase op `ABORTED_TAWNY_OWL` (geen verdere playback meer!) en beëindigt de foreground-audio veilig.
     - `finishEarly()` / `cancelProtocol()`: stopt audio, laat `AudioFocus` los, verwijdert notificatie en `stopSelf()`.
   - **Haptische feedback:** subtiele, stille `VibrationEffect.createOneShot` (bv. 60 ms bij faseovergang, 2× 50 ms bij einde naluisteren) — veilig met `VibratorManager` (API 31+) en `Vibrator` (API 26–30), zonder geluid.
4. `strings.xml`:
   - Voeg alle Nederlandstalige notificatie- en statusstrings voor `ProtocolAudioService` toe (geen hardcoded tekst in Kotlin).

WAAROM DIT MOET WIJZIGEN:
- Elimineert het `MEDIUM-HIGH` ANR/stall-risico van 3× synchrone `MediaPlayer.create()` op Main.
- Garandeert dat het 11-minuten protocol (en vooral het 5-minuten naluisteren) betrouwbaar doorloopt als het toestel in de jaszak zit of het scherm vergrendelt in het donker.
- Volgt de ethische kernregel van Verwaerde et al. (1999): direct stoppen bij Steenuil → 5 min naluisteren, en onmiddellijk afbreken bij Bosuil-predatierisico.

BEWAKING CORE-FUNCTIONALITEIT:
- `ProtocolFragment.kt` mag in deze stap nog ongewijzigd blijven bestaan (zodat de app direct compileert en werkt); de UI-koppeling naar `MapFragment` gebeurt in Prompt 2.3.
- Zorg dat `MediaPlayer` en `AudioFocus` gegarandeerd worden vrijgegeven in `onDestroy()` en bij fouten (`setOnErrorListener`), zodat er nooit achtergrondgeluid blijft doorspelen.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 2.3 — Geïntegreerde Protocol-overlay op `MapFragment`, Naluisteren, Afstandscirkels, Simultane Stippellijn (`A ---- B`) & Niet-blokkerend Weer

```text
TAAK — Athena Fase 2.3: Geïntegreerde Protocol-overlay op MapFragment, 5 min Naluisteren na noodstop, Afstandscirkels, Simultane stippellijn (A ---- B), Nulwaarnemingen & Niet-blokkerende Waarnemingsdialoog

CONTEXT:
Nu `StationVisitEntity` (Prompt 2.1) en `ProtocolAudioService` (Prompt 2.2) gereed zijn, integreren we de volledige veldprotocol-flow rechtstreeks OP `MapFragment` zodat de kaart nooit verdwijnt, het 5-minuten naluisteren direct na een noodstop doorloopt, nulwaarnemingen worden vastgelegd en het kwadrant op de kaart markeren, simultane waarnemingen met een stippellijn tussen de uilen (`A ---- B`) getoond worden, en YR.no-weer niet langer de UI blokkeert.

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/java/be/npmiddenkust/athena/ObservationEditorDialog.kt
- app/src/main/java/be/npmiddenkust/athena/ProtocolFragment.kt (uitfaseren/opruimen of `ESTIMATED_STATION_DURATION_SECONDS` verplaatsen naar `ProtocolState.kt` zodat `AssignedRouteActivity.kt` blijft werken)
- app/src/main/java/be/npmiddenkust/athena/AssignedRouteActivity.kt (indien constante verplaatst wordt)
- app/src/main/res/layout/fragment_map.xml
- Nieuw: app/src/main/res/layout/view_protocol_overlay.xml
- app/src/main/res/layout/fragment_protocol.xml (verwijderen indien `ProtocolFragment` uitgefaseerd wordt)
- app/src/main/res/values/colors.xml
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw `view_protocol_overlay.xml` + opname in `fragment_map.xml` (volledig in VT5 Glassmorph-stijl uit `GLASSMORPH-HUISSTIJL.md`):
   - Compacte, inklapbare glassmorph-kaart bovenaan de kaart (zichtbaar wanneer `ProtocolState.phase != IDLE`) met:
     - Prominente rode knop **NOODSTOP — Steenuil gehoord** (min. 52 dp hoog).
     - Secundaire waarschuwingsknop **Bosuil gehoord (Stop)** (oranje/rood outlined).
     - Grote monospace aftelklok + faselabel + subtiele reminder tijdens playback (beide officiële houdingen, p. 114): *"Draai luidspreker rustig 360° horizontaal OF houd recht omhoog boven het hoofd"*.
     - Waarschuwingsbanner bij `isVolumeZeroWarning` (*"Mediavolume staat uit of heel laag!"*), subtiele tip bij `isVolumeTooHighHint` (*"Let op: niet té luid afspelen — Steenuilen kunnen wegvluchten (Verwaerde 1999)"*), en subtiele tijdsmelding na 23:00 (*"Na 23u00 neemt de roepactiviteit af"*).
     - Compacte hulpknop (`?` in Glassmorph-stijl) die een korte veldgids toont met de 3 roepfasen van Tabel 1 (*Alarm / Miauw / Ghuk*), de 3 klassieke verwarringssoorten van p. 115 (**Kievit, Waterhoen, Meerkoet**) en de regel *"Noteer álle roepen met tijdstip; nooit al op het veld fusioneren"*.
     - Tijdens `ACCLIMATIZE`: knop **Reeds roepend** (slaat playback over, start direct 5 min naluisteren en prik-modus op kaart).
     - Tijdens `POST_LISTEN`: knop **+ Extra / simultane waarneming** en knop **Punt afronden**.
     - Tijdens `COMPLETED` (geen reactie): knop **Nulwaarneming opslaan & afronden** (of automatisch opslaan met duidelijke bevestigingstoast) + **Sluiten**.
2. `MapFragment.kt` & `MainActivity.kt` — Vloeiende 1-scherm protocolflow:
   - Tik op **Start protocol** (of na handmatig kiezen van afspeelpunt) start `ProtocolAudioService` direct en toont de protocol-overlay **op de levende kaart** (vervangt `MainActivity.openFieldProtocol()`). Vraag op Android 13+ (`Build.VERSION_CODES.TIRAMISU`) vriendelijk `POST_NOTIFICATIONS` indien nog niet verleend (zonder het protocol te blokkeren bij weigering).
   - **Fysieke noodstop:** Onderschep in `MainActivity.dispatchKeyEvent()` `KeyEvent.KEYCODE_VOLUME_DOWN` (en `KEYCODE_MEDIA_PLAY_PAUSE` / `KEYCODE_HEADSETHOOK` voor BT-knop) zolang `ProtocolAudioService` in een actieve fase (`ACCLIMATIZE`, `PLAYBACK_*`, `INTERVAL_*`) zit → triggert onmiddellijk de Noodstop!
   - **Flow na Noodstop / Reeds roepend (geen dubbele dialoog meer!):**
     1. Audio stopt direct en de 5-minuten `POST_LISTEN`-balk blijft boven de kaart aftellen.
     2. Kaart schakelt direct naar **uillocatie-prikmodus** met een nieuw lichtgewicht Canvas-overlay voor **afstandscirkels (100 m, 250 m, 500 m)** rond de standplaats én een duidelijke banner *"Tik waar de Steenuil roept (of gebruik Spraakinvoer)"*.
     3. Zodra de teller op de kaart tikt (of via spraak peilt), opent **eenmaal** de geüpgradede `ObservationEditorDialog` met vooraf ingevulde `triggerPhase`, `responseLatencySeconds`, richting, afstand en locatie.
     4. Na opslag blijft de 5-minuten naluistertimer zichtbaar zodat de teller desgewenst direct waarneming `B` (simultaan buurmannetje) kan prikken!
   - **Flow bij Bosuil (`ABORTED_TAWNY_OWL`) of Nulwaarneming (`COMPLETED` zonder waarneming):**
     - Slaat via `FieldSurveyVisitStore.recordStationVisit(...)` een `StationVisitEntity` op (met `NO_RESPONSE` of `ABORTED_TAWNY_OWL` + gecachete YR.no weer-snapshot).
     - Bij Bosuil: biedt direct 1-tap optie om de Bosuil ook als bijvangstwaarneming op de kaart te registreren.
     - Roept **ook bij nulwaarneming en Bosuil-stop** `updateNavigationAfterProtocol(...)` aan zodat *"Navigeer naar volgende standplaats"* direct doorschuift naar het volgende kwadrant!
   - **Visuele kaartverbeteringen (conform Figuur 3 p. 112 & Bijlage 1 p. 116):**
     - Kleur kwadranten/standplaatsen die vanavond (`SurveyNightClock`) zijn afgewerkt op de kaart (groen = waarneming, blauwgrijs/cyaan vinkje = nulwaarneming afgerond, rood = nog te bezoeken) en toon per actief 1×1 km UTM-hok live `X/4 kwadranten vanavond afgewerkt` (met zachte waarschuwing als een teller een onafgewerkt km-hok verlaat — p. 113: één km-hok steeds op éénzelfde avond afwerken!).
     - **Exacte nummering & soortcodes (p. 114 & Bijlage 1 p. 116):** toon afspeelpunten met hun **nummer (`1..16`)**, Steenuil-waarnemingen met hun **letter (`A`, `B`, `C`)**, en bijkomende uilensoorten als **omcirkelde letter: `(B)` Bosuil, `(R)` Ransuil** (en `(K)` Kerkuil).
     - **Simultane stippellijn (`A ---- B`):** Teken in `ObservationConnectionsOverlay` de richtingspijl *standplaats → uil* altijd als volle lijn met pijlpunt, en teken een **duidelijke opvallende streepjeslijn tussen waarnemingen met dezelfde niet-lege `simultaneousGroupId`**.
     - **Overzichtmodus (`chipOverview`) — optionele laag "100 m fusie-cirkels" (p. 114):** voeg een toggle-chip toe die rond elke waarneming een transparante 100 m-straal tekent als visuele interpretatiehulp achteraf (zonder ruwe velddata samen te voegen!).
   - **Route-groepering per UTM-hok in `AssignedRouteActivity.kt`:**
     - Voeg een optionele toggle **"Per UTM-hok groeperen"** toe zodat de route eerst alle 4 kwadranten van een 1×1 km hok aaneengesloten afwerkt voordat het volgende hok start (conform p. 113: voorkomt halve km-hokken als het weer omslaat!).
3. `ObservationEditorDialog.kt`:
   - **Verwijder `ProgressDialogHelper.show(...)` voor YR.no-weer!** Haal het weer volledig **niet-blokkerend** op de achtergrond op via `WeatherService.fetchSuspend(...)` (gebruikt de 30-minuten cache uit Prompt 0.2) en toon een subtiele inline statusregel + **Beaufort-waarschuwing** (in `vt5_orange`) als `!weather.isSuitableForOwlSurvey`.
   - Voeg snelle 1-tap `ChipGroup`s (VT5-stijl) toe voor:
     - **Soort:** *Steenuil* (standaard), *Bosuil*, *Kerkuil*, *Ransuil*, *Velduil*, *Andere* (tekstveld alleen nodig bij *Andere*).
     - **Roeptype / gedrag (conform Tabel 1, p. 110):** *Ghuk / Territoriumroep (♂)*, *Miauw*, *Alarm*, *Duet / paar (♂+♀)*, *Zicht*.
     - **Aantal individuen:** `1`, `2`, `3+`.
     - **Optioneel Bijlage 1-context:** vinkje *Sterk wisselend weer*, optionele tag *Geluidsbelemmering* (*bebouwing / bos / houtkant / reliëf*, p. 115) bij nulwaarnemingen, en invulvelden voor *Medewaarnemers* & *Lokale coördinator (LOC)* in instellingen/ronde.
     - **Simultaan koppelen:** Wanneer er al eerdere waarnemingen van dezelfde nacht/bezoek zijn (`recentVisitObservations`), toon chips *"Simultaan met [A]"*, *"Simultaan met [B]"* die beide waarnemingen dezelfde `simultaneousGroupId` geven (en ook bij de gekoppelde waarneming `simultaneous = true` + `simultaneousGroupId` atomair in Room bijwerken!).

WAAROM DIT MOET WIJZIGEN:
- Reduceert de registratie bij een roepende uil van 5–6 frictiestappen + 2 blocking spinners + kaartreset naar een razendsnelle, directe kaartflow (**Noodstop → 1 tik op kaart binnen afstandsringen → Opslaan**), terwijl de wettelijk/wetenschappelijk voorgeschreven **5 minuten naluisteren** gewoon blijft doorlopen.
- Maakt simultane territoriumafbakening (`A ---- B`), nulwaarnemingen en Bosuil-bescherming volledig conform Verwaerde et al. (1999).

BEWAKING CORE-FUNCTIONALITEIT:
- Handmatig tikken op de kaart buiten het protocol (`showManualObservationDialog`), bewerken/verwijderen via `ObservationsFragment`, overzichtmodus (`chipOverview`) en `ProjectDataJsonStore.syncAsync` blijven allemaal foutloos werken.
- Verplaats `ESTIMATED_STATION_DURATION_SECONDS` naar `ProtocolState.kt` voordat `ProtocolFragment.kt` wordt verwijderd zodat `AssignedRouteActivity.kt` probleemloos compileert.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

## Fase 3 — Maximale Veldefficiëntie in het Donker, Offline Kaarten & Export

### Prompt 3.1 — Roodlicht-nachtzichtmodus & automatische schemeringsstand

```text
TAAK — Athena Fase 3.1: Roodlicht-nachtzichtmodus & automatische avond-/nachtstand op kaart en navigatie

CONTEXT:
`MapFragment.kt` start momenteel altijd in Dagweergave (`isDayMode = true`) met een heldere topografische kaart; `NavigationActivity.kt` en `AssignedRouteActivity.kt` gebruiken altijd de lichte `openTopoMap`. Fel wit en cyaan/blauw licht breekt in het donker binnen enkele seconden het scotopisch nachtzicht (rhodopsine) af, waarvan het herstel 20–30 minuten duurt.

BETROKKEN BESTANDEN:
- Nieuw: app/src/main/java/be/npmiddenkust/athena/NightVisionHelper.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/java/be/npmiddenkust/athena/NavigationActivity.kt
- app/src/main/java/be/npmiddenkust/athena/AssignedRouteActivity.kt
- app/src/main/res/layout/fragment_map.xml
- app/src/main/res/layout/activity_navigation.xml
- app/src/main/res/values/colors.xml
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw `NightVisionHelper.kt`:
   - Sla gebruikersvoorkeur voor kaartmodus (`DAY`, `DARK`, `RED_LIGHT`) op in `SharedPreferences` (`athena_night_vision`, asynchroon `apply()`).
   - Bepaal een slimme standaard wanneer de gebruiker nog niet handmatig gewisseld heeft tijdens de huidige sessie: tussen 17:00 en 07:00 (of eenvoudige zonshoogte-/schemeringsschatting voor België ~51°N) automatisch starten in `DARK` (nachtweergave) i.p.v. `DAY`.
   - Lever een **roodlicht `ColorMatrixColorFilter`** voor `TilesOverlay` (geïnverteerde donkere tegels omgezet naar dieprode luminantie: enkel roodkanaal actief, groen = 0, blauw = 0, gereduceerde helderheid zodat het oog donkergeadapteerd blijft!).
   - Voorzie een helper `applyWindowNightDimming(window: Window, redLightEnabled: Boolean)` die in roodlicht-modus een subtiele, veilige schermdimming instelt (`screenBrightness = 0.12f` met herstel naar `BRIGHTNESS_OVERRIDE_NONE` bij uitschakelen of `onPause`) plus een optionele zachte rode scrim-view (`clickable = false`, `focusable = false`) over de root-layout.
2. `fragment_map.xml` & `MapFragment.kt`:
   - Voeg een extra filterchip **Roodlicht** (`chip_red_light`, VT5-stijl) toe naast `chip_day_mode` en `chip_satellite`.
   - Start niet langer hardcoded met `isDayMode = true`, maar laad de standaard uit `NightVisionHelper`.
   - Pas in `applyMapTheme()` het roodlicht-filter toe op de kaarttegels, pas het UTM-grid en de labels aan naar goed leesbaar donkerrood/amber contrast in roodlicht-modus, en activeer `NightVisionHelper.applyWindowNightDimming(...)`.
3. `NavigationActivity.kt` & `activity_navigation.xml` (+ `AssignedRouteActivity.kt`):
   - Pas het actieve nacht-/roodlicht-thema uit `NightVisionHelper` ook toe op `navigation_map` (en voeg een kleine toggle-knop/chip voor Roodlicht toe op `NavigationActivity`) zodat de overgang tussen kaart en fiets-/autonavigatie in het donker geen verblindende lichtflits geeft.

WAAROM DIT MOET WIJZIGEN:
- Behoud van nachtzicht is bij nachtroofvogelonderzoek cruciaal om aanvliegende Steenuilen (zichtwaarnemingen) op te merken én om veilig te fietsen/stappen langs donkere polderwegen.

BEWAKING CORE-FUNCTIONALITEIT:
- Overdag blijft de VT5 Glassmorph-huisstijl (`GLASSMORPH-HUISSTIJL.md`) met topografische dagkaart en satellietbeelden volledig behouden.
- Schermhelderheid wordt bij het verlaten van het scherm of uitschakelen van Roodlicht altijd teruggezet naar systeemstandaard (`BRIGHTNESS_OVERRIDE_NONE`).

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 3.2 — Kompas-freeze bij spraakinvoer & robuuste Nederlandstalige ASR-parser

```text
TAAK — Athena Fase 3.2: Kompaspeiling bevriezen bij start spraakinvoer & robuuste NL spraakparser

CONTEXT:
In `MapFragment.kt` zitten twee grote veldproblemen bij spraakinvoer:
1. `placeTargetMarker()` gebruikt `currentHeading` pas op het moment dat `SpeechRecognizer.onResults()` binnenkomt — 1 tot 3 seconden NADAT de teller klaar is met spreken en zijn telefoon alweer naar beneden gedraaid heeft → systematische richtingsfout!
2. `handleVoiceCommand()` gebruikt een rigide regex die faalt bij Nederlandse telwoorden (*"tachtig"*, *"honderdvijftig"*), ontbrekend woord *"op"* (*"Steenuil 120 meter"*), windrichtingen of soortvarianten, en gooit dan de hele herkenning weg.

BETROKKEN BESTANDEN:
- Nieuw: app/src/main/java/be/npmiddenkust/athena/VoiceObservationParser.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw `VoiceObservationParser.kt`:
   - Maak `data class ParsedVoiceObservation(val species: String, val distanceMeters: Double?, val explicitBearingDegrees: Double?, val behaviorHint: String?, val isSimultaneousHint: Boolean, val rawTranscript: String)`.
   - Ondersteun flexibele Nederlandse velduitspraken:
     - Soortherkenning + correctie van typische NL ASR-fouten: *Steenuil* (ook *"steen uil"*), *Bosuil* (*"bos uil"*), *Kerkuil* (*"kerk uil"*), *Ransuil*, *Velduil*, *Oehoe* — val terug op *"Steenuil"* als enkel een afstand wordt gezegd tijdens een steenuilronde.
     - Afstand met óf zonder het woord `"op"`, zowel cijfers (`"80"`, `"150 m"`, `"200 meter"`) als **Nederlandse telwoorden** (`twintig` t/m `vijfhonderd`, samengestelde getallen zoals `"honderd twintig"`, `"honderdvijftig"`, `"tachtig"`, `"tweehonderd"`).
     - Optionele uitgesproken windrichting (`noord`, `noordoost`, `oost`, `zuidoost`, `zuid`, `zuidwest`, `west`, `noordwest` → 0°..315°) als alternatief voor kompaspeiling.
     - Optionele gedragshints (`"simultaan"`, `"paar"`, `"duet"`, `"alarm"`, `"zicht"`, `"gezien"`).
   - Geef zelfs bij gedeeltelijke herkenning (bv. wel soort/notitie, geen afstand) een bruikbaar resultaat terug zodat de dialoog geopend kan worden met de herkende tekst in `notes` i.p.v. alles weg te gooien.
2. `MapFragment.kt`:
   - Voeg `private var frozenVoiceHeading: Float? = null` toe.
   - Leg `frozenVoiceHeading = currentHeading` vast in `onReadyForSpeech()` (en update éénmalig bij `onBeginningOfSpeech()` zolang de teller het toestel nog gericht houdt) met een subtiele korte trilpuls zodat de teller voelt dat de richting gelockt is!
   - Gebruik in `placeTargetMarker()` `parsed.explicitBearingDegrees ?: frozenVoiceHeading?.toDouble() ?: currentHeading.toDouble()` en reset `frozenVoiceHeading = null` na verwerking of `onError`.
   - Voeg `putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)` toe aan het `SpeechRecognizer`-intent zodat on-device NL spraakherkenning voorrang krijgt bij zwak of afwezig mobiel bereik in polders.
   - Wanneer spraakinvoer wordt gestart tijdens actief `ProtocolAudioService` (bv. in `POST_LISTEN` of als `Reeds roepend`), koppel automatisch de actieve standplaats, `triggerPhase` en `responseLatencySeconds` aan het waarnemingsontwerp!
3. `strings.xml`:
   - Actualiseer `map_voice_help_body` en `map_voice_not_understood` zodat de nieuwe soepelere voorbeelden (*"Steenuil 80 meter"*, *"Bosuil op 150 meter"*, *"Steenuil noordoost 200 meter"*) en de kompas-lock uitgelegd worden.

WAAROM DIT MOET WIJZIGEN:
- Bevriezen van het kompas op het moment van richten voorkomt grote hoekfouten (vaak 30°–120°!) op de territoriumkaart.
- Robuuste NL-parsing + offline voorkeur maakt hands-free noteren in het donker met koude handen echt betrouwbaar.

BEWAKING CORE-FUNCTIONALITEIT:
- Bestaande uitspraak `"Steenuil op 200 meter"` moet nog steeds exact werken en direct het punt op de kaart uitzetten via `destinationPoint`.
- Microfoonpermissie (`RECORD_AUDIO`), `AsrChipState`-kleuren en opruimen van `recognizer?.destroy()` in `onDestroyView()` blijven ongewijzigd intact.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 3.3 — Naadloze brug `NavigationActivity` ↔ Veldprotocol bij aankomst op standplaats

```text
TAAK — Athena Fase 3.3: Naadloze overgang van NavigationActivity naar het Veldprotocol bij aankomst op standplaats

CONTEXT:
In `NavigationActivity.kt` (regels 427–452) verhoogt `arriveAtTarget()` bij aankomst binnen 30 m van een standplaats onmiddellijk `currentTargetIndex++` en begint meteen de route naar de VOLGENDE standplaats te berekenen. De teller moet nu handmatig navigatie stoppen, teruggaan naar de kaart en daar het protocol opstarten — terwijl de navigatievoortgang het huidige punt al heeft overgeslagen!

BETROKKEN BESTANDEN:
- app/src/main/java/be/npmiddenkust/athena/NavigationActivity.kt
- app/src/main/res/layout/activity_navigation.xml
- app/src/main/java/be/npmiddenkust/athena/MainActivity.kt
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. `activity_navigation.xml`:
   - Voeg in het onderste actiepaneel (boven `stop_navigation`, standaard `visibility="gone"`, volledig in VT5 Glassmorph-stijl) twee duidelijke knoppen toe die verschijnen bij aankomst op een standplaats:
     - `btn_start_station_protocol` (`Widget.VT5.Button.Primary`, min. 52 dp): **"Start protocol op deze standplaats"**
     - `btn_skip_to_next_station` (`Widget.VT5.Button.Outlined`): **"Sla over → volgende standplaats"**
2. `NavigationActivity.kt`:
   - Voeg een state `private var awaitingProtocolAtTarget = false` toe.
   - In `arriveAtTarget(location)`:
     - Als het bereikte punt **Thuis** is (`isHome`): behoud het huidige voltooiingsgedrag (*"Terug bij Thuis. De route is voltooid."* + `currentTargetIndex++` + `persistNavigationProgress()`).
     - Als het bereikte punt een **standplaats** is:
       - Spreek *"Standplaats bereikt. Klaar om het protocol te starten."* uit.
       - Zet `awaitingProtocolAtTarget = true`, verhoog `currentTargetIndex` nog **NIET** (dat doet `MapFragment` pas zodra het protocol op deze standplaats is afgerond met waarneming of nulwaarneming!).
       - Verwijder de huidige `routeOverlay`, toon `btn_start_station_protocol` en `btn_skip_to_next_station` en update `navigationInstruction` / `navigationStatus` duidelijk.
       - Negeer tijdens `awaitingProtocolAtTarget == true` off-route-herberekeningen in `onLocationChanged()`.
   - Klik op `btn_start_station_protocol`:
     - Open `MainActivity` (`FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP`) met extras (`EXTRA_START_PROTOCOL_LAT`, `EXTRA_START_PROTOCOL_LON`, `EXTRA_START_PROTOCOL_LABEL`) en `finish()` `NavigationActivity`.
   - Klik op `btn_skip_to_next_station`:
     - Reset `awaitingProtocolAtTarget = false`, verberg beide aankomstknoppen, verhoog `currentTargetIndex++`, roep `persistNavigationProgress()` aan en bereken de volgende etappe (of voltooi indien laatste punt).
3. `MainActivity.kt` & `MapFragment.kt`:
   - Verwerk de nieuwe intent-extras in `MainActivity.onCreate()` én `onNewIntent()` (aangezien `SINGLE_TOP` gebruikt wordt!): zorg dat het kaarttabblad actief is en geef het startverzoek door aan `MapFragment` zodat de kaart centreert op de bereikte standplaats en het protocol direct start (via `ProtocolAudioService`).
4. `strings.xml`:
   - Voeg de nieuwe knoptitels en spraakmelding toe.

WAAROM DIT MOET WIJZIGEN:
- Sluit de fysieke cirkel van een veldtocht (**Route → Navigatie → Aankomst → 1-tap Protocol → Waarneming/Nulwaarneming → 1-tap Navigeer naar volgende standplaats → … → Thuis**).
- Voorkomt dat standplaatsen per ongeluk worden overgeslagen in `NavigationRoutePlan` voordat het protocol is uitgevoerd.

BEWAKING CORE-FUNCTIONALITEIT:
- Handmatig starten van navigatie vanaf `AssignedRouteActivity` of hervatten via `btn_navigate_next` op `MapFragment` blijft ongewijzigd werken.
- Bestaande `onBackPressed` / `stop_navigation` sluit `NavigationActivity` nog steeds netjes af zonder voortgang te corrumperen.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```

---

### Prompt 3.4 — Offline kaarttegels pre-cachen, offline navigatie-etappes & wetenschappelijke CSV/GeoJSON-export

```text
TAAK — Athena Fase 3.4: Offline kaarttegels voorbereiden, offline navigatie-fallback & wetenschappelijke CSV/GeoJSON-export

CONTEXT:
In landelijke Vlaamse polders valt 4G/5G-bereik 's nachts vaak weg:
1. `osmdroid` heeft momenteel geen geconfigureerde tile-cache en geen mogelijkheid om kaarttegels van de geselecteerde UTM-hokken thuis op Wi-Fi vooraf te downloaden; bij geen bereik blijven OpenTopoMap/Esri grijs.
2. `NavigationActivity` faalt volledig als OSRM bij vertrek naar een volgend punt niet bereikbaar is, hoewel de volledige route al in `AssignedRouteActivity` berekend is.
3. Veldornithologen en coördinatoren van Natuurpunt / Steenuilenwerkgroep werken met CSV (Excel / R / Waarnemingen.be) en GeoJSON (QGIS), inclusief nulwaarnemingen en simultane lijnen — nu bestaat enkel een eigen JSON-structuur.

BETROKKEN BESTANDEN:
- Nieuw: app/src/main/java/be/npmiddenkust/athena/OfflineMapCacheManager.kt
- Nieuw: app/src/main/java/be/npmiddenkust/athena/SurveyExportManager.kt
- app/src/main/java/be/npmiddenkust/athena/AssignedRouteActivity.kt
- app/src/main/res/layout/activity_assigned_route.xml
- app/src/main/java/be/npmiddenkust/athena/MapFragment.kt
- app/src/main/java/be/npmiddenkust/athena/NavigationActivity.kt
- app/src/main/java/be/npmiddenkust/athena/ObservationsFragment.kt
- app/src/main/res/layout/fragment_observations.xml
- app/src/main/java/be/npmiddenkust/athena/AthenaStorage.kt
- app/src/main/res/values/strings.xml

WAT ER MOET WIJZIGEN:
1. Nieuw `OfflineMapCacheManager.kt`:
   - Configureer `org.osmdroid.config.Configuration.getInstance()` éénmalig (off-main / veilig geïnitialiseerd): stel `osmdroidBasePath` en `osmdroidTileCache` in binnen `appContext.cacheDir/osmdroid`, vergroot `tileFileSystemCacheMaxBytes` naar 250 MB en verleng `expirationOverrideDuration` (bv. 30 dagen) zodat gedownloade topografische/satelliettegels offline beschikbaar blijven.
   - Bied een `suspend fun downloadTilesForBlocks(context: Context, mapView: MapView, blocks: List<AssignedBlockGeometry>, zoomMin: Int = 13, zoomMax: Int = 16, onProgress: (Int, Int) -> Unit)` (via osmdroid `CacheManager` of nette batch-download via `AthenaHttpClient` naar de osmdroid-cache met redelijke rate-limiting en annuleerbaarheid) voor de geselecteerde UTM-hokken + 500 m marge.
   - Sla tevens de in `AssignedRouteActivity` berekende volledige routepolylijn (`route.points`) lokaal op in `appContext.filesDir/cached_route_polyline.json` zodat `NavigationActivity` bij uitval van internet/OSRM een directe **offline fallback-lijn + kompas/hemelsbrede afstandsbegeleiding** kan tonen i.p.v. vast te lopen op *"Navigatieroute ophalen mislukt"*!
2. `AssignedRouteActivity.kt` & `activity_assigned_route.xml`:
   - Voeg een knop **Kaart offline opslaan** (`btn_cache_offline_map`, `Widget.VT5.Button.Outlined`) toe waarmee de teller thuis op Wi-Fi met één tik de kaarttegels voor de geselecteerde UTM-hokken (zoom 13–16) kan pre-cachen, met annuleerbare voortgangsstatus.
   - Roep `OfflineMapCacheManager.configure(applicationContext)` aan op `Dispatchers.IO` bij start van `MapFragment`, `AssignedRouteActivity` en `NavigationActivity`.
3. `NavigationActivity.kt`:
   - Wanneer `OsrmRouteService.calculateNavigationLeg()` faalt door gebrek aan internet, val automatisch terug op een offline begeleidingsmodus (toont de gecachete routelijn of directe richtingslijn naar de standplaats + live resterende afstand + aankomstdetectie binnen 30 m), met een duidelijke niet-blokkerende melding *"Offline modus — directe begeleiding naar standplaats"*.
4. Nieuw `SurveyExportManager.kt` + exportknoppen in `ObservationsFragment.kt` / `fragment_observations.xml`:
   - Exporteer op `Dispatchers.IO` naar `Documents/Athena/exports/` (via `AthenaStorage.folder(context, "exports")`, met fallback naar Android `CreateDocument` / Share-sheet als SAF nog niet gekoppeld is):
     - **`athena-waarnemingen-YYYYMMDD-HHmm.csv`** (UTF-8 met BOM voor foutloze Excel-opening, `;`-gescheiden): bevat zowel alle **waarnemingen** als alle **nulwaarnemingen (`station_visits` met `NO_RESPONSE` / `ABORTED_TAWNY_OWL`)**, met alle Bijlage 1- en protocolkolommen: `record_type`, `nachtdatum`, `tijdstip`, `ronde`, `utm_hok`, `kwadrant`, `afspeelpunt_nr`, `offset_centrum_m`, `standplaats_lat`, `standplaats_lon`, `waarneming_code`, `soort`, `aantal`, `roeptype`, `reactiefase`, `latentie_sec`, `simultaan`, `simultaan_groep`, `richting_graden`, `afstand_m`, `uil_lat`, `uil_lon`, `temperatuur_c`, `neerslag`, `bewolking`, `wind`, `wind_beaufort`, `maan`, `sterk_wisselend_weer`, `geluidsbelemmering`, `medewaarnemers`, `loc_coordinator`, `opmerkingen`.
     - **`athena-kaart-YYYYMMDD-HHmm.geojson`** (RFC 7946 `FeatureCollection` in WGS84):
       - `Point`-features voor bezochte standplaatsen (incl. `outcome = NO_RESPONSE` / `OBSERVATION`)
       - `Point`-features voor elke waargenomen uil (met alle eigenschappen)
       - `LineString`-features voor elke richtingspijl (`type = "bearing_arrow"`: standplaats → uil)
       - `LineString`-features voor elk paar simultane waarnemingen met gelijke `simultaneousGroupId` (`type = "simultaneous_link"`: uil A ↔ uil B).
   - Voeg bovenaan `ObservationsFragment` twee compacte glassmorph-exportknoppen toe (**Export CSV** en **Export GeoJSON**) met duidelijke feedback na export.
5. `strings.xml`:
   - Voeg alle nieuwe Nederlandstalige labels, fout- en succesmeldingen toe.

WAAROM DIT MOET WIJZIGEN:
- Maakt Athena 100% inzetbaar in polder- en bosgebieden zonder mobiel datanetwerk (zowel kaart als navigatie).
- Levert direct publiceerbare, wetenschappelijk complete datasets (incl. nulwaarnemingen en simultane lijnen) op voor Natuurpunt, de Vlaamse Steenuilenwerkgroep, Waarnemingen.be en QGIS.

BEWAKING CORE-FUNCTIONALITEIT:
- Online kaarttegels (OpenTopoMap, Mapnik nacht, Esri satelliet) en online OSRM turn-by-turn navigatie blijven de primaire modus zodra er bereik is.
- Bestaande `ProjectDataJsonStore` (`Documents/Athena/results/athena-project-data.json`) blijft ongewijzigd doorwerken naast de nieuwe exportfuncties in `exports/`.

VERPLICHTE BOUW- & TESTREGEL:
- Bouw of schrijf UITDRUKKELIJK GEEN unit-tests of instrumented tests (raak `app/src/test` en `app/src/androidTest` niet aan en draai geen test-taken).
- Draai NA succesvolle integratie verplicht `:app:assembleDebug` en los eventuele fouten op tot de build volledig slaagt.
```
