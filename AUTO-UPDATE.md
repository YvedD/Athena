# AUTO-UPDATE: updatesysteem van VT5 (om te porten naar een nieuw project)

Dit document beschrijft nauwkeurig hoe VT5 nieuwe versies opspoort, de gebruiker waarschuwt en de update **rechtstreeks vanuit de app** downloadt en installeert, buiten Google Play om. Alles is gebaseerd op de huidige code (stand december 2026).

## 0. Samenvatting in één alinea

De APK's staan als bestanden in **één vaste GitHub Release** (tag `VoiceTally-AI`). De app vraagt de publieke GitHub-API naar de assets van die release, leest de versie uit de **bestandsnaam**, vergelijkt die met de geïnstalleerde versie en toont een rode badge plus een eenmalige dialoog. Bij "Nu updaten" downloadt de app de APK naar de cache, controleert de pakketnaam, en geeft de APK via `FileProvider` aan de Android-pakketinstaller. De gebruiker bevestigt in het systeemvenster. Na de installatie ruimt een `MY_PACKAGE_REPLACED`-receiver op en toont een melding.

```mermaid
flowchart TD
    A["Release bouwen<br/>(build.gradle.kts, buildnummer +1)"] --> B["upload-release.ps1<br/>gh release upload --clobber"]
    B --> C["GitHub Release tag VoiceTally-AI<br/>bevat VT-AI.x.y.z build N.apk"]
    C --> D["AppUpdateManager.refreshFromGithub<br/>API-call + bestandsnaam parsen"]
    D --> E{"Nieuwer dan geïnstalleerd?"}
    E -- nee --> F["Badge verbergen"]
    E -- ja --> G["Rode badge + eenmalige dialoog"]
    G --> H["AppUpdateInstaller<br/>toestemming onbekende apps, download, controle"]
    H --> I["Android PackageInstaller<br/>(ACTION_VIEW via FileProvider)"]
    I --> J["PackageReplacedReceiver<br/>opruimen + melding"]
```

## 1. Onderdelen (bestanden in `features/update/` en omgeving)

| Onderdeel | Bestand | Taak |
|---|---|---|
| Versiecontrole en download | `AppUpdateManager.kt` (object) | GitHub-API, parsen, vergelijken, downloaden, controleren |
| Installatie-flow en UI | `AppUpdateInstaller.kt` (klasse, gekoppeld aan één Activity) | toestemmingen, voortgangsdialoog, installer starten |
| Achtergrondcontrole | `AppUpdateWorker.kt` | WorkManager, elk uur |
| Na de update | `PackageReplacedReceiver.kt` | opruimen, melding, app heropenen |
| Meldingen | `AppUpdateNotificationHelper.kt` | kanaal en "VT5 is bijgewerkt"-melding |
| Opslag | `core/opslag/AppDataStore.kt` | DataStore-sleutels voor momentopname en markers |
| Opstartkoppeling | `VT5App.kt`, `HoofdActiviteit.kt`, `InstellingenScherm.kt` | plant worker, badge, dialoog, handmatige knoppen |
| Extra triggers | `HourlyAlarmManager.kt`, `TellingAlarmHandler.kt` | vernieuwen de gegevens elk uur tijdens een telling |
| Build en release | `app/build.gradle.kts`, `app/version.properties`, `upload-release.ps1` | versienummering en uploaden |
| Manifest en resources | `AndroidManifest.xml`, `res/xml/file_provider_paths.xml`, `strings.xml`, layouts | permissie, receiver, provider, teksten, badge |

## 2. Hoe een nieuwe versie wordt gepubliceerd (aanbod-kant)

### 2.1 Eén vaste GitHub Release
- Repo `YvedD/VoiceTally`, release-tag **`VoiceTally-AI`**. Deze release wordt nooit vervangen; er komen alleen **assets** bij.
- De app roept `https://api.github.com/repos/YvedD/VoiceTally/releases/tags/VoiceTally-AI` aan (publiek, zonder token).
- De repo en de release moeten dus **publiek** zijn. Voor een privé-repo werkt dit niet zonder token (zie sectie 10).

### 2.2 Bestandsnaam is de waarheid
De versie wordt **niet** uit een JSON-bestand gelezen, maar uit de naam van de APK. Het patroon (hoofdletterongevoelig):

