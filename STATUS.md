# AutoPilot · actuele overdracht

Het bovenste bericht is het meest recente. Lees ook [de werkwijze](AGENTS.md). De bijbehorende commit vind je met `git log -1 -- STATUS.md`. De laatste spelversie met meetresultaten is [0.4.0](TESTVERSLAG.md).

<!-- VOORTGANG -->

## 2026-12-21 • 0.7.14 • Rijen graven met gewone toetsen

- Status: KLAAR, nog niet in-game getest.
- Video van 0.7.13: ongeveer 2 blokken/s, het vizier springt op en neer en de speler schuift soms een blok terug. De server weigerde gehakte blokken echt. In 0.7.12 verdween een blok pas bij de tweede slag. De verklaring bij 0.7.13 (de server meldt een blok later) klopte dus niet.
- Waarschijnlijke oorzaak, niet bewezen: de mod zette zelf elke tick de snelheid van de speler (0,283 blok per tick zonder te sprinten en zonder toetsen). Timon graaft op dezelfde server zonder problemen met gewone toetsen.
- Fix: `Work.walkRow` graaft een rij te voet. Vooruit en sprinten worden ingedrukt gehouden, het vizier wijst vast 40 graden omlaag en het blok onder het vizier wordt gehakt met `continueDestroyBlock`, net als bij een ingedrukte muisknop. Minecraft doet zelf de beweging. `Row` bevat de berekeningen, `Flight.walk` en `Flight.halt` bedienen de toetsen.
- Aan het eind van een rij laat hij de toets op tijd los, draait hij en gaat hij de volgende rij in. Bij gaten, lava of een andere hoogte neemt de oude, voorzichtige manier het over. Die loopt nu op wandeltempo en hakt niet meer ver vooruit.
- Het verbergen van onbevestigde blokken uit 0.7.13 is weg.
- Test: `java Build.java`, 368 controles geslaagd, waaronder een nagebootste rij op sprinttempo (5,4 tot 5,7 blokken/s) en op tijd stoppen voor een bocht.
- Volgende stap: timon laat enkele rijen graven, met een bocht en een stuk soul sand.


## 2026-12-21 • 0.7.13 • Een rij doorgraven zonder stop per blok

- Status: KLAAR, nog niet in-game getest.
- Verzoek van timon: de rechte lijn vooraf kennen en graven alsof de knop ingedrukt blijft, zonder bij elk blok te stoppen. Het idee van een AI-bot vervalt op zijn verzoek.
- Video van 0.7.12: ongeveer 1,3 blokken/s. Een gehakt blok verdwijnt, staat daarna ongeveer 0,3 seconde weer in beeld en verdwijnt dan echt. Waarschijnlijk bevestigt de server de handeling eerst en stuurt hij het blok zelf pas later. 0.7.12 wachtte zolang een blok weer zichtbaar was, dus bij elk blok.
- Fix: `Work.Break` houdt per gehakt blok bij wat de server zelf over dat blok meldt (`AckMixin`, `setServerVerifiedBlockState`). Tot die melding blijft het blok aan de clientkant weg en gaan lopen en hakken door. Meldt de server dat het blok er nog staat, dan telt het na 20 ticks als teruggezet; zonder melding na 40 ticks. Bij pauze of stop komt een onbevestigd blok weer in beeld.
- De volgorde van de rij lag al vast in `Strip`. Hij hakt nu tot 4 blokken vooruit en de arm blijft zwaaien.
- Test: `java Build.java`, 295 controles geslaagd. De nieuwe mixin is tegen de methode in de 26.3-client gelegd, maar niet in een draaiend spel geladen.
- Volgende stap: timon laat een rij graven. Let op terugspringen van de speler; dan loopt hij te ver voor op de server.


## 2026-12-21 • 0.7.12 • Graven op sprinttempo, soul sand

- Status: KLAAR, nog niet in-game getest.
- Video van timon met 0.7.11, eerst de bot en daarna timon zelf. Gemeten: timon haalt ongeveer 5,6 blokken/s (sprinten met de knop ingedrukt), en dat is het gewenste minimum. De bot haalde kort ongeveer 5 blokken/s en zakte daarna terug naar ongeveer 1,4.
- Oorzaak van het terugzakken: de voorzichtige stand uit 0.7.10, die na een teruggezet blok steeds langer per blok op de server wachtte. Die telde ook een blok mee dat maar één tick terug leek, terwijl bevestiging en blokupdate niet altijd in dezelfde tick aankomen. Of dat in de video zo gebeurde, is niet te zien.
- Fix: `Pace` wacht nooit meer per blok. Een blok telt pas als teruggezet als het 6 ticks na de bevestiging nog staat. Daarna komt er alleen wat tijd tussen de breuken bij (2 tot 8 ticks), en die verdwijnt weer. Teruggezette blokken achter de speler komen aan het eind van de laag, zodat hij niet omkeert. Looptempo bij graven 0,283 blok per tick.
- Soul sand: van een vol blok naar soul sand is een stapje van 0,125 omlaag. `Flight.update` zette dan vliegen aan, waardoor de speler bleef zweven, langzamer groef en niet op het volgende volle blok kon stappen. Nu zakt hij gewoon door naar de vloer, ook als timon zelf loopt met vliegen aan. Dit volgt uit de code, niet uit een proef in het spel.
- Test: `java Build.java`, 294 controles geslaagd, waaronder een nagebootste rij van 40 blokken met 12 ticks serververtraging (meer dan 5,5 blokken/s).
- Volgende stap: timon laat een laag met soul sand graven. Zijn vraag over een echte AI-bot is beantwoord in de projectthread. Daar is nog geen keuze over gemaakt.


