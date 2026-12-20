# Van Codex naar Claude en terug

De gedeelde plek is [TimonNL2/AutoPilot](https://github.com/TimonNL2/AutoPilot). Open de branch met de laatste taak. Op de standaardbranch staat [STATUS.md](../STATUS.md) bovenaan in de leesvolgorde. Een commit bevat de stand van het werk. Lokale wijzigingen die nooit gepusht zijn, komen op een ander apparaat niet vanzelf mee.

## Zo neem je een taak over

Open de repo in Claude Code of koppel hem aan een sessie met repositorytoegang. Vraag de vorige assistent bij een geplande wissel om de laatste wijzigingen met een korte overdracht te pushen. Gebruik daarna deze tekst.

> Open TimonNL2/AutoPilot. Lees CLAUDE.md, AGENTS.md en bovenaan STATUS.md. Controleer de branch, recente commits en het verschil met de werkmap. Vertel in één zin bij welke stap je bent. Hervat de actieve taak. Publiceer je voortgang en de bijbehorende code na iedere afgeronde stap. Bij KLAAR wacht je op mijn nieuwe opdracht.

Een eerste lokale werkkopie maak je met Git.

```sh
git clone https://github.com/TimonNL2/AutoPilot.git
cd AutoPilot
git status -sb
git log -5 --oneline
java --version
java Build.java
```

Bij een bestaande kopie controleer je eerst `git status -sb` en `git fetch origin`. Vergelijk met de overeengekomen branch. Gebruik `git pull --ff-only` bij een schone werkmap zonder afwijkende geschiedenis. Bewaar lokale wijzigingen voordat je synchroniseert. Werk met één schrijver tegelijk. Een openbare repo geeft iedereen leestoegang. Voor een push heeft de gebruikte omgeving apart schrijfrechten nodig.

## Hoe de voortgang wordt vastgelegd

De invoer van [Voortgang.java](../tools/Voortgang.java) is achtereenvolgens **status, auteur, taaknaam, stand en motivatie, testresultaat, volgende stap** en optioneel de exacte bestandspaden. Gebruik één regel per veld. Statussen zijn `start`, `bezig`, `overdracht`, `geblokkeerd` en `klaar`. De tool voegt een bericht met UTC-tijd en branch bovenaan toe. Hij draait met dezelfde JDK als de mod en maakt geen deel uit van de JAR.

Zonder `--push` wordt alleen STATUS.md aangepast. Met `--push` ontstaat een commit op de huidige al gepubliceerde branch van `origin`. De tool controleert eerst of de remote branch dezelfde commit heeft en of de klaargezette paden precies kloppen. Hij gebruikt geen force-push. Gebruik deze optie alleen op de bedoelde projectremote en na controle van de inhoud.

Voorbeeld van een nieuwe taak op een gesynchroniseerde branch met lege staging area.

```sh
java tools/Voortgang.java --push start Claude "Items bij open randen" "Uitzoeken waarom een drop aan een rand ontbreekt." "Nog niet uitgevoerd." "Herhaal de proef met open randen."
```

Voorbeeld van een tussenstap. Pas bewoording en bestanden aan het werkelijk uitgevoerde werk aan. Gebruik `git add` per gecontroleerd bestand. Noem de paden exact zoals bij `git diff --cached --name-only --no-renames`. STATUS.md wordt door de tool toegevoegd.

```sh
git add docs/TESTEN.md
git diff --cached
java tools/Voortgang.java --push bezig Codex "Items bij open randen" "Een proef met een open rand beschreven." "Testopzet nagelezen. Spelproef nog open." "Meet de inventory voor en na de proef." docs/TESTEN.md
```

Voorbeeld van een overdracht als er geen extra code klaarligt.

```sh
java tools/Voortgang.java --push overdracht Codex "Items bij open randen" "Opzet klaar. Geen spelgedrag gewijzigd." "Spelproef nog open." "Begin bij docs/TESTEN.md en vergelijk de itemteller met de inventory."
```

Bij een geweigerde push kan de commit al lokaal bestaan. Bekijk `git status -sb`, `git log -3 --oneline` en `git fetch origin` voordat je opnieuw probeert. Controleer daarna `git rev-parse HEAD` en `git ls-remote origin refs/heads/main` of het equivalent van je taakbranch. Los verschillen bewust op.

## Zonder shell of met alleen leestoegang

- Via een GitHub-koppeling met schrijfrechten kun je de actuele STATUS.md lezen en een vergelijkbaar bericht direct onder de markering `<!-- VOORTGANG -->` zetten. Publiceer code en status bij voorkeur in één commit, werk vanaf de laatst gelezen versie en controleer de remote na afloop.
- Bij een niet-beschikbare tool kun je hetzelfde met de hand doen. Een statusbericht bevat ten minste wie, welke taak, waarom, relevante bestanden, concrete testresultaten en de volgende stap.
- Zonder schrijftoegang lever je de wijzigingen en de bijgewerkte STATUS.md aan de eigenaar. Een lokale Git-patch kan met `git format-patch --stdout origin/main..HEAD > ../autopilot.patch` voor reeds gemaakte commits op basis van main. Controleer de patch op privégegevens.
- Er is geen achtergrondproces dat sessielimieten leest, chats deelt of vanzelf een andere assistent start. Dit werkt door de laatste **gepubliceerde** tussenstand telkens zelfstandig leesbaar te maken. De spelknop F9 heeft uitsluitend invloed op de taken binnen Minecraft.
