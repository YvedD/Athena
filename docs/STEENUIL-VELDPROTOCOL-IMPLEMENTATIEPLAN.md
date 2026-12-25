# Steenuil-veldprotocol — audit en implementatieplan

**Status:** plan, nog niet geïmplementeerd  
**Datum:** 24 december 2026

## Doel

De app praktisch bruikbaar maken tijdens een veldbezoek. De kaart is het startscherm en begeleidt de gebruiker door het protocol, maar neemt geen waarnemingen zelfstandig waar. De gebruiker herkent roepende Steenuilen, kiest wanneer playback moet worden overgeslagen en registreert de waarnemingen.

## Uitgangspunten

- De app detecteert of herkent **geen** Steenuilenroepen.
- De gebruiker luistert zelf. Bij een gehoorde roep stopt de gebruiker het protocol met de noodstop.
- Het geluidsbestand is `app/src/main/res/raw/steenuil.mp3`.
- De app bepaalt zelf de duur van de beschikbare audioclip. Herhaal de clip binnen elke afspeelsessie totdat 60 seconden verstreken zijn; stop ook een clip die op dat moment nog speelt. Voer dit drie keer uit per protocolbezoek.
- Tussen de sessies gelden de tussenpozen van het veldprotocol. De huidige protocoltimer gebruikt één minuut stilte tussen sessies; verifieer dit tegen de formele protocolinstructie voordat dit als definitieve timing wordt vastgelegd.
- De gebruiker kan playback overslaan als er bij aankomst al mannetjes roepen.
- De noodstop en de handmatige route via spraakinvoer openen dezelfde waarnemingsdialoog.
- De gebruiker controleert herkende spraak en automatisch ingevulde gegevens voordat de waarneming wordt opgeslagen.
- Vul weersomstandigheden in met de al aanwezige YR.no-API-aanroep en laat de gebruiker de waarden controleren of aanpassen.
- Een ronde is datum-uniek per UTM-hok. De 500×500m-kwadranten zijn locaties binnen dat hok, maar bepalen niet zelfstandig de ronde. Verschillende UTM-hokken mogen op verschillende datums geteld worden.

## Audit van de bestaande basis

De codebasis bevat al een kaartscherm met GPS en een UTM-grid met 500×500m-kwadranten, een protocolscherm met timers, een waarnemingsformulier en Room-klassen voor surveygegevens. Dit biedt aanknopingspunten voor de nieuwe flow.

In de eerder onderzochte schermflow openden de app en de protocolbediening niet als één geheel: de kaart, het protocol en het formulier waren aparte onderdelen. De protocoltimer bevatte geen daadwerkelijke playback en de stop-reactiebediening opende niet vanzelf de waarnemingsregistratie. De rondekeuze was niet aantoonbaar gekoppeld aan eerdere bezoekdatums in hetzelfde kwadrant. De exacte huidige Room-kolommen en relaties moeten vóór een schemawijziging opnieuw worden gecontroleerd.

De werkboom bevat bestaande wijzigingen. Controleer de actuele code vóór implementatie en behoud wijzigingen die buiten dit plan vallen.

## Gewenste gebruikersflow

1. De gebruiker opent de app en ziet direct de kaart. Het instellingenicoon blijft bovenaan beschikbaar.
2. De gebruiker staat bij een telpunt. De app legt de GPS-positie vast als voorgesteld afspeelpunt en bepaalt het 500×500m-kwadrant. De gebruiker kan het punt op de kaart corrigeren.
3. Als de gebruiker al roepende mannetjes hoort, slaat die playback over en voegt die een waarneming toe via spraakinvoer. De app opent vervolgens de waarnemingsdialoog.
4. Anders start de gebruiker het protocol. De app telt één minuut acclimatisatie af en speelt vervolgens drie sessies van elk exact 60 seconden af, met de vastgelegde tussenpozen.
5. Zodra de gebruiker een roep hoort, tikt die op de duidelijk zichtbare noodstop. De app stopt playback en protocoltimers direct en opent de waarnemingsdialoog.
6. In de scrollbare dialoog staan automatisch beschikbare gegevens ingevuld. De gebruiker spreekt of vult de waarneming aan, kiest het waarnemingspunt op de kaart, controleert de gegevens en slaat op.
7. De kaart toont een pijl van afspeelpunt naar waarnemingspunt, gekoppeld aan het nummer of de letter van de waarneming. Simultane waarnemingen kunnen met een stippellijn worden verbonden.
8. Na het protocol volgt vijf minuten naluisteren waarin de gebruiker bijkomende waarnemingen kan registreren.

