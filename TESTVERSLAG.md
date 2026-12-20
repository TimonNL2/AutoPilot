# AutoPilot 0.4.0 voor Minecraft Java 26.3

## Hoe snel graaft de bot?

De video laat rond 00:30–00:45 zien hoe je tijdens het graven over de vrijgemaakte strook loopt, omdraait en een laag lager verdergaat. De video toont geen teller van de daadwerkelijk verzamelde items. De vergelijking hieronder komt uit afzonderlijke survivalproeven met een diamanten houweel met Efficiency V, zonder Haste.

| Proef | Gemeten tijd | Inventory na afloop |
| --- | ---: | ---: |
| 0.3.0 • 6 × 5 nether bricks, vlakke vloer | 43,66 s | 30 van 30 |
| 0.4.0 • dezelfde opstelling | 13,13 s | 30 van 30 |
| 0.4.0 • 6 × 5 nether bricks, platform boven lava in de Nether | 13,28 s | 30 van 30 |
| 0.4.0 • 6 × 6 × 3 nether bricks, verhoogd platform met open randen | 50,32 s | 105 van 108 |

De eerste twee proeven gebruiken hetzelfde gebied en dezelfde startpositie. Versie 0.4.0 verwerkte de 30 blokken ongeveer 3,33 keer zo snel als versie 0.3.0. De tijd loopt van het inplannen tot het dashboard de voltooide taak meldt. De bot liep tijdens het graven mee en verzamelde al materiaal voor het laatste blok. In de proeven zonder aangewezen kist bleef de opbrengst in de inventory. De interne snelheidsmeter begint na de scan en kan iets hoger uitvallen.

Bij de proef met open randen brak de bot alle 108 blokken af. Een eerdere proef met deze opstelling leverde 106 items op. Een voorwerp dat van een rand verdwijnt, wordt niet altijd meer waargenomen. De bot achtervolgt zulke drops niet. Het aantal opgepakte items kan dus lager zijn dan het aantal gebroken blokken, ook als het logboek nul genegeerde drops meldt.

## Vliegen

Dezelfde rechte route van 36 blokken is gemeten aan de hand van de werkelijke spelerpositie per clienttick. De bot stond in de normale snelheidsstand. Een stilstand is een tussentick met minder dan 0,0001 blok verplaatsing.

| Versie | Duur bij 20 ticks/s | Gemiddelde snelheid | Stilstaande tussenticks |
| --- | ---: | ---: | ---: |
| 0.3.0 | 215 ticks • 10,75 s | 3,35 blokken/s | 32 |
| 0.4.0 | 88 ticks • 4,40 s | 8,18 blokken/s | 0 |

Dit meet reizen. Tijdens het hakken bepaalt ook de combinatie van gereedschap, ondergrond, bloksoort en serververtraging het tempo. Bij een eerdere testversie kwam op een lange vlucht een vliegkick voor. De afgeronde proef verliep zonder vliegkick. Op een andere server kan dit anders uitpakken.

## Herstel en opslag

- Twee lokale Minecraft-clients maakten via een lokale TCP-verbinding een multiplayerproef mogelijk. De host verbrak de verbinding van de speler na 3 van de 15 blokken.
- De client begon na vijf seconden automatisch met opnieuw verbinden, controleerde de laag en voltooide de selectie. De server meldde 15 cobblestone in de aangewezen kist. De speler keerde terug naar de mijn en rondde het laatste onderdeel van de wachtrij af.
- Een aparte proef tijdens de ontwikkeling onderbrak een vlucht op weg naar X 38, Y 89, Z 0. Na hervatting werd het doel bereikt. Bij een tweede onderbreking annuleerde Noodstop de volgende poging en wiste de rij.
- In Chromium zijn de opdracht voor nether bricks, de snelheidskeuze, de kistinstellingen, pauzeren, hervatten, de opslagtaak en de noodstop gecontroleerd. De proef omvatte ook een smal venster van 390 pixels.

## Testomgeving en grenzen

Minecraft Java 26.3, Java 25, Fabric Loader 0.20.1 en Fabric API 0.170.0+26.3. De spelproeven liepen zonder Meteor Client en zonder Baritone. Een lokaal testhulpmiddel maakte de wereld en de testvoorraad klaar en liet de geïntegreerde server voor de vlieginstelling `false` teruggeven. De normale controle op zweven bleef actief. De download bevat geen testmod of servercode.

De build voerde 163 controles uit. De proeven zijn lokale metingen en geven geen garantie voor een externe server, een specifiek videokaartmodel of langdurig onbeheerd gebruik. Elke tijd in de tabel hoort bij één voltooide proef. Servercorrecties, haperingen en wisselende drops kunnen het resultaat veranderen.
