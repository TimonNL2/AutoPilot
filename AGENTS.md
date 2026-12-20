# Werkwijze voor AutoPilot

Deze instructies gelden voor menselijke ontwikkelaars, Codex en Claude. Schrijf updates en uitleg in het Nederlands. Houd de overdracht concreet genoeg voor een nieuwe sessie zonder chatgeschiedenis.

## Begin van elke sessie

1. Lees bovenaan [STATUS.md](STATUS.md) de nieuwste taak en de volgende stap. Bekijk `git status -sb`, `git remote -v` en `git log -5 --oneline`. Deel geen URL met inloggegevens. Haal indien mogelijk eerst de laatste remote wijzigingen op met `git fetch origin`. Controleer of je de juiste branch hebt en synchroniseer een schone werkmap met `git pull --ff-only`.
2. Bekijk bij hervatten de wijzigingen sinds de vorige notitie. Houd rekening met lokale wijzigingen en een andere ontwikkelaar die ondertussen verder kan zijn. Lees de betreffende sectie van [architectuur](docs/ARCHITECTUUR.md) en [testprotocol](docs/TESTEN.md).
3. Volg de actuele opdracht van de gebruiker. Hervat een bestaande taak als die nog actief is. Een nieuwe taak begint met een korte `START` in [STATUS.md](STATUS.md), bij voorkeur direct op GitHub, vóór de eerste inhoudelijke wijziging. Staat er `KLAAR` en ontbreekt een nieuwe vraag, dan is er geen actieve opdracht. De [roadmap](docs/ROADMAP.md) bevat ook ideeën.

## Tijdens en na een taak

- Werk met één actieve schrijver per taak. Gebruik dezelfde branch bij overdracht. Zorg bij een aparte werkbranch voor een verwijzing vanaf de standaardbranch of een zichtbare pull request, zodat de volgende sessie de juiste branch vindt.
- Leg na elk bruikbaar tussenresultaat, belangrijke beslissing of mislukte proef een korte `BEZIG`-update vast. Noteer doel, wat veranderde en waarom, concrete bestanden, tests met resultaat, resterend risico en één uitvoerbare volgende stap. Zet de nieuwste vermelding bovenaan en bewaar de geschiedenis.
- Bewaar voortgang samen met de bijbehorende code. Controleer de diff, commit uitsluitend relevante bestanden en push naar de afgesproken GitHub-branch als er schrijftoegang is. Controleer de remote commit. Gebruik `java tools/Voortgang.java` of werk via de GitHub-koppeling. Zie [overdracht](docs/OVERDRACHT.md). Werk in korte stappen, ook als niemand weet wanneer een sessielimiet nadert.
- Bij wisselen of pauze gebruik je `OVERDRACHT`. Vermeld bij `GEBLOKKEERD` expliciet de fout, de geprobeerde oplossingen en wat de blokkade opheft. Geef bij `KLAAR` de verificatie en eventuele beperkingen. Werk bij veranderd gedrag ook de relevante documentatie bij. Geef de gebruiker de branch en laatste gepubliceerde commit. Is alleen een lokale kopie mogelijk, benoem dat en lever de gewijzigde bestanden of een patch mee.
- Verwijder geen werk van anderen. Bij een verschil met de remote inspecteer je eerst de nieuwe commits. Gebruik geen force-push. Publiceer nooit privéchat, spelopnames, sessielinks, serveradressen van de speler, echte coördinaten, toegangssleutels, profielen of onbewerkte logs.

## Spelregels voor de implementatie

- Behoud de volledig clientside Fabric-mod voor Java 26.3 en JDK 25. Geen verplichte servermod, gewijzigde serverinstellingen, Meteor, betaalde API of zware AI. Houd de gewone gameplay bruikbaar op een laptop. Baritone is optioneel.
- Beschouw alleen geladen blokken als actuele waarheid. Bewaak selectie, bereik, zicht, gereedschap, vloeistoffen en vallende blokken. Ga door bij een verloren drop. Behoud noodstop, handmatige overname, controles op levensgevaar en bevestiging van serverwijzigingen.
- Respecteer expliciete kisttoestemming en de beginvoorraad. Bewaar scheiding tussen bron en lospunt. Zet nooit een oude taak door op een andere server of account. Houd het dashboard op loopback met sessie- en herkomstcontrole.
- Bouw met `java Build.java` vanuit de projectroot. Gebruik bij dashboardwijzigingen ook `node --check src/main/resources/assets/autopilot/web/app.js` als Node beschikbaar is. Test in een afzonderlijke wereld. Onderscheid geautomatiseerde tests, gedrag dat echt in het spel is gezien en zaken die nog moeten worden gecontroleerd. De 163 controles horen bij 0.4.0 en mogen toenemen.
- Behoud gepubliceerde versies. Lever bij een nieuwe modversie een eigen JAR, controlesom en meetverslag. Zet geen Minecraft-client, dependencycache of testwerelden in Git.
