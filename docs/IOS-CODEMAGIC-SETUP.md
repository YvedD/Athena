# Athena iOS bouwen & uitrollen via Codemagic.io (zonder Mac)

Met deze korte handleiding bouw en publiceer je **Athena** (`be.npmiddenkust.athena`) rechtstreeks vanuit Git naar **Apple TestFlight** via **Codemagic.io** (`mac_mini_m2`).

---

## Stap 1 — App & API-sleutel aanmaken in App Store Connect

1. Ga naar [appstoreconnect.apple.com](https://appstoreconnect.apple.com) (met een betaald **Apple Developer Program**-account).
2. **Bundle ID registreren** *(eenmalig)*:
   - Open [developer.apple.com/account/resources/identifiers](https://developer.apple.com/account/resources/identifiers) → **+** → **App IDs** → **App**.
   - Vul als **Explicit Bundle ID** in: `be.npmiddenkust.athena`, naam: `Athena`.
3. **App aanmaken in App Store Connect** *(eenmalig)*:
   - Ga naar **Apps** → **+** → **Nieuwe app**.
   - Kies **iOS**, naam **Athena**, primaire taal **Nederlands**, Bundle ID `be.npmiddenkust.athena`, SKU bv. `athena-ios`.
   - Noteer onder **App-informatie** het numerieke **Apple ID** (optioneel voor automatische build-nummercontrole).
4. **App Store Connect API-sleutel aanmaken** *(eenmalig)*:
   - Ga naar **Gebruikers en toegang** → tabblad **Integraties** → **App Store Connect API** → **Team Keys** → **+**.
   - Geef de sleutel een naam (bv. `Codemagic`) en rol **App Manager** (of **Admin**).
   - Download het `.p8`-bestand (**kan maar één keer!**) en noteer de **Issuer ID** en **Key ID**.

---

## Stap 2 — Koppelen in Codemagic.io

1. Meld je aan op [codemagic.io](https://codemagic.io) en klik op **Add application** → kies je Git-provider en selecteer de **Athena**-repository (projecttype: **Other / codemagic.yaml**).
2. Ga naar **Teams** → **Personal Account / Team settings** → **Integrations** → **App Store Connect** → **Manage keys** → **Add key**:
   - **App Store Connect API key name:** `codemagic` *(exact deze naam staat in `codemagic.yaml`)*
   - **Issuer ID**, **Key ID** en het gedownloade **`.p8`-bestand** invullen → **Save**.
3. *(Optioneel)* Vul in `codemagic.yaml` (of via **Environment variables** in de Codemagic UI) je numerieke `APP_STORE_APPLE_ID` in zodat TestFlight nooit een dubbel build-nummer weigert.

---

## Stap 3 — Eerste TestFlight-build starten

1. Open de **Athena**-app in Codemagic → klik op **Start new build**.
2. Selecteer je branch **`master`** en workflow **`Athena iOS TestFlight`** (`ios-testflight`).
3. Klik op **Start new build**. Codemagic voert automatisch uit:
   - Versienummer (`VERSION_NAME`) en build-nummer (`BUILD_NUMBER`) lezen uit `app/version.properties`.
   - Kotlin Multiplatform + Compose Multiplatform framework compileren (`:composeApp:embedAndSignAppleFrameworkForXcode`).
   - Signing-profielen ophalen (`xcode-project use-profiles`), de `.ipa` bouwen en uploaden naar **TestFlight**.
4. Na ~10–15 minuten verschijnt de build in **App Store Connect → TestFlight**. Installeer de **TestFlight**-app op je iPhone/iPad om Athena te testen.

---

## Tips voor toekomstige releases

- **Versienummer ophogen:** Pas enkel `VERSION_NAME` en `BUILD_NUMBER` aan in `app/version.properties` — zowel Android als iOS nemen dit automatisch over.
- **Eigen app-icoon:** Plaats een eigen `1024×1024` PNG (zonder transparantie) als `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png`. Zolang dat bestand ontbreekt, genereert `codemagic.yaml` er automatisch één uit `app/src/main/res/drawable/favicon.jpeg`.
- **Bestanden in het veld:** Dankzij `UIFileSharingEnabled` en `LSSupportsOpeningDocumentsInPlace` verschijnt de map **Athena** direct in de Apple **Bestanden**-app onder *Op mijn iPhone / iPad*. De interne database en instellingen staan veilig afgeschermd in *Application Support* zodat gebruikers die niet per ongeluk kunnen verwijderen.
- **Apple Privacy Manifest:** `iosApp/iosApp/PrivacyInfo.xcprivacy` is al aanwezig en gekoppeld in Xcode voor de gebruikte Apple API's (bestandstijdstempels, systeem-uptime en voorkeuren).
