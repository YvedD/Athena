# Glassmorph-huisstijl (VT5 Frosted Glass – Dark)

Leidraad voor een consistente "frosted glass"-UI in een klassieke Android **XML/Views**-app (Material 3, View Binding, geen Compose). Geschreven om 1-op-1 in een ander project over te nemen.

## 1. Filosofie

- **Donker glas boven een foto-achtergrond:** een (vervaagde) achtergrondfoto, een donkere halfdoorzichtige scrim en daarboven semi-transparante kaarten met een fijne cyaan rand.
- **Leesbaarheid buiten (zon) gaat voor schoonheid:** data-zware schermen gebruiken de *sterke* scrim; witte titels, minimum tekstgrootte 11sp, grote tikdoelen (≥ 44dp).
- **Eén bron van waarheid:** nooit losse hex-codes in layouts. Alles via tokens (kleuren), styles en drawables.
- **Nooit mixen** met vlakke, ondoorzichtige "oude" stijlen.

## 2. Waar staan de parameters? (bestanden om de stijl te bewaken)

| Doel | Bestand / locatie |
|---|---|
| Kleurtokens (glass) | `res/values/colors_vt5_glass.xml` |
| Basiskleuren / legacy + status (`vt5_white`, `vt5_green`, `vt5_orange`, `vt5_red`) | `res/values/colors.xml` |
| Popup-/dialoogkleuren | `res/values/popup_colors.xml` |
| Thema (`Theme.VT5.Dark`, `.Splash`, `.GlassDatePicker`, `.NumberPicker`) en alle `Widget.VT5.*` / `ThemeOverlay.VT5.*` styles | `res/values/themes.xml`, `res/values/styles.xml` |
| Custom attributen van de backdrop-view | `res/values/attrs.xml` |
| Maten/spacing | `res/values/dimens.xml` |
| Glass-vormen (panelen, chips, badges, dropdown, dialog, highlight) | `res/drawable/bg_vt5_glass_*.xml` |
| Knoppen en invoervelden | `res/drawable/vt5_btn_glass_*.xml`, `vt5_btn_selector.xml` (+ `vt5_btn_checked/unchecked/pressed`), `vt5_input_background.xml` |
| Achtergrondfoto's | `res/drawable-nodpi/*.webp` |
| Backdrop-view (blur + dim) | `core/ui/AdaptiveBackdropView.kt` |
| Dialogen/popups | `core/ui/DialogStyler.kt`, `PopupThemeHelper.kt`, `ProgressDialogHelper.kt` |
| Runtime-thema helper | `core/ui/VT5GlassTheme.kt` |
| Gebruikers-kleurvoorkeuren (compatibiliteit) | `core/ui/UiColorPrefs.kt` |
| Tablet-varianten van elk scherm | `res/layout-sw600dp/` (zelfde bestandsnaam en view-IDs als `res/layout/`) |

> Wijzig een kleur, straal of rand **alleen** in deze bestanden; schermen volgen vanzelf. Bij overname in een nieuw project: kopieer deze set 1-op-1 en hernoem het prefix (`vt5_` → `app_`).

## 3. Kleurtokens (`colors_vt5_glass.xml`)

