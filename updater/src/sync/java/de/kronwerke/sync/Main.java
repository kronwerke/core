package de.kronwerke.sync;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Brings a game folder to the pack version the server runs.
 *
 *     java -cp sync.jar de.kronwerke.sync.Main GAME_FOLDER
 *
 * kronwerke/updater/installed.json says what the folder holds: the pack's version and every
 * file of it with its hash. A freshly imported pack has no such file yet; it names its version
 * in kronwerke/pack.json, and the list of that version is taken over from its release. The
 * server's status page names the version the server runs; that version's release carries the
 * list to go to (client-manifest.json). What the new list no longer
 * names is deleted, what is new or changed is fetched, checked against its hash and put in
 * place. A file the pack did not change is left as the player has it, so settings survive.
 *
 * Nothing is touched before everything is fetched and checked. Without a network, without an
 * answer or with a failed download the folder stays as it is and the game starts with it; the
 * server then tells the player at the door that the pack is behind.
 *
 * The game itself can call this while it runs, for updates that change nothing it holds open:
 *
 *     ... Main GAME_FOLDER --plan --allow "config/fancymenu/;kubejs/assets/;kronwerke/pack.json"
 *     ... Main GAME_FOLDER --live --allow ...
 *
 * --allow names what may change in a running game: folders (ending in a slash) and single
 * files, separated by semicolons. --plan only says whether the way to the server's version
 * stays inside that; --live goes it if it does, and touches nothing if it does not (exit
 * code 3: the game has to start again for this one). Both answer in lines that begin with
 * "KW " and open no window. --to VERSION names the version to go to, for a game that was
 * told it by the server itself; without it the status page is asked, as at the start.
 *
 * For testing: kronwerke/updater/pin.txt holds a version to go to instead of the server's, and
 * the environment variables KRONWERKE_STATUS_URL and KRONWERKE_MANIFEST_URL (with %s for the
 * version) point somewhere else.
 */
public final class Main {
    private static final String STATUS = env("KRONWERKE_STATUS_URL", "https://kronwerke.com/api/status");
    private static final String MANIFEST = env("KRONWERKE_MANIFEST_URL", "https://github.com/kronwerke/pack/releases/download/v%s/client-manifest.json");
    private static final String SELF = "kronwerke/updater/sync.jar";
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();

    record Entry(String path, String url, String hash, long size) {
    }

    record Pack(String version, Map<String, Entry> files) {
    }

    private Main() {
    }

