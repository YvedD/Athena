# Athena — Veldornithologische & Technische Performance-Audit + Stappenplan

**Datum:** 26 december 2026  
**Scope:** Volledige codebase-audit van de huidige live implementatie (32 Kotlin/Java-bronbestanden, Room-schema v3, AndroidManifest, XML-layouts, Gradle-configuratie).  
**Opmerking:** `docs/STEENUIL-VELDPROTOCOL-IMPLEMENTATIEPLAN.md` is als verouderd buiten beschouwing gelaten; elke bevinding in dit document is 100% gebaseerd op de actuele broncode.  
**Wetenschappelijk referentiekader:** Verwaerde, J., Van Nieuwenhuyse, D., Nollet, F., & Bracquené, J. (1999). *Standaardprotocol voor het inventariseren van Steenuilen Athene noctua Scop. (Strigidae) in de West-Europese Laagvlakte.* Oriolus 65(3): 109–116 — **volledig geverifieerd aan de hand van de originele PDF** (`docs/Protocol-1999-Verwaerde-et-al.-1999.-A-standardized-method-for-the-census-of-Little-Owls-in-w.-European-lowlands.-Oriolus.pdf`, incl. Tabel 1, Tabel 2, Fig. 1–3 en Bijlage 1).

---

## 1. Managementsamenvatting

Athena heeft reeds een sterke functionele kern voor Steenuilinventarisatie in Vlaanderen: Belgische 1×1 km UTM/MGRS-hokken met 500×500 m kwadranten, OSRM-fiets-/autoroutering tussen standplaatsen vanaf Thuis, gesproken turn-by-turn navigatie, een Room-database met migraties, een YR.no-weerkoppeling, spraakgestuurde kompaspeiling en SAF JSON-synchronisatie.

Tijdens nachtelijk veldonderzoek volgens **Verwaerde et al. (1999)** ondermijnen echter enkele **kritieke knelpunten in de app-flow** de wetenschappelijke datakwaliteit én het bedieningsgemak in het donker. Tegelijk bevatten verschillende schermen **main-thread I/O, overmatige herberekeningen, dubbele kaart-/sensorinitialisaties en versnipperde threading**, waardoor de app trager reageert dan nodig en onnodig batterij verbruikt tijdens meerurige nachttochten.

### Overzicht van bevindingen naar prioriteit

| Prioriteit | Domein | Bevinding | Impact |
|---|---|---|---|
| **P0 — Kritiek** | Veldprotocol | **Nulwaarnemingen** (bezocht telpunt zonder reactie) worden niet opgeslagen en schuiven de navigatieroute niet door | Verstoort *occupancy*/dekkingsgraad-analyse en breekt de route-flow |
| **P0 — Kritiek** | Veldprotocol | **Middernacht-datumgrens**: waarnemingen vóór en na 00:00 in hetzelfde UTM-hok worden gesplitst in twee verschillende telrondes | Corrumpeert rondenummering (Ronde 1 → Ronde 2 op dezelfde nacht) |
| **P0 — Kritiek** | Veldprotocol | **Geen 5 min naluisteren na noodstop/reactie** (`btnPostListen` is dode code) & geen simultane koppeling *tussen* twee mannetjes | Mist buurmannetjes; stippellijn staat nu foutief op waarnemer→uil i.p.v. uil↔uil |
| **P0 — Kritiek** | ANR / I/O | **Synchrone SAF `DocumentFile`-operaties op de Main Thread** (`MainActivity.onCreate` → `AthenaStorage.ensureStructure`: 12–20+ Binder IPC-calls) | Hoog ANR-risico en trage koude start |
| **P1 — Hoog** | Veldprotocol | **Nachtzicht & ergonomie**: dagkaart standaard aan, fel wit/cyaan licht, 1,8 s geforceerde splash, blokkerende YR.no-spinner (tot 20 s), 5–6 taps per waarneming | Verblindt donkeradaptatie (20–30 min herstel); verliest kostbare seconden bij roepende uil |
| **P1 — Hoog** | Veldprotocol | **Audio & Ethiek**: `MediaPlayer.create()` synchroon op Main (3×), geen AudioFocus/volumecheck, protocol stopt bij scherm-uit (`onStop`), geen Bosuil-noodstop, geen fysieke knop | Geluidsproblemen via BT-speaker; predatierisico voor Steenuil bij Bosuil |
| **P1 — Hoog** | Veldprotocol | **Spraakpeiling bevriest kompas te laat** (bij `onResults` i.p.v. start spraak) + kwetsbare regex (`"op"`) | Systematische richtingsfout (peilfout) zodra toestel na spreken wordt bewogen |
| **P1 — Hoog** | Performance | **Kaart- & sensorhotspots**: `drawUtmGridAround` (tot 15.000 projecties op Main, 3× bij start), `GeomagneticField` 30–60×/s op Main, sensor & GPS blijven draaien in `onPause`, `MapFragment` wordt vernietigd bij elk protocol | Jank, oververhitting en hoog batterijverbruik in het veld |
| **P1 — Hoog** | Bug / Nav | **Valse "van route afgeweken"-herberekeningen** in `NavigationActivity` (afstand tot hoekpunten i.p.v. lijnsegmenten) + direct doorspringen bij aankomst | Onnodige OSRM-calls op rechte polderwegen; geen directe start van protocol |
| **P2 — Medium** | Data / I/O | **3× full-table scan + MGRS-conversie** per opgeslagen waarneming (`FieldSurveyVisitStore`), ongedebouncede volledige SAF JSON-exports, 3 losse Executors + 2 OkHttpClients + `HttpURLConnection`, `UserProfileStore` JSON-parsing op Main | Schaalbaarheidsverlies, I/O-contentie, overtreding met.no caching-beleid |
| **P2 — Medium** | Veldprotocol | **Weerslimieten (Beaufort)**, ontbrekende reactiefase/latentietijd & roeptype (♂ zang vs. paar/duet), geen offline kaarttegels-cache, geen CSV/GeoJSON/Waarnemingen.be-export | Beperkt wetenschappelijke bruikbaarheid en werking zonder mobiel bereik |
| **P3 — Laag** | Onderhoud | Dode code (`SessionsFragment` met `fd.sync()` op Main, hardcoded `2027`, dubbele `satelliteTileSource`), `exportSchema = false`, `ObservationsFragment` `ScrollView` i.p.v. `RecyclerView`, `StartActivity` `Thread.sleep(800)` + `Process.killProcess` | Technische schuld en onderhoudsrisico |

---

## 2. Deel 1 — Veldornithologische Audit (Verwaerde et al., 1999) & Veldwerk-flow

### 2.1 Nulwaarnemingen (negatieve standplaatsen) & dekkingsgraad (P0)
* **Wetenschappelijke context:** In Verwaerde et al. (1999) is een volledig afgewerkt telpunt zonder reactie (1 min acclimatisatie + playback-cyclus + 5 min naluisteren) een volwaardige **nulwaarneming**. Zonder onderscheid tussen *"niet geteld"* en *"geteld, 0 Steenuilen"* zijn dichtheidsberekeningen per km² en detectiekansen (*occupancy modelling*) methodologisch ongeldig.
* **Huidige code (`ProtocolFragment.kt` L195–L208, `MapFragment.kt` L698, L726):**
  * Wanneer alle protocolfasen zonder reactie eindigen, toont `ProtocolFragment` enkel *"Protocol voltooid"*. Er wordt **geen** bezoek of standplaats in Room opgeslagen.
  * `MapFragment.updateNavigationAfterProtocol()` wordt uitsluitend aangeroepen na het opslaan van een *positieve* waarneming (L698). Na een leeg telpunt blijft *"Navigeer naar volgende standplaats"* dus vastzitten op de standplaats waar de teller net stond!
  * Op de kaart is niet zichtbaar welke van de 4 kwadranten van een toegewezen UTM-hok in de lopende ronde al zijn afgewerkt.