| Token | Waarde | Gebruik |
|---|---|---|
| `vt5_glass_overlay_bg` | `#85080E14` | Scrim, lichte hero-/menuschermen |
| `vt5_glass_overlay_bg_strong` | `#C2080E14` | Scrim, standaard voor lijsten, grids, grafieken, kaarten, veldschermen |
| `vt5_glass_card_bg` | `#CC121A24` | Sectiekaarten, dialoogkaarten |
| `vt5_glass_subcard_bg` | `#990E141D` | Invoervelden, grafiekputjes, geneste subpanelen, header/footer-balken |
| `vt5_glass_tile_bg` | `#AA121A24` | Standaard tegel/rij |
| `vt5_glass_tile_selected_bg` | `#C4103B2A` | Geselecteerd/actief (groen glas) |
| `vt5_glass_tile_recent_bg` | `#B3142636` | Recent/accent (cyaan glas) |
| `vt5_glass_tile_pending_bg` | `#BD2B1609` | In afwachting/aggregatie (warm) |
| `vt5_glass_cyan_stroke` | `#227CAF` | Standaard glasrand |
| `vt5_glass_cyan_bright` | `#38BDF8` | Actief/focus-accent, sectiekoppen, actieve badges, tint van controls |
| `vt5_glass_divider` | `#40227CAF` | 1dp scheidingslijnen (nooit grijs `#333`) |
| `vt5_glass_title_text` | `#FFFFFF` | Titels en primaire invoertekst |
| `vt5_glass_subtitle_text` | `#B0BEC5` | Subtitels, hints, metadata |
| `vt5_glass_accent_text` | `#227CAF` | Accenttekst |
| `vt5_green` / `vt5_orange` / `vt5_red` | zie `colors.xml` | Statusaccenten (ok / waarschuwing / destructief) |

Regels: tekst nooit kleiner dan **11sp**; geen ondoorzichtige zwarte of donkergrijze vlakken (`#000`, `#111`, `#1A1A1A`, `#222` …) als scherm- of kaartachtergrond.

## 4. Schermstructuur en achtergrondafbeeldingen

Elk Activity-scherm (telefoon **en** tablet) heeft als root een `FrameLayout` met `android:fitsSystemWindows="true"` en drie gestapelde lagen:

1. **`AdaptiveBackdropView`** (`match_parent` × `match_parent`) – toont een achtergrondfoto, gecentreerd bijgesneden (CENTER_CROP) en met hardware-blur (`RenderEffect`, API 33+) plus dim-laag. Attributen:
   - `app:backdropSrc` – de afbeelding (optioneel indien via standaard).
   - `app:backdropBlurRadius` – **20dp** telefoon / **24dp** tablet.
   - `app:backdropDimAlpha` – **0.22** telefoon / **0.24** tablet.
   - `app:backdropMaxEdgePx` – maximale decodeergrootte (geheugenbewaking).
2. **Scrim-`View`** (`match_parent`) met `vt5_glass_overlay_bg_strong` (data/veld) of `vt5_glass_overlay_bg` (hero/menu).
3. **Voorgrondcontainer** met eigen header (geen standaard ActionBar): terugknop (`Widget.VT5.Button.Outlined`), vette titel in `vt5_glass_title_text`, optioneel een pill-badge (`bg_vt5_glass_badge`) en een 1dp-lijn `vt5_glass_divider`.

### Achtergrondafbeeldingen (aanbevolen werkwijze)
- Gebruik per **functioneel domein** één eigen achtergrondfoto, zodat een scherm herkenbaar blijft: bv. een foto voor het startscherm/formulieren, een voor het actieve werkscherm (tellen/invoer), een voor beheer-/instellingenschermen en een voor het splash-scherm.
- Bewaar ze in `res/drawable-nodpi/` (niet geschaald per dichtheid) en **uitsluitend als geoptimaliseerde `.webp`**. Nooit multi-MB PNG/JPEG committen.
- Kies foto's met rustige, niet te lichte vlakken; de blur + scrim zorgen voor contrast, maar een erg drukke foto blijft storen.
- Een nieuw scherm kiest de foto van zijn domein; een nieuw domein krijgt een nieuwe `.webp`.

## 5. Kaarten, tegels, grafieken en kaarten (maps)