## 2026-12-21 • 0.7.11 • Weer één net lijntje graven

- Status: KLAAR, nog niet in-game getest.
- Melding van timon: het minen in 0.7.10 is rommelig. Vóór het spawnproofen en vliegen ging het netjes in een lijn en snel. Uitgangspunt is 0.5.1, de laatste versie vóór het spawnproofen.
- Teruggezet naar 0.5.1: `Strip` graaft weer rij voor rij (de banen van drie uit 0.7.9 zijn weg), de speler loopt door elke gegraven cel, en richten gaat weer met de oude draaisnelheid en precisie. Korte stukken binnen het graafgebied gaan weer in een rechte lijn (`Flight.nearby`).
- Bewust niet teruggezet: het wachten op de server na ieder blok. In een video van 0.7.7, met dezelfde graaflus als 0.5.1, kostte dat ongeveer 0,6 s per blok. In 0.7.8 tot en met 0.7.10 brak de bot juist alles binnen bereik en liep hij voor de server uit.
- Nieuw: `Work.inLine` en `Pace.next`. Hij pakt het volgende blok pas als hij er tot 2,2 blokken naartoe is gelopen, met hoogstens drie onbevestigde breuken. Zet de server toch een blok terug, dan wacht hij per blok op bevestiging, net als in 0.5.1.
- Behouden: twee hoog onder het Nether-dak, blacklist, vloeistoffen afdekken, spawnproofen, routes, eten en repareren.
- Test: `java Build.java`, 295 controles geslaagd. Het berekende looptempo ligt tussen 3 en 6 blokken per seconde, zonder server. JS is niet gewijzigd.
- Volgende stap: timon laat in het spel een laag graven.


## 2026-12-21 • 0.7.10 • Teruggezette blokken meteen opnieuw graven

- Status: KLAAR, nog niet in-game getest.
- Melding van timon, met video van 0.7.8: het minen werkt niet goed. In de video komen gegraven blokken terug en pendelt de speler heen en weer. Conclusie uit video en code: de server zet een deel van de voorspelde breuken terug. `Work` merkte dat pas na 40 ticks, waarna de graafvolgorde de speler terugtrok.
- Waarom de server blokken terugzet is niet vastgesteld. Mogelijk vertraging, mogelijk een controle op de server.
- Fix: een teruggekomen blok wordt meteen weer een doel. `Pace` laat `Work` daarna 16 bevestigde blokken lang per blok op de server wachten, en bij elke nieuwe weigering vier keer zo lang (hoogstens 1024). Een laag is pas klaar als `pending` leeg is. Een geweigerd blok wordt pas na vijf pogingen overgeslagen.
- Het logboek meldt "Server zet blokken terug" als de voorzichtige stand ingaat.
- Test: `java Build.java`, 295 controles geslaagd. JS is niet gewijzigd, alleen het versienummer in de webpagina.
- Volgende stap: in-game een laag graven, en een reis langs een opgenomen route testen (0.7.9).


## 2026-12-21 • 0.7.9 • Opgenomen route echt volgen, sneller graven