## Implementatiestappen

### 1. Bestaande code en gegevensschema in kaart brengen

- Controleer de huidige hoofdscherm- en navigatieflow, kaartbediening, instellingenknop, protocolbediening en bestaande waarnemingsdialoog.
- Controleer Room-entiteiten, DAO-query’s, databaseversie en migraties.
- Bepaal welke gegevens al worden opgeslagen en welke ontbreken; vermijd dubbele opslag of een tweede bron van waarheid.
- Bepaal de clipduur vanuit de audiobron tijdens runtime en bekijk de bestaande YR.no-integratie.

### 2. Kaart als startpunt maken

- Open de kaart standaard na het opstarten.
- Houd het instellingenicoon zichtbaar in de bovenste app-balk.
- Voeg op de kaart een duidelijke knop **Start protocol** en een afzonderlijke route om een waarneming zonder playback toe te voegen.
- Vraag locatietoestemming op het moment dat die nodig is en toon duidelijk wanneer geen bruikbare GPS-fix beschikbaar is.

### 3. Protocoltiming en audio betrouwbaar uitvoeren

- Modelleer de protocolfasen expliciet: acclimatisatie, sessie 1, interval, sessie 2, interval, sessie 3 en naluisteren.
- Lees de duur van de geladen audioclip automatisch uit; hardcode geen verwachte clipduur.
- Houd per sessie 60 seconden verstreken tijd aan met een monotone klok. Herstart de clip zonder tussenstilte wanneer deze vóór de 60 seconden eindigt; stop playback op de 60-seconden-grens, ook midden in een clip die langer duurt. Voeg geen extra stilte binnen een sessie toe.
- Voer drie van deze sessies uit met de vastgelegde tussenpozen. Een noodstop blijft de sessie onmiddellijk afbreken.
- Gebruik voor alle drie de sessies dezelfde gevalideerde intervalduur.
- Toon de fase en resterende tijd, maar maak de timer nooit de enige manier om playback te stoppen.
- Zet bovenaan een prominente **Noodstop**. Deze stopt de audio onmiddellijk, annuleert timers en opent de waarnemingsdialoog. Er is geen automatische roepdetectie.
- Zorg dat overslaan, noodstop, schermrotatie en verlaten van het scherm geen audio op de achtergrond laten doorspelen.

### 4. Waarnemingsdialoog en spraakinvoer koppelen

- Hergebruik of refactor de bestaande waarnemingsdialoog tot een scrollbare dialoog.
- Open exact dezelfde dialoog na een noodstop als na een waarneming die de gebruiker via spraakinvoer start.
- Laat de gebruiker spraakinvoer expliciet starten. Toon de herkende tekst ter controle en laat die vóór opslag wijzigen.
- Vul bekende gegevens vooraf in, waaronder waarnemingstijd, afspeelpunt, kwadrant, UTM-hok, voorgestelde ronde en volgend waarnemingsnummer.
- Vul weergegevens in via de bestaande YR.no-aanroep. Laat de gebruiker waarden controleren of aanvullen en meld duidelijk wanneer de API geen gegevens kan leveren.

### 5. Kaartregistratie en ronde bepalen

