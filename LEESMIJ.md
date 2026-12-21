# AutoPilot 0.4.0 voor Minecraft Java 26.3

Deze testversie bestuurt je eigen ingelogde speler. De mod draait volledig op je pc. De browser toont de status, verstuurt opdrachten naar de client en hoeft daarna niet open te blijven. Minecraft moet wel blijven draaien.

## Installatie

1. Gebruik een Fabric-profiel voor exact Minecraft Java **26.3**, met Java 25. Getest met Fabric Loader **0.20.1**.
2. Verwijder de eerdere AutoPilot-JAR uit je profiel. Plaats `AutoPilot-0.4.0-mc26.3.jar` in de map `mods`. De JAR in dit pakket is dezelfde als de losse download.
3. Voeg [Fabric API 0.170.0 voor 26.3](https://modrinth.com/mod/fabric-api/version/0.170.0%2B26.3) toe. Eén exemplaar is genoeg.
4. Vliegen werkt met alleen **AutoPilot en Fabric API** op Fabric. Je kunt Meteor Client uit je profiel halen. Als je Meteor voor andere functies gebruikt, zet dan de Flight-module en andere bewegingsmodules uit. Voor automatische routes te voet is [Baritone voor 26.3](https://maven.meteordev.org/snapshots/meteordevelopment/baritone/26.3-SNAPSHOT/baritone-26.3-20261017.173132-1.jar) optioneel. De naam `baritone-meteor` is de mod-ID van deze Baritone-versie. Controleer of Baritone al aanwezig is voordat je het toevoegt.
5. Start Minecraft, open een testwereld en druk op **F8**. Als je browser niet opent, kopieer de tijdelijke link met **Shift + F8** en plak hem in je browser. Houd de link privé.
6. Als Minecraft automatisch pauzeert zodra je naar de browser wisselt, druk dan in het spel op **F3 + P** tot pauzeren bij focusverlies uit staat. Sluit het pauzemenu.

## Graven zoals in de video

1. Zet met **V** de ingebouwde vliegbesturing aan. Hierdoor kan de bot tijdens het graven meelopen en zelf naar een volgende laag afdalen. In **F8 → Locaties → Vliegen** staat **Bot · kruissnelheid** standaard op **Normaal**. Rustig, Normaal en Snel begrenzen horizontale vluchten op respectievelijk 10, 15 en 20 blokken per seconde bij 20 ticks per seconde. Bij reizen mijdt hij Nether-forten, bastions en spawners die hij in deze sessie heeft gezien (behalve als je doel er vlakbij ligt). Hij blijft ook uit de buurt van lava en in de Nether zoveel mogelijk tussen y 65 en 90. Op de grond past de bot zijn tempo aan het hakken aan.
2. Neem een betrouwbaar houweel mee. Efficiency V helpt bij nether bricks. Markeer met **F7** twee tegenoverliggende hoeken in een proefgebied met een stevige vloer. Kies bij **F8 → Werkplaats → Graven** expliciet **nether_bricks**. De optie *Terrein en ertsen* laat deze fortblokken staan. Sluit pilaren, kisten en andere dingen die je wilt bewaren uit van de selectie.
3. Je kunt ook in de Nether bijvoorbeeld `mine nether_bricks 1 81 0 6 81 4` invullen. Vervang de getallen door je eigen coördinaten. Druk op Enter en controleer bloksoort, dimensie en grenzen. Scan het gebied, voeg de taak toe, bevestig en kies **Start**.
4. De bot werkt van boven naar beneden en gebruikt op aaneengesloten vlakken stroken in afwisselende richting. Hij volgt de vrijgemaakte strook terwijl hij de volgende blokken hakt. Voor iedere stap controleert hij de vrije ruimte en de vloer. Als de vloer ontbreekt of de vorm te onregelmatig is, zoekt hij een geschikte werkplek. Hij probeert overgebleven bereikbare drops in groepjes op te halen.
5. Tijdens het graven toont de Werkplaats de bevestigde blokken per seconde en het aantal opgepakte items. Het logboek bewaart de eindstand van de taak tijdens de sessie. De snelheid is een gemiddelde vanaf de scan, inclusief lopen en ophalen. De teller gebruikt ophaalmeldingen van de server voor passende materialen bij het mijngebied. Een drop kan meer dan één item bevatten. Ook eerder gevallen spullen van dezelfde soort kunnen meetellen.

## Na een kick of verbindingsfout

**F8 → Locaties → Opnieuw verbinden** staat standaard aan voor gewone multiplayerservers. De instelling en de snelheid van de bot worden per speler en server bewaard. Er is geen extra mod voor nodig.

- Bij een onverwachte onderbreking tijdens een actieve taak bewaart AutoPilot de wachtrij en voortgang tijdelijk in het geheugen. Laat Minecraft open. De eerste poging volgt na ongeveer 5 seconden. Daarna volgen zo nodig wachttijden van 10, 20, 40 en 60 seconden. Na 90 seconden stabiele verbinding begint de teller opnieuw.
- De client controleert het serveradres, het account, de speler en de dimensie. Een verwachte portaalovergang is toegestaan. Hij wacht tot het terrein geladen is, controleert de laag en hervat de opdracht. Veranderingen aan de wereld en de inhoud van kisten tijdens het offline zijn kunnen het resultaat beïnvloeden.
- Na vijf mislukte pogingen kun je binnen tien minuten na de onderbreking zelf opnieuw verbinden met dezelfde server. **F9** of **Noodstop** annuleert het opnieuw verbinden én wist de rij. Teruggaan naar het menu stopt de automatische pogingen.
- Afsluiten van Minecraft, overlijden, een ander account of een andere server beëindigt de taak. Er is geen hervatting vanaf schijf. Bij singleplayer, Realms, handmatig pauzeren of herkende toegangsweigeringen begint de bot geen automatische inlogpogingen.
- Vliegen op een server met `allow-flight=false` kan nog altijd een kick of terugzetting opleveren. Log eerst in op een plek met een veilige vloer en test daar een kleine opdracht. Controleer bij terugkerende kicks de melding in je serverlog.

## Eerste vlucht

AutoPilot 0.4.0 heeft een eigen vliegfunctie voor handmatige besturing en automatische routes. Die draait volledig in de client. Je hebt geen servermod nodig. AutoPilot verandert niets aan `allow-flight`. De lokale survivalproeven zijn uitgevoerd met de vlieginstelling op `false`. Test eerst vlak boven een vrije vloer op je eigen server. Vertraging en extra servercontroles kunnen alsnog tot een terugzetting, een verbroken verbinding of valschade leiden.

1. Druk in de wereld op **V** en houd **Spatie** kort ingedrukt. Laat Spatie los om te zweven. Met **WASD** stuur je en met **Shift** daal je.
2. Open **F8 → Locaties → Vliegen** om de stand te controleren. Kies **Rustig**, **Normaal** of **Snel** voor handmatig vliegen. Je kunt de vliegstand ook hier aanzetten. De bot gebruikt zijn eigen snelheid.
3. Probeer een korte route. Ga naar **Werkplaats → Reizen** en kies een vrije positie een paar blokken boven de vloer. Gebruik de coördinaten van je voeten. Zet de taak in de wachtrij en druk op **Start**. Houd je bewegingstoetsen vrij tijdens het vliegen.
4. Met **V** tijdens een opdracht pauzeer je de taak en neem je de besturing over. **Hervat** zet de taak voort. **F9** stopt de automatisering en wist de wachtrij. De vliegstand blijft beschikbaar als je in de lucht hangt.
5. Druk buiten een opdracht opnieuw op **V** om vliegen uit te zetten. Als je nog zweeft, blijft de besturing beschikbaar tot je met **Shift** op een vloer landt. Met nogmaals **V** annuleer je het uitschakelen.

Bij een nieuwe sessie staat vliegen uit. Bij het hervatten van een onderbroken taak blijft de vliegstand behouden. De snelheid voor handmatig vliegen geldt voor de huidige sessie. Beëindig een vlucht voordat je uitlogt. Bij het zweven maakt de speler soms een kleine verticale beweging. AutoPilot gebruikt de normale bewegings- en botsingsberekening van het spel. De vliegstand geeft je geen onkwetsbaarheid.

## Snel beginnen met opslag

1. Maak voor de eerste proef een losse kist met **7 gewone eikenstammen en 4 shulkerschelpen**. Zet hem op een bereikbare plek. Gebruik een houweel, een schep en een verder zo leeg mogelijke inventory.
2. Open die kist in Minecraft. Klik naast het kistvenster op **Bot UIT** om hem op **AAN** te zetten. Zet ook **Bron** op **AAN**. Sluit de kist. De speler onthoudt de plek waar je stond.
3. Maak een kleine proefmuur van bijvoorbeeld vijf steenblokken en één dirt. Houd een vlakke, droge strook naast de muur vrij. Een rij van vier plekken met een gangpad ernaast volstaat voor een werkbank, twee boxen en een kist. Laat extra ruimte rond de bron en andere kisten.
4. Gebruik **F7** om twee tegenoverliggende hoeken van de muur aan te wijzen. Open **F8**, kies **Graven**, zet **Opslag naast de mijn bouwen** aan en kies **2** shulkerboxen. Controleer je vliegstand of gebruik Baritone.
5. Kies **Scan gebied → In wachtrij zetten → Bevestigen → Start**. Laat Minecraft actief en sluit de menu's. Volg onder **Logboek** de materiaalkeuze en kijk na afloop in beide shulkers. **F9** of **Noodstop** stopt de taak en wist de rij.

De bot bouwt de opslag vóór het graven zodat hij tussendoor kan lossen. Als je al klaar bent met graven, kies dan **Opslag → Gebruik laatste mijngebied**. Zo kun je dezelfde plek gebruiken zonder opnieuw blokken weg te halen. Met **Ook mijn huidige graafmaterialen lossen** geef je bij deze losse taak ook je bestaande voorraad herkenbare graafmaterialen vrij. Denk daarbij ook aan diamanten, ertsen en redstone. Laat dit uit als je ze wilt houden.

## Alleen graven zonder nieuwe opslag

Neem een houweel en schep mee. Maak bij voorkeur een losse muur van steen en dirt van drie blokken breed en twee hoog. Laat rondom de muur ruimte over. Kies een plek ver van je basis, machines, lava en spelers.

- Richt op de linkerbovenhoek en druk **F7**. Richt op de rechteronderhoek en druk opnieuw **F7**. De derde druk begint een nieuwe selectie.
- Open met **F8** de Werkplaats. Beide hoeken tellen mee. Je kunt XYZ ook typen.
- Klik **Scan gebied**. Controleer de lagen met de schuif. De telling in de legenda geldt voor het hele volume.
- Kies **Graven** en eventueel één bloksoort. Kies **In wachtrij zetten**, controleer de dimensie en grenzen, bevestig en klik **Start**.
- **F9** of **Noodstop** stopt de automatisering en wist de rij. Pauze bewaart de taak. Een al uitgevoerde handeling wordt niet teruggedraaid. Als je zweeft, blijft de vliegbesturing beschikbaar om zelf veilig te landen.

De knoppen zijn aanpasbaar in de Minecraft-toetsinstellingen onder AutoPilot. De pagina Locaties toont je ingestelde vliegtoets. De overige toetsvoorbeelden in deze handleiding en het dashboard gaan uit van de standaardindeling.

## Opdrachten

Je kunt de invoer bovenaan de Werkplaats gebruiken. Druk op Enter om het formulier in te vullen. Dit zijn voorbeelden met fictieve coördinaten. Vervang ze door je eigen waarden.

| Invoer | Resultaat |
| --- | --- |
| `mine 120 74 -80 135 64 -65` | Selecteer een gebied van 16 × 11 × 16 blokken. |
| `mine nether nether_bricks 1 81 0 6 81 4` | Selecteer alleen nether bricks in de Nether. |
| `graaf tussen 120 74 -80 en 135 64 -65` | Dezelfde selectie. |
| `mine nether 36 68 -210 45 64 -200 met opslag` | Kies automatisch één tot acht shulkerboxen op basis van de laagscan en bouw een restkist. |
| `mine 120 74 -80 135 64 -65 met opslag en 3 shulkers` | Bouw naast de mijn maximaal drie shulkers en een restkist. Graaf daarna per laag. |
| `bouw een storage naast de mijn met 2 shulkers` | Neem het laatst ingeplande mijngebied over, of het laatste gestarte mijngebied tijdens deze verbinding. Bouw daar alleen opslag. |
| `opslag 120 74 -80 135 64 -65 met 4 shulkers` | Gebruik een eerder afgegraven gebied met deze grenzen. De bot zoekt zelf een strook ernaast. |
| `ga 120 75 -80` | Reis naar de voetenpositie via Baritone of vliegend. |
| `vlieg 120 90 -80` | Vul de bestemming in. Zet de vliegstand zelf aan voordat je de route start. |
| `wacht 60` | Wacht 1.200 clientticks. |
| `bouw 120 74 -80 125 74 -75` | Vul een rechthoek met de bloksoort die je kiest. |

De invoer gebruikt vaste patronen. Een opdracht als “bouw mijn witch farm” of een Litematica-bestand wordt nog niet verwerkt. Controleer altijd de zes getallen en de gekozen dimensie. In een lopende rij beginnen nieuwe taken automatisch zodra ze aan de beurt zijn.

## Locaties instellen

### Wie mag welke kist gebruiken?

Open zelf een **gewone kist, dubbele kist, vat of geplaatste shulkerbox**. Beide helften van een dubbele kist delen de toegang. Sta op een plek waar de speler later veilig terug kan komen. De knoppen verschijnen als de mod het scherm kan koppelen aan het blok waarop je hebt geklikt. Tijdens het automatisch bedienen van een kist staan ze uit beeld. Pauzeer de taak als je instellingen wilt aanpassen.

| Bot | Bron | Toegang |
| --- | --- | --- |
| UIT | UIT | Standaard voor bestaande kisten. De bot opent ze niet. |
| AAN | UIT | Uitsluitend lossen. De bot haalt hier geen materiaal weg. |
| AAN | AAN | Uitsluitend materiaalbron voor een goedgekeurde opslagtaak. Hier wordt niets gelost. |

Je kunt ook via **F8 → Locaties** een opslag aanwijzen, een bron wisselen of een punt afzonderlijk uitzetten. **Wis kisten** trekt alle toegang in. Nieuwe kisten die de bot op jouw opdracht plaatst, krijgen automatisch toestemming om er te lossen. Je kunt die direct weer intrekken. Er passen maximaal 128 punten in de lijst.

Toegang geldt voor de locatie, dimensie, het soort blok en een eventuele tweede helft. De bot controleert dit voordat hij de kist bedient. Als hij een verandering ziet, vervalt de oude toegang. Een identieke vervanging op dezelfde plek terwijl je weg was kan hij niet onderscheiden. Trek toestemming in voordat je een kist hergebruikt. Controleer na een wereldreset de oude locaties. Bestaande enkelvoudige opslagpunten van 0.1 worden als lospunt gelezen. Registreer dubbele kisten uit die versie opnieuw.

### Hoe de bot de opslag kiest en maakt

- **Auto** schat het aantal shulkers aan de hand van de soorten blokken en aantallen in het geladen mijngebied. Hij rekent met 27 stacks van 64 per box en kiest maximaal acht boxen per opdracht. Fortune, Silk Touch, veranderend terrein en gemiste drops kunnen het echte aantal beïnvloeden. Je kunt ook zelf een aantal kiezen.
- Hij zoekt een vrije rij met een gangpad op een vlakke, vaste vloer buiten de horizontale grenzen, tot zes blokken naast de selectie. Houd daar ruimte vrij. De bot plaatst de boxen met het deksel omhoog en laat ze daar staan. Hij breekt geen bestaande kisten af en bouwt geen redstone-sorteerder.
- Hij telt normale lege shulkers, kisten, hout, planken, werkbanken en shulkerschelpen in je inventory. Voor ontbrekend materiaal bezoekt hij toegestane bronnen, bij voorkeur in dezelfde dimensie. Gebruik gewone onbewerkte voorwerpen. Gevulde of hernoemde boxen en voorwerpen met extra eigenschappen worden niet als bouwmateriaal gebruikt.
- Van één bruikbare stam maakt hij vier planken. Een kist kost acht planken. Een shulkerbox kost één kist en twee schelpen. Er komt één extra restkist bij als er materiaal voor is. Vier extra planken zijn genoeg voor een eigen werkbank.
- De client houdt bij waar hij werkbanken heeft gezien. Voor gebruik zoekt de planner naar een bereikbare plek bij een werkbank binnen 96 blokken in geladen terrein. Hij telt de afstand in blokken langs de drie assen. Is de geschatte heen- en terugweg langer dan 24 blokken en is er hout over, dan maakt hij liever een werkbank naast de opslag. Met een werkbank op zak hanteert hij 6 blokken. Bij houtgebrek krijgt een bestaande werkbank voorrang. De keuze staat in het logboek.
- Het craften gebruikt gewone Minecraft-slots. De bot controleert het receptresultaat en de plaatsing. Raak tijdens het craften de inventory niet aan. Houd voldoende ruimte over voor alle losse boxen, de restkist en tussenproducten. Zorg dat het persoonlijke craftingveld leeg is.
- Hout en schelpen moeten al in je inventory of in een toegestane bron zitten. Hij kapt hiervoor geen bomen en jaagt niet zelf op shulkers. Als er te weinig materiaal of ruimte is, probeert hij een kleinere opstelling. Hij toont hoeveel er is gelukt en gaat bij een graafopdracht verder met de beschikbare opslag. Materiaal dat hij al had opgehaald kan in je inventory blijven.

### Sorteren en lossen

Bij twee of minder lege slots en aan het einde van een graaftaak probeert AutoPilot nieuw verzamelde, herkenbare graafmaterialen te lossen. Hij houdt per soort rekening met je beginvoorraad, ook als drops met je bestaande stacks zijn samengevoegd. Gereedschap blijft bij je.

De bot kijkt bij het openen in elke toegestane shulker. In een lege box begint hij met de grootste beschikbare hoeveelheid. Een box met één soort vult hij uitsluitend met diezelfde soort aan. Een gemengde of volle shulker slaat hij over. Kisten en vaten vangen de rest op. Bestaande gemengde opslag wordt niet leeggehaald of herschikt. Als er nergens meer plek is, gaat de bot verder met graven en kunnen items verloren gaan.

### Gereedschap en XP

- De bot zoekt in de 36 gewone inventarisslots naar geschikt gereedschap. Hij kan een reservetool naar je hotbar verplaatsen. De volgorde van je inventory kan veranderen.
- Bij circa 15% duurzaamheid gebruikt hij een betere reservetool of probeert hij een Mending-tool te repareren.
- Staat de XP-farm in een andere dimensie, dan reist hij via je geregistreerde portaal (beide kanten registreren, vliegen aan) heen en terug. Bij de farm repareert hij ook je andere versleten Mending-spullen voordat hij teruggaat.
- Ook een guardian-farm werkt: staat er geen mob precies onder je kruis, dan slaat hij de monster binnen bereik die het dichtst bij je opgeslagen kijkrichting zit.
- **Slagplek opslaan** neemt je exacte positie en kijkhoek over, ook als je zweeft of op een slab staat. Bij het repareren gaat hij precies daar staan.
- Eten gaat vanzelf: bij honger (14 of lager) of lage gezondheid eet hij veilig eten uit je inventory. Rotten flesh, spider eye, rauwe kip, chorus fruit, pufferfish en gouden appels laat hij liggen.
- Sta op de exacte slagplek bij je XP-farm, kijk naar het punt waar de mobs voor je kruis komen en klik **Slagplek opslaan**. Gebruik een afgesloten killing chamber. Houd een bruikbaar zwaard in de hotbar en je tweede hand leeg.
- De bot kan de beschadigde tool tijdelijk in de tweede hand nemen en met het zwaard slaan. Zonder vrij tweedehandslot of zwaard probeert hij met de tool zelf te slaan zolang deze genoeg duurzaamheid heeft.
- Hij richt zich uitsluitend op zichtbare, naamloze monsters onder het kruis binnen slagbereik. Gebruik geen plek waar andere spelers, huisdieren of waardevolle mobs door een zwaaiaanval kunnen worden geraakt. Bij ongeveer 95% keert hij terug. De XP moet vanzelf bij de speler terechtkomen.
- Er is geen automatische voedselvoorziening. De mod haalt geen reservetools uit kisten. Zorg dat je voorraad en farm op orde zijn.

### Vliegen en portalen

Zet vliegen aan met **V** voor automatische reizen tussen dimensies. Stop andere bewegingsmodules en handmatig gestarte Baritone-taken. Stap eerst uit een voertuig en land als je met een elytra vliegt.

1. Sta op een vaste vloer vlak vóór een actief Netherportaal. Houd de onderrand binnen vier blokken. Klik **Deze kant opslaan**.
2. Ga zelf door het portaal en sla de andere kant op. AutoPilot gebruikt één gekoppeld paar tussen Overworld en Nether. Houd beide uitgangen ruim, droog en vrij. De portalkeuze gebeurt op afstand.
3. Kies de dimensie van je opdracht. Laat de portalen zelf en de opgeslagen staplekken buiten je afgraafgebied. Bij terugreizen kan de bot vanwege de portaalcooldown even wachten.
4. Controleer de daadwerkelijke koppeling van de portalen. Een gewijzigde bestemming of te krappe uitgang kan de route blokkeren.

Op gewone multiplayerverbindingen bewaart AutoPilot kisten, de XP-plek en beide portaalzijden per serveradres en speler lokaal onder `config/timon-autopilot`. Controleer deze punten na een wereldreset. In singleplayer gelden de punten voor de huidige verbinding. Losse favorieten gelden voor de huidige dimensiesessie. Bij een onverwachte onderbreking van een actieve taak op een gewone multiplayerserver gelden de regels onder ‘Na een kick of verbindingsfout’.

## Terrein en grenzen

- **Omgeving** toont 33 × 33 kolommen rond de speler, vanaf de voeten tot vier blokken lager. De **Chunkkaart** is een uitvergrote gebiedsweergave op één hoogte met een steekproef per 4 × 4 blokken. Eerder geziene chunks zijn donkerder. De precieze **Laagscan** leest afzonderlijke blokken in de geselecteerde rechthoek.
- De client gebruikt de door de server verstuurde chunks. Het geheugen bewaart daarnaast maximaal 768 eerder geladen chunks en 24.576 bezochte blokposities per dimensie gedurende de verbinding. Nieuwe routes gebruiken die informatie als aanwijzing. De bot controleert zijn eerstvolgende vliegstap in de actuele wereld. Een onbekend gebied is geen vrije lucht.
- Een groot graafgebied mag je in één keer opgeven. De bot verdeelt het zelf in delen van maximaal 64 × 64 blokken en werkt die van boven naar beneden af. Elk deel moet geladen kunnen worden als de bot erbij is. Alleen het eerste deel bouwt opslag. Gebruik voor verre opdrachten eerst een reis naar een bekende vrije positie bij de selectie.
- **Spawnproof** (F8 → Werkplaats → Spawnproof) vult elke plek waar een mob kan spawnen binnen een bol (straal 24 tot 128) met een blok dat je kiest: een slab, carpet, knop, drukplaat, glas of rail. Kies het middelpunt (je AFK-plek) of neem met **Neem MiniHUD-bol over** de despawn sphere uit MiniHUD over. **Tel spawnplekken** laat zien hoeveel blokken je ongeveer nodig hebt. Hij leest alleen geladen chunks, ziet daarin ook grotten, vliegt erheen en graaft zo nodig een tunnel, alleen door natuurlijke blokken en nooit naast water of lava. Na elke ronde scant hij opnieuw, zodat ook zijn eigen gangen worden afgedekt. Vliegen (V) moet aan staan.
- **Spawnproofblokken aanvullen**: is het gekozen blok op, dan kijkt de bot eerst in de shulkerboxen in je inventory. Hij zet zo'n box naast zich neer, pakt de blokken, breekt de box en raapt hem weer op. Daarna haalt hij het zelf uit de dichtstbijzijnde kist in dezelfde dimensie die op **Bron AAN** staat (F8 → Locaties → Opslag). Hij neemt zoveel als nog nodig is plus een kleine reserve. Andere kisten raakt hij niet aan.
- **Uitsluitzones**: markeer met F7 twee hoeken rond een farm en voeg die toe in het Spawnproof-formulier. Daar plaatst hij niets en graaft hij nooit doorheen. Zones worden per speler en server bewaard.
- De modus **Alle blokken** hakt alles in de selectie, behalve blokken op je **blacklist** (F8 → Locaties → Blacklist), kisten en andere blokken met inhoud, en onbreekbare blokken. De blacklist geldt voor elke graafopdracht en wordt per speler en server bewaard.
- Water in een laag dekt de bot eerst af met gewone blokken uit je inventory (cobblestone, netherrack, dirt en dergelijke), voordat hij die laag graaft. Lava en water naast een blok dat weg moet dekt hij af op het moment dat hij dat blok nodig heeft. Zonder vulblokken pauzeert de taak bij water.
- De modus **Terrein en ertsen** kiest gangbare natuurlijke blokken en ertsen. Hij herkent niet of je zelf steen, dirt of netherrack hebt geplaatst. Sluit gebouwen en redstone uit. Het filter is geen beveiliging tegen schade aan constructies.
- De bot behandelt de hoogste laag eerst, slaat lucht en onbekende blokken over en controleert na elke laag opnieuw. Hij breekt geen doelblok direct naast vloeistof of met een vallend blok erboven. Daardoor kunnen randen blijven staan. Hij dempt geen vloeistoffen. Zand en grind in de selectie kunnen van bovenaf worden verwijderd.
- De bot probeert veilige drops te verzamelen. Hij negeert onder andere brandende, vallende en onbereikbare drops. De teller gaat over waargenomen item-entiteiten, niet over een gegarandeerd exacte hoeveelheid verloren items.
- **Bouwen** werkt met één bloksoort uit de hotbar, een vrij volume en eenvoudige volle steunblokken. Maximaal 512 plekken en 32 per as. De aparte opslagtaak heeft eigen recepten. Algemeen bouwen ondersteunt nog geen complexe redstone of automatische materiaalbevoorrading.
- De bot herhaalt geblokkeerde acties na ongeveer tien seconden, of slaat een doel over. Handmatige invoer, een open menu of een onverwachte fout kan pauzeren. Bij onderdompeling, lava of drie hartjes of minder wordt de taak afgebroken. Er is geen garantie tegen dood, vastlopen, schade of verloren spullen. Test de versie eerst onder toezicht.

## Techniek en foutopsporing

De mod gebruikt een lokaal HTTP-dashboard op 127.0.0.1 met een vrije poort van 8765 tot en met 8784. De tijdelijke sleutel in de F8-link is alleen voor de huidige client. Er is geen cloudaccount, externe AI, webhosting of serverplugin nodig. Publiceer de poort niet. De pagina toont de laatste 80 gebeurtenissen. In `logs/latest.log` staan uitgebreidere meldingen. Deel bij een probleem de fout, de taak, het logboek en je modversies. Verwijder privégegevens en tijdelijke links.

De map met broncode bevat `Build.java`, `dependencies.lock` en tests. Open een terminal in die map met JDK 25 en voer `java Build.java` uit. Op Windows kun je ook `build.bat` gebruiken. De eerste build haalt de vastgelegde bibliotheken op en verifieert SHA-256. De JAR verschijnt onder `build`. De mod compileert rechtstreeks tegen de officiële, leesbare 26.3-klassen. Minecraft, Fabric en Baritone zijn niet in de mod verpakt.

## Routes opnemen

Open het dashboard (F8), ga naar het tabblad **Routes** en druk op **Route opnemen**. Vlieg of loop dan zelf de weg die de bot moet nemen, met om de 3 blokken een punt, en druk op **Opname stoppen** als je er bent. Routes die elkaar binnen 2 blokken raken, worden met elkaar verbonden. Bij een reis van meer dan 48 blokken gaat de bot naar een opgenomen route als die binnen 128 blokken van hem ligt en dicht genoeg bij zijn doel komt. Hij volgt die route punt voor punt, in beide richtingen, tot het punt dat het dichtst bij zijn doel ligt, en vliegt vanaf daar zelf verder. Dat geldt ook voor de reis naar een graafgebied. Komt hij op een stuk niet verder, bijvoorbeeld door een nieuw blok, dan vliegt hij daar omheen en pakt hij de route weer op. In het logboek zie je of hij een route volgt. Wachten op chunks die nog laden is geen reden om de route los te laten.

De kaart toont je opgenomen routes van bovenaf, per dimensie, met de chunks rond je op jouw hoogte (fel: geladen, vaag: onthouden). Sleep om te verschuiven en scroll om te zoomen. Kies **Gebied wissen** en sleep een rechthoek, of kies **Hele route wissen** en klik op een route. Je krijgt altijd eerst een bevestiging. Automatisch geleerde routes uit 0.7.4 tot en met 0.7.6 worden niet meer gebruikt.