```
^VT-AI\.(\d+\.\d+\.\d+)(?:[\s._-]*build[\s._-]*(\d+)|[\s._-]*b(\d+)|[\s._-]*(\d+))?\.apk$
```

Geaccepteerde voorbeelden: `VT-AI.4.0.1 build 3.apk`, `VT-AI.4.0.1.3.apk`, `VT-AI.4.0.1-b3.apk`, `VT-AI.4.0.1.apk`. Assets die niet matchen worden stilzwijgend genegeerd (dus ook andere bijlagen in de release).

### 2.3 Versienummering in Gradle (`app/build.gradle.kts`)
- `app/version.properties` bevat `VERSION_NAME` (semver `x.y.z`) en `BUILD_NUMBER`.
- Bij elke **release-artifact build** (`assemble`, `bundle` of een taak met "release") wordt `BUILD_NUMBER` automatisch met 1 verhoogd en teruggeschreven. Debug-builds en sync doen dat niet. Via `-PVT_BUILD_NUMBER` of `-PVT_VERSION_CODE` kan dit overschreven worden (dan geen automatische ophoging).
- `versionName = "<x.y.z> build <N>"`, bijvoorbeeld `4.0.1 build 3`.
- `versionCode = major*10_000_000 + minor*100_000 + patch*1_000 + buildnummer`. Dit is **bewust identiek** aan `ParsedVersion.versionCode` in de app, zodat de app het versiecode van een bestandsnaam kan uitrekenen. Beperking: buildnummer < 1000 en minor < 100 per patchniveau.
- `buildConfigField` voegt `BASE_VERSION_NAME` en `BUILD_NUMBER` toe.

