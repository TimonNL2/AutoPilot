# Bouwen, testen en uitbrengen

## Snelle controle na een wijziging

Gebruik JDK 25 met `java` en `javac` op het pad. Start in de projectroot. Behoud de volledige bronmap en de hoofdlettergevoelige paden.

```sh
java --version
javac --version
java Build.java
node --check src/main/resources/assets/autopilot/web/app.js
git status -sb
```

Node is alleen nodig voor de JavaScript-controle. Er is geen Gradle-project of npm-installatie nodig. [Build.java](../Build.java) haalt de vastgelegde bibliotheken uit [dependencies.lock](../dependencies.lock), controleert de SHA-256-waarden en gebruikt `.cache/`. De bouwstap compileert productiecode en tests apart en verpakt alleen de productieklassen en resources. De mod gebruikt de leesbare Minecraft-klassen van 26.3. Als een download mislukt, noteer welke dependency ontbreekt en controleer netwerk, bron en versie. Laat de hashcontrole intact.

[Tests.java](../src/test/java/nl/timon/autopilot/Tests.java) voert bij 0.4.0 163 controles uit. Ze behandelen onder andere invoergrenzen, hout en shulkers, vluchtbeweging, rijvolgorde, herverbinding, toestemming, profielen en de lokale HTTP-interface. Deze tests starten Minecraft niet. Het oorspronkelijke externe testhulpmiddel, de Minecraft-runtime, accounts, opnames en testwerelden zitten niet in de repo. [TESTVERSLAG.md](../TESTVERSLAG.md) bevat de afzonderlijke spelmetingen.

## Spelproeven

Gebruik een afzonderlijke testwereld of een eigen testserver. Gebruik wegwerpmateriaal, een vrije vloer en een leeg testgebied. Controleer waar beide hoeken liggen voordat je een taak bevestigt. Test geen destructieve actie op de normale basis.

| Proef | Opstelling en handeling | Verwachting |
| --- | --- | --- |
| Installatie | Fabric 26.3, loader 0.20.1, Fabric API 0.170.0+26.3 en één AutoPilot-JAR. Begin zonder andere bewegingsmods. Open met F8. | Dashboard en toetsen werken. De browser kan na het starten dicht. Gebruik zo nodig F3 + P en sluit het pauzemenu. |
| Tempo | Een vlak van 6 × 5 nether bricks op een vaste vloer. Begin naast de eerste rij met een diamanten houweel met Efficiency V, zonder Haste. Zorg voor nul nether bricks in de inventory en geen kist. Activeer V en kies Normaal. | Kies `nether_bricks` en start de taak. Meet de tijd van inplannen tot klaar. Controleer 30 verdwenen blokken, teller en inventory. Vergelijk met 13,13 s als lokale referentie. |
| Meerdere lagen | Zet drie lagen van 6 × 6 op een platform en begin bovenop. Test eerst met opvangvloer en daarna met een ongevaarlijke open rand. | Van boven naar beneden, effectief contact met de werkvloer, geen stilstand door een gemiste drop. Noteer elk achtergebleven blok en de uiteindelijke opbrengst. |
| Vliegen | Leg een vrije route van 36 blokken uit en test daarna een bocht, een muur en een landing op een volle vloer. | Vergelijk met 88 clientticks op de vrije route in de normale stand. Let op hoekbotsingen, stilstand, gezondheid en terugzettingen. |
| Opslag | Zet twee lege shulkers en een kist op Bot AAN. Houd een extra kist op UIT. Neem enkele bestaande blokken mee en graaf twee soorten materiaal. | De beginvoorraad blijft behouden. De uitgeschakelde kist verandert niet. Eén materiaal per beschikbare shulker. Controleer de feitelijke inhoud. |
| Craften | Vul een aparte bron met zeven eikenstammen en vier shulkerschelpen. Vraag twee shulkers plus opslag aan naast een kleine testmuur. | Test met en zonder werkbank in de buurt. Controleer of bron, restkist, werkbank en geplaatste boxen kloppen. Herhaal met onvoldoende hout. |
| Onderbreking | Geef op een eigen multiplayerproef een reis, 15 te graven steenblokken en drie seconden wachten op. Stel een loskist in. Verbreek de verbinding tijdens het graven en laat Minecraft open. | Na circa vijf seconden start een nieuwe poging. Controleer de eerder behaalde voortgang, de nieuwe laagscan, 15 cobblestone in de kist, terugkeer en de laatste taak. Gebruik geen ban of operatorweigering voor deze proef. |
| Annuleren | Onderbreek nogmaals tijdens een taak. Kies Noodstop in de browser of druk F9 tijdens het aftellen. Test ook Opnieuw verbinden UIT. | Geen ongewenste inlogpoging. Een noodstop wist de wachtrij. Een andere server of account neemt de oude taak nooit over. |
| Portaal en XP | Registreer een gekoppeld portaalpaar, een veilige slagplek en een kist. Gebruik een bijna versleten Mending-tool, een zwaard en een vrij tweedehandslot. | Controleer gereedschapskeuze, slagdoel, reparatie, terugkeer en volgorde per dimensie. Noteer welke deelproeven werkelijk zijn uitgevoerd. |

Controleer voor een dashboardwijziging ook het invoerveld met `mine nether_bricks 1 81 0 6 81 4` in een testwereld. De dimensie blijft dezelfde. Met een apart woord `nether` moet de dimensie naar de Nether veranderen. Bekijk de bevestiging, de knoppen op een smal scherm, pauzeren, hervatten en de noodstop.

Noteer altijd de geteste versie, tool en betovering, afmetingen, ondergrond, snelheid, tijd, aantal gebroken blokken, opbrengst, overgeslagen doelen, eventuele kick en de omstandigheden. Deel alleen geanonimiseerde resultaten. Behandel een eerdere succesvolle run niet als bewijs voor een latere wijziging.

## Bij een uitgave

1. Werk de versies in `Build.java`, `src/main/resources/fabric.mod.json`, `src/main/resources/assets/autopilot/web/index.html` en de documentatie samen bij.
2. Bouw opnieuw, test de gewijzigde onderdelen en schrijf een actueel verslag. Geef bij beperkte testmogelijkheden aan welke spelproeven nog openstaan.
3. Bewaar de definitieve JAR en controlesom in een nieuwe map onder `downloads/`. Controleer de inhoud met `jar tf`. Werk de downloadlink in de README bij. Laat eerdere uitgaven intact.
4. Controleer een schone kopie. Voor 0.4.0 kun je op Linux onderstaande opdrachten gebruiken. Vergelijk op Windows met `Get-FileHash -Algorithm SHA256` op beide bestanden. De twee builds moeten met dezelfde toolchain en bronbestanden worden vergeleken.

```sh
(cd downloads/0.4.0 && sha256sum -c SHA256SUMS.txt)
cmp build/AutoPilot-0.4.0-mc26.3.jar downloads/0.4.0/AutoPilot-0.4.0-mc26.3.jar
```

5. Sluit de taak af zoals beschreven in [de overdracht](OVERDRACHT.md).
