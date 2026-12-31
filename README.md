# Athena — Steenuil-inventarisatie voor het veld

**Athena** (`be.npmiddenkust.athena`, huidige versie **v2.1.0**) is een gespecialiseerde veldwerk-app ontwikkeld voor vrijwilligers en projectverantwoordelijken van **Natuurpunt Middenkust** voor de gestandaardiseerde inventarisatie van **Steenuil** (*Athene noctua*) volgens het veldprotocol van **Verwaerde et al. (1999)**.

De app bundelt de volledige workflow — van voorbereiding bij daglicht en routeplanning tot nachtelijk veldwerk met roodlicht-nachtzicht, protocolaudio, spraakpeiling en coördinator-totaalexport — in één overzichtelijke **Glassmorph**-interface op **Android** én **iOS**.

---

## Inhoudsopgave

1. [Startscherm, welkomstgids & Wat is nieuw?](#1-startscherm-welkomstgids--wat-is-nieuw)
2. [Eerste installatie, UTM-hokken, thuislocatie & offline kaarten](#2-eerste-installatie-utm-hokken-thuislocatie--offline-kaarten)
3. [Afspeelpunten vooraf verkennen](#3-afspeelpunten-vooraf-verkennen)
4. [Slimme routeplanner & navigatie](#4-slimme-routeplanner--navigatie)
5. [Veldkaart & volledig Steenuil-protocol](#5-veldkaart--volledig-steenuil-protocol)
6. [Waarnemingen beheren, verplaatsen & weergegevens](#6-waarnemingen-beheren-verplaatsen--weergegevens)
7. [Administratie, e-mailuitwisseling, coördinatorbeheer & Harde RESET](#7-administratie-e-mailuitwisseling-coördinatorbeheer--harde-reset)
8. [Installatie & updates (Android & iOS)](#8-installatie--updates-android--ios)
9. [Technische architectuur & bouwen](#9-technische-architectuur--bouwen)

---

## 1. Startscherm, welkomstgids & Wat is nieuw?

Op het startscherm kies je direct tussen **Afspeelpunten verkennen**, **Start navigatie**, **Start protocol**, **Overzichtskaart & waarnemingen** en **Administratie**.

- **Welkomstgids (`!`):** Korte praktijkuitleg voor nieuwe vrijwilligers, inclusief directe toegang tot de originele protocol-PDF (*Verwaerde et al., 1999*).
- **Wat is nieuw?:** Toont na elke update in gewone mensentaal (met praktijkvoorbeelden) wat er nieuw en verbeterd is. Oudere versies blijven altijd terug te lezen via de versiekeuzelijst.

<table>
  <tr>
    <td align="center"><img src="docs/athena_basis_uitleg_popup.webp" width="250" alt="Welkomstgids popup"/><br/><sub>Welkomstgids (deel 1)</sub></td>
    <td align="center"><img src="docs/athena_basis_uitleg2.webp" width="250" alt="Welkomstgids vervolg"/><br/><sub>Welkomstgids (deel 2)</sub></td>
    <td align="center"><img src="docs/wat_is_nieuw_functie.webp" width="250" alt="Wat is nieuw venster"/><br/><sub>Wat is nieuw?-overzicht</sub></td>
  </tr>
</table>

---

## 2. Eerste installatie, UTM-hokken, thuislocatie & offline kaarten

Via het tandwiel-icoon (**Instellingen**) stel je eenmalig alles in:

- **Eigen opslagmap (Android SAF / iOS Bestanden):** Bewaar je exports, imports en back-ups overzichtelijk op je toestel.
- **Profiel & thuislocatie:** Sla je naam, contactgegevens en vertrekpunt **"Thuis"** (via adres of kaartprikker) op.
- **Toegewezen 1 × 1 km UTM-hokken:** Kies je telhokken rechtstreeks op de kaart of typ codes zoals `DS9876` / `31U DS9876`.
- **Offline kaarttegels (Downloadmanager):** Download thuis op wifi de topografische NGI-kaarten en satellietbeelden van jouw UTM-hokken, zodat de kaart onderweg in de polder zonder mobiel bereik direct laadt.

<table>
  <tr>
    <td align="center"><img src="docs/installatie_saf_map_kiezen.webp" width="200" alt="Opslagmap kiezen"/><br/><sub>Opslagmap kiezen</sub></td>
    <td align="center"><img src="docs/mijn_utm_hokken.webp" width="200" alt="Mijn UTM-hokken"/><br/><sub>Mijn UTM-hokken</sub></td>
    <td align="center"><img src="docs/veldwerkkaart_thuislocatie.webp" width="200" alt="Thuislocatie op kaart"/><br/><sub>Thuislocatie kiezen</sub></td>
    <td align="center"><img src="docs/downloadmanager.webp" width="200" alt="Offline kaart downloadmanager"/><br/><sub>Offline downloadmanager</sub></td>
  </tr>
</table>

---

## 3. Afspeelpunten vooraf verkennen

Met **Afspeelpunten verkennen** zet je al bij daglicht — tijdens een voorafgaand plaatsbezoek of gewoon thuis op satellietbeeld — per kwadrant één vast afspeelpunt klaar, volledig los van telronde 1, 2 of 3.

- **Noord-boven verkenningskaart:** Rustige, niet-roterende kaart die je GPS-positie volgt, subtiel je afgelegde verkenningsspoor tekent en met één tik schakelt tussen **Topografisch**, **Satelliet** en **Nachtweergave**.
- **Pin vastpakken & verslepen:** Plaats een pin en sleep die vrij naar de ideale berm, inrit of boomgaard. Tijdens het slepen verschijnen live afstandsringen op **250 m** en **500 m**, krijg je een waarschuwing bij nabijgelegen afspeelpunten en worden UTM-hok en kwadrant automatisch bijgewerkt.
- **Automatisch hergebruikt:** Zowel de routeplanner als het nachtelijke protocol herkennen jouw vooraf verkende blauwe bakens (binnen 75 m gebruikt het protocol automatisch dat vaste punt, zodat ronde 1, 2 en 3 op precies dezelfde plek liggen).

<table>
  <tr>
    <td align="center"><img src="docs/afspeelpunten_vooraf_bezoeken.webp" width="280" alt="Afspeelpunten vooraf verkennen"/><br/><sub>Afspeelpunten vooraf verkennen met live 250 m / 500 m ringen</sub></td>
  </tr>
</table>

---

## 4. Slimme routeplanner & navigatie

Via **Start navigatie** berekent Athena een efficiënte **fiets- of autoroute** vanaf jouw thuislocatie langs minstens één volledig 1 × 1 km UTM-hok (4 kwadranten).

- Gebruikt automatisch jouw **vooraf verkende afspeelpunten** (en valt voor niet-verkende kwadranten terug op het kwadrantcentrum).
- Biedt **turn-by-turn navigatie** met gesproken begeleiding en roodlicht-nachtzicht.
- De routepunten zijn puur informatief en vervuilen je veldkaart niet; eenmaal ter plaatse sluit je de navigatie af en start je het protocol.

<table>
  <tr>
    <td align="center"><img src="docs/navigatie.webp" width="280" alt="Routeplanner en navigatie"/><br/><sub>Routeplanner langs toegewezen UTM-hokken</sub></td>
  </tr>
</table>

---

## 5. Veldkaart & volledig Steenuil-protocol

Tijdens het nachtelijke veldwerk combineert Athena de officiële Belgische **NGI CartoWeb.be** topografische kaarten, **Esri World Imagery** satellietbeelden, het **1 × 1 km UTM-raster** met **500 × 500 m kwadranten** en een volledig ingebouwd afspeelprotocol:

- **Compact protocolpaneel:** Chronometer, **Start / Pauze / Stop**, **Stop Protocol** en de **Bosuil-noodstop** overzichtelijk bij de hand, met inklapfunctie voor maximaal zicht op de kaart.
- **Betrouwbare achtergrond-audio & 5 min. naluisteren:** Het geluidsfragment blijft doorlopen met vergrendeld scherm, waarschuwt bij te laag volume en start na een reactie of afloop automatisch de **5 minuten naluisterfase**.
- **Afstandscirkels & kompasbevriezing:** Duidelijke cirkels op **100 m, 250 m en 500 m** rond je standplaats. Met het kompasbord rechtsonder bevries je met één tik het meedraaien van de kaart om nauwkeurig aan te prikken.
- **Spraakpeiling & snelkeuze (`+`):** Richt je toestel naar de roepende vogel en zeg bijvoorbeeld *"Steenuil 80 meter"* (kompasrichting wordt meteen vastgezet zodra je spreekt), of gebruik de `+`-snelknop om zonder pauzeren direct een steenuil of meerdere gelijktijdig roepende exemplaren (`◄- - - -►`) in te tekenen.
- **Roodlicht-nachtzicht & nulwaarnemingen:** Schakelt na zonsondergang automatisch over op donkere weergave met optioneel zacht rood licht. Geen reactie? Met één tik bewaar je een geldige nulwaarneming.

<table>
  <tr>
    <td align="center"><img src="docs/veldkaart1.webp" width="200" alt="Veldkaart met UTM-raster"/><br/><sub>Veldkaart & UTM-raster</sub></td>
    <td align="center"><img src="docs/overzichtkaart_satelietview.webp" width="200" alt="Overzichtskaart satellietweergave"/><br/><sub>Satellietweergave</sub></td>
    <td align="center"><img src="docs/protocol_scherm.webp" width="200" alt="Actief Steenuil-protocol"/><br/><sub>Actief Steenuil-protocol</sub></td>
    <td align="center"><img src="docs/waarneming_voorbeeld_op_kaart.webp" width="200" alt="Waarneming op de kaart"/><br/><sub>Waarneming & peiling op kaart</sub></td>
  </tr>
</table>

---

## 6. Waarnemingen beheren, verplaatsen & weergegevens

Alle tellingen, nulbezoeken, bezochte standplaatsen (groen vinkje `✓`) en simultane koppelingen (`◄- - - -►`) worden netjes per telnacht en telronde (R1/R2/R3) gegroepeerd — ook wanneer een telling over middernacht heen loopt.

- **Automatische weergegevens:** Temperatuur, wind (Beaufort & m/s), bewolking, neerslag en maanstand worden automatisch bij elke waarneming en standplaats opgeslagen.
- **Achteraf bijsturen op de kaart:** Staat een roepende uil of je afspeelplaats nét naast de juiste boom of schuur? Verplaats één of meerdere exemplaren achteraf tot op de meter nauwkeurig op satellietbeeld of topokaart — peilingspijl, UTM-hok en simultane stippelpijlen schuiven live mee.
- **Exporteren:** Exporteer je waarnemingen in één tik naar **CSV** (Excel) of **GeoJSON** (QGIS / kaartprogramma's).

<table>
  <tr>
    <td align="center"><img src="docs/waarnemingen1.webp" width="250" alt="Waarnemingenoverzicht 1"/><br/><sub>Waarnemingenoverzicht (1)</sub></td>
    <td align="center"><img src="docs/waarnemingen2.webp" width="250" alt="Waarnemingenoverzicht 2"/><br/><sub>Waarnemingenoverzicht (2)</sub></td>
    <td align="center"><img src="docs/waarnemingen3.webp" width="250" alt="Waarnemingenoverzicht 3"/><br/><sub>Waarnemingenoverzicht (3)</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/waarnemingen_bewerken.webp" width="250" alt="Waarneming bewerken 1"/><br/><sub>Waarneming bewerken</sub></td>
    <td align="center"><img src="docs/waarnemingen_bewerken2.webp" width="250" alt="Waarneming bewerken 2"/><br/><sub>Details & positie bijsturen</sub></td>
    <td align="center"><img src="docs/waarnemingen_weergegevens.webp" width="250" alt="Automatische weergegevens"/><br/><sub>Automatische weergegevens</sub></td>
  </tr>
</table>

---

## 7. Administratie, e-mailuitwisseling, coördinatorbeheer & Harde RESET

In het centrale **Administratiescherm** beheer je jouw rol en alle gegevensuitwisseling:

- **Voor waarnemers:** Verstuur met één tik je volledige dataset (of een selectie per jaar, telronde of UTM-hok) als uitwisselingspakket (`.json`) per e-mail naar je projectverantwoordelijke — inclusief waarnemingen, bezochte standplaatsen en simultane pijlen.
- **Voor projectverantwoordelijken (coördinatoren):** Importeer ontvangen inzendingen van vrijwilligers in een gescheiden coördinatoroverzicht, werk nieuwe inzendingen van dezelfde waarnemer veilig bij zonder dubbels, bekijk de gezamenlijke totaalkaart en maak één **geconsolideerde totaalexport (CSV & GeoJSON)** voor de hele telgroep.
- **Veilige Harde RESET:** Heb je de app eerst thuis getest? Onderaan Administratie ruim je met een drietrapsbevestiging alle testwaarnemingen en tijdelijke bestanden op, terwijl je persoonsgegevens, thuislocatie, permissies en offline kaarten netjes bewaard blijven.

<table>
  <tr>
    <td align="center"><img src="docs/administratie1.webp" width="250" alt="Administratie en e-mailuitwisseling"/><br/><sub>Administratie & doorsturen</sub></td>
    <td align="center"><img src="docs/administratie2.webp" width="250" alt="Coördinatorbeheer en totaalexport"/><br/><sub>Coördinatorbeheer & export</sub></td>
    <td align="center"><img src="docs/hard_reset.webp" width="250" alt="Veilige Harde RESET"/><br/><sub>Veilige Harde RESET</sub></td>
  </tr>
</table>

---

## 8. Installatie & updates (Android & iOS)

### Android
- Download de nieuwste getekende APK via **GitHub Releases** van deze repository.
- Bestaande gebruikers kunnen op het startscherm met de **updateknop** controleren op nieuwe versies en deze rechtstreeks installeren.

### iOS (TestFlight via Codemagic.io)
- Athena is voorbereid op geautomatiseerde iOS-builds zonder eigen Mac via **Codemagic.io** (`codemagic.yaml`) en distributie via **Apple TestFlight**.
- Zie de volledige stap-voor-stap handleiding in [`docs/IOS-CODEMAGIC-SETUP.md`](docs/IOS-CODEMAGIC-SETUP.md).

---

## 9. Technische architectuur & bouwen

Athena is opgebouwd met **Kotlin Multiplatform (KMP)** en **Compose Multiplatform**, met een gedeelde codebase voor Android en iOS:

| Module | Verantwoordelijkheid |
|---|---|
| `:core:domain` | Domeinmodellen, UTM/MGRS-berekeningen, spraakparser, protocolstatus, `WhatsNewCatalog` |
| `:core:data` | Room KMP-database (`BundledSQLiteDriver`), DataStore, Ktor-clients (OSRM & weer), export/import & platformcontrollers |
| `:core:designsystem` | Glassmorph-huisstijl, roodlicht-nachtzicht, `AthenaMapSurface` (MapLibre Compose) en gedeelde Compose-resources |
| `:composeApp` | Alle gedeelde schermen, ViewModels en navigatie (`AthenaRootApp`) voor Android en iOS |
| `:app` | Android-applicatiehost, achtergrondservices, SAF-opslag en offline kaartcache |
| `iosApp/` | SwiftUI/Xcode-hostproject voor iOS (`be.npmiddenkust.athena`) |

### Android debug-build lokaal verifiëren

```bash
./gradlew :app:assembleDebug
```

---

*Ontwikkeld voor het steenuil-inventarisatieproject van Natuurpunt Middenkust.*
