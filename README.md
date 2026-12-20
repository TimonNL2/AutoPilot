# AutoPilot

Een clientmod voor **Minecraft Java 26.3** met een lokaal Nederlandstalig dashboard. Geef je eigen speler een gebied om af te graven, laat hem tussendoor gereedschap wisselen en breng de opbrengst naar aangewezen kisten. De server heeft geen AutoPilot-mod nodig.

**[Download AutoPilot 0.4.0](downloads/0.4.0/AutoPilot-0.4.0-mc26.3.jar?raw=true)** · [Installatie en bediening](LEESMIJ.md) · [Actuele taak en overdracht](STATUS.md) · [Meetresultaten](TESTVERSLAG.md)

## Eerste proef

1. Gebruik Java 25 met Fabric voor Minecraft 26.3. Getest met Fabric Loader 0.20.1 en [Fabric API 0.170.0+26.3](https://modrinth.com/mod/fabric-api/version/0.170.0%2B26.3). Zet één versie van de mod in de map `mods` van je client.
2. Open een testwereld met een stevige vloer. Neem een houweel en zet de ingebouwde vliegbesturing aan met **V**. Markeer twee tegenoverliggende hoeken met **F7**.
3. Druk **F8**. Kies **Graven**, controleer bloksoort en dimensie, scan het gebied, bevestig en start de wachtrij. **F9** stopt de bot en wist de rij.
4. Gebruik bij een Netherfort het filter `nether_bricks`. De optie *Terrein en ertsen* laat deze blokken staan. Een voorbeeld met fictieve coördinaten in de huidige dimensie is `mine nether_bricks 1 81 0 6 81 4`.

AutoPilot werkt zonder Meteor, cloudmodel of serverplugin. Baritone is optioneel voor autonome looproutes. De dashboardlink bevat een tijdelijke sleutel en hoort op je eigen computer te blijven. Gebruik automatisering alleen waar de serverbeheerder dat toestaat.

## Wat de bot kan

- Laag voor laag graven op basis van geladen terrein. Hij loopt tijdens het hakken mee, verzamelt bereikbare drops en slaat onveilige doelen over.
- Aangewezen kisten, vaten en shulkers gebruiken. Hij kan naast de mijn een kleine opslag bouwen met hout, kisten en schelpen uit toegestane bronnen.
- Gereedschap wisselen en een vooraf ingestelde XP-farm voor Mending bezoeken. Een geregistreerd portaalpaar verbindt de Overworld en de Nether.
- Bij een tijdelijke verbindingsfout dezelfde lopende taak hervatten zolang Minecraft open blijft. Vliegen kan tot een kick of terugzetting leiden. Geen garantie op behoud van alle drops.
- Eenvoudige volumes vullen met één bloksoort. Een complete farm uit vrije tekst of een schema bouwen staat nog op de [wensenlijst](docs/ROADMAP.md).

## Verder werken met Claude of Codex

Open deze repository op de branch van de lopende taak. Dezelfde opdracht werkt bij een overstap in beide richtingen.

> Lees CLAUDE.md, AGENTS.md en de nieuwste vermelding in STATUS.md. Vergelijk die met de laatste commits en de werkmap. Pak de eerstvolgende stap van de actieve taak op. Houd de status én de bijbehorende code op GitHub bij. Is de laatste taak klaar, wacht dan op mijn nieuwe opdracht.

| Ik wil… | Open |
| --- | --- |
| Weten waar de vorige sessie stopte | [STATUS.md](STATUS.md) |
| De taak starten, overdragen of afronden | [AGENTS.md](AGENTS.md) en [praktische stappen](docs/OVERDRACHT.md) |
| Begrijpen hoe de code samenwerkt | [Architectuur](docs/ARCHITECTUUR.md) |
| De mod bouwen en wijzigingen testen | [Testprotocol](docs/TESTEN.md) |
| Beslissingen, beperkingen en mogelijke vervolgtaken bekijken | [Roadmap](docs/ROADMAP.md) |

## Bouwen

Voer in deze map met een volledige **JDK 25** het volgende uit.

```sh
java Build.java
```

Op Windows werkt ook `build.bat`. De eerste build downloadt de afhankelijkheden uit [dependencies.lock](dependencies.lock) en verifieert de SHA-256-waarden. De tests draaien voor het verpakken. Je vindt de nieuwe JAR in `build/`. De [gepubliceerde controlesom](downloads/0.4.0/SHA256SUMS.txt) hoort bij de ingebouwde download van 0.4.0.
