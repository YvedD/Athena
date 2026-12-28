# Note-to-self — To-Do voor volgende sessie

## ~~1. Rondes niet meer automatisch laten bepalen~~
- Stop met het automatisch toewijzen/afleiden van telrondes (ronde 1 / 2 / 3).
- Uitwerken hoe de gebruiker de ronde zelf kiest of vastlegt (bv. expliciete keuze bij start van veldtocht/waarneming).
- AFGEWERKT !

## ~~2. Eén vaste standplaats als vertrekpunt voor alle pijlen~~
- **Probleem (gezien in veldtest-screenshot):** vanaf één en dezelfde fysieke standplaats ontstaan door GPS-drift twee licht verschoven standplaats-vinkjes vlak naast elkaar, waardoor de pijlen naar waarneming **A** en **B** niet exact uit hetzelfde punt vertrekken.
- **Gewenst gedrag:** zodra er voor het kwadrant/telpunt reeds een standplaats/afspeelpunt gekend is, moeten alle latere waarnemingspijlen richting de waargenomen steenuilen vertrekken vanaf **dat bestaande, vaste standplaatspunt** op de kaart (niet telkens een nieuwe GPS-positie met drift opslaan/tekenen als afzonderlijk afspeelpunt).
- **Aandachtspunten om te checken:**
  - Hoe een bestaande standplaats wordt herkend/hergebruikt (zelfde telpunt/kwadrant binnen dezelfde veldtocht of over rondes heen).
  - Vastleggen van `observerLatitude` / `observerLongitude` en `stationVisitId` bij vervolgwaarnemingen (zowel via spraakinvoer, prikmodus als simultane waarnemingen).
  - Kaartweergave (`MapFragment` & `CoordinatorOverviewMapActivity`): één gedeeld standplaats-icoon waar alle pijlen exact samenkomen.
  - AFGEWERKT !

## ~~3. In het protocolscherm de 'Noodstop' knop opdelen in drie afzonderlijke knoppen~~
- **De knop "Noodstop - Steenuil roepend" zou beter gesplitst worden in 3 knoppen : start - pauze -stop . "Start" laat het geluidsfragment starten of herstarten na een pauze. Pauze pauzeert het geluidsfragment. Stop zorgt ervoor dat het geluidsfragment niet meer verder kan worden afgestpeeld. 
- AFGEWERKT !

## ~~4. In het settingsscherm de gebruikers de mogelijkheid geven om op een kaart hun toevertrouwde UTM-hokken visueel te kiezen.~~
- *Op dit moment moeten de gebruikers hun UTM hokken via de juiste code ingeven, Beter zou zijn dat ze dit ook kunnen doen door visueel op een kaart (zonder 500x500 meter kwadranten!) hun keuze te maken, met een popup "Dit UTM-hok toevoegen aan de reeks" [Annueleren][OK]. 
- *Bij de persoonlijke gegevens zijn enkel de naam van de waarnemer en zijn email 'verplichte' velden, de rest blijft optioneel ('straat + nummer', 'postnummer', 'Woonplaats', 'telefoonnummer') Wat wel verplicht blijft is de gekozen rol (gewone waarnemer of project verantwoordelijke).
- *De knop 'Thuis bijwerken' moet initiëel altijd de huidige locatie voorstellen als er geen adres ingegeven werd, maar de gebruiker moet de thuislocatie ook op een kaart kunnen aanwijzen en bewaren.
- *De layout, en marges, in de settings-popup-dialog zijn ook niet in orde, velden staan tot tegen of zelfs in de rand van de dialog, de dialog mag schermvullend zijn, ... Dit moet relevant in orde gebracht worden. Mogelijks is het een optie om dit deel van het settingsscherm (personalia + rol) te verplaatsen naar 'Administratie & totaalkaart'.