- **Sectiekaart:** `MaterialCardView`, `cardBackgroundColor=vt5_glass_card_bg`, hoek **14dp** (telefoon) / 16–18dp (tablet), `strokeColor=vt5_glass_cyan_stroke`, `strokeWidth` 1,2–1,5dp, bovenaan een 2dp-lijn `bg_vt5_glass_top_highlight` (horizontale cyaan gradient die uitdooft).
- **Sectiekop in een kaart:** HOOFDLETTERS, 11–12sp, vet, `letterSpacing=0.08`, kleur `vt5_glass_cyan_bright`.
- **Aanklikbare tegel / lijstitem:** `MaterialCardView` met `vt5_glass_tile_bg`, hoek 12–14dp, rand `vt5_glass_cyan_stroke`, binnenglans `bg_vt5_glass_tile_sheen`. Voor niet-kaart-containers: `bg_vt5_glass_panel` (kaart-look, 14dp) of `bg_vt5_glass_subpanel` (12dp, `subcard_bg`).
- **Grafieken:** plaats ze in een `bg_vt5_glass_subpanel` / `vt5_glass_subcard_bg`-putje, nooit op volle zwarte achtergrond.
- **Kaarten (maps):** in een afgeronde `MaterialCardView`; zwevende knoppen met `backgroundTint=vt5_glass_card_bg` en `tint=vt5_glass_cyan_bright`.
- **Lijsten:** `RecyclerView` + `ListAdapter`/`DiffUtil`; geen `notifyDataSetChanged()`.

## 6. Knoppen, chips en badges

Altijd `android:textAllCaps="false"`.

| Rol | Opbouw |
|---|---|
| **Primair** (Opslaan, Verder, Toevoegen) | `style=Widget.Material3.Button`, `background=@drawable/vt5_btn_glass_primary` (blauw glas `#7709334D`, groene rand `#80D97A` 2dp, hoek 16dp), `backgroundTint=@null`, tekst `vt5_white`, `rippleColor=#40D97A` |
| **Secundair / annuleren** | zelfde stijl, `background=@drawable/vt5_btn_glass_secondary`, `rippleColor=#40117CAF` |
| **Outlined / navigatie / toggle** | `Widget.VT5.Button.Outlined` (varianten `.Compact`, `.IconOnly`), selector `vt5_btn_selector` (`unchecked`/`checked`/`pressed`) |
| **Dynamische tint** (code wijzigt `backgroundTintList`) | `Widget.VT5.Button` |
| **Destructief** (Verwijderen, Wissen) | `Widget.VT5.Button.Outlined` + `textColor=vt5_red` + `strokeColor=vt5_red` |
| **Status-knoppen** (bv. weer) | `vt5_btn_glass_weather_idle` / `_loaded` |
| **Filterchip / pill** | actief `bg_vt5_glass_chip_active` (vulling `#AA0E3B54`, rand 1,5dp `cyan_bright`), inactief `bg_vt5_glass_chip_inactive` (vulling `#88121A24`, rand 1dp `#66227CAF`); beide volledig afgerond (999dp). Min. hoogte 44dp, vette tekst; actieve tekst `vt5_white`, inactieve `vt5_glass_subtitle_text` |
| **Badges** | `bg_vt5_glass_badge`, `_badge_world`, `bg_vt5_glass_spinner_badge`, en statusbadges (`bg_badge_available`, `_reconstructed`, `_todo`) |
| **Vinkjes** | `bg_vt5_check_checked` / `bg_vt5_check_unchecked` |
| **Checkbox / Radio / Tabs** | tint `vt5_glass_cyan_bright` (of `vt5_green`/`vt5_orange`); `TabLayout`: achtergrond `vt5_glass_subcard_bg`, indicator `vt5_glass_cyan_bright` |

## 7. Invoer, dropdowns en spinners

- `TextInputLayout`: **altijd** `Widget.VT5.TextInputLayout.Glass` (dicht formulier: `.Glass.Compact`), voor uitklapmenu's `.Glass.Dropdown` / `.Glass.Dropdown.Compact`. Nooit kale of `Widget.MaterialComponents.*`.
- Dropdown-items: `item_vt5_glass_dropdown` als layout en `bg_vt5_glass_dropdown` (vulling `#EB121A24`, rand 1,5dp, hoek 12dp) als popup-achtergrond (`setDropDownBackgroundResource` of `android:popupBackground`). Nooit `simple_list_item_1` (geeft witte popup).
- Losse `EditText`/`Spinner`: `android:background=@drawable/vt5_input_background` (subcard-vulling, 1dp cyaanrand, hoek 10dp) + `popupBackground=@drawable/bg_vt5_glass_dropdown`.

