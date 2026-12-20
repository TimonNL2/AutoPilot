import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Los ontwikkelhulpmiddel. Wordt nooit opgenomen in de Minecraft-JAR. */
class Voortgang {
    private static final Path FILE = Path.of("STATUS.md");
    private static final String MARK = "<!-- VOORTGANG -->";
    private static final Set<String> STATES = Set.of("start", "bezig", "geblokkeerd", "overdracht", "klaar");
    static String git(String... args) throws Exception {
        List<String> cmd = new ArrayList<>(List.of("git"));
        cmd.addAll(List.of(args));
        var p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IllegalStateException("git " + args[0] + " is mislukt. Controleer git status en git log.");
        return out.stripTrailing();
    }
    static void require(boolean ok, String problem) {
        if (!ok) throw new IllegalArgumentException(problem);
    }
    static String text(String s) {
        s = s.strip();
        require(!s.isEmpty() && s.length() <= 1200 && s.chars().noneMatch(Character::isISOControl),
            "Gebruik één niet-lege regel per veld, maximaal 1200 tekens.");
        require(!s.matches("(?i).*(localhost:|127\\.0\\.0\\.1:|github_pat_|gh[pousr]_|bearer\\s+|https?://[^/ ]+@).*"),
            "Laat dashboardlinks, toegangscodes en aanmeldgegevens weg.");
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
    static void write(String[] args) throws Exception {
        List<String> input = new ArrayList<>(Arrays.asList(args));
        boolean push = !input.isEmpty() && input.getFirst().equals("--push");
        if (push) input.removeFirst();
        require(input.size() >= 6 && STATES.contains(input.getFirst()),
            "java tools/Voortgang.java [--push] start|bezig|overdracht|geblokkeerd|klaar wie taak stand test volgende [bestand ...]");
        require(Files.isRegularFile(FILE, LinkOption.NOFOLLOW_LINKS) && Files.exists(Path.of("Build.java")),
            "Start in de hoofdmap van AutoPilot.");
        String old = Files.readString(FILE);
        require(old.indexOf(MARK) >= 0 && old.indexOf(MARK) == old.lastIndexOf(MARK), "Controleer de markering in STATUS.md.");
        int place = old.indexOf(MARK) + MARK.length();
        String state = input.get(0).toUpperCase(Locale.ROOT);
        String who = text(input.get(1)), task = text(input.get(2));
        String info = text(input.get(3)), tests = text(input.get(4)), next = text(input.get(5));
        String branch = git("branch", "--show-current");
        require(!branch.isBlank() && !branch.contains("`"), "Kies eerst de juiste Git-branch.");
        Set<String> files = new TreeSet<>(input.subList(6, input.size()));
        for (String f : files) {
            require(f.matches("[a-zA-Z0-9_./+-]+") && !f.startsWith("/") && !f.contains("..")
                && !f.startsWith("-") && !f.equals("STATUS.md"), "Gebruik relatieve projectpaden zonder spaties.");
        }
        if (push) {
            require(git("status","--porcelain","--","STATUS.md").isEmpty(), "Bewaar de vorige wijziging aan STATUS.md eerst.");
            var staged = new TreeSet<>(Arrays.asList(git("diff","--cached","--name-only","--no-renames","-z").split("\\x00")));
            staged.remove("");
            require(staged.equals(files), "De opgegeven paden zijn niet precies de klaargezette bestanden. Controleer git diff --cached --name-only.");
            for (String f : files) {
                require(f.matches("(?:src/|tools/|docs/)[^ ]+\\.(?:java|md|json|html|js|css)|[A-Za-z0-9_-]+\\.md|Build\\.java|build\\.bat|dependencies\\.lock|\\.gitignore|\\.gitattributes"),
                    "Publiceer bestanden buiten de normale broncode en documentatie handmatig na controle.");
            }
            String remote = git("ls-remote","--heads","origin","refs/heads/" + branch);
            require(remote.startsWith(git("rev-parse","HEAD") + "\t"), "De remote branch ontbreekt of wijkt af. Controleer eerst git fetch origin en git log.");
        }
        String paths = files.isEmpty() ? "Alleen deze voortgangsnotitie" : "`" + String.join("`, `", files) + "`";
        String now = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss 'UTC'").format(Instant.now().atZone(ZoneOffset.UTC));
        String item = "\n## " + now + " · " + state + " · " + task + "\n\n"
            + "- **Door** " + who + " op `" + text(branch) + "`\n"
            + "- **Doel en stand** " + info + "\n"
            + "- **Bestanden** " + paths + "\n"
            + "- **Controle** " + tests + "\n"
            + "- **Volgende stap** " + next + "\n";
        Path tmp = Files.createTempFile(Path.of("."), "status-", ".tmp");
        try {
            Files.writeString(tmp, old.substring(0, place) + item + old.substring(place));
            require(old.equals(Files.readString(FILE)), "STATUS.md is intussen gewijzigd. Lees de nieuwe status.");
            try { Files.move(tmp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
        if (!push) {
            System.out.println("STATUS.md is lokaal bijgewerkt. Controleer de wijzigingen, commit en push.");
            return;
        }
        git("add", "--", "STATUS.md");
        System.out.println(git("commit","-m",state + " · " + task));
        git("push","origin","HEAD:refs/heads/" + branch);
        String head = git("rev-parse","HEAD");
        require(git("ls-remote","--heads","origin","refs/heads/" + branch).startsWith(head + "\t"),
            "De branch is na het pushen gewijzigd. Controleer de laatste commits.");
        System.out.println("Gepubliceerd op " + branch + " in " + head);
    }
    public static void main(String[] args) {
        try { write(args); }
        catch (Exception ex) { System.err.println(ex.getMessage()); System.exit(1); }
    }
}