- Status: KLAAR, nog niet in-game getest.
- Melding van timon: bij reizen volgt hij de opgenomen route nog steeds niet. Oorzaken in de code:
  1. Naar een graafgebied dat nog niet geladen was, vloog `Work` in sprongen van 24 blokken. Routes gelden pas vanaf 48 blokken, dus daar werd nooit een route gekozen.
  2. Eén geblokkeerd stukje zette `noRoute` voor de hele reis.
  3. Hij keek 24 routepunten vooruit (zo'n 100 blokken) en sneed daardoor bochten af.
  4. Bij meer losse routes kon het beginpunt op een andere route liggen dan het eindpunt, en dan koos hij niets.
- Fix: `Work.approach` geeft het echte doel door. `Flight.followTrail` volgt de punten met hoogstens 0,75 blok afwijking, vliegt om een blokkade heen en pakt de route weer op. `Routes.find` beoordeelt elke losse route apart, instappen kan binnen 128 blokken. Opnemen gaat om de 3 blokken. Het logboek meldt of een route gevolgd wordt.
- Sneller: `Strip` graaft in banen van drie rijen. De speler loopt over de middelste rij, zodat lopen bij snel brekende blokken minder de rem is. Nog steeds laag voor laag.
- Test: `java Build.java`, 290 controles geslaagd. Routekeuze ook gecontroleerd met een kopie van timons eigen opname, heen en terug.
- Risico: vlieggedrag en oprapen in de buitenste rijen zijn nog niet in het spel gezien. JS is niet gewijzigd.
- Volgende stap: in-game een reis naar een ver graafgebied en een laag van minstens 9 × 9 testen. Mogelijke versnelling daarna: de standaardpauze van Minecraft tussen twee blokken (`destroyDelay`), alleen in overleg met timon.


## 2026-12-21 • Project opgezet op timons laptop

- Status: KLAAR. Geen wijzigingen in de code. 0.7.8 is nog niet in-game getest.
- Broncode van branch `laag-voor-laag` (commit 711ba68) gebouwd op de laptop. Git voor Windows 2.56.1.2 is geïnstalleerd en de map is gekoppeld aan deze branch.
- Test: `java Build.java` met de JDK 25.0.1 van Prism Launcher, 185 controles geslaagd. SHA-256 van de JAR is gelijk aan `downloads/0.7.8/SHA256SUMS.txt`. JS-syntaxis niet gecontroleerd.
- Volgende stap: 0.7.8 in het spel testen, vooral het vlotte minen en het volgen van opgenomen routes.


## 2026-12-21 • Herbouw van 0.7.8 op timons pc

- Status: KLAAR. Geen wijzigingen in de code. 0.7.8 is nog niet in-game getest.
- Op verzoek van timon opnieuw gebouwd vanaf branch `laag-voor-laag` (commit 991f85c). `main` loopt 27 commits achter en bevat 0.7.8 nog niet.
- Test: `java Build.java` met JDK 25.0.5.1, 185 controles geslaagd. SHA-256 van de JAR is gelijk aan `downloads/0.7.8/SHA256SUMS.txt`. JS-syntaxis niet gecontroleerd, want Node ontbreekt.
- Volgende stap: 0.7.8 in het spel testen, vooral het vlotte minen.


## 2026-12-20 • 0.7.8 • Minen weer vlot

- Status: KLAAR, nog niet in-game getest.
- Melding van timon, met video: het minen ging blok voor blok, met per blok een pauze. Oorzaak: na elke breuk wachtte `Work` op de serverbevestiging (`sequence`/`ack`) voordat hij het volgende blok koos, en het richten wachtte tot de hoek binnen 0,6° lag.
- Fix: een blok dat de client al als lucht toont, telt meteen, en het volgende blok start in dezelfde tick. De server wordt achteraf gecontroleerd via `pending`: komt een blok na 2 s terug, dan gaat het opnieuw in de doelen. Bij minen draait hij sneller (70°/60° per tick) en hakt hij al binnen 2,5°. Bouwen blijft precies.
- Test: `java Build.java`, 185 controles geslaagd.


## 2026-12-20 • 0.7.7 • Routes zelf opnemen, kaart met chunks

- Status: KLAAR, nog niet in-game getest.
- Op wens van timon: automatisch leren is vervangen door opnemen op verzoek, omdat het leren ook doodlopende stukken vastlegde. Actie `routeRecord {on}` en knop "Route opnemen" op het tabblad Routes. Het opnemen geldt per sessie en alleen zonder lopende taak.
- Het routebestand heeft nu `manual:true`. Oude, automatisch geleerde bestanden worden genegeerd.
- `Routes.find()`: hij stapt in binnen 64 blokken en stapt uit bij het punt dat het dichtst bij het doel ligt, binnen min(96, afstand/2).
- De kaart tekent de chunks van `atlas.overview` (de laag op spelershoogte) onder de routes, en de routes hebben een donkere rand.
- Test: `java Build.java`, 185 controles geslaagd. JS-syntaxis gecontroleerd, en de kaart met testdata gerenderd in headless Edge.


## 2026-12-20 • 0.7.6 • Reizen stopt niet meer aan de rand van geladen chunks

- Status: KLAAR, nog niet in-game getest.
- Oorzaak, volgens timons lokale log (0.7.4): "Geen vrije vliegroute naar <portaal>" tijdens een lange Nether-reis. Aan de rand van de geladen wereld vond A* geen buur dichter bij het doel. Hij gaf dan op en probeerde het pas na 10 s opnieuw. Een geleerde route met een volgend punt in een niet-geladen chunk gold als geblokkeerd, waarna hij terugviel op de gewone zoektocht. Zo vloog hij met horten en stoten en schijnbaar willekeurig.
- Fix: staat het doel of het volgende routepunt in een niet-geladen chunk, dan blijft hij zweven tot de chunk binnen is. Hij plant elke 10 ticks opnieuw en stopt pas na 30 s zonder vooruitgang. Binnen 32 blokken van het einde van het geladen pad remt hij af tot 9 b/s, zodat de server de chunks kan bijhouden.
- Test: `java Build.java`, 185 controles geslaagd.


## 2026-12-20 • 0.7.5 • Routekaart in het dashboard

- Status: KLAAR, nog niet in-game getest.
- Nieuw tabblad Routes: een canvas met alle geleerde routes per dimensie (kleur naar hoogte, speler als witte stip). Verschuiven, zoomen en "Naar mij".
- Wissen: Gebied wissen (rechthoek slepen) en Hele route wissen (klik, verbonden deel). Altijd met bevestiging. Acties `routeErase` met x1/z1(/x2/z2).
- `GET /api/routes` (met hetzelfde token) geeft `{version,dims}`. `AutoPilot.publish()` ververst die alleen als de versie veranderd is en het dashboard openstaat, hooguit om de 4 s.
- Test: `java Build.java`, 185 controles geslaagd. JS-syntaxis gecontroleerd, en de kaart met testdata gerenderd in headless Edge.


## 2026-12-20 • 0.7.4 • Routes leren, slagplek exact opslaan

- Status: KLAAR, nog niet in-game getest.
- Bug: "Slagplek opslaan" eiste dat de speler steunde, waardoor timon zweefde en steeds "Ga op de slagplek staan" kreeg. Nu bewaart `Stations.Farm` ook de exacte x/y/z. `Supplies.repair()` schuift eerst tot op 4 cm naar die plek, met de opgeslagen yaw en pitch.
- Nieuw: `Routes` (een graaf per dimensie, met punten om de 4 blokken die binnen 3 blokken samensmelten). Hij leert alleen als er geen taak loopt, en slaat op in `<profiel>-routes.json`, maximaal 150.000 punten per dimensie.
- `Flight.plan()`: bij meer dan 48 blokken zoekt hij een bekende route (start binnen 24 blokken, einde binnen min(64, afstand/3) van het doel, en hooguit 3 keer de rechte afstand). Naar het eerste punt gaat hij met de gewone A*. Is de route geblokkeerd, dan valt hij voor dit doel terug op de gewone zoektocht.
- Dashboard: schakelaar Routes leren en de knop Wis routes onder Locaties. Opgeslagen als `learn` in het profiel.
- Test: `java Build.java`, 183 controles geslaagd. De JS-syntaxis is gecontroleerd in headless Edge.


## 2026-12-20 • 0.7.3 • Om forten, bastions en spawners heen reizen

- Status: KLAAR, nog niet in-game getest.
- Een clientmod kan structuren niet opvragen. Daarom telt `Atlas.index()` per geladen chunk de typische blokken: nether bricks (blok, hek, trap), polished blackstone bricks (ook cracked, trap, muur), gilded en chiseled blackstone, en spawners. Vanaf 24 punten (een spawner telt 24) is de chunk gevaarlijk.
- `Atlas.risky()` kijkt naar die chunk en de 8 chunks eromheen. A* rekent er 25 extra per stap, behalve binnen 40 blokken van het doel.
- Let op: eigen bouwwerken van nether bricks of blackstone bricks gelden ook als gevaarlijk.
- Test: `java Build.java`, 179 controles geslaagd.


## 2026-12-20 • 0.7.2 • Repareren bij een guardian-farm

- Status: KLAAR, nog niet in-game getest.
- timon gebruikt een guardian-farm met een vaste staplek en kijkrichting. De bestaande reparatiefase (slagplek, yaw en pitch) dekt dat al.
- Nieuw: staat er geen monster precies onder het kruis, dan kiest `Supplies.repair()` het monster binnen slagbereik dat het dichtst bij de opgeslagen kijkrichting zit (cosinus > 0,9).
- De slagplek wordt nu bewaard met `Flight.feet()`, net als de aankomstcontrole.
- Test: `java Build.java`, 179 controles geslaagd.


## 2026-12-20 • 0.7.1 • Nether-vlieghoogte tussen y 65 en 90

- Status: KLAAR, nog niet in-game getest.
- Op wens van timon: `Flight.band()` vervangt de voorkeur voor "zo hoog mogelijk". Onder y 65 en boven y 90 kost elke stap 1 punt extra per 4 blokken afwijking.
- Test: `java Build.java`, 179 controles geslaagd.


## 2026-12-20 • 0.7.0 • Hoog vliegen in de Nether, weg van lava, vloeiender en sneller

- Status: KLAAR, nog niet in-game getest.
- Op wens van timon: de server zette hem soms terug, lager, waardoor hij in een lavameer kon belanden.
- A* in `Flight.plan()` geeft strafpunten voor lava tot 6 blokken onder de route (30 punten bij 3 blokken of minder) en voor lava ernaast. In de Nether kost vliegen onder y 112 extra, dus hij blijft zo hoog mogelijk.
- Bij reizen van meer dan 12 blokken keurt `clear()` ook rechte stukken af met lava tot 3 blokken onder het lichaam.
- Vloeiender: de bot kijkt bij het afsnijden van de route 24 knooppunten vooruit in plaats van 14, en versnelt met 0,12 in plaats van 0,10 per tick. Sneller: 10, 15 en 20 b/s in plaats van 8, 12 en 16.
- Test: `java Build.java`, 178 controles geslaagd.


## 2026-12-20 • 0.6.9 • Portaal pas controleren als hij er dichtbij is

- Status: KLAAR, nog niet in-game getest.
- Probleem: bij reizen tussen dimensies gaf hij meteen "Portaal niet meer actief" als het portaal ver weg stond, aan de rand van de render distance.
- Fix: `Work.relocateDimension()` vliegt eerst naar het geregistreerde portaal en controleert het pas binnen 12 blokken. Is het precies geregistreerde portaalblok weg, dan gebruikt hij een actief portaalblok binnen een paar blokken ervan.
- Test: `java Build.java`, 178 controles geslaagd.


## 2026-12-20 • 0.6.8 • Spawnproof: niet meer eindeloos "Geen vrije doorgang"

- Status: KLAAR, nog niet in-game getest.
- Oorzaak (uit timons video): hij stond op de rand van een zelf geplaatste slab (y .5) en zijn midden hing boven lucht in de cel ernaast. `Flight.feet()` gaf toen de cel van de slab zelf, en elke route vanaf die hoogte botste met de slab. Daarom kwam steeds "Geen vrije doorgang", met elke 10 s een nieuwe poging.
- Fix: `feet()` rondt de hoogte af (`floor(y+.5)`). Lukt geen route, dan stijgt hij eerst naar een hele blokhoogte of een blok hoger.
- Spawnproof: lukt de route naar een spawnplek niet, dan probeert hij het nog één keer en slaat hij de plek daarna over. Na 8 mislukkingen zonder plaatsing wacht hij de gewone 10 s en gaat daarna verder met overslaan.
- Test: `java Build.java`, 178 controles geslaagd.
- Volgende stap: in-game spawnproofen op slabs testen.


## 2026-12-20 • 0.6.7 • Vastlopen op niet-volle blokken, hoger vliegen

- Status: KLAAR, nog niet in-game getest.
- Oorzaak: bij aankomst mikte `Flight.drive()` op de onderkant van de doelcel. Boven soul sand, een slab of een padblok zakte hij een tick, viel dan buiten de aankomstmarge en vloog weer omhoog naar die onderkant. Zo bleef hij eindeloos op en neer zweven.
- Fix: `Flight.point()` geeft de echte hoogte van de vloer. Rijden, stappen en landen mikken daarop, en boven het doel zakt hij recht omlaag tot hij staat.
- Hekken, muren en poorten steken een halve cel uit. De cel erboven geldt niet meer als vrij in de route.
- Op wens van timon: vanaf 6 blokken afstand volgt hij de route, en A* geeft een strafpunt voor vliegen vlak boven de grond als er ruimte is. Zo blijft hij ongeveer een blok boven de grond, behalve in gangen van 2 hoog.
- Test: `java Build.java`, 178 controles geslaagd.
- Volgende stap: in-game testen van het landen op soul sand en slabs, en de vlieghoogte tijdens het reizen.


## 2026-12-20 • 0.6.6 • Repareren bij XP-farm, automatisch eten, soul sand

- Status: KLAAR, nog niet in-game getest.
- Lage duurzaamheid tijdens tunnelgraven onderweg leidt nu ook naar de XP-farm; de route wordt dan afgebroken in plaats van doorgelopen. Onderweg blijft de versleten Mending-tool bruikbaar zonder de terugkeerplek te overschrijven.
- Bij de farm repareert hij alle versleten Mending-items (vanaf 20% slijtage) voor hij terugkeert. Andere dimensie gaat via het geregistreerde portaal.
- Nieuw: `Meal` eet automatisch veilig eten bij honger ≤ 14 of gezondheid < 14; de taak wacht zolang.
- Soul sand, modder en slabs: `Flight.feet()` bepaalt de echte cel van het lichaam. Lopen en vliegen stappen nu omhoog naar een hoger vol blok.
- Test: `java Build.java`, 178 controles geslaagd.
- Volgende stap: in-game testen van portaalreis naar de XP-farm, eten en opstappen vanaf soul sand.

## 2026-12-20 17:15:00 UTC · BEZIG · Menu's en plaatsen bij kisten

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.6.5. `Work.coverHit` klikt nooit meer op een blok dat iets doet bij klikken (kist, vat, oven, werkbank, deur, enzovoort: `interactive`); dan plaatst de bot via de zijkant van een gewoon buurblok, laag op het vlak voor een onderste slab. Ook de shulkerplek vermijdt zulke vloeren. `AutoPilot` sluit tijdens een taak elk containermenu of de eigen inventory dat niet van de taak is en gaat door, in plaats van te pauzeren.
- **Bestanden** `Work.java`, `AutoPilot.java`, versienummers, `downloads/0.6.5/`
- **Controle** `java Build.java` met JDK 25.0.5: 176 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test spawnproofen rond kisten en vaten.

## 2026-12-20 17:05:00 UTC · BEZIG · Vliegen langs halve blokken, spawnproof 2 hoog

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.6.4. `Flight.clear` gebruikt nu de echte botsingsvormen (`noBlockCollision`) in plaats van "alleen lucht", met een aparte weigering van vloeistoffen. `Flight.safe` laat blokken zonder botsing door (gras, bloemen, fakkels, knoppen), behalve cobweb, bessenstruik, vuur, wither rose, poedersneeuw en portalen. `floorAt` accepteert vloeren van minstens een half blok (soul sand, modder, slabs). Aankomst en meelopen werken nu ook als de voeten op zo'n lagere vloer staan; voorheen bleef de bot daar hangen. Spawnproof telt alleen plekken met minstens 2 vrije blokken boven een geldige vloer.
- **Bestanden** `Flight.java`, `Proof.java`, versienummers, `downloads/0.6.4/`
- **Controle** `java Build.java` met JDK 25.0.5: 176 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test vliegen over soul sand, slabs en hekken, en opnieuw een spawnproof-telling.

## 2026-12-20 16:55:00 UTC · BEZIG · Spawnproofen

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.6.3. `Work.unpackTick` gebruikt eerst shulkerboxen in de inventory waar het dekblok in zit (via `DataComponents.CONTAINER`): box naast de speler plaatsen op een vaste vloer met lucht erboven (niet in een zone), openen, met shift-klik stapels pakken, sluiten, box breken en oprapen (zo nodig erheen stappen). Pas daarna een bronkist. Bij pauze tijdens het openen wordt de box opnieuw geopend.
- **Bestanden** `Work.java`, `LEESMIJ.md`, versienummers, `downloads/0.6.3/`
- **Controle** `java Build.java` met JDK 25.0.5: 176 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test spawnproofen met de slabs alleen in een shulkerbox in de inventory en controleert dat de box weer terugkomt.

## 2026-12-20 16:45:00 UTC · BEZIG · Spawnproofen

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.6.2. `Work.restockTick` haalt spawnproofblokken uit de dichtstbijzijnde kist met Bron AAN in dezelfde dimensie zodra de inventory er geen meer heeft: erheen vliegen, openen, met shift-klik stapels van het gekozen blok pakken (nog nodig + 16), sluiten. Probeert zo nodig de volgende bron. Alleen kisten met expliciete brontoestemming.
- **Bestanden** `Work.java`, `LEESMIJ.md`, versienummers, `downloads/0.6.2/`
- **Controle** `java Build.java` met JDK 25.0.5: 176 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon zet een kist met slabs op Bron AAN en test spawnproofen met een lege inventory.

## 2026-12-20 16:35:00 UTC · BEZIG · Graven onder het Nether-dak

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.6.1. Is er boven de eerste laag met doelblokken geen ruimte (meer dan de helft van de cellen heeft een vast blok erboven, zoals bedrock onder het Nether-dak), dan laadt `loadLayer` die laag en de laag eronder samen (`pair`). De bot staat dan met zijn voeten in de onderste laag (`standY()`), hakt per kolom eerst het bovenste en dan het onderste blok, en stapt in de vrijgekomen ruimte. Alleen voor de eerste twee lagen; daarna gewoon laag voor laag. Lava naast een blok wordt zoals in 0.5.0 eerst afgedekt.
- **Bestanden** `Work.java`, versienummers, `downloads/0.6.1/`
- **Controle** `java Build.java` met JDK 25.0.5: 176 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test een strook onder het Nether-dak (bijv. y 122 t/m 118), staand op y 121 aan de rand.

## 2026-12-20 16:25:00 UTC · BEZIG · Spawnproofen

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.6.0 met nieuwe taak PROOF. `Proof` zoekt stap voor stap (500 kolommen per tick) alle spawnplekken in een bol van 24 tot 128 blokken in geladen chunks: lege, niet-verlichte cel (blocklicht 0, Nether ≤ 11) op een vloer met `isValidSpawn`, buiten 24 blokken van het middelpunt en buiten uitsluitzones. `Work.proofTick` bezoekt de dichtstbijzijnde plek, klikt op de bovenkant van de vloer met het gekozen dekblok en controleert of de plek niet meer spawnbaar is. Daarna nieuwe rondes (max. 6) voor eigen gangen en pas geladen chunks. `Flight` kan in deze taak tunnelen: de A* mag door natuurlijke blokken (`Job.TERRAIN`, niet in een zone, niet naast vloeistof, niet op de blacklist) tegen extra kosten, en `Work.digTick` breekt het volgende tunnelblok. MiniHUD: `Proof.minihud` leest `config/minihud/<server>_dim_<dimensie>.json` en neemt de ingeschakelde `despawn_sphere` over. Uitsluitzones staan in `Stations.zones` en het profiel. Dashboard: tab Spawnproof, Tel spawnplekken, MiniHUD-knop, zonelijst.
- **Bestanden** `Proof.java` (nieuw), `Work.java`, `Flight.java`, `Job.java`, `Stations.java`, `Profile.java`, `AutoPilot.java`, `web/*`, `Tests.java`, `LEESMIJ.md`, `downloads/0.6.0/`
- **Controle** `java Build.java` met JDK 25.0.5: 176 controles geslaagd. JavaScript-syntaxis gecontroleerd in headless Edge. Nog niet in het spel gezien.
- **Volgende stap** Timon test eerst Tel spawnplekken en de MiniHUD-knop, daarna een kleine straal (bijv. 40) met slabs in een testwereld.

## 2026-12-20 16:10:00 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.5.1, reizen. `Flight.plan` is nu een gewogen A* (tot 60.000 knopen) over alle bekende ruimte: geladen chunks plus de onthouden chunks uit `Atlas`. Onbekende ruimte telt nooit als lucht; is het doel niet bereikbaar via bekende ruimte, dan vliegt de bot naar het dichtstbijzijnde bekende punt en plant opnieuw. Vrije ruimte krijgt een kleine voorkeur boven langs muren schuren. `waypoint` vliegt alleen rechtdoor als er geen route is of het doel binnen 16 blokken in zicht is, zodat hij niet steeds terugkeert naar dezelfde doodlopende muur. Kruissnelheden omhoog: 8, 12 en 16 b/s (was 5,7, 8,4 en 10,8).
- **Bestanden** `Flight.java`, `Steering.java`, `web/index.html`, `LEESMIJ.md`, versienummers, `downloads/0.5.1/`
- **Controle** `java Build.java` met JDK 25.0.5: 171 controles geslaagd. De routeplanner zelf wordt niet door de tests gedekt (vereist Minecraft). Nog niet in het spel gezien.
- **Volgende stap** Timon test een reis in de Nether door eerder bezocht gebied. Let op terugzettingen door de server bij 16 b/s.

## 2026-12-20 15:55:00 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.5.0. Nieuwe blokkeuze `all` (Alle blokken) met een blacklist per speler en server (`Stations.blacklist`, opgeslagen in het profiel, beheerd via F8 → Locaties → Blacklist met een lijst van alle vanilla-blokken). `Work.minable` is de gedeelde regel voor Work en Depot. Vloeistoffen: `Work.fillTick` dekt eerst al het water in de laag af met een gewoon blok uit de inventory, en lava of water naast een blok dat weg moet op het moment dat het nodig is. Lukt afdekken niet, dan wordt dat gelogd en het blok later overgeslagen.
- **Bestanden** `Work.java`, `Job.java`, `Stations.java`, `Profile.java`, `Supplies.java`, `Depot.java`, `AutoPilot.java`, `web/app.js`, `web/index.html`, `web/style.css`, `Tests.java`, `LEESMIJ.md`, `downloads/0.5.0/`
- **Controle** `java Build.java` met JDK 25.0.5: 171 controles geslaagd. JavaScript-syntaxis gecontroleerd in headless Edge (geen Node op deze pc). Nog niet in het spel gezien.
- **Volgende stap** Timon test 0.5.0: alle blokken met een blacklist, en een laag met water. Let op het afdekken en of de bot daarna netjes verder graaft.

## 2026-12-20 15:00:00 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.4.4. `Work.FRONT` is 1: de bot neemt alleen het eerstvolgende blok van de strip. `followStrip` stapt in de net vrijgemaakte cel (pakt de drop op) terwijl het volgende blok al wordt gebroken. Overgeslagen blokken van een laag worden aan het eind van die laag één keer opnieuw geprobeerd. Hekken (nether brick en houten) horen nu bij terrein, zodat de bot er niet meer op vastloopt.
- **Bestanden** `Work.java`, `Job.java`, `Tests.java`, versienummers, `downloads/0.4.4/`
- **Controle** `java Build.java` met JDK 25.0.5: 169 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test 0.4.4 met vliegen aan en meldt of hij blok voor blok naar voren loopt en of er nog blokken overblijven.

## 2026-12-20 14:50:00 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.4.3 na Timons video van handmatig graven: in de laag staan en achter het front aan lopen. Relocate geeft bij vliegen een sterke voorkeur aan een plek in het vrijgemaakte deel van de laag (voeten op laaghoogte, op de volgende laag). Descend werkt nu bij elk vliegend graafwerk, niet alleen bij een dichte laag. Geen tussentijdse tochten meer om drops op te halen; die worden onderweg opgepakt en wat overblijft één keer aan het eind van elke laag.
- **Bestanden** `Work.java`, versienummers, `downloads/0.4.3/`
- **Controle** `java Build.java` met JDK 25.0.5: 169 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test 0.4.3 met vliegen aan (V) en meldt of de bot in de laag blijft staan en drops onderweg oppakt.

## 2026-12-20 14:35:00 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.4.2. Timon wil een graafgebied van elke grootte kunnen opgeven. `Job.pieces` splitst een groot MINE-gebied bij het inplannen in delen van maximaal 64 × 64 blokken en 32.768 plekken: plakken van boven naar beneden, binnen een plak in slangvolgorde. Maximaal 256 delen; de wachtrij mag daarom 288 items bevatten. Alleen het eerste deel bouwt opslag.
- **Bestanden** `Job.java`, `AutoPilot.java`, `Tests.java`, `LEESMIJ.md`, `docs/ARCHITECTUUR.md`, `downloads/0.4.2/`
- **Controle** `java Build.java` met JDK 25.0.5: 169 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test 0.4.2 met het gebied van 54 × 18 × 36 en controleert volgorde, beweging en de delen in de wachtrij.

## 2026-12-20 14:20:00 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Testversie 0.4.1 gebouwd. Naast de vaste slangvolgorde in Work.choose kiest relocate nu een werkplek op basis van de volgende 8 cellen van de strip, in plaats van alle blokken binnen 3 blokken. De bot gaat ook nooit meer boven op het blok staan dat als volgende weg moet; daardoor bleef hij eerder heen en weer zoeken en sloeg hij blokken over.
- **Bestanden** `Work.java`, `Build.java`, `fabric.mod.json`, `web/index.html`, `downloads/0.4.1/`
- **Controle** `java Build.java` met JDK 25.0.5 op Windows: 166 controles geslaagd. Nog niet in het spel gezien.
- **Volgende stap** Timon test 0.4.1 in een testwereld met een gebied van 6x5x3 en meldt of de volgorde en de beweging kloppen. Daarna een meetverslag schrijven en mergen.

## 2026-12-20 13:55:29 UTC · BEZIG · Laag voor laag graven

- **Door** Claude op `laag-voor-laag`
- **Doel en stand** Work.choose volgt nu strikt de slangvolgorde van Strip binnen de laag: alleen de eerste 3 open cellen mogen, anders loopt de bot naar de voorkant van de strip. Onveilige of veranderde cellen aan de voorkant worden overgeslagen. Zo sloopt hij rij voor rij en pas daarna de volgende laag.
- **Bestanden** Alleen deze voortgangsnotitie
- **Controle** Strip.front los getest. Volledige build nog niet gedraaid: deze sessie kan de Minecraft- en Fabric-downloads niet bereiken.
- **Volgende stap** Op branch laag-voor-laag java Build.java draaien met JDK 25, daarna in een testwereld een 6x5x3-gebied laten graven en de volgorde controleren.

## 2026-12-20 13:54:33 UTC · START · Laag voor laag graven

- **Door** Claude op `main`
- **Doel en stand** Timon ziet in 0.4.0 dat de bot blokken in willekeurige volgorde sloopt en slecht beweegt. Doel: binnen een laag een vaste slangvolgorde aanhouden, rij voor rij, en pas na de laag omlaag.
- **Bestanden** Alleen deze voortgangsnotitie
- **Controle** Nog niet uitgevoerd.
- **Volgende stap** Volgorde in Work.choose vastleggen op de stripvolgorde en een test toevoegen.

## 2026-12-20 13:43:43 UTC · KLAAR · Publicatie op GitHub

- **Door** Codex op `main`
- **Doel en stand** AutoPilot 0.4.0 staat op TimonNL2/AutoPilot. De broncode, de JAR, de spelproeven en de werkwijze voor Claude en Codex zijn gepubliceerd. De mod zelf is ongewijzigd.
- **Bestanden** Alleen deze voortgangsnotitie
- **Controle** Alle 54 bestanden van commit d19249d op main komen overeen met de lokaal geteste kopie. Ook de JAR is teruggelezen en byte voor byte vergeleken. De herbouw met JDK 25 slaagde met 163 controles.
- **Volgende stap** Er is geen actieve ontwikkeltaak. Wacht op de volgende opdracht. Begin die met een START-bericht in STATUS.md en publiceer daarna per stap de gewijzigde code en de voortgang samen.

## 2026-12-20 13:24:08 UTC · OVERDRACHT · Publicatie op GitHub

- **Door** Codex op `main`
- **Doel en stand** Project en overdracht zijn compleet in deze kopie. De afgesproken bestemming is de afzonderlijke openbare repository TimonNL2/AutoPilot op main. De andere Minecraft-client blijft ongewijzigd.
- **Bestanden** Alleen deze voortgangsnotitie
- **Controle** Nagelopen in een schone clone met de geverifieerde dependencycache. 163 controles, geldige JavaScript-syntaxis, 60 interne links en een byte-identieke JAR. De overdracht tussen twee lokale clones werkt.
- **Volgende stap** Controleer of de publicatie op TimonNL2/AutoPilot al is voltooid. Bij een bestaande nieuwere versie vanaf GitHub verdergaan. Anders een lege openbare repo vullen en de remote bestanden verifiëren. Start zonder nieuwe opdracht geen andere modwijziging.

## 2026-12-20 13:23:11 UTC · BEZIG · Project overdraagbaar maken

- **Door** Codex op `main`
- **Doel en stand** Claude en Codex hebben dezelfde werkwijze. Architectuur, tests, grenzen en wensen zijn gedocumenteerd.
- **Bestanden** `AGENTS.md`, `CLAUDE.md`, `docs/ARCHITECTUUR.md`, `docs/OVERDRACHT.md`, `docs/ROADMAP.md`, `docs/TESTEN.md`
- **Controle** Geslaagd met twee aparte lokale clones en een testremote. Een vergeten bestand, verouderde branch en dashboardlink werden tegengehouden.
- **Volgende stap** Controleer een nieuwe clone, de documentatielinks, de JAR en de overdracht.

## 2026-12-20 13:18:46 UTC · BEZIG · Project overdraagbaar maken

- **Door** Codex op `main`
- **Doel en stand** Voortgang en broncode kunnen nu samen worden vastgelegd. De startpagina verwijst naar de actieve taak.
- **Bestanden** `README.md`, `tools/Voortgang.java`
- **Controle** Bestanden van 0.4.0 gecontroleerd. De publicatieproef volgt nog.
- **Volgende stap** Test de overdracht tussen twee werkkopieën en leg spelregels en testscenario’s vast.

## 2026-12-20 · BEZIG · Project overdraagbaar maken

- **Door** Codex op `main`
- **Doel en stand** De gebruiker wil tijdens een taak tussen Codex en Claude kunnen wisselen. De geteste mod, bouwbestanden en handleiding zijn verzameld voor een eigen openbare repository. De spelcode blijft gelijk aan versie 0.4.0.
- **Bestanden** `src/`, `Build.java`, `downloads/0.4.0/`, `LEESMIJ.md`, `TESTVERSLAG.md`
- **Controle** Alle bronnen zijn byte voor byte vergeleken met het geteste 0.4.0-pakket. De oorspronkelijke JAR staat met de SHA-256-controlesom in de downloadmap.
- **Volgende stap** Voeg de werkwijze, architectuur en testinstructies toe. Test de overdracht en controleer de build in een aparte kopie. Verifieer na publiceren de branch en de download.

## 2026-12-20 · KLAAR · Vloeiend graven en hervatten in 0.4.0

- **Door** Codex
- **Doel en stand** De speler liep per blok vast en verloor na een kick de wachtrij. De bot beweegt nu over vrijgemaakte stroken terwijl hij hakt, verzamelt onderweg, kiest effectief gereedschap en kan een lopende taak binnen dezelfde Minecraft-sessie hervatten. Het dashboard toont snelheid en opgepakte items.
- **Bestanden** `Work.java`, `Strip.java`, `Steering.java`, `Flight.java`, `Rejoin.java`, `Supplies.java`, `AutoPilot.java`, `assets/autopilot/web/`
- **Controle** 163 buildcontroles. In de vlakke proef met 30 nether bricks ging de tijd van 43,66 naar 13,13 seconden inclusief ophalen. Op een platform met open randen kwamen 105 van 108 items binnen. In de multiplayerproef onderbrak de host de verbinding na 3 van 15 blokken. Na terugkeer lagen alle 15 items in de kist en werd de volgende taak uitgevoerd.
- **Volgende stap** Zie [testverslag](TESTVERSLAG.md) en [open punten](docs/ROADMAP.md). De resultaten zijn lokale metingen. Er is nog geen meting van 0.4.0 op de eigen server van de speler.
