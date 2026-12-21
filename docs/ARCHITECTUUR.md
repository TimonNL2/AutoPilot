# Hoe AutoPilot werkt

De gebruiker bestuurt de eigen ingelogde speler. De mod draait uitsluitend op de Fabric-client. De lokale browser is een bedieningspaneel en mag na het inplannen dicht. Minecraft moet actief blijven. De mod heeft geen cloudmodel en het spel zelf gebruikt geen GitHub.

De Java-klassen staan in [src/main/java/nl/timon/autopilot](../src/main/java/nl/timon/autopilot). Hier vind je de onderdelen die je bij een wijziging samen moet controleren.

| Vraag | Begin hier | Samenhang |
| --- | --- | --- |
| Waarom doet de knop niets? | [app.js](../src/main/resources/assets/autopilot/web/app.js), [Web.java](../src/main/java/nl/timon/autopilot/Web.java) | `AutoPilot.handle` controleert sessie en wereld. `Job.parse` valideert de opdracht. |
| Waarom stopt of hervat de bot? | [AutoPilot.java](../src/main/java/nl/timon/autopilot/AutoPilot.java), [Rejoin.java](../src/main/java/nl/timon/autopilot/Rejoin.java) | `onStart` verwerkt invoer en veiligheidsgrenzen. `onEnd` voert de volgende stap uit. `changed` verwerkt wereld- en verbindingswissels. |
| Waarom slaat hij een blok over? | [Work.java](../src/main/java/nl/timon/autopilot/Work.java), [Survey.java](../src/main/java/nl/timon/autopilot/Survey.java) | Controleer `matches`, `available`, `safeToRemoveExceptFeet`, `findHit`, `choose` en de serverbevestiging. |
| Waarom staat hij stil of draait hij om? | [Strip.java](../src/main/java/nl/timon/autopilot/Strip.java), [Steering.java](../src/main/java/nl/timon/autopilot/Steering.java), [Flight.java](../src/main/java/nl/timon/autopilot/Flight.java) | `followStrip` en `stride` combineren hakken met lopen. `waypoint` en `drive` verzorgen verplaatsingen. `FlightMotion` regelt de hoogte. |
| Wat weet hij over de omgeving? | [Atlas.java](../src/main/java/nl/timon/autopilot/Atlas.java) | Geladen chunks, eerder waargenomen secties, bezochte posities en werkbanken per dimensie. `Survey` maakt een exacte scan per laag voor de selectie. |
| Waar gaan de drops en tools heen? | [Supplies.java](../src/main/java/nl/timon/autopilot/Supplies.java) | `needStorage`, `equip`, `transfer`, `repair` en de terugweg. `Work.pickup` zoekt overgebleven drops. `recordPickup` telt werkelijk opgepakte items. |
| Hoe maakt hij opslag? | [Depot.java](../src/main/java/nl/timon/autopilot/Depot.java), [DepotPlan.java](../src/main/java/nl/timon/autopilot/DepotPlan.java) | `Site` zoekt ruimte, `Craft` voert recepten uit en `Containers` opent een gecontroleerd menu. |
| Waarom mag hij een kist openen? | [Stations.java](../src/main/java/nl/timon/autopilot/Stations.java), [BoxButtons.java](../src/main/java/nl/timon/autopilot/BoxButtons.java), [Profile.java](../src/main/java/nl/timon/autopilot/Profile.java) | Toestemming, bron of lospunt, dubbele kist en geldigheid van de opgeslagen locatie. |
| Hoe loopt hij zonder te vliegen? | [Walker.java](../src/main/java/nl/timon/autopilot/Walker.java) | `BaritoneWalker` wordt alleen gebruikt bij een beschikbare optionele integratie. Vliegstand geeft ook toegang tot de ingebouwde loopstappen tijdens het graven. |

## Van browser naar speler

1. [fabric.mod.json](../src/main/resources/fabric.mod.json) registreert `AutoPilot` als client-entrypoint. De client registreert toetsen, schermgebeurtenissen en ticks. De [webbestanden](../src/main/resources/assets/autopilot/web) zijn in de JAR verpakt.
2. `Web` luistert op de eerste beschikbare poort tussen 8765 en 8784 op 127.0.0.1. F8 opent de lokale link. De willekeurige sleutel blijft bij die client. Behoud de controles van Host, Origin, loopback, Bearer en de grootte van de JSON. Schrijf de volledige link nooit in publieke logs.
3. De browser leest `GET /api/state`. De invoer in `app.js` gebruikt vaste patronen en vult een formulier. `POST /api/action` met `add` voegt na bevestiging een taak toe. `start` start de wachtrij. `pause` behoudt de opdracht. `stop` zet onmiddellijk het noodstopverzoek buiten de normale aanvraagrij.
4. De HTTP-threads werken met een gepubliceerde momentopname en een begrensde verzoekenrij. Alleen de spelthread werkt met de wereld, speler en menu’s. `AutoPilot.onStart` verwerkt maximaal acht webverzoeken per tick. Controleer het sessie-ID na een herverbinding of dimensiewissel. Een verouderd formulier moet afgewezen worden.
5. De taakrij bevat maximaal 32 opdrachten. `Job` beschrijft `MINE`, `DEPOT`, `BUILD`, `WALK` en `WAIT`. Eén instantie van `Work` bezit de actieve opdracht. Een tussenrit naar opslag of de XP-farm blijft onderdeel van die opdracht. Na afronden verwijdert `AutoPilot` alleen de eerste taak en verhoogt de teller.

## Graven en bewegen

