# Projectdoel en open punten

AutoPilot moet langdurige werkzaamheden op een eigen survivalserver via de gewone Minecraft-client kunnen uitvoeren. De eerste prioriteit is betrouwbaar afgraven met beheer van opbrengst en gereedschap. De gewenste stijl is die van een speler die tijdens het hakken meeloopt, aan het einde van een rij omkeert en op een veilige plek afdaalt.

De actieve opdracht staat altijd in [STATUS.md](../STATUS.md). Hieronder staan uitgangspunten en mogelijke vervolgtaken. Een idee wordt pas een taak als de gebruiker het kiest.

## Besluiten die het ontwerp bepalen

- Houd de installatie volledig clientside. De serverinstelling `allow-flight=false` blijft staan. De server blijft gezaghebbend en kan verplaatsingen terugzetten of de verbinding verbreken. Test veilig boven een vloer.
- Werk met de chunks die de client echt ontvangt. Kijk langs de vliegroute vooruit, controleer de lichaamsruimte en actualiseer de selectie per laag. Sla lucht over. Ga niet op zoek naar een onbereikbare drop in een lavameer.
- Ga bij kleine tegenslagen waar mogelijk door. Behoud de noodstop, handmatige overname, bevestiging van risicovolle opdrachten en de bescherming bij levensgevaar. Laat precies zien wat werd overgeslagen en wat nog niet zeker is.
- Gebruik kisten uitsluitend met het juiste doel en toestemming. Sorteer herkenbare drops in shulkers en gebruik gewone opslag voor de rest. Houd rekening met de beginvoorraad. De XP-plek vereist zelf slaan op mobs.
- Houd de mod licht op een laptop. Het gedrag berust op gerichte terreincontroles en routekeuzes. Een lokaal AI-model is tot nu toe niet nodig.
- Behoud de bestaande installatie met Fabric API en de ingebouwde vliegfunctie. Bij een mixinfout tussen een losse Meteor-installatie en Baritone moet je de conflicterende versies apart onderzoeken. Deze mod heeft Meteor niet als afhankelijkheid.

## Wat nog aandacht verdient

| Onderwerp | Stand | Bruikbare volgende proef |
| --- | --- | --- |
| Tempo op echte servers | De 0.4.0-metingen zijn lokaal. | Herhaal dezelfde 30-blokkenproef onder verschillende vertragingen. Noteer looptijd, opbrengst, terugzettingen en de langste stilstand. |
| Randen en drops | In de proef met open randen vielen er drie items buiten de opbrengst. | Meet de opbrengst per rij. Controleer of er al tijdens het hakken iets op een veilige plek te winnen valt. Houd de grens bij lava en diepe afgronden in stand. |
| Verbinding tijdens kistgebruik | Hervatten na een kick tijdens het hakken is getest. Andere fasen hebben minder dekking. | Onderbreek tussen klikken en bevestiging bij lossen, craften en repareren. Controleer dat niets dubbel wordt gepakt of geplaatst. |
| XP-farm | Er is een instelbare slagplek voor Mending. | Test met een reservetool, zonder reservetool, met volle tweede hand en wanneer mobs uitblijven. |
| Vloeistoffen en zwaartekracht | Onveilige blokken worden overgeslagen. De bot dicht geen lavabronnen. | Controleer veranderende randen, vallend grind en een lege laag tussen twee volle lagen. |
| Grotere projecten | Een selectie moet binnen de ingestelde limieten passen en geladen kunnen worden. | Onderzoek later kleinere deelgebieden en een hervatbare controle per deelgebied. |

## Langetermijnwensen

Uiteindelijk wil de gebruiker een opdracht kunnen geven om een farm te bouwen, de juiste materialen bij toegestane bronnen te halen en de bouw aan het terrein aan te passen. Versie 0.4.0 heeft hiervoor enkele bouwstenen. Vrije taal, complete schema’s, complexe redstoneconstructies, algemene bevoorrading, zelf eten, automatisch uit opslag halen van reservetools en hervatten na een volledige clientherstart zijn nog niet geïmplementeerd.

Een mogelijke eerste stap voor de bouwer is een klein schema met een materiaalstaat en alleen een voorvertoning. Beoordeel daarna bereikbaarheid, beschikbare voorraad, plaatsingsvolgorde en controle op wijzigingen door andere spelers voordat er gebouwd wordt.