- Laat de gebruiker het waarnemingspunt op de kaart aanwijzen.
- Bewaar afspeel- en waarnemingslocatie afzonderlijk, zodat de rechte verbindingspijl reproduceerbaar is.
- Koppel de kaartlijn aan de waarneming en het bijbehorende nummer of de letter. Ondersteun stippellijnen voor simultane waarnemingen.
- Stel de ronde voor op basis van eerdere unieke teldatums voor hetzelfde UTM-hok: geen eerdere datum → ronde 1; één eerdere datum → ronde 2; twee eerdere datums → ronde 3. Een UTM-hok kan op een andere datum geteld worden dan een ander hok.
- Behandel de combinatie UTM-hok + teldatum als één ronde; voorkom dubbele rondes of verhoging van het rondenummer door meerdere waarnemingen of kwadranten binnen hetzelfde hok op dezelfde datum.
- Toon de voorgestelde ronde aan de gebruiker en laat correctie toe. Bevestig bij implementatie hoe uitzonderingen of een herbezoek op dezelfde datum behandeld worden.

### 6. Room-opslag en migratie

- Sla bezoek, waarneming, ronde, tijdstippen, locaties, weergegevens en kaartrelaties op in Room.
- Gebruik een passende relatie tussen bezoek, standplaats en waarnemingen; leg coördinaten op een consistente manier vast en behoud voldoende precisie.
- Sla een waarneming en de bijbehorende kaartgegevens atomair op, zodat geen halve registratie ontstaat.
- Voeg alleen indien nodig een Room-migratie toe en behoud bestaande gegevens.
- Geef opslagfouten zichtbaar terug; toon pas succes nadat Room de opslag heeft bevestigd.

### 7. Validatie in veldscenario’s

- Test clips korter dan, gelijk aan en langer dan 60 seconden: herhalen waar nodig, op de 60-seconden-grens stoppen en drie sessies met de juiste tussenpozen uitvoeren.
- Test automatische weersinvulling via YR.no, inclusief API-fout of geen netwerk.
- Test noodstop tijdens elk deel van een afspeelsessie en bevestig dat playback direct stopt.
- Test playback overslaan bij reeds roepende mannetjes en daarna invoeren via spraak.
- Test correctie van spraakherkenning, ontbrekende GPS, handmatige kaartpuntselectie en mislukte opslag.
- Test nummering, ronde 1–3, meerdere waarnemingen op één datum en simultane waarnemingen.
- Test vijf minuten naluisteren en registratie van bijkomende waarnemingen.

## Acceptatiecriteria

- De kaart is het eerste scherm en het instellingenicoon is daar steeds bovenaan bereikbaar.
- De gebruiker kan het protocol starten of direct playback overslaan en een waarneming invoeren.
- Playback bestaat uit drie sessies van exact 60 seconden met de overeengekomen intervallen.
- De noodstop stopt audio direct en opent de waarnemingsdialoog; er vindt nergens automatische roepdetectie plaats.
- Spraakinvoer opent dezelfde dialoog en laat de gebruiker de herkenning controleren.
- De dialoog toont automatisch beschikbare gegevens, laat correctie toe en slaat de waarneming duurzaam in Room op.
- De kaart toont de opgeslagen pijl tussen afspeelpunt en waarnemingspunt en ondersteunt de afgesproken aanduiding voor simultane waarnemingen.
- De ronde wordt voorgesteld op basis van eerdere unieke teldatums voor hetzelfde UTM-hok; meerdere waarnemingen of kwadranten binnen dat hok op één datum tellen als één ronde.

## Nog te verifiëren vóór implementatie

1. De formeel voorgeschreven duur van de intervallen tussen de drie sessies; de bestaande timer gebruikt één minuut stilte.
2. Hoe een herbezoek aan hetzelfde UTM-hok op dezelfde datum behandeld moet worden; meerdere registraties op die datum blijven in ieder geval binnen dezelfde ronde.
3. Welke YR.no-velden beschikbaar zijn en hoe ontbrekende of onbetrouwbare waarden aan de gebruiker worden getoond.