* **Verbetering:**
  * Registreer **elk** afgerond telpunt (met resultaat `OBSERVATION`, `NO_RESPONSE`, `ABORTED_TAWNY_OWL`, of `ABORTED_WEATHER`) als `SurveyStationVisit` (of `FieldSurveyVisit` + `StationVisit`) met exacte start-/eindtijd, gebruikte playback-duur en weersomstandigheden.
  * Werk `advanceNavigationAfterProtocol()` ook bij na een **nulwaarneming**, en kleur bezochte kwadranten/standplaatsen op de kaart (bijv. groen = waarneming, grijs/blauw vinkje = nulwaarneming afgerond, rood = nog te bezoeken).

### 2.2 Middernacht-grens bij nachtelijke inventarisaties (P0)
* **Wetenschappelijke context:** Steenuil- en nachtroofvogelinventarisaties starten ca. 30 min na zonsondergang en lopen regelmatig door tot na middernacht (21:00–02:00). Een doorlopende nachtelijke teltocht is wetenschappelijk **één enkele telronde**.
* **Huidige code (`MapFragment.kt` L587, L811; `FieldSurveyVisitStore.kt` L30, L104):**
  * `surveyDate` wordt afgeleid via `SimpleDateFormat("yyyy-MM-dd")` op de ruwe kloktijd.
  * **Gevolg:** Kwadrant 2 van UTM `DS9876` om **23:50** krijgt datum `D` (Ronde 1). Kwadrant 3 van hetzelfde hok om **00:08** krijgt datum `D+1` en wordt door `FieldSurveyRoundPolicy.roundForDate()` automatisch gepromoveerd naar **Ronde 2**! Bij het 3e nachtbezoek loopt de 3-rondes-limiet vast met een `IllegalStateException`.
