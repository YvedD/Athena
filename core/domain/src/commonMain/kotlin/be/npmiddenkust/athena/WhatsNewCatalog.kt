package be.npmiddenkust.athena

enum class WhatsNewBadge {
    NEW,
    IMPROVED,
    BASE
}

data class WhatsNewItem(
    val title: String,
    val description: String,
    val example: String? = null,
    val badge: WhatsNewBadge? = null
)

data class WhatsNewRelease(
    val id: Int,
    val versionLabel: String,
    val dateLabel: String,
    val intro: String,
    val highlightsHeader: String? = null,
    val highlights: List<WhatsNewItem>,
    val earlierHighlights: List<WhatsNewItem> = emptyList()
)

/**
 * Centrale catalogus van alle 'Wat is nieuw'-edities (nieuwste bovenaan).
 *
 * Voeg na een grote codewijziging een nieuwe [WhatsNewRelease] bovenaan [releases] toe
 * met een strikt hoger [WhatsNewRelease.id]. Oudere edities blijven altijd bewaard
 * zodat gebruikers ze via de versie-spinner kunnen teruglezen.
 */
object WhatsNewCatalog {
    val releases: List<WhatsNewRelease> = listOf(
        WhatsNewRelease(
            id = 13,
            versionLabel = "v2.1.0 — Afspeelpunten vooraf verkennen",
            dateLabel = "December 2026",
            intro = "Je kan voortaan al bij daglicht — tijdens een voorafgaand plaatsbezoek of gewoon thuis op satellietbeeld — rustig je beste afspeelpunten uitzetten en vastleggen. Zo weet je 's nachts in het donker precies waar je moet zijn, zonder dat dit al meetelt als een telronde.",
            highlightsHeader = "Nieuw & verbeterd in deze update",
            highlights = listOf(
                WhatsNewItem(
                    title = "Eigen verkenningskaart op het startscherm",
                    description = "Via de nieuwe knop \"Afspeelpunten verkennen\" op het startscherm open je een rustige, niet-roterende kaart die altijd met het noorden bovenaan blijft staan. De kaart volgt je huidige positie, tekent subtiel je afgelegde verkenningsspoor en wisselt met één tik tussen Topografisch, Satelliet en Nachtweergave. Stop je even in een nog niet verkend kwadrant, dan licht de onderste knop vanzelf zachtjes op.",
                    example = "Voorbeeld: je fietst of rijdt overdag langs je telhokken, ziet meteen welke weggetjes je al bekeken hebt en zet per kwadrant één vast afspeelpunt klaar — volledig los van ronde 1, 2 of 3.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Pin vastpakken, verslepen & live afstandsringen",
                    description = "Tik onderaan op de knop (of druk ergens lang op de kaart) om een pin te plaatsen. Vóór je definitief bevestigt, kan je de pin gewoon vastpakken en vrij verslepen naar de exacte berm, inrit of boomgaard. Tijdens het slepen tilt de pin boven je vinger op zodat het grondkruisje goed zichtbaar blijft, zie je live ringen op 250 m en 500 m, krijg je een oranje seintje als je dicht bij een ander afspeelpunt komt en past het UTM-hok en kwadrant zich direct aan.",
                    example = "Voorbeeld: ligt een groot deel van je kwadrant onder water en is de beste luisterplek net buiten je toegewezen UTM-hok? Sleep de pin gewoon naar die plek — Athena geeft een vriendelijke melding en laat je het punt toch netjes opslaan.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Automatisch gebruikt bij navigatie én tijdens het tellen",
                    description = "Bereken je een fiets- of autoroute via \"Start navigatie\", dan stuurt Athena je voortaan rechtstreeks langs jouw vooraf verkende afspeelpunten in plaats van het midden van elk kwadrant. Op de veldkaart herken je ze als heldere blauwe bakens (tot je er echt geteld hebt, dan verschijnt het groene vinkje). Start je 's nachts binnen 75 meter van een verkend punt het protocol, dan gebruikt Athena dat vaste punt automatisch opnieuw.",
                    example = "Voorbeeld: in het donker fiets je rechtstreeks naar de rustige standplaats die je overdag uitzocht en liggen ronde 1, 2 en 3 op precies dezelfde plek.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Verkenningsoverzicht & rustiger 'Wat is nieuw?'-venster",
                    description = "Tik bovenaan de verkenningskaart op de teller om per UTM-hok te zien welke kwadranten al verkend zijn en er met één tik naartoe te springen. Tik op een bestaand blauw baken om het te verplaatsen of te verwijderen. Daarnaast is de vaste verwijzing naar de protocol-PDF uit dit 'Wat is nieuw?'-venster weggehaald; je vindt die nog altijd terug in de welkomstgids (!).",
                    example = "Voorbeeld: tik op \"6/12\" bovenaan om in één oogopslag te zien welke kwadranten nog openstaan en vlieg direct naar het volgende open kwadrant.",
                    badge = WhatsNewBadge.IMPROVED
                )
            )
        ),
        WhatsNewRelease(
            id = 12,
            versionLabel = "v2.0.0 — Compact protocolscherm & kaartrotatie bevriezen",
            dateLabel = "December 2026",
            intro = "Het protocolpaneel bovenaan de veldkaart is veel compacter en rustiger geworden, zodat je meer kaart ziet in het veld. Daarnaast kan je het meedraaien van de kaart met het kompas voortaan met één tik bevriezen of weer vrijgeven.",
            highlightsHeader = "Nieuw & verbeterd tijdens het veldwerk",
            highlights = listOf(
                WhatsNewItem(
                    title = "Compacter protocolpaneel zonder overbodige teksten",
                    description = "De chronometer en de knoppen Start, Pauze en Stop staan nu netjes naast elkaar op één rij (elk een kwart van de breedte). Daaronder staan Stop Protocol en Bosuil gehoord samen op één lijn, gevolgd door Dagweergave en Nachtweergave. Overbodige hulpteksten zijn weggehaald, en bovenaan rechts heb je alle snelknoppen (spraakuitleg, microfoon, Steenuil + en inklappen) direct bij de hand. Ingeklapt blijft er enkel een smalle kopbalk over.",
                    example = "Voorbeeld: tijdens een telling zie je de afteltimer en Start/Pauze/Stop direct op één compacte rij, en met één tik op het pijltje klap je het paneel nog verder in voor maximaal zicht op de kaart.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Stop Protocol altijd direct bereikbaar",
                    description = "De knop Stop Protocol staat nu gedurende de hele telling op een vaste plek links naast Bosuil gehoord. Zo kan je een lopend protocol op elk moment netjes stoppen en sluiten wanneer dat nodig is.",
                    example = "Voorbeeld: merk je na het starten dat je toch even moet verplaatsen, dan tik je links op \"Stop Protocol\" om de telling meteen af te breken.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Kaartrotatie bevriezen met één tik",
                    description = "Onderaan rechts op de veldkaart staat nu een duidelijk kompasbord (rode cirkel met witte achtergrond en kompasnaald). Tik erop om de kaart te bevriezen zodat hij niet langer meedraait met je kompasrichting — er verschijnt dan een schuine rode streep door het bord. Tik nog een keer om het meedraaien met het kompas weer in te schakelen.",
                    example = "Voorbeeld: wil je op een rustige kaart een roepende steenuil precies aanprikken terwijl je rondkijkt? Tik op het kompasbord rechtsonder om de kaart stil te zetten, prik je waarneming aan en tik opnieuw om weer mee te draaien.",
                    badge = WhatsNewBadge.NEW
                )
            )
        ),
        WhatsNewRelease(
            id = 11,
            versionLabel = "v1.3.0 — Harde RESET in Administratie",
            dateLabel = "December 2026",
            intro = "Heb je Athena eerst uitgebreid getest voor je aan het echte telwerk begint? Onderaan het scherm Administratie vind je nu een veilige Harde RESET-knop om alle testgegevens en oude bestanden in één keer op te ruimen.",
            highlightsHeader = "Nieuw in Administratie",
            highlights = listOf(
                WhatsNewItem(
                    title = "Harde RESET met drietrapsbevestiging",
                    description = "Onderaan Administratie kan je met één duidelijke functie alle testwaarnemingen, standplaatsen, telrondes en oude bestanden uit de submappen verwijderen, ontbrekende submappen automatisch laten herstellen en de app schoon heropstarten. Je persoonsgegevens, thuislocatie, gegeven permissies, offline kaarten en app-updategegevens blijven daarbij netjes bewaard. Voor maximale veiligheid werkt de reset nooit tijdens een actieve telling en doorloop je eerst drie duidelijke bevestigingsstappen.",
                    example = "Voorbeeld: na een oefenavond thuis open je Administratie, scrol je naar onderen en gebruik je \"Harde RESET uitvoeren\" — na drie bevestigingen herstart Athena helemaal schoon, klaar voor het echte veldwerk.",
                    badge = WhatsNewBadge.NEW
                )
            )
        ),
        WhatsNewRelease(
            id = 10,
            versionLabel = "v1.3.0 — Snelkeuze-knop op de veldwerkkaart",
            dateLabel = "December 2026",
            intro = "Tijdens een actieve luistertelling kan je nu met één enkele tik meteen een waargenomen steenuil op de veldwerkkaart prikken, zonder eerst apart te hoeven pauzeren.",
            highlightsHeader = "Nieuw tijdens het veldwerk",
            highlights = listOf(
                WhatsNewItem(
                    title = "Nieuwe snelkeuze-knop (+1) bovenaan het telpaneel",
                    description = "Bovenaan het protocolpaneel staat voortaan altijd een handige snelkeuze-knop met het Athena-icoon en een '+'-teken. Zodra je een steenuil hoort of ziet, tik je op deze knop: het afspelen van de geluidsopname pauzeert onmiddellijk, het paneel klapt automatisch in zodat je maximaal zicht hebt op de veldwerkkaart, en je kan meteen de plek van het exemplaar op de kaart aanprikken.",
                    example = "Voorbeeld: tijdens het afspelen reageert er een steenuil in een boomrij — tik op de '+'-knop bovenaan, de opname pauzeert direct en je prikt het exemplaar meteen op de juiste plek op de kaart.",
                    badge = WhatsNewBadge.NEW
                )
            )
        ),
        WhatsNewRelease(
            id = 9,
            versionLabel = "v1.3.0 — UTM-hokken & Thuis kiezen op kaart",
            dateLabel = "December 2026",
            intro = "Het instellen van je toegewezen UTM-hokken, je vertrekplaats Thuis en je persoonlijke gegevens is een stuk eenvoudiger en overzichtelijker geworden.",
            highlightsHeader = "Nieuw & verbeterd",
            highlights = listOf(
                WhatsNewItem(
                    title = "UTM-hokken visueel kiezen op de kaart",
                    description = "Je hoeft je toegewezen 1 × 1 km UTM-hokken niet langer alleen via codes in te typen. Open via Instellingen de kaart (bewust zonder 500 × 500 m kwadranten), tik op een hok en bevestig met één tik om het toe te voegen of weer uit je reeks te verwijderen. Handmatig een hokcode invoeren blijft daarnaast gewoon mogelijk.",
                    example = "Voorbeeld: tik bij Instellingen op \"UTM-hokken op kaart kiezen\", tik op hok DS9876 en kies \"OK\" — het hok licht direct groen op en staat meteen in je reeks.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Thuislocatie instellen via huidige locatie of op de kaart",
                    description = "Heb je geen woonadres ingevuld, dan stelt \"Thuis instellen\" of \"Thuis bijwerken\" automatisch je huidige GPS-locatie voor als vertrekpunt. Daarnaast kan je je thuislocatie altijd zelf op de kaart aanwijzen en bewaren — of opzoeken via je adres als je dat wel hebt ingevuld.",
                    example = "Voorbeeld: tik bij Instellingen op \"Thuis instellen\" om direct je huidige locatie te bewaren, of kies \"Thuislocatie op kaart aanwijzen\" om exact het juiste vertrekpunt aan te tikken.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Ruimer, schermvullend Instellingen-scherm",
                    description = "Het vroegere kleine instellingenvenster is vervangen door een volledig scherm met ruime marges en heldere kaarten voor je toegewezen UTM-hokken en je vertrekplaats Thuis.",
                    example = "Voorbeeld: tik op het tandwiel op het startscherm om overzichtelijk je UTM-hokken en vertrekplaats Thuis te beheren zonder afgeknipte velden.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Persoonsgegevens & rol samen in Administratie (minder verplichte velden)",
                    description = "Je persoonsgegevens en je rol (gewone waarnemer of projectverantwoordelijke) staan voortaan samen op één centrale plek bovenaan Administratie. Enkel je volledige naam, je e-mailadres en je rol zijn verplicht om te starten; adres, telefoonnummer en de gegevens van je projectverantwoordelijke zijn optioneel (die laatste heb je pas nodig wanneer je waarnemingen per e-mail doorstuurt).",
                    example = "Voorbeeld: vul bij Administratie enkel je naam, e-mailadres en rol in, kies je UTM-hokken op de kaart en je kan meteen vertrekken.",
                    badge = WhatsNewBadge.IMPROVED
                )
            )
        ),
        WhatsNewRelease(
            id = 8,
            versionLabel = "v1.3.0 — Totaalkaart & Compleet Veldwerkpakket",
            dateLabel = "December 2026",
            intro = "Met de nieuwe Totaalkaart voor projectverantwoordelijken is de volledige keten in Athena rond: van voorbereiding, navigatie en nachtelijk veldwerk tot beheer, uitwisseling en één gezamenlijk kaartoverzicht. " +
                "Hieronder vind je eerst alles wat nieuw is, gevolgd door een overzicht van alle functies in de app.",
            highlightsHeader = "Nieuw & verbeterd in versie 1.3.0",
            highlights = listOf(
                WhatsNewItem(
                    title = "Nieuwe Totaalkaart voor de projectverantwoordelijke",
                    description = "Alle getelde 1 × 1 km UTM-hokken (groen voor hokken met waarnemingen, cyaan voor nulbezoeken), alle bezochte standplaatsen met het vertrouwde groene vinkje (✓), alle ingezonden waarnemingen in een eigen kleur per waarnemer, de peilingspijlen én de groene gestippelde pijlen tussen simultane exemplaren staan nu samen op één kaart. " +
                        "Wissel met één tik tussen Topografisch, Donker en Satelliet en gebruik \"Passend\" om direct op het hele telgebied in te zoomen.",
                    example = "Voorbeeld: open de Totaalkaart om in één oogopslag te zien welke UTM-hokken in het werkgebied al geteld zijn en waar nog geen bezoek is gebracht.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Tik op een waarneming of UTM-hok voor alle details",
                    description = "Tik op een marker op de Totaalkaart om onderaan een heldere infokaart te openen met het aantal exemplaren, de exacte datum en het uur, de naam van de waarnemer (met label \"Eigen telling\" voor jouw eigen gegevens), soort, gedrag, telronde, UTM-hok, peiling, simultane koppelingen met onderlinge afstand, weer en opmerkingen. " +
                        "Liggen meerdere waarnemingen vlak bij elkaar, dan blader je met de pijltjes vlot door alle overlappende punten. Tik je op een geteld UTM-hok, dan verschijnt direct een samenvatting van rondes, waarnemers, exemplaren en standplaatsen in dat hok.",
                    example = "Voorbeeld: tik op twee dicht bij elkaar liggende markers — bovenaan verschijnt \"1 / 2 overlappend\" en je ziet direct de waarnemer, het exacte uur én \"Simultaan gekoppeld met B (142 m)\".",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Slim filteren op de Totaalkaart & directe snelkoppeling",
                    description = "Filter de Totaalkaart op teljaar, waarnemer of telronde (R1, R2, R3) en schakel je eigen tellingen, standplaatsen (✓) of pijlen met één tik aan of uit. " +
                        "Bovenaan zie je live hoeveel hokken, waarnemingen, exemplaren en waarnemers zichtbaar zijn. Als projectverantwoordelijke staat er nu bovendien een directe knop \"Totaalkaart openen\" op het startscherm.",
                    example = "Voorbeeld: kies bij Filters voor telronde \"R2\" en één vrijwilliger om gericht de tweede ronde van die teller te bekijken.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Coördinatorbeheer: veilig importeren & totaalexport",
                    description = "Importeer ontvangen telbestanden van vrijwilligers (of scan rechtstreeks de map Athena/imports) in een apart coördinatoroverzicht dat los blijft van je eigen tellingen. " +
                        "Bij een bijgewerkte inzending of deel-inzending toont Athena vooraf de oude en nieuwe aantallen en kies je veilig tussen bijwerken, samenvoegen of apart bewaren. " +
                        "Met één tik maak je een gezamenlijk totaalbestand voor Excel (CSV) of digitale kaarten (GeoJSON), met of zonder je eigen tellingen.",
                    example = "Voorbeeld: stuurt een vrijwilliger na ronde 2 een vernieuwd bestand door, dan vervangt Athena netjes enkel de vorige gegevens van die vrijwilliger zonder andere tellers te raken.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Centraal Administratiescherm & gegevens mailen",
                    description = "Stel je rol in (Gewone waarnemer of Projectverantwoordelijke) en stuur al je waarnemingen, bezochte standplaatsen en simultane pijlen met één tik als bijlage per e-mail naar je projectverantwoordelijke — volledig of gericht per jaar, ronde of UTM-hok. " +
                        "Je kan het uitwisselingsbestand ook rechtstreeks als kopie op je toestel bewaren.",
                    example = "Voorbeeld: tik na je avondronde bij Waarnemingen op \"Administratie & Mailen\" en kies \"Volledige dataset\" om je e-mail met bijlage en overzicht direct klaar te zetten.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Waarnemingen uitgebreid beheren & verplaatsen op de kaart",
                    description = "Open elke waarneming of elk standplaatsbezoek om alle gegevens achteraf overzichtelijk te bekijken, aan te passen of veilig te verwijderen. " +
                        "Staat een roepende uil of je afspeelplaats enkele meters naast de echte plek? Verplaats één of meerdere exemplaren of je afspeelplaats achteraf nauwkeurig op satellietbeeld, dag- of nachtkaart: peilingspijlen, UTM-hok en groene gestippelde simultane pijlen bewegen direct live mee.",
                    example = "Voorbeeld: schakel thuis even naar Satelliet, kies \"Ex. A (Steenuil)\", tik op het juiste erf en controleer hoe de peilingspijl en de groene pijl naar \"Ex. B\" direct meeschuiven.",
                    badge = WhatsNewBadge.IMPROVED
                )
            ),
            earlierHighlights = listOf(
                WhatsNewItem(
                    title = "Volledig Steenuil-veldprotocol & Bosuil-noodstop",
                    description = "Start vanaf het startscherm met één tik \"Start protocol\" en kom direct op de roterende veldkaart met afstandscirkels (100, 250 en 500 m). " +
                        "Athena begeleidt acclimatisatie, geluidsessies en 5 minuten naluisteren (ook met vergrendeld scherm), waarschuwt bij stil volume en biedt een directe Bosuil-noodstop. " +
                        "Het originele standaardprotocol van Verwaerde et al. (1999) open je altijd direct via de PDF-knop onderaan.",
                    example = "Voorbeeld: hoor je tijdens het afspelen een Bosuil? Tik op de rode noodstop — het geluid stopt onmiddellijk en de locatie wordt direct opgeslagen.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Vaste GPS-standplaatsen, nulwaarnemingen & slimme nachtdatum",
                    description = "Bij je allereerste protocol op een gekozen plek bewaart Athena je exacte GPS-standplaats permanent: tijdens het luisteren blijft je verrekijker-met-pijl stevig op die plek staan terwijl het kompas meedraait. " +
                        "Op de overzichtskaart verschijnen al je bezochte standplaatsen als een groene cirkel met wit vinkje (✓) — ook bij nulwaarnemingen zonder reactie. " +
                        "Tellingen vóór en ná middernacht blijven automatisch netjes in dezelfde telnacht en ronde gegroepeerd.",
                    example = "Voorbeeld: tel je van 23:30 tot 01:15 met twee steenuilen en drie nulbezoeken, dan zie je alle vijf je standplaatsen samen in één telnacht op de kaart.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Spraakpeiling, simultane exemplaren & automatische weergegevens",
                    description = "Richt de bovenkant van je toestel naar de roep en spreek soort en afstand in: het kompas wordt direct bij de start van je zin vastgezet. " +
                        "Hoor je meerdere exemplaren tegelijk of binnen hetzelfde luistermoment, dan leg je per exemplaar het exacte tijdstip en de kaartlocatie vast en verbindt Athena automatisch telkens de dichtstbijzijnde buren met groene gestippelde pijlen (◄- - - -►). " +
                        "Temperatuur, wind, bewolking, neerslag en maanstand worden automatisch meegenomen.",
                    example = "Voorbeeld: richt je toestel naar de roep en zeg \"Steenuil 80 meter\", of geef bij drie gelijktijdig roepende steenuilen één voor één hun plek op de kaart aan.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Roodlicht-nachtzicht & kaartweergaves met UTM-raster",
                    description = "Na zonsondergang kiest de kaart automatisch een donkere weergave. Met de roodlichtknop schakel je kaart en navigatie over op zacht rood licht zodat je ogen gewend blijven aan het donker. " +
                        "Je wisselt vlot tussen nachtkaart, topografische dagkaart en satellietbeelden, met het Belgische 1 × 1 km UTM-raster en 500 × 500 m kwadranten.",
                    example = "Voorbeeld: zet roodlicht aan voor je het veld in stapt — na een blik op je scherm zie je meteen weer scherp in de duisternis.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Profiel, UTM-hokken, losstaande navigatie & offline kaarten",
                    description = "Vul via het tandwiel-icoon éénmalig je gegevens, vertrekpunt \"Thuis\" en toegewezen UTM-hokken in. " +
                        "Via \"Start navigatie\" berekent Athena een fiets- of autoroute met gesproken aanwijzingen langs de gekozen hokken (met informatieve richtpunten die je kaart niet vervuilen) en download je vooraf offline kaarten voor gebieden zonder bereik.",
                    example = "Voorbeeld: download thuis op wifi de kaart van je UTM-hokken, navigeer naar een geschikte plek en tik op \"Navigatie afsluiten\" om op het startscherm \"Start protocol\" te kiezen.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Persoonlijke export & automatische updates",
                    description = "Exporteer je eigen waarnemingen, nulbezoeken en simultane pijlen op elk moment naar Excel (CSV) of een kaartbestand (GeoJSON), en controleer op het startscherm met één tik of er een nieuwere versie van Athena klaarstaat.",
                    badge = WhatsNewBadge.BASE
                )
            )
        ),
        WhatsNewRelease(
            id = 7,
            versionLabel = "v1.2.4 — Coördinatorbeheer, veilig importeren & totaalexport",
            dateLabel = "December 2026",
            intro = "Projectverantwoordelijken kunnen ontvangen inzendingen van vrijwilligers nu veilig verzamelen, zonder dubbels bijwerken en samen exporteren naar één totaaloverzicht.",
            highlights = listOf(
                WhatsNewItem(
                    title = "Inzendingen van waarnemers importeren & veilig bijwerken",
                    description = "Importeer één of meerdere ontvangen telbestanden (of scan direct de map Athena/imports) in een apart coördinatoroverzicht dat volledig gescheiden blijft van je eigen tellingen. " +
                        "Stuurt dezelfde waarnemer later een bijgewerkt bestand door, dan vervangt Athena netjes de vorige gegevens van die waarnemer zonder andere vrijwilligers te raken. " +
                        "Bij een deel-inzending waarschuwt Athena vooraf en laat je kiezen tussen samenvoegen of volledig vervangen.",
                    example = "Voorbeeld: stuurt een vrijwilliger na telronde 2 een vernieuwd bestand door, dan zie je eerst de oude en nieuwe aantallen naast elkaar en werk je de gegevens met één tik veilig bij.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Duidelijk overzicht per geïmporteerde waarnemer",
                    description = "Onder Beheer Projectverantwoordelijke zie je per waarnemer meteen de naam, de laatste update-datum, de getelde UTM-hokken en het aantal waarnemingen, standplaatsen en simultane pijlen. " +
                        "Een onjuiste of oude inzending verwijder je eenvoudig met een bevestigingsvraag.",
                    example = "Voorbeeld: bekijk in één oogopslag welke vrijwilligers hun gegevens al ingestuurd hebben en hoeveel UTM-hokken er al geteld zijn.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Geconsolideerde totaalexport (CSV & GeoJSON)",
                    description = "Maak met één tik één gezamenlijk spreadsheetbestand (CSV, met de naam van elke waarnemer) of één gezamenlijk kaartbestand (GeoJSON) met alle waarnemingen, bezochte standplaatsen, peilingspijlen en groene gestippelde simultane pijlen. " +
                        "Via de schakelaar \"Eigen tellingen mee opnemen\" bepaal je zelf of ook jouw eigen tellingen mee in de totaalexport komen.",
                    example = "Voorbeeld: schakel \"Eigen tellingen mee opnemen\" in en tik op \"Totaal GeoJSON\" om alle resultaten van de hele telgroep samen op één kaart te openen.",
                    badge = WhatsNewBadge.NEW
                )
            )
        ),
        WhatsNewRelease(
            id = 6,
            versionLabel = "v1.2.3 — Administratie & gegevens doorsturen per e-mail",
            dateLabel = "December 2026",
            intro = "Alle administratie, exports en het doorsturen van je steenuilgegevens naar de projectverantwoordelijke zijn nu samengebracht in één overzichtelijk Administratiescherm.",
            highlights = listOf(
                WhatsNewItem(
                    title = "Nieuw Administratiescherm op één centrale plek",
                    description = "Vanuit het startscherm, de menubalk bovenaan en de nieuwe snelknop \"Administratie & Mailen\" bij je waarnemingen open je meteen het Administratiescherm. " +
                        "Daar regel je zowel je rol, je e-mailinzendingen als je exports voor Excel (CSV) en kaartprogramma's (GeoJSON).",
                    example = "Voorbeeld: tik na je telronde bij Waarnemingen op \"Administratie & Mailen\" om je gegevens meteen door te sturen.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Volledige dataset of deelgegevens mailen naar je projectverantwoordelijke",
                    description = "Verstuur al je waarnemingen, echte standplaatsen én groene gestippelde pijlen tussen simultane exemplaren met één tik per e-mail naar je projectverantwoordelijke. " +
                        "Kies voor \"Volledige dataset (aanbevolen)\" zodat eerdere inzendingen bij je verantwoordelijke automatisch netjes worden bijgewerkt, of selecteer gericht op jaar, telronde (R1/R2/R3) of UTM-hok. " +
                        "Je ziet live hoeveel waarnemingen, standplaatsen, simultane pijlen en UTM-hokken worden meegestuurd.",
                    example = "Voorbeeld: na telronde 2 kies je \"Volledige dataset\" en tik je op \"Verstuur naar [naam]\" — je e-mailapp opent automatisch met de bijlage en een helder teloverzicht klaar om te verzenden.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Rol kiezen: Gewone waarnemer of Projectverantwoordelijke",
                    description = "Stel rechtstreeks in Administratie (of via Instellingen) in of je telt als gewone waarnemer of als projectverantwoordelijke. " +
                        "Als waarnemer vul je éénmalig de naam en het e-mailadres van je projectverantwoordelijke in; als projectverantwoordelijke krijg je onderaan het scherm je eigen beheersectie te zien.",
                    example = "Voorbeeld: vul bij \"Rol & Projectverantwoordelijke\" het e-mailadres van je coördinator in en tik op \"Rol & gegevens opslaan\" — voortaan staat de verzendknop meteen op naam klaar.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Uitwisselingsbestand ook los opslaan",
                    description = "Wil je eerst een kopie bewaren of het bestand op een andere manier doorgeven? Met \"Uitwisselingsbestand (.json) opslaan\" bewaar je exact hetzelfde pakket met waarnemingen, standplaatsen en simultane pijlen rechtstreeks op je toestel.",
                    badge = WhatsNewBadge.IMPROVED
                )
            )
        ),
        WhatsNewRelease(
            id = 5,
            versionLabel = "v1.2.2 — Uilen & afspeelplaats verplaatsen op de kaart",
            dateLabel = "December 2026",
            intro = "Je kan nu achteraf op satellietbeeld, topografische kaart of nachtkaart de exacte locatie van één of meerdere roepende exemplaren én je afspeelplaats tot op de meter nauwkeurig bijsturen.",
            highlights = listOf(
                WhatsNewItem(
                    title = "Roepende exemplaren nauwkeurig verplaatsen op de kaart",
                    description = "Staat een waarneming nét naast de juiste boom of schuur? Open de waarneming in het overzicht, tik op \"Roepend(e) exempla(a)r(en) verplaatsen op kaart\", kies onderaan het gewenste exemplaar (of tik rechtstreeks op de marker op de kaart) en tik op de juiste nieuwe plek. " +
                        "De peilingspijl, het UTM-hok, de verschuiving in meters én de groene stippelpijlen tussen simultane exemplaren schuiven meteen live mee. Met \"Herstel\" zet je een exemplaar eenvoudig terug.",
                    example = "Voorbeeld: schakel thuis even naar Satelliet, kies onderaan \"Ex. A (Steenuil)\", tik op het juiste erf en controleer hoe de peilingspijl en de groene pijl naar \"Ex. B\" direct meebewegen.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Afspeelplaats (standplaats) achteraf bijsturen",
                    description = "Stond je GPS-signaal bij de start van je luisterbeurt enkele meters naast je echte staanplaats? Open de waarneming of het standplaatsbezoek, tik op \"Afspeelplaats wijzigen op kaart\" en tik op de juiste plek. " +
                        "De afstandscirkels (100 m, 250 m en 500 m) en alle peilingspijlen bewegen direct mee, en je kiest zelf of alle gekoppelde waarnemingen op die plek meteen mee bijgewerkt worden.",
                    example = "Voorbeeld: tik op de echte kruising waar je stond; Athena herberekent automatisch het UTM-hok, het kwadrant en de richting en afstand naar elke roepende uil vanaf dat punt.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Veilig opslaan met dubbele bevestiging",
                    description = "Om te voorkomen dat een punt per ongeluk verschuift, bevestig je elke kaartaanpassing altijd in twee duidelijke stappen: eerst tik je onderaan de kaart op \"Voorlopig bevestigen\" en daarna controleer je in het overzichtsscherm rustig alle oude en nieuwe posities (met verschuiving in meters) vóór je op \"Definitief toepassen\" tikt.",
                    example = "Voorbeeld: twijfel je na stap 1? Tik op \"Terug naar kaart\" om bij te sturen of op \"Herstel wijzigingen\" om alles ongedaan te maken.",
                    badge = WhatsNewBadge.IMPROVED
                )
            )
        ),
        WhatsNewRelease(
            id = 4,
            versionLabel = "v1.2.1 — GeoJSON-export & simultane pijlen",
            dateLabel = "December 2026",
            intro = "Jouw veldwaarnemingen en onderlinge verbindingen tussen tegelijk roepende exemplaren worden nu nog nauwkeuriger bewaard en geëxporteerd.",
            highlights = listOf(
                WhatsNewItem(
                    title = "Exporteren naar GeoJSON",
                    description = "Je kan al je waarnemingen, bezochte standplaatsen, peilingspijlen en onderlinge koppelingen exporteren als een GeoJSON-kaartbestand. " +
                        "Zo open je jouw volledige telronde rechtstreeks op een digitale kaart of deel je ze eenvoudig met de projectverantwoordelijke.",
                    example = "Voorbeeld: open na je avondronde het tabblad Waarnemingen en kies voor GeoJSON-export om alle punten en pijlen meteen op een kaart te bekijken.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Dubbelzijdige gestippelde pijlen tussen simultane exemplaren",
                    description = "Roepen er verschillende exemplaren simultaan of tijdens dezelfde protocolduur op jouw afspeelpunt? " +
                        "Dan worden de dichtstbijzijnde exemplaren nu automatisch onderling verbonden met reproduceerbare dubbelzijdige gestippelde pijlen. " +
                        "Deze verbindingen worden vast bewaard en mee opgenomen bij het exporteren.",
                    example = "Voorbeeld: hoor je op één afspeelpunt drie steenuilen tijdens hetzelfde luistermoment, dan verbindt Athena telkens de dichtstbijzijnde buren met een dubbelzijdige gestippelde pijl — overzichtelijk en zonder spinnenweb.",
                    badge = WhatsNewBadge.NEW
                )
            )
        ),
        WhatsNewRelease(
            id = 3,
            versionLabel = "v1.2 — Direct protocol & vaste standplaatsen",
            dateLabel = "December 2026",
            intro = "Het starten van een afspeelprotocol en het bijhouden van je bezochte standplaatsen werken nu nog vlotter en nauwkeuriger in het veld.",
            highlights = listOf(
                WhatsNewItem(
                    title = "Standplaats permanent bewaard bij je allereerste bezoek",
                    description = "Zodra je voor de allereerste keer het protocol op een gekozen afspeellocatie (standplaats) start, " +
                        "slaat Athena jouw precieze GPS-positie meteen permanent op voor later gebruik. " +
                        "Tijdens het luisteren blijft je verrekijker-en-pijl-icoon stevig verankerd op die exacte plek terwijl het kompas live meedraait, " +
                        "zodat kleine GPS-schommelingen je standplaats en peilingspijlen niet verschuiven. Manueel een afspeelpunt aanprikken is niet meer nodig.",
                    example = "Voorbeeld: sta je op een rustige kruising aan een weide en tik je op Start protocol? " +
                        "Jouw exacte plek wordt meteen voorgoed vastgelegd, zodat je bij een volgende ronde en op de overzichtskaart altijd precies weet waar je gestaan hebt.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Direct naar de roterende veldkaart & automatische GPS-start",
                    description = "Tik op het startscherm op Start protocol om meteen op de roterende veldkaart te komen. " +
                        "Is je GPS-positie nog even aan het scherpstellen, dan toont Athena een duidelijke wachtmelding (met annuleerknop) " +
                        "en start het protocol automatisch zodra je eerste GPS-positie vastligt. Loopt er al een protocol, dan opent gewoon je lopende sessie.",
                    example = "Voorbeeld: stap op je afspeelplek uit, tik meteen op Start protocol en wacht enkele seconden — zodra GPS scherp staat begint het protocol vanzelf.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Overzichtskaart met groene vinkjes voor alle standplaatsen",
                    description = "Via Overzichtskaart & waarnemingen op het startscherm zie je voortaan al je opgeslagen standplaatsen terug als een groene cirkel met wit vinkje — " +
                        "ook plekken waar geen uil reageerde (nulwaarnemingen). De kaart zoomt automatisch uit zodat zowel al je standplaatsen als waarnemingen in beeld komen, " +
                        "en in roodlicht-modus passen de kleuren zich aan zonder fel groen licht. Rode stippen van informatieroutes verschijnen niet meer op de kaart.",
                    example = "Voorbeeld: na een avond met twee steenuilen en drie nulwaarnemingen zie je alle vijf je standplaatsen netjes als groene vinkjes terug op één kaart.",
                    badge = WhatsNewBadge.NEW
                )
            ),
            earlierHighlights = listOf(
                WhatsNewItem(
                    title = "Volledig Steenuil-protocol, Bosuil-noodstop & roodlicht",
                    description = "Werk met het volledige afspeelprotocol met afstandscirkels (100, 250 en 500 meter), 5 minuten naluisteren, " +
                        "Bosuil-noodstop, spraakpeiling en roodlicht-nachtzicht.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Losstaande navigatie, offline kaarten & export",
                    description = "Bereken via Start navigatie een route langs je UTM-hokken, sla kaarten vooraf offline op en exporteer al je waarnemingen naar CSV of GeoJSON.",
                    badge = WhatsNewBadge.BASE
                )
            )
        ),
        WhatsNewRelease(
            id = 2,
            versionLabel = "v1.1 — Veldprotocol, Nachtzicht & Offline",
            dateLabel = "December 2026",
            intro = "Athena kreeg een grote upgrade voor avond- en nachtelijk veldwerk. " +
                "Hieronder lees je kort wat nieuw is, aangevuld met handige voorbeelden uit de praktijk.",
            highlights = listOf(
                WhatsNewItem(
                    title = "Roodlicht-nachtzicht & automatische schemerstand",
                    description = "Na zonsondergang kiest de kaart automatisch een donkere weergave. " +
                        "Met de roodlichtknop schakel je kaart en navigatie over op zacht rood licht zodat je ogen gewend blijven aan het donker.",
                    example = "Voorbeeld: zet roodlicht aan voor je het veld in stapt — na een blik op je scherm zie je meteen weer scherp in de duisternis.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Volledig Steenuil-veldprotocol op de kaart",
                    description = "Start het afspeelprotocol rechtstreeks boven op de veldkaart, met duidelijke afstandscirkels (100, 250 en 500 meter). " +
                        "Na een reactie of noodstop start automatisch 5 minuten naluisteren en kan je twee tegelijk roepende uilen aan elkaar koppelen.",
                    example = "Voorbeeld: reageert er een steenuil op 100 m en antwoordt een buurmannetje tijdens het naluisteren? Koppel ze met één tik als gelijktijdige waarneming.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Bosuil-noodstop & betrouwbaar geluid",
                    description = "Hoor je een Bosuil? Met één tik op de noodstop stopt het geluid onmiddellijk en wordt de locatie bewaard. " +
                        "Het geluid blijft bovendien gewoon doorlopen wanneer je het scherm vergrendelt, en Athena waarschuwt als je volume te stil staat.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Nulwaarnemingen & slimme nachtdatum",
                    description = "Geen reactie op een telpunt? Registreer met één tik een nulwaarneming zodat je bezoek volledig meetelt. " +
                        "Waarnemingen vóór en ná middernacht blijven voortaan netjes in dezelfde telronde zitten.",
                    example = "Voorbeeld: tel je van 23:30 tot 01:15 in hetzelfde UTM-hok, dan groepeert Athena alles samen als één telnacht.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Nauwkeurigere en vlottere spraakpeiling",
                    description = "Zodra je begint te spreken zet Athena de kompasrichting meteen vast, zodat bewegen tijdens het praten geen richtingsfout meer geeft. " +
                        "Je hoeft het woord \"op\" ook niet meer verplicht te gebruiken.",
                    example = "Voorbeeld: zowel \"Steenuil 80 meter\", \"Steenuil op 100 meter\" als \"Steenuil noordoost 200 meter\" worden vlot herkend.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Duidelijk startscherm & losstaande navigatie",
                    description = "Kies op het startscherm meteen tussen Start navigatie, Start protocol of Overzichtskaart & waarnemingen. " +
                        "In de routeplanner kies je per avond minstens één volledig UTM-hok (4 kwadranten); de routepunten zijn puur informatief en worden niet bewaard op je kaart. " +
                        "Aangekomen? Sluit de navigatie af om via het startscherm je protocol te starten.",
                    example = "Voorbeeld: tik op Start navigatie, kies je hokken voor vanavond, rijd naar een geschikte plek en tik op Navigatie afsluiten om op het startscherm Start protocol te kiezen.",
                    badge = WhatsNewBadge.IMPROVED
                ),
                WhatsNewItem(
                    title = "Offline kaarten & exporteren van waarnemingen",
                    description = "Download vooraf kaarttegels voor gebieden zonder mobiel bereik. " +
                        "Via het tabblad Waarnemingen exporteer je jouw resultaten in één keer naar CSV of GeoJSON (voor Excel, QGIS of Waarnemingen.be).",
                    example = "Voorbeeld: download thuis op wifi de kaart van je UTM-hokken, zodat de kaart onderweg in de polder direct laadt.",
                    badge = WhatsNewBadge.NEW
                ),
                WhatsNewItem(
                    title = "Sneller opstarten & zuiniger met je batterij",
                    description = "Athena start merkbaar vlotter op, reageert soepeler bij veel waarnemingen en schakelt sensoren rustig terug op de achtergrond.",
                    badge = WhatsNewBadge.IMPROVED
                )
            ),
            earlierHighlights = listOf(
                WhatsNewItem(
                    title = "UTM-hokken, thuislocatie & slimme route",
                    description = "Stel via het tandwiel-icoon eenmalig je gegevens, vertrekpunt \"Thuis\" en toegewezen 1 × 1 km UTM-hokken in. " +
                        "Via Start navigatie op het startscherm berekent Athena een fiets- of autoroute langs de kwadranten van jouw gekozen UTM-hokken.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Kaartweergaves & automatische updates",
                    description = "Wissel op de kaart tussen donkere nachtweergave, dagkaart en satellietbeelden, en blijf met de updateknop steeds op de nieuwste versie.",
                    badge = WhatsNewBadge.BASE
                )
            )
        ),
        WhatsNewRelease(
            id = 1,
            versionLabel = "v1.0 — Eerste versie & Basisfunctionaliteiten",
            dateLabel = "Eerste uitgave",
            intro = "De eerste volledige versie van Athena bracht de basis voor voorbereiding, navigatie en registratie tijdens je veldtochten samen op één plek.",
            highlightsHeader = "Belangrijkste functies in versie 1.0",
            highlights = listOf(
                WhatsNewItem(
                    title = "Verschillende kaartweergaves & UTM-raster",
                    description = "Schakel vlot tussen nachtkaart, topografische dagkaart en satellietbeelden, met het Belgische 1 × 1 km UTM-raster en 500 × 500 m kwadranten op de kaart.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Spraakinvoer met kompaspeiling",
                    description = "Richt de bovenkant van je toestel naar de roepende vogel en spreek soort en afstand in. Athena berekent de positie en plaatst de waarneming direct op de kaart.",
                    example = "Voorbeeld: richt je toestel naar de roep en zeg \"Steenuil op 80 meter\".",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Persoonsgegevens, \"Thuis\" & UTM-hokken",
                    description = "Via het tandwiel-icoon rechtsboven bewaar je éénmalig je contactgegevens, je woonadres als vertrekpunt \"Thuis\" en jouw toegewezen UTM-hokken.",
                    example = "Voorbeeld: voeg hokken toe zoals \"DS9876\" of \"31U DS9876\" en vink aan welke je deze avond bezoekt.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Automatische route & gesproken begeleiding",
                    description = "Met het navigatie-icoon bovenaan berekent Athena een efficiënte fiets- of autoroute vanaf \"Thuis\" langs alle geselecteerde standplaatsen.",
                    badge = WhatsNewBadge.BASE
                ),
                WhatsNewItem(
                    title = "Waarnemingenoverzicht & automatisch updatesysteem",
                    description = "Bekijk je opgeslagen waarnemingen op het tabblad Waarnemingen en installeer nieuwe app-versies rechtstreeks via de updateknop op het startscherm.",
                    badge = WhatsNewBadge.BASE
                )
            )
        )
    )

    val latest: WhatsNewRelease
        get() = releases.first()
}