## 8. Dialogen en popups

- **AlertDialog:** nooit onopgemaakt tonen; altijd `DialogStyler.apply(dialog)` (→ `PopupThemeHelper`, `ThemeOverlay.VT5.GlassAlertDialog`, achtergrond `bg_vt5_glass_dialog` – kaartkleur, 1,5dp rand, hoek 20dp, dim 0,55, blur-achter op Android 13+). Eigen view in een AlertDialog: root **transparant** laten (anders dubbele rand).
- **Eigen `Dialog`:** root `MaterialCardView` (hoek 20dp, `card_bg`, `cyan_stroke`, top-highlight). Vóór `show()`: `PopupThemeHelper.configureGlassWindowOnly(dialog, useTransparentWindow = true)` (voorkomt witte flits); ná `show()`: `PopupThemeHelper.applyDialogWindow(dialog, context)`.
- **Voortgang en datums:** `ProgressDialogHelper.show/dismissSafely`, `Theme.VT5.GlassDatePicker`.
- **Bewuste uitzondering:** een kritisch infoscherm mag ondoorzichtig wit/rood zijn voor maximale leesbaarheid in fel licht (eigen `floating_info_*`-kleuren). Niet omzetten naar glas.

## 9. Responsief (telefoon / tablet)

- Elk scherm in `layout/` heeft een tegenhanger in `layout-sw600dp/` met **identieke view-IDs**.
- Tablet: iets grotere stralen (16–18dp), blur 24dp, dim 0,24, en multi-kolom/master-detail waar zinvol. Ontbrekende of afwijkende IDs tussen beide mappen zijn een bug.

## 10. Verboden (anti-regressie)

- Ondoorzichtige scherm-/kaartachtergronden (`#000`, `#111111`, `#1A1A1A`, `#222222`, `vt5_black`, `vt5_dark_gray`) en vlakke gekleurde titelbalken.
- `Widget.MaterialComponents.*` of een kale `Button` zonder glass-stijl/drawable.
- Witte standaard-dropdowns (geen `popupBackground`).
- Grijze scheidingslijnen buiten `vt5_glass_divider`; tekst < 11sp.
- Multi-MB PNG/JPEG-achtergronden.

## 11. Checklist voor een nieuw scherm

1. Root `FrameLayout` + `fitsSystemWindows`; `AdaptiveBackdropView` met de `.webp` van het domein.
2. Scrim (`overlay_bg_strong` of `overlay_bg`).
3. Header: terugknop (Outlined), titel, optioneel badge, `glass_divider`.
4. Inhoud in sectiekaarten/tegels met glass-tokens; geen hex-codes.
5. Knoppen volgens tabel §6, invoer volgens §7, dialogen volgens §8.
6. Tablet-layout met dezelfde IDs aanmaken.
7. Controle: contrast in zon, tekst ≥ 11sp, tikdoelen ≥ 44dp.

## 12. Overnemen in een ander project

1. Kopieer de bestanden uit §2 (kleuren, styles, thema, attrs, `bg_*`/`btn_*`/`input_*` drawables, `AdaptiveBackdropView`, dialoog-helpers).
2. Hernoem het prefix en pas (indien gewenst) enkel de tokens in `colors_vt5_glass.xml` aan (bv. een andere accentkleur dan cyaan).
3. Voeg eigen `.webp`-achtergronden toe aan `drawable-nodpi/` (één per domein).
4. Activeer het thema (`Theme.VT5.Dark` of hernoemd) in `AndroidManifest.xml`; `minSdk` 33 maakt de blur beschikbaar (lager: de view valt terug op enkel dim).
5. Werk deze leidraad bij zodra een token, straal of component wijzigt.