### 2.4 Uploaden (`upload-release.ps1`)
Zoekt de APK (naam meegegeven door Gradle, anders de nieuwste in `release\` of `app\build\outputs\apk\release\`) en voert uit:

```
gh release upload VoiceTally-AI <apk> --clobber
```

`--clobber` overschrijft een bestaand asset met dezelfde naam. Dat is het "hotfix"-mechanisme van sectie 3.3. Vereist GitHub CLI (`gh`), aangemeld.

> **Belangrijk:** de APK moet met **dezelfde ondertekeningssleutel** gebouwd zijn als de geïnstalleerde app, anders weigert Android de update. Zie sectie 10.

## 3. Hoe de app een update herkent (`AppUpdateManager`)

### 3.1 Ophalen (`refreshFromGithub(context, allowCache)`)
Draait op `Dispatchers.IO`, geeft `Result<UpdateState>` terug.
1. Leest de geïnstalleerde `versionName` en `longVersionCode` via `PackageManager`.
2. Is `allowCache = true` en is de laatste controle jonger dan **2 uur** (`CACHE_TTL_MS`)? Dan wordt de opgeslagen momentopname teruggegeven zonder netwerk.
3. Anders: OkHttp-GET naar de API met `Accept: application/vnd.github+json` en `User-Agent: VoiceTally-Android`. Een niet-2xx-antwoord geeft een fout (`HTTP nnn bij updatecontrole`).
4. Per asset in `assets[]`: naam tegen het patroon, `browser_download_url`, `digest` (GitHub levert `sha256:<hex>`; het voorvoegsel wordt verwijderd) en `updated_at` (anders `published_at` van de release).
5. Sorteert aflopend op `ParsedVersion` (major, minor, patch, build). Het eerste item is de nieuwste.
6. Bepaalt `updateAvailable` (3.2) en slaat een momentopname op in DataStore (3.4).

Alle assets worden bewaard in `UpdateState.allAssets`. Daarmee werkt ook **terugdraaien naar een oudere versie** (zie 6.3).

### 3.2 Vergelijking (`isUpdateAvailable`)
Er is een update als:
1. `remote > lokaal` volgens `ParsedVersion.compareTo` (versienaam), **of**
2. `remote.versionCode > lokale longVersionCode`, **of**
3. **hotfix met dezelfde versie:** remote en lokaal zijn gelijk **en** de `updated_at` van het asset ligt meer dan **60 seconden** na `lastUpdateTime` van de geïnstalleerde app (`PackageInfo.lastUpdateTime`).

Punt 3 vangt een opnieuw geüploade APK met dezelfde naam op. Let op: dit werkt alleen als de nieuwe APK ná de installatietijd geüpload is; installeert iemand de oude versie ná de upload, dan is er geen update meer.

### 3.3 `ParsedVersion`
Zoekt `(\d+)\.(\d+)(?:\.(\d+))?` met optioneel `build N`, `bN` of `.N`. Ontbrekende delen worden 0. Zowel de bestandsnaam als de geïnstalleerde `versionName` ("4.0.1 build 3") gaan door dezelfde parser.

### 3.4 Opgeslagen momentopname (AppDataStore, Jetpack DataStore)
Sleutels (prefix `app_update_…`): `available`, `latest_version`, `latest_url`, `latest_sha256`, `latest_updated_at`, `last_check_at`, `last_prompted_version`, `pending_self_install_at`, `pending_self_..._from_version_code`.
- `getCachedState()` bouwt hieruit een `UpdateState` en **herberekent** `updateAvailable` ten opzichte van de nu geïnstalleerde versie. Zo blijft de badge correct na een installatie zonder netwerk.
- `clearUpdateAvailableFlag()` zet de vlag uit.

## 4. Hoe de gebruiker gewaarschuwd wordt

### 4.1 Achtergrondcontrole (elk uur)
- `AppUpdateWorker.scheduleHourlyCheck()` wordt in `VT5App.onCreate` aangeroepen (`PeriodicWorkRequest`, 1 uur, uniek werk `HourlyAppUpdateCheck`, beleid `KEEP`, voorwaarde `NetworkType.CONNECTED`).
- De worker roept `refreshFromGithub(allowCache = false)` aan. Succes geeft `success`, een fout geeft `retry`.
- Aanvullend roepen `HourlyAlarmManager` en `TellingAlarmHandler` (uur-alarmen tijdens een telling) hetzelfde aan, zodat de momentopname ook vers blijft als WorkManager vertraagd is.
- De worker toont **zelf geen melding**. Hij werkt alleen de momentopname bij; de badge verschijnt zodra het hoofdscherm opnieuw getoond wordt.

### 4.2 Hoofdscherm (`HoofdActiviteit.refreshAppUpdateBadge(showPrompt)`)
- Wordt aangeroepen bij het opstarten (`showPrompt = true`) en bij terugkeer in het scherm (`showPrompt = false`).
- Stappen:
  1. Toon meteen de badge `badgeAppUpdate` (rode ronde `TextView` met "!", in de hoek van de instellingenknop, in `layout/` en `layout-sw600dp/`) op basis van de **gecachte** staat.
  2. Doe direct een verse GitHub-controle (`allowCache = false`) en werk de badge bij. Netwerkfouten worden genegeerd; de laatste badge blijft staan.
  3. Bij `showPrompt` en een beschikbare update (en scherm nog actief): toon **één keer per versie** een dialoog "Nieuwe update beschikbaar" met **Nu updaten** / **Later**.
- **Eenmalig per versie:** de sleutel is `latestVersion` of, indien beschikbaar, `latestVersion|updatedAtIso`. Hij wordt vóór het tonen opgeslagen (`setLastPromptedUpdateVersion`). Tikt de gebruiker op "Nu updaten" en mislukt de flow, dan wordt de sleutel gewist (`onFailure`), zodat de dialoog opnieuw verschijnt.

### 4.3 Instellingenscherm (handmatig)
Sectie "App updates" met drie knoppen:
- **Controleer op update** (`btnCheckAppUpdate`): forceert een netwerkcontrole en toont een toast.
- **Download en installeer** (`btnInstallAppUpdate`): installeert de nieuwste.
- **Installeer vorige versie** (`btnShowAppRollback`): lijst van alle gevonden assets in een dialoog, met een bevestiging ("de huidige app wordt vervangen") vóór de installatie.
- Een tekst `tvUpdateStatus` (huidige versie, nieuwste versie, fouten) en een kopbadge `badgeAppUpdateHeader`.

## 5. Hoe de update rechtstreeks geïnstalleerd wordt (`AppUpdateInstaller`)

Een `AppUpdateInstaller(activity)` wordt als **veld** van de Activity gemaakt (`private val appUpdateInstaller = AppUpdateInstaller(this)`), omdat hij `registerForActivityResult` gebruikt. Dat moet vóór `STARTED` gebeuren; maak hem dus als propertyinitialisatie, niet later.

`startUpdate(asset?, onFailure?)`:
1. **Dubbelklikbeveiliging:** `isUpdating`-vlag; niets doen als de Activity eindigt.
2. Is `asset == null`: toon een voortgangsdialoog ("Nieuwste versie ophalen…"), doe een verse controle en kies `latestAsset`. Geen assets: toast `update_no_versions`.
3. **Toestemming "Onbekende apps installeren":** `packageManager.canRequestPackageInstalls()`. Zo niet: toon een (glass-)dialoog met uitleg en de knop "Open installatie-instellingen". Die opent `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` met `package:<naam>` via een `StartActivityForResult`-launcher. Bij terugkomst: is de toestemming er nu, dan gaat de flow verder met hetzelfde asset (`pendingAsset`); zo niet, toast `update_permission_still_denied` en `onFailure`.
4. **Notificatietoestemming** (`POST_NOTIFICATIONS`, Android 13+): eenmalig per `AppUpdateInstaller`-instantie gevraagd (`hasRequestedNotificationPermission`). Het resultaat (ja of nee) laat de flow doorgaan; zonder toestemming ontbreekt enkel de melding na de update.
5. **Download** (`AppUpdateManager.downloadAsset`) met een voortgangsdialoog (`ProgressDialogHelper`), UI-updates gethrottled op 150 ms, percentage en MB.
6. **Marker schrijven** (`AppDataStore.markPendingSelfUpdate(fromVersionCode)`) op `Dispatchers.IO`. Een fout hierbij is niet fataal (alleen gelogd).
7. **Installer openen** (`openPackageInstaller`): `FileProvider.getUriForFile(activity, "<pakket>.fileprovider", apk)` en een `ACTION_VIEW`-intent met MIME `application/vnd.android.package-archive`, `FLAG_GRANT_READ_URI_PERMISSION` en `FLAG_ACTIVITY_NEW_TASK`. Android toont zelf het installatievenster; de gebruiker moet bevestigen. De app wordt door Android gestopt en vervangen.
8. Bij een downloadfout: dialoog met de foutmelding en **Opnieuw proberen** / **Sluiten**.

Opmerking: er wordt de klassieke `ACTION_VIEW`-aanpak gebruikt, **niet** de `PackageInstaller`-sessie-API. Dat is eenvoudiger, maar vraagt altijd een gebruikersbevestiging en kan niet stil installeren.

### 5.1 Downloaden en controleren (`downloadAsset`)
1. OkHttp-GET op `browser_download_url` (`Accept: application/octet-stream`).
2. Schrijft eerst naar `cacheDir/<naam>.part` met een buffer van 16 KB; `ensureActive()` per blok, zodat annuleren werkt. Oude `.part` wordt eerst verwijderd.
3. **Controle 1 (pakketidentiteit):** `getPackageArchiveInfo` moet de eigen `packageName` geven, anders fout. Zo wordt nooit een vreemd pakket geïnstalleerd.
4. **Controle 2 (SHA-256):** berekend en vergeleken met het door GitHub opgegeven `digest`. Let op: bij een **verschil** wordt de installatie **niet** geweigerd. Er wordt enkel de momentopname bijgewerkt met de echte hash (bedoeld voor opnieuw geüploade hotfixes waar de API-digest nog verouderd kan zijn). De harde bescherming tegen een foute of gemanipuleerde APK is daarom de **handtekeningcontrole van Android** zelf (zelfde sleutel vereist).
5. Ruimt andere oude APK's in de cache op die het patroon matchen.
6. Hernoemt `.part` naar de definitieve naam (met kopie als fallback). Bij elke uitzondering wordt het `.part`-bestand verwijderd.
7. Geeft het `File` terug.

## 6. Na de installatie (`PackageReplacedReceiver`)

- Geregistreerd in de manifest met `android.intent.action.MY_PACKAGE_REPLACED`, `exported="false"`, `enabled="true"`. Deze broadcast wordt alleen aan de eigen app gestuurd na een update.
- Gebruikt `goAsync()` en een coroutine (via `VT5App.appScope`, anders een eigen scope) met een **time-out van 4 s**, en roept altijd `pendingResult.finish()` aan.
- Stappen:
  1. `cleanupCachedApks`: verwijdert alle `VT-AI…apk` en `.part` uit `cacheDir`.
  2. Is de gecachte staat niet meer "update beschikbaar": wis de badge-vlag.
  3. `consumePendingSelfUpdateIfUpgraded(currentVersionCode)`: leest en **wist** de marker; geeft `true` als de marker bestaat, nieuw genoeg is, en `currentVersionCode > fromVersionCode`. Zo krijgt men **alleen** een melding na een update die via de app zelf gebeurde, niet na een installatie via ADB of een andere weg.
  4. Zo ja: `AppUpdateNotificationHelper.showAppUpdatedNotification` ("VT5 is bijgewerkt: versie x geïnstalleerd, tik om te openen"), een heads-up (`IMPORTANCE_HIGH`, kanaal `vt5_app_updates`, ID 5001) die `HoofdActiviteit` schoon opent (`NEW_TASK | CLEAR_TOP | CLEAR_TASK`). Overgeslagen als de meldingstoestemming ontbreekt of meldingen uitstaan.
  5. Alleen als `Settings.canDrawOverlays()` waar is, wordt `HoofdActiviteit` ook direct gestart. Op Android 13–15 blokkeert het systeem anders stilzwijgend een activiteitsstart vanuit een receiver.

## 7. Wat je in het nieuwe project nodig hebt (porteerlijst)

### 7.1 Manifest
```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<!-- optioneel, voor het direct heropenen na update: SYSTEM_ALERT_WINDOW -->

<receiver android:name=".features.update.PackageReplacedReceiver"
          android:enabled="true" android:exported="false">
    <intent-filter>
        <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
    </intent-filter>
</receiver>

<provider android:name="androidx.core.content.FileProvider"
          android:authorities="${applicationId}.fileprovider"
          android:exported="false" android:grantUriPermissions="true">
    <meta-data android:name="android.support.FILE_PROVIDER_PATHS"
               android:resource="@xml/file_provider_paths" />
</provider>
```
`res/xml/file_provider_paths.xml` moet minstens `<cache-path name="update_apk_cache" path="." />` bevatten (de APK staat in `cacheDir`). VT5 heeft er ook `files-path`, dat voor de update niet nodig is.

### 7.2 Dependencies
OkHttp, WorkManager (`androidx.work:work-runtime-ktx`), DataStore Preferences, Coroutines, AppCompat, Core-KTX (voor `FileProvider`, `NotificationCompat`). JSON gebeurt met `org.json` (Android-ingebouwd).

### 7.3 Te kopiëren en aan te passen
Kopieer de vijf bestanden uit `features/update/`. Pas aan:
- In `AppUpdateManager`: `OWNER`, `REPO`, `TAG`, de **regex** (`VT-AI` vervangen door de nieuwe bestandsprefix), het `User-Agent`, de bestandsnaam in `getCachedState` (`VT-AI.<versie>.apk`).
- In `AppUpdateInstaller` en `PackageReplacedReceiver`: afhankelijkheden op `R.string.*`, `DialogStyler`, `ProgressDialogHelper`, `HoofdActiviteit` (hoofdscherm), `VT5App.appScope`. Vervang of vereenvoudig die in het nieuwe project.
- `AppDataStore`: kopieer de update-sleutels en functies (`UpdateSnapshot`, `setUpdateSnapshot`, `getUpdateSnapshot(Flow)`, `get/setLastPromptedUpdateVersion`, `markPendingSelfUpdate`, `consumePendingSelfUpdateIfUpgraded`, `clearUpdateAvailableFlag`).
- `AppUpdateNotificationHelper`: kanaalnaam, icoon (`ic_action_refresh`) en hoofdscherm-klasse.
- Strings: alle `update_*`, `install_unknown_sources_title`, `badge_warning`, `annuleer`, `sluiten`.
- In de `Application`-klasse: `AppUpdateWorker.scheduleHourlyCheck(applicationContext)`.
- In het hoofdscherm: een badge-`TextView` en `refreshAppUpdateBadge` (sectie 4.2).
- Een instellingen-sectie met drie knoppen (sectie 4.3) is optioneel.

### 7.4 Build en release
- Neem de versielogica uit `build.gradle.kts` over (`version.properties`, `semverToVersionCode`, release-detectie, `buildConfigField`).
- De regex, de bestandsnaam in `upload-release.ps1` en de tag moeten overeenkomen.
- Maak éénmalig handmatig de GitHub Release met de gekozen tag aan (`gh release create <tag>`), vóór het eerste `upload`.
- **Houd de sleutel (keystore) stabiel.** Verlies of wissel je die, dan kan geen bestaande installatie nog bijwerken zonder verwijderen.

## 8. Teststappen voor het nieuwe project
1. Installeer versie 1, upload versie 2 naar de release, open de app: badge en dialoog moeten verschijnen.
2. Tik "Nu updaten", zonder toestemming: instellingenscherm "onbekende apps" moet openen en daarna automatisch verder gaan.
3. Controleer download, installatie, melding "bijgewerkt", en het verdwijnen van de badge.
4. Test hotfix: upload dezelfde versie opnieuw met `--clobber`.
5. Test zonder internet: badge blijft op gecachte staat, geen crash.
6. Test een APK met een andere pakketnaam in de release: moet geweigerd worden.
7. Test annuleren en een afgebroken download (geen `.part`-resten).
8. Test op telefoon én tablet (badge in beide layouts).

## 9. Bekende zwakke punten in de huidige implementatie (verbeter dit bij het porteren)
1. **SHA-256 is niet bindend.** Een afwijkende hash blokkeert de installatie niet; bovendien kijken `showDownloadFailureDialog` naar de meldingen "Checksum mismatch" en "APK metadata mismatch", die nergens meer worden gegooid (dode foutteksten). Maak de controle in het nieuwe project bindend, of controleer de **handtekening-certificaathash** van de gedownloade APK met `getPackageArchiveInfo(..., GET_SIGNING_CERTIFICATES)` tegen de eigen handtekening.
2. **Geen hervatbare download**; de APK wordt bij een fout volledig opnieuw gedownload.
3. **`ACTION_VIEW`-installatie** vereist altijd een bevestiging. Wil je een nettere ervaring (voortgang, resultaat, mogelijk stil via `setRequireUserAction(USER_ACTION_NOT_REQUIRED)` voor Android 12+), gebruik dan `PackageInstaller.Session`.
4. **Hotfix-detectie op tijdstempel** is fragiel (klokverschil, herinstallatie). Een beter alternatief is een eigen `latest.json` of het opnemen van het buildnummer in de bestandsnaam bij elke upload (zoals nu al standaard gebeurt).
5. **Publieke GitHub-API zonder token:** limiet van 60 aanvragen per uur per IP. Elk uur controleren per toestel is meestal veilig, maar veel toestellen achter hetzelfde netwerk kunnen de limiet raken. Een `If-None-Match`-/ETag-aanpak of een statisch JSON-bestand op GitHub Pages lost dit op.
6. **Release-builds met `isMinifyEnabled = true`** (en ook debug): `org.json` en OkHttp werken zonder extra regels, maar controleer R8-regels voor de receiver en de worker in het nieuwe project.
7. Het dialoogvenster bij ontbrekende installatietoestemming is een gewone `AlertDialog` met `DialogStyler`; in het nieuwe project kies je zelf de stijl.

## 10. Beveiligingsoverwegingen
- De APK komt uit een publieke GitHub-release. Wie schrijftoegang tot die repo of release krijgt, kan een update uitrollen. Beveilig het GitHub-account met 2FA en beperk de rechten.
- Android installeert alleen een update met **dezelfde ondertekening**; dat is de belangrijkste bescherming. Bewaar de keystore veilig buiten de repo.
- `REQUEST_INSTALL_PACKAGES` is gevoelig voor Google Play-beleid. Dit systeem is bedoeld voor **zij-geladen** (buiten Play) distributie. In een Play Store-versie moet het uitgeschakeld worden (bijvoorbeeld via een aparte build flavor), anders kan de app geweigerd worden.
- De `FileProvider` is `exported="false"`; de rechten worden per intent met `FLAG_GRANT_READ_URI_PERMISSION` verleend.