- `Work.scan` telt echte doelen in de geladen selectie. `loadLayer` werkt van boven naar beneden. `nextLayer` controleert opnieuw, onder meer bij vallende blokken. Een groter graafgebied splitst `Job.pieces` bij het inplannen in delen van maximaal 64 × 64 blokken en 32.768 posities, van boven naar beneden per plak en binnen een plak in slangvolgorde. Maximaal 256 delen. Voor bouwen geldt maximaal 512 en 32 per as.
- `Strip` berekent de volgorde rij voor rij, heen en terug, vanaf de dichtstbijzijnde hoek. `Work.inLine` zorgt dat de speler eerst naar het volgende blok toe loopt. Op een voldoende dicht vlak met de vliegbesturing aan krijgen opeenvolgende doelen voorrang. Op een onregelmatig vlak spelen afstand, draaihoek en zicht mee. De bot zet zijn voeten op vrijgemaakte tegels met steun en hakt tegelijk het volgende doel.
- `Work.walkRow` graaft een rij te voet met gewone toetsen (`Row` rekent, `Flight.walk` en `Flight.halt` bedienen vooruit en sprinten). Waar dat niet kan, graaft `Work.choose` voorzichtig verder en regelt `Pace` het tempo. `Work.Break` onthoudt elk gehakt blok tot de server er iets over meldt (`AckMixin`).
- `Routes.find` kiest een opgenomen route en `Flight.followTrail` volgt die punt voor punt. De zoektocht `Flight.search` overbrugt alleen de weg naar de route en geblokkeerde stukken.
- Voor vluchten controleert `Flight.clear` de ruimte voor de speler langs de hele stap. Als de rechte lijn niet vrij is zoekt de bot lokaal een omweg. Bij de landing zorgt normale botsing met de vloer voor contact. Zelfs een kleine zweefhoogte vertraagt het graven. Behoud deze controle bij snelheidswijzigingen.
- `Work.use` gebruikt de gewone interactie van de client. Een lokale voorspelling is voorlopig. `PredictionMixin` en `AckMixin` volgen de bevestiging. Controleer daarna de actuele blokstatus voordat je telt. `MiningMixin` voorkomt dat de client een lopende hakactie van de bot afbreekt.
- `ContentMixin` signaleert gesynchroniseerde menu-inhoud en opgepakte items. Een opgepakt stapeltje kan meerdere items bevatten. De teller kan ook oudere, passende drops in het gebied meetellen. Gevallen spullen die meteen uit beeld raken tellen soms nergens mee. Vergelijk bij een proef ook de inventory en de kist.

## Kisten, bouwen en repareren

`UseMixin` koppelt een aangeklikte container aan het geopende scherm. Bestaande kisten staan standaard uit. Een toegestane bron dient voor het ophalen van materiaal voor de opslagtaak. Een lospunt ontvangt de opbrengst. Een geopende kist geeft op zichzelf geen toestemming. Controleer beide helften van dubbele kisten en de actuele menu-inhoud.

`Supplies` bewaart de beginvoorraad per materiaal. Bij twee of minder lege slots en aan het einde probeert hij te lossen. De fasen zijn `WORK`, `STORAGE`, `OPENING`, `TRANSFER`, `REPAIR` en `RETURN`. De bot kiest gereedschap op geschiktheid, snelheid, betovering en slijtage. Bij ongeveer 15% gaat een bruikbaar alternatief voor. Voor reparatie zijn Mending, een ingestelde slagplek en bereikbare mobs nodig. Er is geen algemene gevechtsbot.

Een `MINE` met opslag laat eerst `Depot` een werkplek en materialen plannen. Een losse `DEPOT` laat het mijngebied intact. `DepotPlan` rekent met één tot acht shulkers, een eventuele restkist en een werkbank. Bij een tekort kan de planning verkleinen. Controleer de daadwerkelijk geplaatste blokken en de melding over gedeeltelijke uitvoering.

## Wat een verbinding overleeft

| Gegevens | Levensduur |
| --- | --- |
| Toegestane kisten, XP-plek, portaalpaar, kruissnelheid, opnieuw verbinden | Lokaal profiel onder `config/timon-autopilot`, op gewone multiplayer per speler en server. |
| Lopende opdracht met wachtrij en vliegstand | Tijdelijk in geheugen bij een geschikte onderbreking. Maximaal tien minuten na de onderbreking. Geen herstel na afsluiten van Minecraft. |
| Bevestigingsnummers, entity-ID’s, open menu’s en beweging | Na verbreking opnieuw vaststellen. Het nieuwe spel krijgt een nieuw dashboard-sessie-ID. |
| Atlas, bezochte posities en werkbankindex | Tijdelijke kennis. Bij verbreking worden de caches geleegd. Eerder gezien terrein blijft een aanwijzing en moet opnieuw gecontroleerd worden. |

`Rejoin` gebruikt de oorspronkelijke servergegevens uit Minecraft. De eerste poging volgt na vijf seconden. Vervolgens 10, 20, 40 en 60 seconden. Het aantal pogingen wordt na 90 stabiele seconden gereset. Hervatten vereist hetzelfde account, speler-ID, serveradres en dimensie of een verwachte portaalovergang. Herkende toegangsweigeringen, Realms en singleplayer starten geen automatische herstelprocedure.

`Work.disconnected` bewaart logische voortgang en laat tijdelijke interacties los. Na terugkeer wacht `AutoPilot` op het terrein. `Work.verifyProgress` leest de laag en een eventueel onbevestigd blok opnieuw. Let bij wijzigingen ook op de aparte herstelmethoden van `Supplies`, `Depot` en `Craft` en op [de registratie van de mixins](../src/main/resources/timon_autopilot.mixins.json).