    private static String env(String name, String or) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? or : v;
    }

    private static void log(String line) {
        System.out.println(LocalDateTime.now().withNano(0) + " " + line);
    }

    private enum Mode { START, PLAN, LIVE }

    /** Exit code of a plan or a live run whose way needs the game to start again. */
    static final int RESTART = 3;

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /** A line for the game that called: what it reads of a plan or a live run. */
    private static void say(String line) {
        System.out.println("KW " + line);
    }

    static boolean allowed(String path, String[] allow) {
        for (String a : allow) {
            if (a.isEmpty()) continue;
            if (a.endsWith("/") ? path.startsWith(a) : path.equals(a)) return true;
        }
        return false;
    }

    static int run(String[] args) {
        int code = 0;
        Window window = null;
        Mode mode = Mode.START;
        String[] allow = {};
        String asked = "";
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--plan")) mode = Mode.PLAN;
            else if (args[i].equals("--live")) mode = Mode.LIVE;
            else if (args[i].equals("--allow") && i + 1 < args.length) allow = args[++i].split(";");
            else if (args[i].equals("--to") && i + 1 < args.length) asked = args[++i];
        }
        try {
            Path game = Path.of(args.length > 0 ? args[0] : "").toAbsolutePath().normalize();
            Path dir = game.resolve("kronwerke").resolve("updater");
            Path installed = dir.resolve("installed.json");
            if (!Files.isRegularFile(installed)) {
                // a fresh import of the pack: it says which version it is, and that version's release has its list
                String fresh = packVersion(game);
                if (fresh.isEmpty()) {
                    log("no installed.json and no kronwerke/pack.json: this folder is not kept by the sync");
                    if (mode != Mode.START) say("FAILED not a folder of the pack");
                    return mode == Mode.START ? 0 : 1;
                }
                String list = text(String.format(MANIFEST, fresh), 20);
                if (!pack(list).version().equals(fresh)) throw new IOException("the list for " + fresh + " names another version");
                Files.createDirectories(dir);
                Files.writeString(installed, list);
                log("took over the folder as " + fresh);
            }
            Pack have = pack(Files.readString(installed));
            String want = asked.matches("\\d+\\.\\d+\\.\\d+") ? asked : wanted(dir);
            if (want.isEmpty() || want.equals(have.version())) {
                log(want.isEmpty() ? "the server did not say which version it runs; staying on " + have.version() : "up to date: " + have.version());
                if (mode != Mode.START) say(want.isEmpty() ? "FAILED no answer from the server" : "UPTODATE " + have.version());
                return want.isEmpty() && mode != Mode.START ? 1 : 0;
            }
            log("going from " + have.version() + " to " + want);
            Pack next = pack(text(String.format(MANIFEST, want), 20));
            if (!next.version().equals(want)) throw new IOException("the list is for " + next.version() + ", not for " + want);

            List<Entry> fetch = new ArrayList<>();
            List<String> delete = new ArrayList<>();
            for (Entry e : next.files().values()) {
                Entry old = have.files().get(e.path());
                boolean same = old != null && old.hash().equals(e.hash());
                // a mod that went missing is fetched again; a setting the player removed stays removed
                if (!same || (e.path().startsWith("mods/") && !Files.isRegularFile(safe(game, e.path())))) fetch.add(e);
            }
            for (String path : have.files().keySet()) if (!next.files().containsKey(path)) delete.add(path);
            long total = fetch.stream().mapToLong(Entry::size).sum();
            log(fetch.size() + " to fetch (" + total / 1024 + " KiB), " + delete.size() + " to delete");

            if (mode != Mode.START) {
                // a running game: only what it does not hold open and can take in as it is
                List<String> outside = new ArrayList<>();
                for (Entry e : fetch) if (!allowed(e.path(), allow)) outside.add(e.path());
                for (String path : delete) if (!allowed(path, allow)) outside.add(path);
                if (!outside.isEmpty()) {
                    log(outside.size() + " changes need a start of the game, the first: " + outside.get(0));
                    say("RESTART " + want + " " + outside.size() + " " + outside.get(0));
                    return RESTART;
                }
                if (mode == Mode.PLAN) {
                    say("LIVE " + want + " " + (fetch.size() + delete.size()) + " " + total);
                    return 0;
                }
            }

            if (mode == Mode.START && !GraphicsEnvironment.isHeadless()) window = Window.open(have.version(), want);
            Path tmp = dir.resolve("tmp");
            wipe(tmp);
            Files.createDirectories(tmp);
            Map<String, Path> got = download(fetch, tmp, total, window);

            // everything is here and checked: only now the folder changes
            Map<String, Entry> now = new LinkedHashMap<>(next.files());
            for (String path : delete) {
                try {
                    Files.deleteIfExists(safe(game, path));
                    if (mode == Mode.LIVE) say("CHANGED " + path);
                } catch (IOException e) {
                    log("could not delete " + path + ": " + e);
                }
            }
            for (Entry e : fetch) {
                Path to = e.path().equals(SELF) ? dir.resolve("sync.jar.new") : safe(game, e.path());      // this program's own file is in use
                try {
                    Files.createDirectories(to.getParent());
                    Files.move(got.get(e.path()), to, StandardCopyOption.REPLACE_EXISTING);
                    if (mode == Mode.LIVE) say("CHANGED " + e.path());
                } catch (IOException ex) {
                    log("could not place " + e.path() + ": " + ex);
                    Entry old = have.files().get(e.path());        // the next start tries again
                    if (old != null) now.put(e.path(), old);
                    else now.remove(e.path());
                    code = 2;
                }
            }
            wipe(tmp);
            Files.writeString(installed, write(new Pack(code == 0 ? want : have.version(), now)));
            log(code == 0 ? "now on " + want : "not everything could be placed; the next start goes on");
            if (mode == Mode.LIVE) say(code == 0 ? "DONE " + want : "FAILED not everything could be placed");
        } catch (Throwable t) {
            log("the pack was not synced: " + t);
            if (mode != Mode.START) say("FAILED " + t);
            code = 1;
        } finally {
            if (window != null) window.close();
        }
        return code;
    }

    /** What kronwerke/pack.json, a file of the pack, says the folder holds. */
    private static String packVersion(Path game) {
        try {
            Path file = game.resolve("kronwerke").resolve("pack.json");
            return Files.isRegularFile(file) ? Json.string(Json.object(Json.parse(Files.readString(file))).get("version")) : "";
        } catch (Exception e) {
            return "";
        }
    }

    /** The version to go to: a pinned one, or the one the server says it runs. */
    private static String wanted(Path dir) {
        try {
            Path pin = dir.resolve("pin.txt");
            if (Files.isRegularFile(pin)) return Files.readString(pin).strip();
            Map<String, Object> status = Json.object(Json.parse(text(STATUS, 5)));
            String v = Json.string(Json.object(status.get("server")).get("pack"));
            return v.matches("\\d+\\.\\d+\\.\\d+") ? v : "";
        } catch (Exception e) {
            log("no answer from " + STATUS + ": " + e);
            return "";
        }
    }

    private static String text(String url, int seconds) throws IOException, InterruptedException {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(seconds)).header("User-Agent", "kronwerke-sync").build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() != 200) throw new IOException(url + " answered " + r.statusCode());
        return r.body();
    }

    static Pack pack(String json) {
        Map<String, Object> o = Json.object(Json.parse(json));
        Map<String, Entry> files = new LinkedHashMap<>();
        if (o.get("files") instanceof List<?> list) {
            for (Object f : list) {
                Map<String, Object> m = Json.object(f);
                String path = Json.string(m.get("path"));
                long size = m.get("size") instanceof Double d ? d.longValue() : 0;
                if (!path.isEmpty()) files.put(path, new Entry(path, Json.string(m.get("url")), Json.string(m.get("hash")), size));
            }
        }
        return new Pack(Json.string(o.get("version")), files);
    }

    static String write(Pack p) {
        StringBuilder out = new StringBuilder("{\"version\":").append(Json.quote(p.version())).append(",\"files\":[");
        boolean first = true;
        for (Entry e : p.files().values()) {
            out.append(first ? "\n" : ",\n").append("{\"path\":").append(Json.quote(e.path())).append(",\"url\":").append(Json.quote(e.url()))
                    .append(",\"hash\":").append(Json.quote(e.hash())).append(",\"size\":").append(e.size()).append('}');
            first = false;
        }
        return out.append("\n]}\n").toString();
    }

    /** A path of the list inside the game folder; a list may not reach outside it. */
    static Path safe(Path game, String path) throws IOException {
        Path p = game.resolve(path).normalize();
        if (path.isEmpty() || path.startsWith("/") || path.contains("\\") || !p.startsWith(game) || p.equals(game)) throw new IOException("a path outside the game folder: " + path);
        return p;
    }

    private static void wipe(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) Files.deleteIfExists(f);
        }
        Files.deleteIfExists(dir);
    }

    /** Fetches every entry into the temporary folder and checks it; throws if one cannot be had. */
    private static Map<String, Path> download(List<Entry> fetch, Path tmp, long total, Window window) throws Exception {
        Map<String, Path> got = new LinkedHashMap<>();
        AtomicLong done = new AtomicLong();
        ExecutorService pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "fetch");
            t.setDaemon(true);
            return t;
        });
        try {
            List<Future<Path>> jobs = new ArrayList<>();
            for (int n = 0; n < fetch.size(); n++) {
                Entry e = fetch.get(n);
                Path to = tmp.resolve(Integer.toString(n));
                jobs.add(pool.submit(() -> {
                    IOException last = null;
                    for (int attempt = 0; attempt < 3; attempt++) {
                        long[] mine = {0};
                        try {
                            one(e, to, done, mine, total, window);
                            return to;
                        } catch (IOException ex) {
                            last = ex;
                            done.addAndGet(-mine[0]);       // what this try had counted does not count
                        }
                    }
                    throw last;
                }));
            }
            for (int n = 0; n < fetch.size(); n++) got.put(fetch.get(n).path(), jobs.get(n).get());
        } finally {
            pool.shutdownNow();
        }
        return got;
    }

    private static void one(Entry e, Path to, AtomicLong done, long[] mine, long total, Window window) throws IOException {
        int colon = e.hash().indexOf(':');
        if (colon < 0) throw new IOException("no hash for " + e.path());
        String algorithm = switch (e.hash().substring(0, colon)) {
            case "sha1" -> "SHA-1";
            case "sha256" -> "SHA-256";
            case "sha512" -> "SHA-512";
            default -> throw new IOException("unknown hash for " + e.path());
        };
        try {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            HttpResponse<InputStream> r = HTTP.send(HttpRequest.newBuilder(URI.create(e.url())).timeout(Duration.ofMinutes(10)).header("User-Agent", "kronwerke-sync").build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) {
                r.body().close();
                throw new IOException(e.url() + " answered " + r.statusCode());
            }
            try (InputStream in = r.body(); var out = Files.newOutputStream(to)) {
                byte[] buffer = new byte[1 << 16];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                    digest.update(buffer, 0, n);
                    mine[0] += n;
                    long d = done.addAndGet(n);
                    if (window != null) window.progress(d, total, e.path());
                }
            }
            String hex = HexFormat.of().formatHex(digest.digest());
            if (!hex.equalsIgnoreCase(e.hash().substring(colon + 1))) throw new IOException("wrong content for " + e.path());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IOException(ex);
        }
    }

    /** A path as it goes into an address: every part encoded, the slashes kept. */
    static String encode(String path) {
        StringBuilder out = new StringBuilder();
        for (String part : path.split("/")) {
            if (out.length() > 0) out.append('/');
            out.append(URLEncoder.encode(part, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return out.toString();
    }

    static boolean german() {
        return Locale.getDefault().getLanguage().equals("de");
    }
}