* **Verbetering:**
  * Introduceer een centrale helper `SurveyNightClock.surveyNightDate(epochMillis)` met een **veld-dagwissel op 12:00 lokale tijd** (tijdstippen vóór 12:00 's middags behoren tot de inventarisatienacht van de voorgaande kalenderdag). Voeg unit-tests toe rond 23:59 → 00:01 en zomertijdovergang (laatste zondag van maart — midden in het Steenuilseizoen!).

### 2.3 Noodstop, 5 minuten naluisteren en simultane territoria (P0)
* **Wetenschappelijke context (Verwaerde et al., 1999):**
  1. Bij de eerste reactie stopt men de geluidsbron **onmiddellijk** (geen onnodige verstoring en minimale aantrekking van predatoren).
  2. Daarna volgt **5 minuten naluisteren** om bijkomende, **simultaan roepende buurmannetjes** vast te stellen — simultane waarnemingen zijn het gouden bewijs voor het scheiden van aangrenzende territoria.
  3. Op de veldkaart wordt per waarneming een pijl getekend vanaf de standplaats naar de vermoedelijke locatie van de uil, én een **stippellijn tussen de twee simultaan roepende uilen** (`A ---- B`).
* **Huidige code:**
  * `ProtocolFragment.kt` L51 zet `binding.btnPostListen.visibility = View.GONE` en toont de knop nergens.
  * `ProtocolFragment.kt` L210 (`requestObservation`) breekt het volledige protocol af bij noodstop en sluit het fragment. De 5 minuten naluisteren starten dus **nooit** na een reactie!
  * `MapFragment.kt` L1068–L1077 en L2165 (`ObservationConnectionOverlay`) gebruiken `record.simultaneous` om de pijl *van waarnemer naar uil* gestippeld te maken, in plaats van een stippellijn te trekken *tussen* gelijktijdig roepende individuen. In `ObservationEntity` ontbreekt een koppelveld (`simultaneousGroupId` / `linkedObservationId`).
* **Verbetering:**
  * **Protocol-balk als zwevende overlay op `MapFragment`** (in plaats van het wegdrukken van de kaart door `ProtocolFragment` via `replace()`): de teller ziet continu de kaart, zijn kompasrichting en zijn kwadrant!
  * **Noodstop-flow:** 1 tik op Noodstop → audio stopt binnen <20 ms → de **5-minuten naluistertimer start direct** (zichtbaar als compacte balk bovenaan de kaart) → de teller tikt direct de locatie van de uil aan op de kaart (of gebruikt spraak/kompas) om waarneming `A` te loggen → tijdens de resterende naluistertijd kan hij met 1 tik waarneming `B` toevoegen en met 1 knop **"Simultaan met A"** koppelen → kaart tekent een duidelijke stippellijn tussen `A` en `B`.

### 2.4 Ontbrekende wetenschappelijke velden & Bosuil-veiligheidsregel (P1)
* **Reactiefase & latentietijd:** `ProtocolFragment` geeft momenteel `playbackSession` en de verstreken seconden sinds start playback niet door aan de waarneming. Voor Verwaerde et al. (1999) is de **reactielatentie** (spontaan / sessie 1 / pauze 1 / sessie 2 / pauze 2 / sessie 3 / naluisteren + exacte seconden na start cassette) belangrijke gedrags- en detectiedata. (`SurveyStationEntity` heeft zelfs al `cassetteStartTime` en `callFrom1..3`, maar deze worden vanuit de actuele protocolflow nooit gevuld.)
* **Roeptype & gedrag:** `observationType` is nu beperkt tot `Roepend | Zicht | Beide`. Breid uit met snelle chips (1-tap) voor:
  * *Territoriumroep / zang (♂)*
  * *Duet / paar (♂+♀)*
  * *Alarm- / contactroep*
  * *Zichtwaarneming*
  * Optioneel aantal individuen (1 / 2 / >2).
* **Predatierisico — Bosuil (*Strix aluco*):** Een gouden ethische regel in het Steenuilprotocol is: **zodra een Bosuil roept tijdens acclimatisatie of playback, stop de Steenuil-playback onmiddellijk** en vervolg geen playback op dat punt (Bosuilen prederen op Steenuilen). Voorzie een duidelijke secundaire stopknop **"Bosuil gehoord — Stop"** die het geluid direct stopt, de Bosuil registreert als bijvangst, en het telpunt veilig afrondt.
* **Snelle soort-chips:** Vervang het vrije tekstveld *"Soort"* door directe chips (*Steenuil*, *Bosuil*, *Kerkuil*, *Ransuil*, *Velduil*, *Overige*) zodat typen in het donker vervalt.
* **Weersbeoordeling volgens Beaufort (`WeatherService.kt` L78–L83 — geverifieerd op p. 113 & Bijlage 1 p. 116):**
  * Momenteel valt `windSpeed < 5.5 m/s` (tot 3 Bft) onder *"Lichte wind"* en `windSpeed < 14.0 m/s` (tot **6 Bft / 50 km/u!**) onder *"Stevige bries"*.
  * **Exacte grens uit Verwaerde et al. (1999), p. 113:** *"Inventarisaties worden niet uitgevoerd bij regen of té sterke wind (**meer dan windkracht 3**)"*.
  * Bereken en toon het **exacte Beaufort-getal** (bijv. `2 Bft · 2.4 m/s`), ondersteun de volledige weersopties van Bijlage 1 (incl. `normale wind` en `sterk wisselend weer`), én toon een niet-blokkerende **protocolwaarschuwing** bij **wind > 3 Bft (> 5,4 m/s)** of neerslag/regen (met subtiele tip dat 0–2 Bft optimaal is).
* **360°-draaireminder, speaker-omhoog & exact 78s roepspoor (Tabel 1–2 p. 110–111, p. 114):**
  * Het originele roepspoor duurt **exact 78 seconden** in vaste volgorde: *Alarm (0–28 s) → Miauw (28–52 s) → Ghuk (52–78 s)*; het schema in Tabel 2 is `78s – 60s – 78s – 60s – 78s – 300s` = **654 seconden** (+ ~60 s acclimatisatie = 714 s).
  * **Belangrijke codebase-vondst:** `app/src/main/res/raw/steenuil.mp3` is momenteel slechts **18 seconden** lang en `ProtocolFragment.kt` kapt elke sessie af op **60 seconden**! Ondersteun het laden van het volledige 78s-roepspoor vanuit `Documents/Athena/sounds/` (met `R.raw.steenuil` als fallback) en stel de standaard sessieduur in op **78 s**.
  * Toon tijdens playback beide officiële houdingen (p. 114): *"Draai geluidsbron rustig 360° horizontaal OF houd de speaker recht omhoog boven het hoofd"*.

### 2.5 Veldergonomie, Nachtzicht, Audio & Spraakpeiling (P1)
* **Nachtzichtbescherming (scotopisch zicht):**
  * `MapFragment.kt` L148 start standaard in **Dagweergave** (`isDayMode = true`) met een heldere topografische kaart; `NavigationActivity.kt` L201 en `AssignedRouteActivity.kt` L86 gebruiken altijd de lichte `openTopoMap`. Daarnaast gebruikt de UI fel wit (`#FFFFFF`) en cyaan (`#38BDF8`), dat staafjes/rhodopsine in het menselijk oog snel afbreekt.
  * **Verbetering:** Kies automatisch Nachtweergave na burgerlijke schemering (of onthoud de laatste keuze in preferences) en voeg een echte **Roodlicht-nachtmodus** toe (dieprood kleurfilter over kaart + dimbare schermhelderheid via `window.attributes.screenBrightness`) zonder de VT5-huisstijl overdag te verstoren.
* **Koude start & onnodige taps verkorten:**
  * `SplashActivity.kt` L24 houdt de gebruiker **altijd 1.800 ms** vast met `postDelayed`, gevolgd door `StartActivity` met een extra tik op *"Start Athena"* (die met een blocking progressdialog opnieuw het profiel laadt).
  * **Verbetering:** Vervang `SplashActivity` door de Android 12+ `SplashScreen` API (0 ms kunstmatige wachttijd) en laat terugkerende gebruikers met compleet profiel direct op de kaart landen (of bied 1-tap *"Direct naar kaart"*).
* **Spraakinvoer & Kompas-peiling (`MapFragment.kt` L402–L475):**
  * **Kritieke peilfout:** `placeTargetMarker()` gebruikt `currentHeading` pas wanneer `SpeechRecognizer.onResults()` terugkomt (1–3 seconden nadat de teller uitgesproken is en de telefoon vaak al omlaag heeft gebracht). **Oplossing:** Leg `frozenHeading = currentHeading` vast op `onReadyForSpeech` / `onBeginningOfSpeech` (met korte haptische feedback).
  * **Kwetsbare parser:** De regex vereist letterlijk het woord `"op"` en een numeriek cijfer. Nederlandse ASR transcribeert vaak telwoorden (`"tachtig"`, `"honderdvijftig"`), mist `"op"` (`"Steenuil 120 meter"`), of hoort richtingen (`"Steenuil noordoost 150 meter"`). **Oplossing:** Verruim de parser met NL-telwoorden, optioneel `"op"`, soort-synoniemen, en open bij gedeeltelijke herkenning de vooraf ingevulde dialoog i.p.v. de spraakinvoer weg te gooien.
  * **Offline spraakherkenning:** Voeg `RecognizerIntent.EXTRA_PREFER_OFFLINE = true` toe als voorkeur wanneer geen mobiel internet beschikbaar is.
* **Afstandscirkels op de kaart:** Teken tijdens het aanwijzen van een waarnemingspunt subtiele concentrische **afstandsringen (100 m, 250 m, 500 m)** rond de standplaats. In een donker polderlandschap verhoogt dit de positienauwkeurigheid van geschatte roepafstanden enorm.
* **AudioFocus, Volumecheck, Achtergrondbestendigheid & Fysieke Noodstop (`ProtocolFragment.kt`):**
  * Vraag `AudioFocusRequest` aan (zodat navigatie-TTS of meldingen niet door de playback klinken).
  * Controleer vóór start van playback of `AudioManager.getStreamVolume(STREAM_MUSIC)` niet op 0% (of extreem laag) staat en geef anders een directe melding.
  * `ProtocolFragment.onStop()` (L257) breekt het lopende protocol hard af zodra het scherm uitgaat of de telefoon in de zak glijdt. Voer het actieve protocol uit via een **lifecycle-bestendige `ForegroundService`** (`FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK`) met notificatiebediening (Noodstop op lockscreen!).
  * Koppel de **fysieke volumeknop (Volume Down)** tijdens actief protocol aan de **Noodstop** (en overweeg ondersteuning voor de Bluetooth HID-knop waarvoor `BLUETOOTH_CONNECT` al in `AndroidManifest.xml` L15 staat).
  * Voeg **subtiele trilsignalen** (`VibrationEffect`) toe op faseovergangen (einde acclimatisatie, einde playback, einde naluisteren) zodat de teller niet op het scherm hoeft te kijken.
* **Naadloze brug tussen `NavigationActivity` en het Veldprotocol:**
  * Nu verhoogt `NavigationActivity.arriveAtTarget()` (L427–L452) direct `currentTargetIndex++` en berekent meteen de volgende etappe bij aankomst binnen 30 m.
  * **Verbetering:** Pauseer bij aankomst binnen 30 m van een standplaats (niet Thuis), spreek *"Standplaats bereikt"* en toon een grote actieknop **"Start protocol op deze standplaats"** (opent direct de kaart/protocol op dat punt) naast *"Sla over / Volgende"*.
* **Niet-blokkerend weer ophalen (`ObservationEditorDialog.kt` L247–L266):**
  * Verwijder `ProgressDialogHelper.show(...)` bij het ophalen van YR.no-weer. Haal het weer op de achtergrond op (of hergebruik de 30-minuten weercache van de huidige veldtocht) en toon een subtiele inline statusregel in de dialoog zodat de teller direct kan werken — ook zonder bereik.
  * Fix tevens de dubbele flow bij `ObservationEditorDialog` (nu moet je na noodstop eerst de dialoog openen → op "locatie kiezen" drukken → dialoog sluit → op kaart tikken → dialoog heropent en haalt YR.no **opnieuw** op!). Laat de gebruiker na noodstop eerst met 1 tik op de kaart de uillocatie (met afstandscirkels!) aanwijzen, en open dán eenmaal de vooraf ingevulde waarnemingsdialoog.

### 2.6 Offline kaarttegels & Wetenschappelijke export (P2)
* **Offline tegels (`osmdroid`):** `Configuration.getInstance().load(...)` en cache-limieten worden nergens geconfigureerd. Voeg een **"Download kaarttegels voor geselecteerde UTM-hokken"** knop toe op `AssignedRouteActivity` (via `osmdroid` `CacheManager` voor zoom 13–17) zodat de kaart in polders zonder 4G vlekkeloos blijft werken, én bewaar de berekende OSRM-etappes offline voor `NavigationActivity`.
* **Wetenschappelijke export naast JSON:** Voeg export toe naar **CSV** (direct inleesbaar in Excel/R/Waarnemingen.be-sjabloon, met kolommen voor UTM-hok, kwadrant, ronde, nachtdatum, soort, reactiefase, latentie, richting, afstand, simultane groep, weer/Beaufort én nulwaarnemingen) en **GeoJSON** (voor QGIS/Natuurpunt-kartering, incl. standplaats-punten, uillocaties, richtingspijlen en simultane verbindingslijnen).
* **Opruimen verouderde/dubbele code:**
  * Verwijder of integreer het ongebruikte `SessionsFragment.kt` (598 regels dode code met hardcoded `year = 2027`).
  * Verwijder `private val surveyYear = 2027` in `MapFragment.kt` L448 (gebruik dynamisch jaar).
  * Verwijder de dubbele `satelliteTileSource` in `MapFragment.kt` L103–L118 en hergebruik `AthenaMapTileSources.satellite`.

### 2.7 Extra verbeteringen rechtstreeks uit de originele brontekst (*Oriolus* 65(3), 1999: 109–116)
Na het integraal inlezen van alle 9 pagina's van de originele publicatie komen nog **7 aanvullende, wetenschappelijk waardevolle verbeteringen** naar voren:

1. **Roepspoor 78 s (654 s + 60 s acclimatisatie) & 18 s-bestand in `res/raw/steenuil.mp3` (p. 110–111, 114):**
   * Het originele roepspoor (*Tous les Oiseaux d'Europe*, deel 3, Jean Roché) duurt **exact 78 s** (`Alarm` 0–28 s → `Miauw` 28–52 s → `Ghuk` 52–78 s) en mag volgens p. 111 niet in volgorde of lengte worden gewijzigd. De ingebouwde `steenuil.mp3` is echter slechts **18 s** lang en wordt nu op 60 s afgekapt. Laat Athena het officiële 78s-spoor uit `Documents/Athena/sounds/` laden (met 18s fallback) en hanteer 78 s per sessie (`ESTIMATED_STATION_DURATION_SECONDS = 714`).
2. **Regel *"één 1×1 km UTM-hok steeds binnen éénzelfde avond"* & 2×2 km basiseenheid (p. 111–113):**
   * Een 2×2 km blok (16 punten) mag over twee opeenvolgende avonden gespreid worden, **maar elk individueel 1×1 km UTM-hok moet volledig binnen éénzelfde avond bezocht worden**.
   * *Tip:* Toon per UTM-hok live `X/4 kwadranten vanavond bezocht` op de kaart, waarschuw als een teller een onafgewerkt km-hok verlaat, en bied in `AssignedRouteActivity` een optie **"Route per UTM-hok groeperen"** zodat alle 4 kwadranten van een hok aaneengesloten worden afgewerkt (cruciaal als het weer plots omslaat).
3. **Monitoring (1 bezoek/jaar) vs. Census (3–5 bezoeken/seizoen) (p. 110, 113):**
   * Verwaerde onderscheidt het basis-monitoringprotocol (1 bezoek/jaar) en het uitputtende census-protocol (**3 tot 5 bezoeken** binnen één seizoen). Verruim de harde limiet in `FieldSurveyRoundPolicy` en `SurveyRoundStore` van `1..3` naar **`1..5`**.
4. **Uurvenster 19u00–24u00 wintertijd (voorkeur ≤ 23u00) & seizoenspiek feb–mrt/apr (p. 113–114):**
   * Toon na 23:00 (Belgische wintertijd) een subtiele melding dat de roepactiviteit afneemt, terwijl `SurveyNightClock` toch garandeert dat een uitloop over middernacht niet foutief naar een volgende ronde springt.
5. **Exacte kaartsymboliek Figuur 3 & Bijlage 1 — afspeelpuntnummers `1..16`, letters `A..Z`, en omcirkelde `(B)` / `(R)` (p. 112, 114, 116):**
   * Strikt onderscheid op p. 114: **afspeelpunten krijgen een uniek nummer (`1..16`)**, **waarnemingen een letter (`a, b, c...`)**.
   * Bijlage 1 (p. 116) specificeert letterlijk: *"Bijkomende waarnemingen mag je aanduiden met een omcirkelde letter: **(B) Bosuil**, **(R) Ransuil**"* (uit te breiden met **(K) Kerkuil**).
   * Sla automatisch de **afstand (m) tussen het reële afspeelpunt en het vooropgestelde kwadrantcentrum** op (Fig. 1 & 2, p. 111–112).
6. **100 m fusie-straal in Overzichtmodus & *"nooit op het veld fusioneren"* (p. 112, 114):**
   * Alle roepen — ook van mogelijk hetzelfde dier vanaf meerdere zangposten — moeten met tijdstip genoteerd worden; pas achteraf mag binnen een **straal van 100 m** gefusioneerd worden (behalve simultaan roepende dieren!). Voeg in `chipOverview` een optionele laag **"100 m fusie-cirkels"** toe als visuele interpretatiehulp achteraf.
7. **Volume-waarschuwing (Juillard 1984, p. 111), verwarringssoorten (p. 115) & Bijlage 1-velden (p. 116):**
   * Waarschuw niet alleen tegen te zacht (0%), maar herinner ook aan Juillard (1984): **niet té luid afspelen** (Steenuilen vluchten anders weg; richtlijn ~62 dB op 10 m / 5W-speaker).
   * Voeg een korte veldhulp toe voor de 3 klassieke verwarringssoorten (p. 115): **Kievit (*Vanellus vanellus*), Waterhoen (*Gallinula chloropus*) en Meerkoet (*Fulica atra*)**, naast de 3 roeptypes uit Tabel 1 (*Alarm, Miauw, Ghuk*).
   * Maak ontbrekende Bijlage 1-velden beschikbaar: **Medewaarnemers** (p. 113: idealiter 2 waarnemers), **Lokale coördinator (`LOC`)** (p. 116) en een optionele tag voor **geluidsbelemmering** (*bebouwing / bos / dichte houtkant / reliëf*, p. 115) bij nulwaarnemingen.

---

## 3. Deel 2 — Technische Performance-, Threading-, ANR- & I/O-Audit

### 3.1 ANR-Verdict
> **ANR risk: yes (`HIGH`)**

Onderstaande bevindingen zijn getoetst volgens strikte thread-bewijsvoering: voor elke bevinding zijn de exacte regels, de bewezen uitvoerende thread (inclusief aanroepketen) en het blokkeringsmechanisme geverifieerd.

### 3.2 Bewezen Main-Thread Blocking & ANR-bevindingen

| # | Ernst | Bestand & Regels | Bewezen Thread & Call-Chain | Blokkeringsmechanisme | Oplossing |
|---|---|---|---|---|---|
| **A1** | **HIGH** | `MainActivity.kt` L91, L20 → `AthenaStorage.kt` L45–L90 | **Main Thread**: `MainActivity.onCreate()` (L91) en `pickStorage` result callback (L20) | `ensureStructure()` voert voor de root + 8 submappen `DocumentFile.exists()`, `canWrite()`, `name`, `findFile()` en `createDirectory()` uit. Elke `findFile()` is een synchrone cross-process `ContentResolver.query()` IPC-call naar `ExternalStorageProvider` (12–20+ synchrone Binder+disk calls op startup). | Verplaats `hasPersistedAccess`, `ensureStructure` en `onTreePicked` naar `lifecycleScope.launch { withContext(Dispatchers.IO) { ... } }`. |
| **A2** | **HIGH** *(in ongebruikte code)* | `SessionsFragment.kt` L81, L99, L585 | **Main Thread**: `onViewCreated()` (L81), `btnSaveSession` onClick (L99), `onPause()` (L585) | `loadFromFile()` doet synchrone `file().readText()`; `saveToFile()` schrijft JSON en roept **`output.fd.sync()`** (blokkerende fysieke disk-fsync!) aan op de Main Thread in `onPause()`. | `SessionsFragment` is momenteel onbereikbaar vanuit navigatie; verwijder het of verplaats bestands-I/O onmiddellijk naar `Dispatchers.IO` alvorens het ooit opnieuw te koppelen. |
| **A3** | **MEDIUM-HIGH** | `ProtocolFragment.kt` L86 | **Main Thread**: `startProtocol()` → `CountDownTimer.onFinish()` (Main Looper) → `startPlaybackSession()` (3× per bezoek) | `MediaPlayer.create(context, R.raw.steenuil)` opent de resource en roept synchroon `prepare()` aan (IPC met `mediaserver` + MP3-decoder init). Bij Bluetooth-audio-routing kan dit honderden ms tot seconden blokkeren. | Gebruik `MediaPlayer()` met `setDataSource(AssetFileDescriptor)` + `prepareAsync()` (of voorbereid op `Dispatchers.IO`) en hergebruik één instantie over de 3 sessies. |
| **A4** | **MEDIUM** | `MapFragment.kt` L1703–L1895 | **Main Thread**: `onViewCreated` (L197, L201), `DelayedMapListener` `onScroll`/`onZoom` (L240, L246), `loadAssignedBlocks` (L1975) | `drawUtmGridAround()` berekent tot 1.200 UTM-cellen × 9–13 WGS84↔UTM/MGRS-projecties en alloceert duizenden `Polygon`/`Polyline`-objecten synchroon op Main; draait bovendien **3× bij openen** van `MapFragment`. | Verplaats UTM-gridberekening naar `Dispatchers.Default` (met gecancelde `Job`), dedupliceer aanroepen, en teken het hele raster in **één enkele custom Canvas `Overlay`** (`canvas.drawLines`). |
| **A5** | **MEDIUM** | `MapFragment.kt` L1477–L1515 | **Main Thread**: `SensorManager.registerListener(..., SENSOR_DELAY_UI)` zonder `Handler` → `onSensorChanged()` | Alloceert 15–60×/s een nieuw `GeomagneticField` (volledig World Magnetic Model) op Main en triggert via `runOnUiThread` bij elke micro-hoekverandering een volledige `map.invalidate()`. Bovendien wordt de sensor niet gepauzeerd in `onPause()`. | Cache declinatie (herbereken enkel bij >5 km verplaatsing), voeg 1,5°/40 ms deadband toe, verwijder overbodige `runOnUiThread`, en stop/hervat sensor & GPS in `onPause()`/`onResume()`. |
| **A6** | **MEDIUM** | `StartActivity.kt` L243, L260, L292, L544, L603; `MapFragment.kt` L1950 | **Main Thread**: `lifecycleScope.launch` (`Dispatchers.Main.immediate`) → `UserProfileStore.read()` / `save()` | Hoewel DataStore zelf disk-I/O offloadt, draaien de volledige `JSONArray`/`JSONObject` decodering/encodering (quadrants, standplaatsen, routeplan) én `UtmUtil.parseAssignedBlock()` op de Main Thread. | Maak alle `UserProfileStore`-methoden intern **main-safe** via `withContext(Dispatchers.IO)` / `Dispatchers.Default`. |
| **A7** | **MEDIUM** | `AssignedRouteActivity.kt` L660–L695 | **Main Thread**: `btnSaveRoutePng` onClick → `renderHighResolutionMap()` | Alloceert een software-bitmap tot **12 MP (~48 MB ARGB_8888)** en tekent alle kaartlagen + overlays 3× geschaald synchroon op de Main Thread. | Beperk standaard exportresolutie (bijv. 2× / max 6 MP), gebruik `PixelCopy` (hardware-versneld, async) waar mogelijk, en houd PNG-compressie op `Dispatchers.IO`. |
| **A8** | **LOW** *(latent)* | `SurveyRoundStore.kt` L35 | Momenteel op `SurveyDatabaseProvider.ioExecutor` (via `FieldSurveyVisitStore`, `MapFragment`, `SessionsFragment`) | `runBlocking { UserProfileStore.read(...) }` blokkeert de aanroepende thread (vandaag de enkele DB-IO-thread, waardoor andere DB-taken moeten wachten; wordt een `HIGH` ANR bij elke toekomstige aanroep vanaf Main). | Migreer DAO's naar `room-ktx` `suspend`-functies en maak `ensureRound()` een `suspend fun` zonder `runBlocking`. |

> **Step 4 — View Threading / Sync Barrier Leak Check:** Er zijn **geen** off-main-thread mutaties van aangekoppelde `View`-instanties aangetroffen in de huidige codebase; alle background callbacks posten UI-updates via `runOnUiThread`, `mainHandler.post`, `SurveyDatabaseProvider.onMain` of `lifecycleScope` (Main).

### 3.3 Vrijgesproken ANR-kandidaten (Dismissed Candidates)
* `StartActivity.kt` L664–L673, L776 (`runBlocking`, `Thread.sleep`, `SharedPreferences.commit()`): uitgevoerd op eigen achtergrondthread `Thread("athena-safe-exit")`, niet op Main Thread *(wel aanbevolen te refactoren als UX/lifecycle-verbetering)*.
* `AppUpdateManager.kt` (`checkForUpdate`, `downloadApk`): uitsluitend aangeroepen op `StartActivity.updateExecutor`.
* `OsrmRouteService.kt` & `HomeAddressGeocoder.kt`: alle aanroepen zijn omwikkeld met `withContext(Dispatchers.IO)`.
* `ProjectDataJsonStore.kt` (`syncAsync`): draait op eigen `CoroutineScope(SupervisorJob() + Dispatchers.IO)`.
* `WeatherService.kt` (`fetch`): draait op eigen `SingleThreadExecutor` *(maar `ObservationEditorDialog` L249 toont wel een niet-annuleerbare `ProgressDialogHelper` die gebruikersinvoer tot 20 s blokkeert!)*.
* `MapFragment.kt` & `ObservationsFragment.kt` (Room DAO-calls): uitgevoerd op `SurveyDatabaseProvider.ioExecutor`.

### 3.4 Diepgaande Performance-, Geheugen-, Netwerk- & Correctheidsoptimalisaties

1. **Database-bottleneck — 3× Full-Table Scan + MGRS-herberekening per opslag (`FieldSurveyVisitStore.kt` L25–L148):**
   * `saveObservation()` roept `propose()` → `legacyObservationsForUtm()` (L139) aan vóór de transactie, nogmaals *binnen* `runInTransaction`, én een derde keer via `codesForDate()` (L91). Elke aanroep doet `dao.getAllObservations()` en draait `UtmUtil.cellFor()` voor **elke** waarneming in de hele database.
   * **Oplossing:** Voeg een geïndexeerde kolom `stationUtmCode` toe op `ObservationEntity` (gevuld in migratie v3→v4), en schrijf directe SQL-queries in `SurveyDao` (`SELECT observationCode FROM observations WHERE stationUtmCode = :utm AND observedAtMillis BETWEEN :start AND :end`). Dit reduceert de complexiteit van `O(3 × N)` met zware MGRS-projecties naar een enkele **`O(log N)` SQLite index-lookup (<1 ms)**!

2. **Fragment-vernietiging & dubbele opbouw bij elk protocol (`MainActivity.kt` L75, L111–L128):**
   * `openFragment()` doet telkens `.replace(R.id.fragment_container, MapFragment())`. Bij elke tabwissel of terugkeer van het protocol worden `MapView`, kaarttegels in geheugen, markers, GPS-fix en kompassensor volledig afgebroken en opnieuw gestart.
   * **Oplossing:** Gebruik een blijvende `MapFragment`-instantie (`show`/`hide` tussen tabbladen) en toon de protocolbediening als overlay/child-fragment **op** de kaart.

3. **Kritische navigatiebug — Valse "off-route"-herberekeningen op rechte wegen (`NavigationActivity.kt` L483–L496):**
   * `routeProgress()` berekent enkel de afstand tot de individuele *hoekpunten* (`points[index]`) van de GeoJSON-polyline in plaats van de loodrechte afstand tot het **lijnsegment** `points[i] → points[i+1]`.
   * Op een rechte polderweg van 300 m tussen twee vertices is de afstand halverwege 150 m → overschrijdt `OFF_ROUTE_RADIUS_METERS` (75 m) → triggert elke 10 s onterecht een nieuwe OSRM HTTP-aanvraag en onderbreekt spraakbegeleiding! Bovendien alloceert `distanceMeters()` in een krappe lus voortdurend `FloatArray(1)`.
   * **Oplossing:** Implementeer een snelle equirectangulaire **punt-tot-lijnsegment projectie** zonder heap-allocaties in de lus.

4. **Overmatige SAF JSON-syncs (`ProjectDataJsonStore.kt` L45–L85):**
   * `syncAsync()` wordt aangeroepen in `MainActivity.onResume()`, `MapFragment.loadRoomObservations()`, na elke opslag en na elke navigatiestap — vaak **2–3× per seconde** tegelijk. Elke run hercontroleert alle 8 SAF-submappen, leest de volledige DB, serialiseert pretty-printed JSON (`toString(2)`) en doet 6+ SAF bestandshernoemingen.
   * **Oplossing:** Voeg **coalescing/debouncing** (bijv. 2 seconden via een enkele `Channel(CONFLATED)` / `MutableSharedFlow` + `debounce`) toe, cache de `results` `DocumentFile`-URI en schrijf compacte of alleen gewijzigde snapshots.

5. **Threading- & Netwerkconsolidatie (weg van handmatige Executors & ruwe Threads):**
   * Huidige situatie: 3 aparte `Executors.newSingleThreadExecutor()` (`SurveyDatabaseProvider`, `WeatherService`, `StartActivity.updateExecutor`), 1 ruwe `Thread("athena-safe-exit")`, 1 eigen `CoroutineScope` (`ProjectDataJsonStore`), 2 losse `OkHttpClient`s (`OsrmRouteService`, `HomeAddressGeocoder`) en 2 losse `HttpURLConnection`-implementaties (`WeatherService`, `AppUpdateManager`).
   * **Oplossing:**
     * Voeg `androidx.room:room-ktx` toe → converteer `SurveyDao` naar `suspend`-functies en `Flow<List<ObservationEntity>>` (reactieve UI, geen handmatige `SurveyDatabaseProvider.ioExecutor` + `Handler.post` meer!).
     * Introduceer één gecentraliseerde `AthenaHttpClient` (`OkHttpClient` singleton met gedeelde connection pool, HTTP/2 en 10 MB schijfcache) voor **alle 4** de services (OSRM, Nominatim, YR.no met.no, GitHub Updates).
     * **met.no / YR.no compliance:** Voeg een in-memory + HTTP-cache (30 min per ~1 km afgeronde lat/lon) en een geldige `User-Agent` met contact-URL/e-mail toe, conform de met.no Terms of Service.
     * Verwijder `Thread.sleep(800)` en `Process.killProcess()` uit `StartActivity.closeApplication()`; Android beheert procesbeëindiging veilig zodra pending DataStore/Room/JSON-writes zijn geflusht.

6. **UI-rendering, Geheugen & GPU-overdraw:**
   * **`MapFragment.kt` L1052 (`createLocationMarkerBitmap`):** Alloceert een nieuwe ~113 KB `Bitmap` per observatie. Cache één gedeelde `Drawable`/`Bitmap` (bespaart ~10+ MB bij 100 waarnemingen).
   * **`MapFragment.kt` L1562 (`HeadingArrowOverlay.draw`):** `toPixels(me, null)` alloceert elke frame een `Point`. Hergebruik een member `ScreenPoint`.
   * **`MapFragment.kt` L2240 (`QuadrantLabelsOverlay.draw`):** Cache kleuren en `dimension` buiten de render-lus.
   * **`MapFragment.kt` L2165 (`ObservationConnectionOverlay`):** Bundel alle pijlen en simultane stippellijnen in één gezamenlijke `Overlay` i.p.v. N losse overlays.
   * **`ObservationsFragment.kt` L65–L130:** Vervang `ScrollView` + dynamische `LinearLayout` door `RecyclerView` + `ListAdapter`/`DiffUtil` en één gedeelde `java.time.format.DateTimeFormatter`.
   * **`activity_main.xml` L10–L25:** Verwijder of zet de dubbele blurred `@drawable/steenuil` achtergrond op `View.GONE` wanneer de full-screen `MapFragment` actief is (elimineert volledige GPU-overdraw achter de kaart).

---

## 4. Gefaseerd Stappenplan (Implementatie-Roadmap)

> **Gouden regel — Bewaking van de core functionaliteit:**  
> Elke fase wordt afzonderlijk geïmplementeerd, gebouwd en getest. Geen enkele wijziging mag bestaande Room-waarnemingen (v1/v2/v3), UTM/MGRS-berekeningen, OSRM-routeberekening, spraaknavigatie, SAF-export of auto-update breken.

---

### Fase 0 — Fundament, Testvangnet & Opschoning *(Laag risico, hoge veiligheid)*
**Doel:** Een betrouwbaar regressievangnet leggen en de architectuur voorbereiden op off-main coroutines en veilige schema-evolutie.

- [ ] **0.1 Room-schema & Kotlin Coroutines activeren**
  - Voeg `androidx.room:room-ktx` (2.7.2) en `androidx.room:room-testing` toe in `gradle/libs.versions.toml` en `app/build.gradle.kts`.
  - Zet `exportSchema = true` in `AthenaDatabase.java` met schema-exportdirectory (`app/schemas`) om Room-migraties geautomatiseerd te testen.
- [ ] **0.2 Centrale netwerkclient (`AthenaHttpClient.kt`)**
  - Maak één gedeelde `OkHttpClient` singleton (met schijfcache in `cacheDir/http_cache`) en migreer `WeatherService`, `AppUpdateManager`, `HomeAddressGeocoder` en `OsrmRouteService` hierop.
  - Voorzie `WeatherService` van een 30-minuten locatiecache (~1 km afronding), HTTP-statuscontrole en met.no-conforme `User-Agent`.
- [ ] **0.3 Dode en dubbele code opruimen**
  - Verifieer met de producteigenaar of `SessionsFragment.kt` + `fragment_sessions.xml` definitief weg mogen (indien ja: verwijderen; indien behouden: `file().readText()` en `saveToFile()` met `fd.sync()` direct naar `Dispatchers.IO`).
  - Verwijder dubbele `satelliteTileSource` in `MapFragment.kt` (hergebruik `AthenaMapTileSources.satellite`) en vervang hardcoded `2027` door dynamisch kalenderjaar.
- [ ] **0.4 Basis-unit-tests uitbreiden**
  - Voeg unit-tests toe voor `SurveyNightClock` (middernacht/zomertijd), `ObservationCodes`, `WeatherService.parse` (incl. Beaufort-schaal) en Room-migratie v2 → v3 → v4.

**Regressiecontrole Fase 0:** `./gradlew testDebugUnitTest assembleDebug` groen; bestaande database op testtoestel opent foutloos met alle oude waarnemingen intact.

---

### Fase 1 — Razendsnelle & ANR-vrije Basis (Off-Main, Dispatchers & Rendering)
**Doel:** Alle bewezen Main-Thread blokkades, UI-jank, batterijlekken en de navigatie-off-route-bug elimineren.

- [ ] **1.1 SAF-opslag volledig off-main (`MainActivity.kt`, `AthenaStorage.kt`)**
  - Maak `AthenaStorage.ensureStructureSuspend()` / `onTreePickedSuspend()` met `withContext(Dispatchers.IO)`.
  - Roep dit asynchroon aan vanuit `MainActivity.onCreate()` via `lifecycleScope.launch`; start de folder-picker pas na IO-resultaat.
- [ ] **1.2 `UserProfileStore` main-safe & `SurveyDao` naar `suspend`/`Flow`**
  - Verpak `read()`, `save()`, `saveNavigationRoutePlan()`, etc. in `UserProfileStore` met `withContext(Dispatchers.IO)`.
  - Migreer `SurveyDao` methoden naar `suspend` (en `Flow` voor de waarnemingenlijst) en vervang `runBlocking` in `SurveyRoundStore.ensureRound()` door `suspend fun`.
  - Vervang `StartActivity.updateExecutor` door `lifecycleScope` + `Dispatchers.IO`, en verwijder `Thread.sleep(800)` + `Process.killProcess()` in `closeApplication()`.
- [ ] **1.3 `FieldSurveyVisitStore` O(log N) queries & `ProjectDataJsonStore` debounce**
  - Voeg geïndexeerde kolom `stationUtmCode` toe (of combineer in Fase 2 migratie v3→v4) zodat `propose()` en `codesForDate()` geen 3× full-table scan meer doen.
  - Voeg 2-seconden debouncing + conflation toe aan `ProjectDataJsonStore.syncAsync()` en cache de `results`-map.
- [ ] **1.4 Kaart- & sensoroptimalisatie (`MapFragment.kt`, `MainActivity.kt`)**
  - Verplaats `drawUtmGridAround()` projectieberekeningen naar `Dispatchers.Default` (met gecancelde `Job`) en teken het 1 km / 500 m raster via **één enkele Canvas-overlay** i.p.v. duizenden `Polygon`/`Polyline`-objecten.
  - Cache `GeomagneticField.declination`, voeg 1,5°/40 ms deadband toe in `onSensorChanged()`, en stop/hervat kompassensor én GPS keurig in `onPause()` / `onResume()`.
  - Cache één gedeelde marker-bitmap (`createLocationMarkerBitmap()`), hergebruik `ScreenPoint` in `HeadingArrowOverlay.draw()`, bundel `ObservationConnectionOverlay` in één overlay, en verberg de dubbele blurred backdrop onder de kaart.
  - Behoud `MapFragment` in `MainActivity` via `show`/`hide` (geen `replace()` vernietiging meer bij tabwissel).
- [ ] **1.5 `NavigationActivity` & `ObservationsFragment` versnellen**
  - Fix `NavigationActivity.routeProgress()` naar allocatievrije **punt-tot-lijnsegment afstand** (lost valse herberekeningen op rechte wegen op).
  - Zet `ObservationsFragment` om naar `RecyclerView` + `ListAdapter`/`DiffUtil` met hergebruikte `DateTimeFormatter`.
  - Verwijder de kunstmatige 1.800 ms wachttijd in `SplashActivity` (of gebruik AndroidX `SplashScreen`).

**Regressiecontrole Fase 1:** StrictMode (`detectAll()` op debug builds!) rapporteert **0 disk/network violations op Main Thread**; vloeiend pannen/zoomen bij zoom 11–18; navigatie op rechte wegen herberekenen niet onterecht; batterij- en CPU-profiel significant lager.

---

### Fase 2 — Wetenschappelijke Upgrade Veldprotocol (Verwaerde et al., 1999)
**Doel:** Het volledige standaardprotocol wetenschappelijk waterdicht en razendsnel bedienbaar maken op de kaart.

- [ ] **2.1 Room-migratie v3 → v4 (achterwaarts compatibel, 0 dataverlies)**
  - Breid `ObservationEntity` uit met:
    - `stationUtmCode` (geïndexeerd)
    - `triggerPhase` (`SPONTANEOUS`, `SESSION_1`, `INTERVAL_1`, `SESSION_2`, `INTERVAL_2`, `SESSION_3`, `POST_LISTEN`, `MANUAL`)
    - `responseLatencySeconds` (`Int?`)
    - `behaviorType` (`TERRITORIAL_CALL`, `PAIR_DUET`, `ALARM_CONTACT`, `VISUAL`)
    - `individualCount` (`Int`, default 1)
    - `simultaneousGroupId` (`String?`, koppelt simultaan roepende uilen `A ↔ B`)
    - `windBeaufort` (`Int?`) & `windSpeedMs` (`Double?`)
  - Breid `FieldSurveyVisitEntity` (of nieuwe tabel `station_visits`) uit met een **station-uitkomst** (`status`: `OBSERVATION`, `NO_RESPONSE`, `ABORTED_TAWNY_OWL`, `ABORTED_WEATHER`, `endedAtMillis`, `playbackDurationSeconds`, `quadrant`, weer-snapshot) zodat **nulwaarnemingen** volwaardig opgeslagen worden.
  - Voeg een geautomatiseerde Room-migratietest (`MigrationTestHelper`) toe van v3 → v4.
- [ ] **2.2 Ornithologische nachtdatum (`SurveyNightClock`)**
  - Vervang alle `yyyy-MM-dd` dagafleidingen door de nachtdatum (wissel om 12:00 lokale tijd) zodat nachtelijke rondes over middernacht altijd binnen dezelfde telronde blijven.
- [ ] **2.3 Geïntegreerde Protocol-overlay op de kaart + Noodstop → 5 min Naluisteren**
  - Integreer de protocolbediening als compacte, inklapbare glassmorph-overlay bovenaan `MapFragment` (kaart blijft live zichtbaar!).
  - **Flow bij Noodstop of Reeds roepend:**
    1. Geluid stopt onmiddellijk (<20 ms).
    2. **5-minuten naluistertimer start direct** in de compacte bovenbalk.
    3. Kaart toont **100 m / 250 m / 500 m afstandsringen** rond de standplaats met prompt *"Tik locatie van de Steenuil op de kaart (of gebruik Spraak)"*.
    4. Na 1 tik op de kaart opent éénmaal de gestroomlijnde waarnemingsdialoog (met snelle chips voor soort, roeptype, *"Simultaan met [A]"*, en **inline niet-blokkerend weer**).
    5. Tijdens de resterende naluistertijd kan de teller extra/simultane uilen met 1 tik toevoegen; de kaart tekent een **stippellijn tussen simultane waarnemingen** (`A ---- B`) naast de richtingspijlen vanaf de standplaats.
  - **Flow bij Nulwaarneming (geen reactie):**
    - Slaat na einde protocol (of expliciete knop *"Geen reactie — punt afronden"*) de nulwaarneming op in Room, kleurt het kwadrant op de kaart als afgewerkt, en werkt `advanceNavigationAfterProtocol()` bij zodat *"Navigeer naar volgende standplaats"* direct klaarstaat!
- [ ] **2.4 AudioService, Bosuil-veiligheid & Fysieke Noodstop**
  - Verplaats playback en protocollok naar een lichtgewicht `ProtocolAudioService` (`ForegroundService` met `mediaPlayback`), `MediaPlayer.prepareAsync()`, `AudioFocusRequest`, mediavolume-controle en subtiele trilfeedback op faseovergangen.
  - Voeg de **Bosuil-noodstop** toe (*"Bosuil gehoord — Stop playback"*).
  - Koppel **Volume Down** tijdens actief protocol aan de Noodstop (en optioneel Bluetooth HID-knop).
  - Toon de **360°-draai-instructie** tijdens actieve geluidsessies.

**Regressiecontrole Fase 2:** Volledig doorlopen van 5 veldscenario's op echt toestel: (1) spontaan roepende Steenuil, (2) noodstop tijdens sessie 1 + 5 min naluisteren + simultaan buurmannetje B, (3) Bosuil gehoord, (4) nulwaarneming + navigatie naar volgend punt, (5) scherm-uit tijdens acclimatisatie/naluisteren, (6) waarnemingen om 23:55 en 00:05 in hetzelfde UTM-hok.

---

### Fase 3 — Maximale Veldefficiëntie in het Donker & Wetenschappelijke Export
**Doel:** Het veldwerk moeiteloos maken in het donker, zonder bereik, en de data direct inzetbaar maken voor Natuurpunt / Steenuilenwerkgroep.

- [ ] **3.1 Nachtzicht- & Roodlichtmodus**
  - Automatische inschakeling van donkere kaart na zonsondergang (of onthouden van voorkeur), plus een optionele **Roodlicht-filtermodus** (rode `ColorMatrixColorFilter` op kaart en gedimde helderheid) voor maximaal behoud van donkeradaptatie.
- [ ] **3.2 Verbeterde Spraakpeiling (`MapFragment`)**
  - Bevries `currentHeading` bij `onReadyForSpeech` / `onBeginningOfSpeech` (met korte trilling) i.p.v. bij `onResults`.
  - Verruim de NL-parser voor telwoorden (`"honderd"`, `"tachtig"`), optioneel `"op"`, windrichtingen en soort-synoniemen; voeg `EXTRA_PREFER_OFFLINE` toe en open bij gedeeltelijke herkenning de vooraf ingevulde dialoog.
- [ ] **3.3 Naadloze `NavigationActivity` ↔ Protocol-overgang & Weerwaarschuwing**
  - Pauzeer bij aankomst binnen 30 m van een standplaats met een grote knop **"Start protocol op deze standplaats"** (en *"Sla over"*).
  - Toon Beaufort-waarde en een heldere (maar niet-blokkerende) waarschuwing wanneer wind > 3 Bft (> 5,4 m/s, conform Verwaerde et al. 1999 p. 113) of neerslag/regen wordt gemeten.
- [ ] **3.4 Offline kaarttegels & Wetenschappelijke export (CSV / GeoJSON)**
  - Configureer `osmdroid` tile-cache en voeg **"Kaart offline voorbereiden"** toe in `AssignedRouteActivity` (pre-cache zoom 13–17 voor de geselecteerde UTM-hokken + offline opslag van OSRM-etappes).
  - Voeg in `ProjectDataJsonStore` (of een aparte `SurveyExportManager`) export toe naar `Documents/Athena/exports/`:
    - **`athena-waarnemingen.csv`** (inclusief nulwaarnemingen, nachtdatum, ronde, UTM/kwadrant, reactiefase, latentie, simultane groep, Beaufort).
    - **`athena-kaart.geojson`** (standplaatsen, waarnemingen, richtingspijlen en simultane verbindingslijnen voor QGIS).

**Regressiecontrole Fase 3:** Test volledige veldtocht in **vliegtuigmodus** (nadat route + kaarttegels vooraf zijn opgeslagen); verifieer CSV-import in Excel/R en GeoJSON-import in QGIS.

---

## 5. Samenvattende Waarborg voor Core Functionaliteit

Bij elke stap in dit plan gelden vier harde kwaliteitshekken:
1. **Databehoud:** Elke Room-wijziging vereist een expliciete, geteste `Migration` — nooit `fallbackToDestructiveMigration()`. `athena-project-data.json` blijft achterwaarts compatibel (`schemaVersion` ophogen bij nieuwe velden, bestaande velden ongewijzigd behouden).
2. **Thread-veiligheid:** Alle disk-, SAF-, Room-, netwerk- en zware projectieberekeningen draaien op `Dispatchers.IO` of `Dispatchers.Default`; alle View- en OSMDroid-mutaties gebeuren strikt op `Dispatchers.Main` (voorkomt zowel ANR als Sync Barrier Leaks).
3. **Geen vals-positieve automatisering:** De app blijft trouw aan het veldornithologisch principe dat de **waarnemer** de roep herkent en valideert — geen onbetrouwbare automatische uildetectie.
4. **Geleidelijke uitrol:** Fase 0 → 1 → 2 → 3 kunnen in kleine, onafhankelijk testbare PR's/commits worden opgeleverd, zodat de app na elke stap volledig veldrijp blijft.
