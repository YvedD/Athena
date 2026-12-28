# Athena — Project- en Agentrichtlijnen

Deze richtlijnen gelden **altijd** bij het werken aan het Android-project **Athena** (`be.npmiddenkust.athena`).

---

## 1. Harde werkafspraken

1. **Nooit unit tests uitschrijven:** Schrijf nooit nieuwe unit tests (geen bestanden of testmethodes toevoegen onder `src/test/` of `src/androidTest/`). Verifieer wijzigingen via een Gradle build-check (`assembleDebug`).
2. **Altijd de huisstijl 'Glassmorph' respecteren en implementeren:** Elke nieuwe of gewijzigde UI (schermen, kaarten, dialogen, knoppen, invoervelden, spinners en dropdowns) volgt strikt de Glassmorph-huisstijl zoals vastgelegd in `GLASSMORPH-HUISSTIJL.md`.
3. **Na elke codeaanpassing vragen over 'Wat is nieuw?':** Vraag na **elke** codeaanpassing expliciet aan de gebruiker of er een nieuwe *"Wat is nieuw?"*-tekst moet worden uitgeschreven.

---

## 2. Glassmorph-huisstijl (verplicht)

- **Leidraad:** Raadpleeg `GLASSMORPH-HUISSTIJL.md`, `app/src/main/res/values/colors_vt5_glass.xml`, `app/src/main/res/values/colors.xml` en `app/src/main/res/values/themes.xml`.
- **Geen losse hex-codes of vlakke standaardstijlen:** Gebruik uitsluitend de bestaande glass-kleurtokens (`vt5_glass_card_bg`, `vt5_glass_subcard_bg`, `vt5_glass_cyan_stroke`, `vt5_glass_cyan_bright`, `vt5_glass_divider`, `vt5_glass_title_text`, `vt5_glass_subtitle_text`), styles (`Widget.VT5.*`) en glass-drawables (`bg_vt5_glass_*`, `vt5_btn_glass_*`).
- **Spinners & dropdowns:** Nooit standaard witte Android-dropdowns (`simple_list_item_1` zonder popup-achtergrond). Gebruik altijd donkere glass-achtergronden (`bg_vt5_glass_spinner`, `bg_vt5_glass_dropdown`) en aangepaste item-layouts met minimaal 44dp tikhoogte.
- **Dialogen:** Floating glassmorph-dialogen gebruiken een transparant venster met een `MaterialCardView` (`vt5_glass_card_bg`, hoekradius 20dp, rand `vt5_glass_cyan_stroke` 1,5dp en `bg_vt5_glass_top_highlight`).
- **Leesbaarheid in het veld:** Tekst nooit kleiner dan 11sp, duidelijke contrasten en tikdoelen van minstens 44dp. Houd bij kaart- en navigatieschermen rekening met de roodlicht-nachtzichtmodus (`NightVisionHelper`).

---

## 3. 'Wat is nieuw?'-beleid (verplicht bij grote wijzigingen)

Athena heeft op het startscherm (`StartActivity`, `activity_start.xml`) een eigen **Wat is nieuw**-icoon (`whats_new_info`) met ongelezen-badge (`whats_new_badge`) dat een zwevende Glassmorph-dialoog (`dialog_whats_new.xml` via `WhatsNewDialogHelper.kt`) opent.

### Wanneer een nieuwe tekst genereren?
- **Na elke codeaanpassing:** Vraag de gebruiker aan het einde van je antwoord altijd expliciet of er een nieuwe *"Wat is nieuw?"*-tekst moet worden uitgeschreven.
- **Na elke grote codewijziging** (nieuwe functionaliteit, merkbare verbetering voor veldmedewerkers of wijziging in bediening/protocol): genereer een nieuwe *"Wat is nieuw?"*-editie zodra de gebruiker dit wenst of bij een grote feature-oplevering.

### Hoe toevoegen?
- **Bestand:** `app/src/main/java/be/npmiddenkust/athena/WhatsNewCatalog.kt`
- Voeg een nieuw `WhatsNewRelease`-object **bovenaan** `WhatsNewCatalog.releases` toe met een **strikt hoger `id`** (bv. `2` → `3`).
  - Door dit oplopende `id` toont `WhatsNewPreferences` de dialoog automatisch weer één keer bij het opstarten — ook bij gebruikers die een eerdere versie op *"Niet meer tonen"* hadden gezet.
- **Historie altijd behouden:** Verwijder of overschrijf **nooit** oudere `WhatsNewRelease`-edities. Alle oudere *"Wat is nieuw?"*-teksten moeten beschikbaar blijven via de **spinner-selectie** bovenaan de dialoog.
- **Versienummer:** Werk bij een nieuwe grote release zo nodig ook `VERSION_NAME` in `app/version.properties` bij zodat versienaam en release-label op elkaar aansluiten.

### Schrijfstijl voor 'Wat is nieuw'-teksten
- **Voor gewone mensen:** Schrijf kort, helder en begrijpelijk Nederlands, gericht op vrijwilligers en veldmedewerkers. Vermijd technisch jargon (geen klassennamen en geen termen zoals *Room*, *SAF*, *Coroutines*, *ViewBinding*, *OSRM* of *ForegroundService*).
- **Met kleine voorbeeldjes:** Voeg bij nieuwe of vernieuwde functies waar nuttig een kort, concreet praktijkvoorbeeld toe in het `example`-veld (bv. *"Voorbeeld: ..."*).
- **Duidelijke structuur:** Gebruik de badges `WhatsNewBadge.NEW`, `WhatsNewBadge.IMPROVED` of `WhatsNewBadge.BASE`, en vat indien nuttig eerdere kernfuncties kort samen in `earlierHighlights`.

---

## 4. Technische projectcontext & build-verificatie

- **Architectuur:** Android XML/Views, Material 3, ViewBinding (geen Jetpack Compose), Kotlin & Java, Room-database, OSMDroid.
- **Build-check:** Controleer na elke codewijziging dat de app foutloos compileert met Gradle (`:app:assembleDebug`).
