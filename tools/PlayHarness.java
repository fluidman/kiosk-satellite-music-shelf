// SPDX-License-Identifier: Apache-2.0

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import io.github.fluidman.musicshelf.MusicShelfPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Drives the plugin the way Kiosk Satellite does, without a device: a host that answers Music
 * Assistant and Home Assistant from sample data, and a run through what the view's links ask.
 * tools/test.py compiles it with the plugin and runs it. It prints each check that fails and
 * ends with an error when one did.
 */
public final class PlayHarness {
    private static int checks;
    private static int failed;
    private static Fake host;
    private static MusicShelfPlugin plugin;

    private PlayHarness() {}

    private static void check(boolean ok, String what) {
        checks++;
        if (ok) return;
        failed++;
        System.out.println("FAILED  " + what);
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
        return out;
    }

    private static int place(List<?> items, String name) {
        for (int i = 0; i < items.size(); i++) {
            if (name.equals(((Map<?, ?>) items.get(i)).get("name"))) return i;
        }
        return -1;
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ended) {
            throw new IllegalStateException(ended);
        }
    }

    /** As the view asks: ks://plugin/music-shelf/&lt;command&gt;/&lt;args&gt;. */
    private static void ask(String command, Object... args) {
        plugin.execute(command, map("args", Arrays.asList(args)));
    }

    private static Map<String, Object> library() {
        return host.cards.get("library");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> row(String kind) {
        return (List<Object>) library().get(kind);
    }

    private static Map<String, Object> album() {
        return host.cards.get("album");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> item(List<?> page, int at) {
        return (Map<String, Object>) page.get(at);
    }

    private static boolean turns(Map<String, Object> spine) {
        return Boolean.TRUE.equals(spine.get("more")) || Boolean.TRUE.equals(spine.get("back"));
    }

    /** What a page shows besides its spines that turn: the names of its items, or the numbers of its tracks. */
    @SuppressWarnings("unchecked")
    private static List<Object> inside(List<?> page) {
        List<Object> out = new ArrayList<>();
        for (Object one : page) {
            Map<?, ?> row = (Map<?, ?>) one;
            if (!turns((Map<String, Object>) row)) out.add(row.containsKey("n") ? row.get("n") : row.get("name"));
        }
        return out;
    }

    /** The first object of each, in order. */
    private static List<Object> of(List<Map<String, Object>> items, String key) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> item : items) out.add(item.get(key));
        return out;
    }

    private static String join(List<?> list) {
        StringBuilder out = new StringBuilder();
        for (Object one : list) out.append(out.length() > 0 ? ", " : "").append(one);
        return out.toString();
    }

    /** The numbers of the tracks from up to to. */
    private static List<Object> between(int from, int to) {
        List<Object> out = new ArrayList<>();
        for (int i = from; i <= to; i++) out.add(Integer.valueOf(i));
        return out;
    }

    /** What the host takes for the data of the plugin, counted roughly as it counts it. */
    private static int size(Map<String, Object> data) {
        int size = 0;
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            size += entry.getKey().length() + String.valueOf(entry.getValue()).length();
        }
        return size;
    }

    /** What Music Assistant has: 450 albums, 46 playlists, 3 radio stations, 12 audiobooks of 7 chapters, and what their tracks are. */
    private static final int ALBUMS = 450;
    private static final int PLAYLISTS = 46;
    private static final int RADIOS = 3;
    private static final int AUDIOBOOKS = 12;
    private static final int CHAPTERS = 7;
    private static final int TRACKS = 600;
    private static final int PLAYLIST_TRACKS = 520;

    private static String artist(int i) {
        return (char) ('A' + i % 26) + "rtist " + i;
    }

    /**
     * The albums in the order the shelf shows them with the order by artist: by artist, then by
     * name, as the device's language sorts. Each is the number Music Assistant knows it by.
     */
    private static List<Integer> sorted() {
        final Collator collator = Collator.getInstance();
        collator.setStrength(Collator.PRIMARY);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < ALBUMS; i++) out.add(i);
        Collections.sort(out, (a, b) -> {
            int byArtist = collator.compare(artist(a), artist(b));
            return byArtist != 0 ? byArtist : collator.compare("Album " + a, "Album " + b);
        });
        return out;
    }

    /** The names of albums number from up to to. */
    private static List<Object> named(List<Integer> order, int from, int to) {
        List<Object> out = new ArrayList<>();
        for (int i = from; i < to; i++) out.add("Album " + order.get(i));
        return out;
    }

    /** What the plugin is given: a library, a player and a queue. */
    private static final class Fake implements PluginHost {
        final ThreadFactory daemon = run -> {
            Thread thread = new Thread(run, "fake-host");
            thread.setDaemon(true);
            return thread;
        };
        final ScheduledExecutorService worker = Executors.newScheduledThreadPool(2, daemon);
        final Map<String, Map<String, Object>> cards = new LinkedHashMap<>();
        final List<String> services = Collections.synchronizedList(new ArrayList<String>());
        final List<String> maCalls = Collections.synchronizedList(new ArrayList<String>());
        final List<String> logs = Collections.synchronizedList(new ArrayList<String>());
        Map<String, Object> entity = map("state", "idle", "attributes", map());
        final AtomicInteger libraryCalls = new AtomicInteger();
        final AtomicInteger follows = new AtomicInteger();
        final AtomicInteger ends = new AtomicInteger();
        /** How many of the plugin's cards show on the dashboards now. */
        volatile int cardShown;
        /** When the last changes were published, as Kiosk Satellite counts them. */
        final List<Long> changes = new ArrayList<>();
        /** When set, Music Assistant has no radio station, as many a server has none. */
        volatile boolean noRadios;
        /** When set, a page of playlist tracks is too large for the host from 126 tracks on. */
        volatile boolean heavy;
        /** When set, the player's entity cannot be read. */
        volatile boolean noEntity;
        /** What the host takes for all the data of a plugin together. */
        volatile int cap = 65536;

        @Override public void showWindow(String title, String message, String buttonLabel) {}
        @Override public void hideWindow() {}
        @Override public void log(String message) { logs.add(message); }
        @Override public void subscribe(String event) {}
        @Override public void maUnsubscribe(String key) { ends.incrementAndGet(); }

        /** Kiosk Satellite takes ten changes a second, and refuses the rest. */
        private void counted() {
            long now = System.nanoTime();
            synchronized (changes) {
                changes.removeIf(at -> now - at > 1_000_000_000L);
                if (changes.size() >= 10) throw new IllegalStateException("At most 10 card data changes per second are supported");
                changes.add(now);
            }
        }

        @Override
        public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            if ("getCardState".equals(command)) {
                final int shown = cardShown;
                later(() -> callback.onResult(true, map("placed", 1, "shown", shown), null));
                return;
            }
            if (!"getHaEntityState".equals(command)) {
                later(() -> callback.onResult(false, null, "unknown"));
                return;
            }
            // While noEntity is set, Home Assistant cannot be reached, as after it closed its connection.
            if (noEntity) {
                later(() -> callback.onResult(false, null, "connection_lost"));
                return;
            }
            final Map<String, Object> snapshot = entity;
            later(() -> callback.onResult(true, snapshot, null));
        }

        @Override
        public void haCall(Map<String, Object> message, CommandCallback callback) {
            services.add(message.get("service") + " " + message.get("service_data"));
            later(() -> callback.onResult(true, map("context", map("id", "1")), null));
        }

        @Override
        public void maCall(String command, Map<String, Object> args, CommandCallback callback) {
            maCalls.add(command + " " + args);
            // Kiosk Satellite refuses an answer over 512 KB as too_large. While heavy is set, a page of
            // playlist tracks over 125 is that large, as a service's tracks are.
            if (heavy && command.equals("music/playlists/playlist_tracks") && ((Number) args.get("limit")).intValue() > 125) {
                later(() -> callback.onResult(false, null, "too_large"), 60);
                return;
            }
            // As the host does: what a command refuses comes back as an error, never as silence.
            later(() -> {
                try {
                    callback.onResult(true, answer(command, args), null);
                } catch (RuntimeException refused) {
                    callback.onResult(false, null, refused.toString());
                }
            }, 60);
        }

        @Override
        public void maSubscribe(String key, Map<String, Object> filter, CommandCallback callback) {
            follows.incrementAndGet();
            later(() -> callback.onResult(true, map(), null));
        }

        /** As the host does: what a publish asks is added to what the plugin has published already. What is too much is not counted. */
        @Override
        public void publishCardData(String key, Map<String, Object> data) {
            int size = PlayHarness.size(data);
            for (Map.Entry<String, Map<String, Object>> entry : cards.entrySet()) {
                if (!entry.getKey().equals(key)) size += PlayHarness.size(entry.getValue());
            }
            if (size > cap) throw new IllegalArgumentException("Card data exceeds " + cap / 1024 + " KB");
            counted();
            cards.put(key, data);
        }

        @Override public void removeCardData(String key) { counted(); cards.remove(key); }
        @Override public void status(String message, boolean error) {}

        private void later(Runnable run) { later(run, 5); }

        private void later(Runnable run, long ms) {
            worker.schedule(run, ms, TimeUnit.MILLISECONDS);
        }

        private Object answer(String command, Map<String, Object> args) {
            if (command.equals("music/artists/library_items")) {
                // Two pages of artists. Every other one is German hip hop, a few of the others pop,
                // and the rest has no genre, as a library usually has it.
                int offset = ((Number) args.get("offset")).intValue();
                List<Object> out = new ArrayList<>();
                for (int i = offset; i < Math.min(offset + ((Number) args.get("limit")).intValue(), 60); i++) {
                    Object genres = i % 2 == 0 ? Arrays.asList(map("name", "German Hip Hop"))
                        : i < 10 ? Arrays.asList(map("name", "Pop"), map("name", "R&b")) : null;
                    Map<String, Object> artist = map("uri", "library://artist/" + i,
                                                     "name", artist(i),
                                                     "item_id", String.valueOf(i), "provider", "library");
                    if (genres != null) artist.put("metadata", map("genres", genres));
                    out.add(artist);
                }
                return out;
            }
            if (command.endsWith("library_items")) {
                // A page of what was asked for, by limit and offset, as Music Assistant serves it.
                libraryCalls.incrementAndGet();
                boolean albums = command.contains("albums");
                boolean books = command.contains("audiobooks");
                int count = albums ? ALBUMS : command.contains("playlists") ? PLAYLISTS : books ? AUDIOBOOKS : noRadios ? 0 : RADIOS;
                int limit = ((Number) args.get("limit")).intValue();
                int offset = ((Number) args.get("offset")).intValue();
                List<Object> out = new ArrayList<>();
                for (int i = offset; i < Math.min(offset + limit, count); i++) {
                    if (books) {
                        // An audiobook names its authors and who reads it. Its id is no album's.
                        out.add(map("uri", "library://audiobook/b" + i, "name", "Book " + i,
                                    "authors", Arrays.asList(map("name", artist(i))),
                                    "narrators", Arrays.asList(map("name", "Reader " + i % 3)),
                                    "item_id", "b" + i, "provider", "library", "duration", 600 + 37 * i));
                        continue;
                    }
                    if (!albums) {
                        out.add(command.contains("playlists")
                            ? map("uri", "library://playlist/" + i, "name", "Playlist " + i, "owner", i == 3 ? "Spotify" : "Nova",
                                  "item_id", String.valueOf(i), "provider", "library")
                            : map("uri", "library://radio/" + i, "name", "Radio " + i,
                                  "item_id", String.valueOf(i), "provider", "library"));
                        continue;
                    }
                    // Every other album has its covers on the server, behind the picture proxy.
                    // Some of the others have one on the internet, and the rest none at all.
                    List<Object> pictures = i % 2 == 0
                        ? Arrays.asList(map("type", "thumb", "path", "/data/thumbnails/" + i + "_600x600.jpg",
                                            "remotely_accessible", false, "proxy_id", "thumb" + i),
                                  map("type", "front", "path", "/data/thumbnails/" + i + "_front.jpg",
                                      "remotely_accessible", false, "proxy_id", "front" + i))
                        : i < 10
                        ? Arrays.asList(map("type", "front", "path", "https://i.scdn.co/image/" + i,
                                            "remotely_accessible", true, "proxy_id", null))
                        : Collections.emptyList();
                    // Only the first four albums name a genre of their own. The others get that of their artist.
                    Map<String, Object> metadata = new LinkedHashMap<>();
                    if (i < 4) metadata.put("genres", Arrays.asList(map("name", i % 2 == 0 ? "Rock" : "Jazz")));
                    metadata.put("images", pictures);
                    out.add(map("uri", "library://album/" + i, "name", "Album " + i,
                                "artists", Arrays.asList(map("name", artist(i))), "item_id", String.valueOf(i),
                                "provider", "library", "year", 1980 + i % 40, "date_added", "2026-01-01T00:00:00Z",
                                "metadata", metadata,
                                "provider_mappings", Arrays.asList(map("provider_domain", "library", "audio_format",
                                    map("content_type", "audio/flac", "bit_depth", 24, "sample_rate", 96000)))));
                }
                return out;
            }
            if (command.equals("music/audiobooks/get_audiobook")) {
                // A book as Music Assistant tells it: one item, and its chapters are places in it, in
                // seconds. The book the library keeps names chapters every other one; the others have
                // them only on the copy its provider keeps. Book 2 names none anywhere, and book 9
                // does not come.
                String id = String.valueOf(args.get("item_id"));
                if (id.endsWith("9")) throw new IllegalArgumentException("InvalidDataError: unknown item " + id);
                boolean copy = id.startsWith("v");
                int book = Integer.parseInt(id.substring(1));
                Map<String, Object> metadata = new LinkedHashMap<>();
                if (book != 2 && (copy || book % 2 == 0)) {
                    List<Object> chapters = new ArrayList<>();
                    double start = 0;
                    for (int k = 0; k < CHAPTERS; k++) {
                        double length = 300 + 37 * k;
                        chapters.add(map("position", k + 1, "name", "Chapter " + (k + 1), "start", start, "end", start + length));
                        start += length;
                    }
                    metadata.put("chapters", chapters);
                }
                return map("uri", "library://audiobook/b" + book, "name", "Book " + book, "item_id", id,
                        "provider", copy ? "filesystem_local" : "library", "duration", 2877, "metadata", metadata,
                        "provider_mappings", Arrays.asList(map("provider_domain", "filesystem_local",
                                "provider_instance", "filesystem_local", "item_id", "v" + book, "audio_format",
                                map("content_type", "audio/mpeg", "bit_rate", 48000))));
            }
            if (command.equals("music/albums/album_tracks") && String.valueOf(args.get("item_id")).startsWith("b")) {
                // Asked for tracks as it is, a book is not an album: that is refused. A book's id can be
                // an album's, which is why its chapters are never looked for there.
                throw new IllegalArgumentException("InvalidDataError: " + args.get("item_id") + " is not an album");
            }
            if (command.endsWith("_tracks")) {
                // An album has 600 tracks, a playlist 520 and a radio station 5. Albums and playlists
                // answer a page by limit and offset, as Music Assistant does; a radio station names its tracks whole.
                boolean radios = command.contains("radios");
                int count = radios ? 5 : command.contains("albums") ? TRACKS : PLAYLIST_TRACKS;
                int limit = args.get("limit") instanceof Number ? ((Number) args.get("limit")).intValue() : count;
                int offset = args.get("offset") instanceof Number ? ((Number) args.get("offset")).intValue() : 0;
                List<Object> out = new ArrayList<>();
                for (int i = offset + 1; i <= Math.min(offset + limit, count); i++) {
                    out.add(map("name", "Track " + i, "duration", 200 + i, "uri", "library://track/" + i,
                                "provider_mappings", Arrays.asList(
                                    map("provider_domain", "spotify--someone", "item_id", "sp" + i, "audio_format",
                                        map("content_type", "audio/mpeg", "bit_rate", 320000)),
                                    map("provider_domain", "local", "audio_format",
                                        map("content_type", "audio/flac", "bit_depth", 16, "sample_rate", 44100)))));
                }
                return out;
            }
            if (command.equals("player_queues/items")) {
                List<Object> out = new ArrayList<>();
                for (String uri : Arrays.asList("library://track/250", "library://track/1", "library://track/3")) {
                    out.add(map("uri", uri));
                }
                return out;
            }
            return map();
        }
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable problem) {
            failed++;
            System.out.println("FAILED  the run stopped: " + problem);
            for (StackTraceElement at : problem.getStackTrace()) System.out.println("        at " + at);
        }
        System.out.println(failed == 0 ? checks + " checks of the plugin passed" : failed + " of " + checks + " checks of the plugin failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    @SuppressWarnings("unchecked")
    private static void run() {
        host = new Fake();
        plugin = new MusicShelfPlugin();
        Map<String, Object> settings = map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30,
                                           "server", "http://192.168.1.10:8095/");
        plugin.start(host, settings);
        pause(700);
        List<Integer> order = sorted();

        // The library is read in pages. The shelf shows the first page of a kind, with a spine that
        // turns to the next at its end.
        List<Object> albums = row("albums");
        int per = inside(albums).size();
        check(albums.size() == per + 1 && Boolean.TRUE.equals(item(albums, per).get("more")),
              "the first page ends with the spine that turns to the next page: " + albums.size() + " spines");
        check(named(order, 0, per).equals(inside(albums)), "the page shows the albums in the order of the shelf");
        check("More albums".equals(item(albums, per).get("name")) && "shelf://more".equals(item(albums, per).get("uri"))
                  && "mdi:chevron-right".equals(item(albums, per).get("gi")) && "".equals(item(albums, per).get("sub")),
              "the spine that turns says what it does: " + item(albums, per));
        check(!item(albums, 0).containsKey("l") && !item(albums, 0).containsKey("da"),
              "what only the plugin keeps is not published: " + item(albums, 0).keySet());
        check(host.libraryCalls.get() == 6, "the library is read in six pages: three of albums, one of playlists, one of radio, one of audiobooks, got " + host.libraryCalls.get());
        check(host.maCalls.get(0).endsWith("music/albums/library_items {limit=200, offset=0, summary=false}")
                  && host.maCalls.get(3).endsWith("music/audiobooks/library_items {limit=200, offset=0}")
                  && host.maCalls.get(4).endsWith("music/albums/library_items {limit=200, offset=200, summary=false}")
                  && host.maCalls.get(5).endsWith("music/albums/library_items {limit=200, offset=400, summary=false}"),
              "each page is asked for by limit and offset: " + join(host.maCalls.subList(0, 6)));
        Map<String, Object> first = item(albums, 0);
        check("Artist 0".equals(first.get("sub")), "the first album is by Artist 0, got " + first.get("sub"));
        check(Arrays.asList("#8CCBFF").equals(first.get("sv")), "the services of a spine: " + first.get("sv"));
        check(Integer.valueOf(1).equals(library().get("window")) && Integer.valueOf(0).equals(library().get("start")),
              "the shelf is whole once loaded");
        check("ABCDEFGHIJKLMNOPQRSTUVWXYZ".equals(library().get("letters")), "the letters: " + library().get("letters"));
        check(row("playlists").isEmpty() && row("radios").isEmpty(), "only the page of the row that shows is published");
        // What a card on a native dashboard cannot read from the settings comes with the library.
        check("media_player.kitchen".equals(library().get("player")) && Boolean.FALSE.equals(library().get("debug")),
              "the library names the player and the readings setting for a card: " + library().get("player") + ", " + library().get("debug"));
        // The covers: the server's picture proxy first, then a picture on the internet, else nothing.
        check("http://192.168.1.10:8095/imageproxy/front0?size=512&fmt=jpg".equals(first.get("img")),
              "a cover comes from the picture proxy: " + first.get("img"));
        check("https://i.scdn.co/image/1".equals(item(albums, place(albums, "Album 1")).get("img")),
              "a cover on the internet: " + item(albums, place(albums, "Album 1")).get("img"));
        check(item(albums, place(albums, "Album 27")).get("img") == null,
              "an album without a picture has no cover: " + item(albums, place(albums, "Album 27")).get("img"));
        Object guitar = null;
        for (Object album : albums) {
            if ("Artist 0".equals(((Map<String, Object>) album).get("sub"))) guitar = ((Map<String, Object>) album).get("gi");
        }
        check("mdi:guitar-electric".equals(guitar), "a rock album carries the guitar: " + guitar);
        // The albums without a genre of their own carry that of their artist.
        check("mdi:music-note".equals(item(albums, place(albums, "Album 5")).get("gi")),
              "an album by a pop artist carries the note: " + item(albums, place(albums, "Album 5")).get("gi"));
        check("mdi:microphone-variant".equals(item(albums, place(albums, "Album 30")).get("gi")),
              "an album by a hip hop artist carries the microphone: " + item(albums, place(albums, "Album 30")).get("gi"));
        check("mdi:album".equals(item(albums, place(albums, "Album 27")).get("gi")),
              "an album by an artist without a genre keeps the album: " + item(albums, place(albums, "Album 27")).get("gi"));

        // The user comes to the view.
        plugin.onEvent("ks.navigation.view", map("view", "plugin_view", "id", "music-shelf/shelf"));
        pause(100);

        // A letter jump: the first few spines, then the rest of the page. Past the first page, the
        // page begins with the spine that turns back, and the row starts past it.
        ask("open", "albums", "C");
        check("C".equals(library().get("letter")) && Integer.valueOf(0).equals(library().get("window")), "a jump starts narrow");
        int start = (Integer) library().get("start");
        albums = row("albums");
        int at = 0;
        while (at < order.size() && !artist(order.get(at)).startsWith("C")) at++;
        check(start == 1 && Boolean.TRUE.equals(item(albums, 0).get("back")) && artist(order.get(at)).equals(item(albums, start).get("sub")),
              "a jump past the first page: the spine that turns back, then the first artist under C: " + start + ", " + item(albums, start).get("sub"));
        pause(600);
        check(Integer.valueOf(1).equals(library().get("window")), "the rest of the page follows");
        int shown = Math.min(per, ALBUMS - at);
        List<Object> jumped = inside(albums);
        check(named(order, at, at + shown).equals(jumped), "the page from a letter holds the items from there on");
        check(albums.size() == shown + 2 && Boolean.TRUE.equals(item(albums, albums.size() - 1).get("more")),
              "with a spine that turns at each end: " + albums.size() + " spines");
        ask("open", "albums", "C");
        check("".equals(library().get("letter")) && Integer.valueOf(0).equals(library().get("start")),
              "tapping the letter again shows the page from its start");
        pause(500);
        check(Boolean.TRUE.equals(item(row("albums"), 0).get("back")), "which is the spine that turns back: " + item(row("albums"), 0));
        ask("open", "albums", "z");
        check("Z".equals(library().get("letter")), "a lower case letter works too");
        pause(600);
        int zAt = 0;
        while (zAt < order.size() && !artist(order.get(zAt)).startsWith("Z")) zAt++;
        check(named(order, zAt, ALBUMS).equals(inside(row("albums"))) && Boolean.TRUE.equals(item(row("albums"), 0).get("back")),
              "the page under the last letter begins with the spine that turns back and runs to the end of the library: "
              + row("albums").size() + " spines");
        ask("open", "albums", "more");
        pause(600);
        check(named(order, zAt, ALBUMS).equals(inside(row("albums"))),
              "the spine that turns forward does nothing on the last page");

        // The pages of a row: forward from the start, and back again.
        ask("open", "albums");
        pause(600);
        albums = row("albums");
        List<Object> page1 = inside(albums);
        check(named(order, 0, per).equals(page1) && !turns(item(albums, 0)) && turns(item(albums, albums.size() - 1)),
              "the row shows its first page: a spine that turns at its end only, got " + albums.size() + " spines");
        ask("open", "albums", "back");
        pause(300);
        check(page1.equals(inside(row("albums"))), "the spine that turns back does nothing on the first page");
        ask("open", "albums", "more");
        pause(600);
        List<Object> page2 = row("albums");
        check(named(order, per, Math.min(2 * per, ALBUMS)).equals(inside(page2)) && Boolean.TRUE.equals(item(page2, 0).get("back"))
                  && Boolean.TRUE.equals(item(page2, page2.size() - 1).get("more")),
              "the next page begins with the spine that turns back and ends with the one that turns forward: " + page2.size() + " spines");
        check(Integer.valueOf(1).equals(library().get("window")) && Integer.valueOf(0).equals(library().get("start")),
              "and shows it: the row starts at its left");
        ask("open", "albums", "back");
        pause(600);
        check(named(order, 0, per).equals(inside(row("albums"))), "back shows the page that was shown before");
        ask("open", "albums", "more");
        pause(600);
        ask("open", "albums", "more");
        pause(600);
        check(named(order, 2 * per, 3 * per).equals(inside(row("albums"))), "the third page holds as many again: " + inside(row("albums")).size());
        ask("open", "albums", "more");
        pause(600);
        check(named(order, 3 * per, ALBUMS).equals(inside(row("albums"))) && Boolean.TRUE.equals(item(row("albums"), 0).get("back"))
                  && !turns(item(row("albums"), row("albums").size() - 1)),
              "the last page holds the rest, with a spine that turns back only: " + row("albums").size() + " spines");
        ask("open", "albums", "more");
        pause(300);
        check(named(order, 3 * per, ALBUMS).equals(inside(row("albums"))), "the spine that turns forward does nothing on the last page");
        ask("open", "albums", "back");
        pause(600);
        ask("open", "albums", "back");
        pause(600);
        check(named(order, per, 2 * per).equals(inside(row("albums"))), "and back is the page between");
        ask("open", "albums", "back");
        pause(600);
        check(named(order, 0, per).equals(inside(row("albums"))), "and back again the first");

        // Another row shows its own page.
        ask("open", "radios");
        pause(600);
        check("radios".equals(library().get("tab")) && "Radio 0".equals(item(row("radios"), 0).get("name")) && row("radios").size() == RADIOS
                  && row("albums").isEmpty(),
              "the radio row shows its three stations alone");
        ask("open", "playlists");
        pause(600);
        check(row("playlists").size() == PLAYLISTS && "Playlist 0".equals(item(row("playlists"), 0).get("name")),
              "the playlist row shows its 46 playlists");
        // A radio station names its tracks whole: Music Assistant's command for them takes no page.
        ask("open", "radios");
        pause(1100);
        ask("open", "radios", "1");
        pause(500);
        check("Radio 1".equals(album().get("name")) && ((List<?>) album().get("tracks")).size() == 5,
              "Radio 1 is out with its five tracks: " + album());
        check(host.maCalls.get(host.maCalls.size() - 1).endsWith("music/radios/radio_tracks {item_id=1, provider_instance_id_or_domain=library}"),
              "asked for whole, without limit and offset: " + host.maCalls.get(host.maCalls.size() - 1));
        plugin.execute("close", map());

        // An album comes out of the page it is on. The spine said how tall the shelf is. Another
        // row than the one that shows may be named, as a gesture does: it shows from its start.
        int five = order.indexOf(5);
        ask("open", "albums", String.valueOf(five), "272");
        pause(50);
        check(album() != null && "Album 5".equals(album().get("name")) && Integer.valueOf(five).equals(album().get("i")),
              "an album of another row comes out of that row's first page: " + album());
        pause(400);
        check(album() != null && !album().containsKey("opening") && Long.valueOf(272).equals(album().get("h")),
              "Album 5 is out and its cover unfolds: " + album());
        // An album plays at once when it comes out, as a cassette does: the whole album from its start.
        check(host.services.contains("play_media {media_content_id=library://album/5, media_content_type=music}"),
              "an album that comes out plays at once, got " + host.services);
        check(Boolean.TRUE.equals(album().get("plays")), "and the view is told that it plays: " + album().get("plays"));
        List<Object> tracks = (List<Object>) album().get("tracks");
        check(Boolean.FALSE.equals(album().get("loading")) && tracks.size() == 100 && inside(tracks).size() == 99,
              "of 600 tracks the first page shows 99 and the line that turns forward: " + tracks.size());
        check(Boolean.TRUE.equals(item(tracks, 99).get("more")) && "More tracks".equals(item(tracks, 99).get("title"))
                  && "shelf://more".equals(item(tracks, 99).get("uri")),
              "the last line turns to the next page: " + item(tracks, 99));
        check(((String) album().get("meta")).contains("600 tracks"), "the item counts all its tracks: " + album().get("meta"));
        check(host.maCalls.stream().anyMatch(call -> call.endsWith("music/albums/album_tracks {item_id=5, provider_instance_id_or_domain=library, limit=500}"))
                  && host.maCalls.stream().anyMatch(call -> call.endsWith("music/albums/album_tracks {item_id=5, provider_instance_id_or_domain=library, limit=500, offset=500}")),
              "the tracks are read in pages of 500, by limit and offset: " + join(host.maCalls.subList(host.maCalls.size() - 3, host.maCalls.size())));
        check("Spotify · Local files".equals(album().get("badge")), "the badge: " + album().get("badge"));
        check("FLAC 16/44".equals(album().get("q")), "the quality: " + album().get("q"));
        check(((List<?>) album().get("sv")).size() == 2, "the colors: " + album().get("sv"));

        // The pages of the track list: 99 tracks on the first, 98 on the pages between, each page
        // with a line that turns at each end where another page is.
        // Opening the item took six changes in half a second; the host takes ten a second.
        pause(1100);
        ask("press", "more");
        tracks = (List<Object>) album().get("tracks");
        check(Boolean.TRUE.equals(album().get("short")) && Boolean.TRUE.equals(item(tracks, 0).get("back"))
                  && "Previous tracks".equals(item(tracks, 0).get("title")),
              "the next page begins with the line that turns back, and stands short until it is drawn: " + item(tracks, 0));
        check(between(100, 197).equals(inside(tracks)) && tracks.size() == 100 && turns(item(tracks, 99)),
              "it holds the next 98 tracks and a line that turns forward");
        pause(700);
        check(!album().containsKey("short"), "then the whole page stands");
        ask("press", "back");
        pause(700);
        check(Integer.valueOf(1).equals(item((List<?>) album().get("tracks"), 0).get("n")), "back is the first page again");
        for (int page = 2; page <= 7; page++) {
            ask("press", "more");
            pause(700);
        }
        tracks = (List<Object>) album().get("tracks");
        check(between(595, TRACKS).equals(inside(tracks)) && turns(item(tracks, 0)) && !turns(item(tracks, tracks.size() - 1)),
              "the last page holds the rest, and no line that turns forward: " + tracks.size() + " lines");
        ask("press", "more");
        pause(300);
        check(Integer.valueOf(595).equals(item((List<?>) album().get("tracks"), 1).get("n")), "the line that turns forward does nothing on the last page");
        ask("press", "back");
        pause(700);
        check(between(496, 593).equals(inside((List<?>) album().get("tracks"))), "back from the last page is the page before it");
        for (int page = 0; page < 5; page++) {
            ask("press", "back");
            pause(700);
        }
        tracks = (List<Object>) album().get("tracks");
        check(Integer.valueOf(1).equals(item(tracks, 0).get("n")) && !turns(item(tracks, 0)) && turns(item(tracks, 99)),
              "and back five times more is the first page, without a line that turns back: " + item(tracks, 0));
        ask("press", "back");
        pause(300);
        check(Integer.valueOf(1).equals(item((List<?>) album().get("tracks"), 0).get("n")), "the line that turns back does nothing on the first page");

        // Play from a track of a page that is not shown: Music Assistant starts the album there, on
        // the player's queue.
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_title", "Old", "media_album_name", "Other"));
        ask("press", "track", "150");
        pause(1300);
        String started = host.maCalls.get(host.maCalls.size() - 2);
        check(started.contains("player_queues/play_media {queue_id=RINCON_1, media=library://album/5, start_item=library://track/150, option=replace}"),
              "play_media at the track: " + started);
        String read = host.maCalls.get(host.maCalls.size() - 1);
        check(read.startsWith("player_queues/items"), "the queue is read after a start: " + read);
        List<Object> queued = (List<Object>) album().get("qorder");
        check(Arrays.asList(250, 1, 3).equals(of((List<Map<String, Object>>) (List<?>) queued, "n"))
                  && Arrays.asList(1, 2, 3).equals(of((List<Map<String, Object>>) (List<?>) queued, "ord")),
              "the item carries its tracks in the order of the queue, each with its place: " + queued);

        // Hold a track: the view asks, the answer adds it.
        ask("press", "hold", "240");
        pause(60);
        check(Integer.valueOf(240).equals(album().get("ask")), "holding a track of another page asks about it");
        ask("press", "cancel");
        pause(60);
        check(!album().containsKey("ask"), "cancel dismisses the question");
        ask("press", "hold", "5");
        pause(60);
        ask("press", "playnext", "5");
        pause(60);
        check(host.maCalls.get(host.maCalls.size() - 1).endsWith("media=library://track/5, option=next}"),
              "play next: " + host.maCalls.get(host.maCalls.size() - 1));
        ask("press", "append", "6");
        pause(60);
        check(host.maCalls.get(host.maCalls.size() - 1).endsWith("media=library://track/6, option=add}"),
              "add to the end: " + host.maCalls.get(host.maCalls.size() - 1));

        // The play button.
        host.services.clear();
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 5"));
        plugin.execute("pause", map());
        pause(100);
        check(host.services.contains("media_pause {}"), "this album plays: pause, got " + host.services);
        host.services.clear();
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 5"));
        plugin.execute("pause", map());
        pause(100);
        check(host.services.contains("media_play {}"), "this album is paused: play, got " + host.services);
        host.services.clear();
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Something else"));
        plugin.execute("pause", map());
        pause(100);
        check(host.services.contains("play_media {media_content_id=library://album/5, media_content_type=music}"),
              "another album is paused: start this one, got " + host.services);
        host.services.clear();
        ask("press", "next");
        pause(100);
        check(host.services.isEmpty(), "next does nothing while another album plays");
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 5"));
        ask("press", "next");
        pause(100);
        check(host.services.contains("media_next_track {}"), "next skips within the album");

        // Volume, seeking, mute and shuffle.
        host.services.clear();
        ask("press", "volume", "55");
        ask("press", "volume", "400");
        ask("press", "volume", "loud");
        ask("press", "seek", "83.9");
        ask("press", "mute");
        ask("press", "shuffle");
        pause(200);
        check(host.services.contains("volume_set {volume_level=0.55}"), "volume 55, got " + host.services);
        check(host.services.contains("volume_set {volume_level=1.0}"), "volume 400 is 1");
        check(host.services.contains("media_seek {seek_position=83.0}"), "seek 83.9 goes to 83");
        check(host.services.contains("volume_mute {is_volume_muted=true}"), "mute");
        check(host.maCalls.get(host.maCalls.size() - 1).contains("player_queues/shuffle {queue_id=RINCON_1, shuffle_enabled=true}"),
              "shuffle on the queue: " + host.maCalls.get(host.maCalls.size() - 1));

        // Stop & shelve.
        host.services.clear();
        plugin.execute("stop", map());
        pause(100);
        check(!host.cards.containsKey("album"), "stop puts the album back");
        check(host.services.contains("media_stop {}"), "and stops it, got " + host.services);
        host.services.clear();

        // The host takes 64 KB for everything together. Where the page and the item that is out are
        // more, the page stands shorter, and is whole again once the item is back.
        ask("open", "albums");
        pause(600);
        int whole = size(library());
        int at27 = place(row("albums"), "Album 27");
        ask("open", "albums", String.valueOf(at27), "272");
        pause(500);
        int one = size(album());
        check(one < whole, "the item is smaller than the page: " + one + " against " + whole);
        ask("open");
        pause(150);
        host.cap = whole + one / 2;
        ask("open", "albums", String.valueOf(at27), "272");
        pause(500);
        check(album() != null && album().get("tracks") != null && !host.logs.stream().anyMatch(line -> line.contains("does not fit")),
              "the item shows where the host takes less than the page and the item together: " + album());
        check(row("albums").size() <= 101 && size(library()) + size(album()) <= host.cap && Integer.valueOf(at27).equals(album().get("i")),
              "so the page stood shorter, with the item still on it: " + row("albums").size() + " spines");
        ask("open");
        pause(150);
        check(row("albums").size() == per + 1, "and is whole again once the item is back: " + row("albums").size() + " spines");
        host.cap = 65536;

        // A letter jump while an album is out puts it back first. The host's changes of the last
        // second are spent by now, so the shelf is shown from its start first.
        ask("open", "albums");
        pause(1100);
        ask("open", "albums", String.valueOf(place(row("albums"), "Album 3")), "290");
        check(host.cards.containsKey("album") && Long.valueOf(290).equals(album().get("h")),
              "another album comes out with the shelf's height: " + album());
        ask("open", "albums", "B");
        check(!host.cards.containsKey("album"), "a jump puts the item back");
        check("B".equals(library().get("letter")), "and starts the row under B: " + library().get("letter"));
        pause(600);
        // Without a letter on, a refresh shows the first page again.
        ask("open", "albums");
        pause(1100);

        // Without the server's address only covers on the internet can be loaded.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30, "server", ""));
        ask("press", "refresh");
        pause(700);
        albums = row("albums");
        check(named(order, 0, per).equals(inside(albums)), "a refresh shows the first page again");
        check(item(albums, 0).get("img") == null,
              "without the address a cover on the server is not loaded, got " + item(albums, 0).get("img"));
        check("https://i.scdn.co/image/1".equals(item(albums, place(albums, "Album 1")).get("img")),
              "one on the internet still is: " + item(albums, place(albums, "Album 1")).get("img"));
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30,
                             "server", "http://192.168.1.10:8095/"));
        ask("press", "refresh");
        pause(700);
        albums = row("albums");
        check("http://192.168.1.10:8095/imageproxy/front0?size=512&fmt=jpg".equals(item(albums, 0).get("img")),
              "with the address the proxy serves it again, got " + item(albums, 0).get("img"));

        // Without the address the plugin reads it off the player's entity: Home Assistant shows the
        // player's picture from Music Assistant's picture proxy, whose address names the server.
        host.entity = map("state", "idle", "attributes",
                          map("entity_picture", "http://192.168.1.10:8095/imageproxy/front9?size=512&fmt=jpg"));
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30, "server", ""));
        pause(1000);
        albums = row("albums");
        check("http://192.168.1.10:8095/imageproxy/front0?size=512&fmt=jpg".equals(item(albums, 0).get("img")),
              "the address is read off the player's entity, got " + item(albums, 0).get("img"));
        // What the user set wins over what was found.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30,
                             "server", "http://192.168.1.99:8095/"));
        pause(1000);
        albums = row("albums");
        check("http://192.168.1.99:8095/imageproxy/front0?size=512&fmt=jpg".equals(item(albums, 0).get("img")),
              "an address that is set wins, got " + item(albums, 0).get("img"));
        // A picture from somewhere else names no server.
        host.entity = map("state", "idle", "attributes", map("entity_picture", "https://example.com/picture.png"));
        plugin.configure(map("player", "media_player.hall", "order", "Artist", "closeAfter", 30, "server", ""));
        pause(1000);
        albums = row("albums");
        check(item(albums, 0).get("img") == null,
              "a picture from somewhere else names no server, got " + item(albums, 0).get("img"));

        // The look comes with the library, and changes at once when the user chooses another.
        check("Dark".equals(library().get("look")),
              "the look is published, got " + library().get("look"));
        plugin.configure(map("player", "media_player.hall", "order", "Artist", "closeAfter", 30,
                             "look", "Light"));
        check("Light".equals(library().get("look")),
              "another look is published at once, got " + library().get("look"));

        host.services.clear();
        ask("open", "playlists", "p");
        pause(600);
        List<?> playlists = row("playlists");
        check("playlists".equals(library().get("tab")) && "P".equals(library().get("letter")),
              "open with a row and a letter starts that row under the letter: " + library().get("tab")
              + ", " + library().get("letter"));
        pause(600);
        ask("open", "playlists", String.valueOf(place(playlists, "Playlist 2")));
        pause(400);
        check("Playlist 2".equals(album().get("name")), "Playlist 2 is out");
        check(((String) album().get("meta")).contains("520 tracks") && inside((List<?>) album().get("tracks")).size() == 99,
              "with its 520 tracks, read in two pages and shown a page at a time: " + album().get("meta"));
        // A playlist that comes out is a cassette, and it plays at once.
        check(host.services.contains("play_media {media_content_id=library://playlist/2, media_content_type=music}"),
              "a cassette that comes out plays at once, got " + host.services);
        check(((Number) album().get("length")).longValue() == 239460L,
              "the cassette says how long its tape is: " + album().get("length"));
        host.services.clear();
        plugin.execute("stop", map());
        pause(100);
        check(host.services.isEmpty(), "stop on a playlist nobody plays stops nothing, got " + host.services);

        // The tape stands where the playlist is: the tracks before the one that plays, as the queue orders them.
        // A cassette that plays already is left alone.
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_playlist", "Playlist 3",
                "media_content_id", "library://track/1"));
        ask("open", "playlists", String.valueOf(place(playlists, "Playlist 3")));
        pause(1500);
        check(host.services.isEmpty(), "a cassette that plays already is left alone, got " + host.services);
        check(Boolean.TRUE.equals(album().get("official")) && !row("playlists").get(place(playlists, "Playlist 2")).toString().contains("official"),
              "a playlist a service made is told apart from a person's, got " + album().get("official"));
        check(((Number) album().get("before")).longValue() == 450L,
              "the tape stands behind the first track of the queue, got " + album().get("before"));
        // Not every Music Assistant names the playlist in the player's entity, and the entity names a
        // track by the id its provider gives it, with the instance of that provider. The track says it then.
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1",
                "media_album_name", "Chillhop Essentials", "media_content_id", "spotify--CVoeqSu6://track/sp3"));
        ask("open", "playlists", String.valueOf(place(playlists, "Playlist 4")));
        pause(1500);
        check(host.services.isEmpty(), "a cassette whose track plays is left alone, got " + host.services);
        check(Boolean.TRUE.equals(album().get("plays")) && ((Number) album().get("before")).longValue() == 651L,
              "the view is told that the playlist plays, and the tape stands behind two tracks of the queue: "
              + album().get("plays") + ", " + album().get("before"));
        // SHELF stops what plays of the playlist, which only its track tells.
        host.services.clear();
        plugin.execute("stop", map());
        pause(150);
        check(host.services.contains("media_stop {}") && !host.cards.containsKey("album"),
              "stop on a cassette that plays by its track stops it and puts it back, got " + host.services);
        host.services.clear();
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1",
                "media_album_name", "Another Album", "media_content_id", "library://track/9000"));
        ask("open", "playlists", String.valueOf(place(playlists, "Playlist 5")));
        pause(1500);
        check(host.services.contains("play_media {media_content_id=library://playlist/5, media_content_type=music}"),
              "a cassette whose playlist does not play is started, got " + host.services);
        host.services.clear();
        plugin.execute("close", map());

        // An item nobody plays goes back by itself: a radio station, which plays only when one of its
        // tracks is tapped. An album plays as soon as it comes out, and one that plays stays out.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 1));
        ask("open", "radios");
        pause(600);
        host.entity = map("state", "idle", "attributes", map());
        host.services.clear();
        ask("open", "radios", String.valueOf(place(row("radios"), "Radio 2")));
        pause(300);
        check(host.cards.containsKey("album") && "Radio 2".equals(album().get("name")), "Radio 2 is out of the radio row");
        check(host.services.isEmpty(), "a radio station that comes out does not play, got " + host.services);
        pause(1500);
        check(!host.cards.containsKey("album"), "and goes back after a second without a touch");
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 4"));
        ask("open", "albums");
        pause(600);
        host.services.clear();
        ask("open", "albums", String.valueOf(place(row("albums"), "Album 4")));
        pause(1500);
        check(host.cards.containsKey("album"), "the album that plays stays out");
        check(host.services.isEmpty(), "an album that plays already is left alone, got " + host.services);
        host.entity = map("state", "idle", "attributes", map());
        pause(1500);
        check(host.cards.containsKey("album"), "and stays out after the player stopped it");
        plugin.execute("close", map());
        check(!host.cards.containsKey("album"), "close puts it back");
        ask("open", "albums", String.valueOf(place(row("albums"), "Album 1")));
        check(host.cards.containsKey("album"), "Album 1 is out again");
        plugin.execute("open", map());
        check(!host.cards.containsKey("album"), "open alone puts it back");

        // Away from the view a gesture still works.
        plugin.onEvent("ks.navigation.view", map("view", "compass", "id", "home"));
        ask("open", "albums", String.valueOf(place(row("albums"), "Album 1")));
        pause(300);
        check(host.cards.containsKey("album"), "a gesture opens an album while the view is away");

        // A card on a native dashboard has no view of its own. While one shows, the library is followed too.
        check(host.follows.get() == 1 && host.ends.get() == 1,
              "the view followed the library once and ended it once, got " + host.follows.get() + " and " + host.ends.get());
        host.cardShown = 1;
        plugin.onEvent("ks.dashboard.cards", map("time", 1L));
        pause(150);
        check(host.follows.get() == 2, "a card that shows follows the library: " + host.follows.get());
        host.cardShown = 0;
        plugin.onEvent("ks.dashboard.cards", map("time", 2L));
        pause(150);
        check(host.ends.get() == 2, "and ends the follow when it hides: " + host.ends.get());
        // A change the host refused for the moment is tried again; what was given up on is in the log for good.
        check(host.logs.stream().noneMatch(line -> line.contains("does not fit") || line.contains("too large")),
              "nothing was given up on with the host: " + join(host.logs));

        // The switch of the rows names the rows that have content alone, each with its label. Where it
        // is too wide for the screen, the view shows one row and a list of the others: that list
        // closes by choosing a row, and by itself.
        check(Arrays.asList(Arrays.asList("albums", "ALBUMS"), Arrays.asList("playlists", "PLAYLISTS"),
                            Arrays.asList("radios", "RADIO"), Arrays.asList("audiobooks", "AUDIOBOOKS")).equals(library().get("rows"))
                  && Integer.valueOf(10).equals(library().get("rowsLong")),
              "the switch names the four rows that have content, and the longest of their names: "
              + library().get("rows") + ", " + library().get("rowsLong"));
        ask("open", "radios");
        pause(1100);
        ask("press", "rows");
        check(Boolean.TRUE.equals(library().get("menu")), "the list of the rows opens");
        ask("press", "rows");
        check(Boolean.FALSE.equals(library().get("menu")), "and closes again");
        pause(1100);
        ask("press", "rows");
        ask("open", "playlists");
        pause(600);
        check(Boolean.FALSE.equals(library().get("menu")) && "playlists".equals(library().get("tab")),
              "choosing a row closes the list: " + library().get("menu"));
        pause(600);
        ask("press", "rows");
        pause(8500);
        check(Boolean.FALSE.equals(library().get("menu")), "and it closes by itself after a while");
        // A row that loses its items while it shows does not show any longer: the first with content does.
        // A gesture may still show the empty row, and the switch names it then.
        ask("open", "radios");
        pause(1100);
        host.noRadios = true;
        ask("press", "refresh");
        pause(1200);
        check("albums".equals(library().get("tab"))
                  && Arrays.asList(Arrays.asList("albums", "ALBUMS"), Arrays.asList("playlists", "PLAYLISTS"),
                                   Arrays.asList("audiobooks", "AUDIOBOOKS")).equals(library().get("rows")),
              "a row without items is not on the switch, and the first with items shows: " + library().get("tab")
              + ", " + library().get("rows"));
        ask("open", "radios");
        pause(1100);
        check("radios".equals(library().get("tab")) && row("radios").isEmpty()
                  && Arrays.asList(Arrays.asList("albums", "ALBUMS"), Arrays.asList("playlists", "PLAYLISTS"),
                                   Arrays.asList("radios", "RADIO"), Arrays.asList("audiobooks", "AUDIOBOOKS"))
                      .equals(library().get("rows")),
              "a gesture shows the empty row, and the switch names it: " + library().get("rows"));
        host.noRadios = false;
        ask("press", "refresh");
        pause(1200);
        check("radios".equals(library().get("tab")) && row("radios").size() == RADIOS,
              "the row stays once its items are back: " + library().get("tab"));

        // Kiosk Satellite takes 512 KB for an answer. A playlist whose tracks are more in a page is asked
        // for again in shorter pages, down to what the host takes; the next item starts with the long page.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30, "look", "Light", "server", ""));
        ask("open", "playlists");
        pause(1100);
        host.heavy = true;
        int calls = host.maCalls.size();
        ask("open", "playlists", String.valueOf(place(row("playlists"), "Playlist 2")));
        pause(2500);
        List<String> asked = new ArrayList<>(host.maCalls.subList(calls, host.maCalls.size()));
        int shortPages = 0;
        for (String call : asked) if (call.contains("playlist_tracks {item_id=2,") && call.contains("limit=125")) shortPages++;
        check(album().get("trouble") == null && ((String) album().get("meta")).contains("520 tracks")
                  && asked.contains("music/playlists/playlist_tracks {item_id=2, provider_instance_id_or_domain=library, limit=500}")
                  && asked.contains("music/playlists/playlist_tracks {item_id=2, provider_instance_id_or_domain=library, limit=250}")
                  && shortPages == 5
                  && asked.contains("music/playlists/playlist_tracks {item_id=2, provider_instance_id_or_domain=library, limit=125, offset=500}"),
              "a page too large for the host is halved until it is taken, and the item is read in those pages: " + asked);
        check(inside((List<?>) album().get("tracks")).size() == 99, "the list shows a page of its tracks");
        host.heavy = false;
        calls = host.maCalls.size();
        ask("open", "playlists", String.valueOf(place(row("playlists"), "Playlist 3")));
        pause(1500);
        check(host.maCalls.get(calls).endsWith("music/playlists/playlist_tracks {item_id=3, provider_instance_id_or_domain=library, limit=500}"),
              "the next item is asked for in the long page again: " + host.maCalls.get(calls));
        plugin.execute("close", map());

        // A track of a playlist may play under an id the list does not know it by, as another copy of it
        // does. Its title and its length say it then, and the cassette that plays is left alone.
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_title", "  track 3 ",
                "media_duration", 203, "media_content_id", "spotify--someone-else://track/xyz"));
        host.services.clear();
        ask("open", "playlists", String.valueOf(place(row("playlists"), "Playlist 1")));
        pause(1500);
        check(host.services.isEmpty() && Boolean.TRUE.equals(album().get("plays")),
              "a cassette whose track plays under another id is left alone: " + host.services);
        plugin.execute("close", map());

        // Where the player cannot be read, an item that comes out is started all the same, and stop
        // stops it: that is what was asked for.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 1, "look", "Light", "server", ""));
        host.entity = map("state", "idle", "attributes", map());
        ask("open", "albums");
        pause(1100);
        host.services.clear();
        host.noEntity = true;
        ask("open", "albums", String.valueOf(place(row("albums"), "Album 3")));
        pause(1600);
        check(host.cards.containsKey("album") && host.services.contains("play_media {media_content_id=library://album/3, media_content_type=music}"),
              "an album that comes out is started where the player cannot be read, and stays out: " + host.services);
        plugin.execute("stop", map());
        pause(300);
        check(!host.cards.containsKey("album") && host.services.contains("media_stop {}"),
              "stop puts it back and stops it, though the player cannot be read: " + host.services);
        host.noEntity = false;
        pause(1100);
        ask("open", "playlists");
        pause(1100);
        ask("open", "playlists", String.valueOf(place(row("playlists"), "Playlist 3")));
        pause(1500);
        host.noEntity = true;
        host.services.clear();
        plugin.execute("stop", map());
        pause(300);
        check(host.services.contains("media_stop {}") && !host.cards.containsKey("album"),
              "stop on an item that was started from here stops it where the player cannot be read: " + host.services);
        host.noEntity = false;

        // An item that was started from here stays out, also once the player plays something else. Stop
        // then stops nothing, as that is not the item.
        host.entity = map("state", "idle", "attributes", map());
        ask("open", "playlists", String.valueOf(place(row("playlists"), "Playlist 4")));
        pause(700);
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1",
                "media_album_name", "Another Album", "media_content_id", "library://track/9000"));
        pause(2500);
        check(host.cards.containsKey("album"), "the item that was started from here stays out while the player plays something else");
        host.services.clear();
        plugin.execute("stop", map());
        pause(300);
        check(!host.cards.containsKey("album") && !host.services.contains("media_stop {}"),
              "stop on an item the player no longer plays stops nothing: " + host.services);
        host.entity = map("state", "idle", "attributes", map());

        // Audiobooks are a row of their own. A book names its author and who reads it. Its chapters
        // are places in the book, which the book carries itself: the one the library keeps, or else
        // the copy its provider keeps.
        ask("open", "audiobooks");
        pause(600);
        check("audiobooks".equals(library().get("tab")) && row("audiobooks").size() == AUDIOBOOKS
                  && "Book 0".equals(item(row("audiobooks"), 0).get("name")) && "Artist 0".equals(item(row("audiobooks"), 0).get("sub"))
                  && "Reader 0".equals(item(row("audiobooks"), 0).get("nar"))
                  && "mdi:book-open-variant".equals(item(row("audiobooks"), 0).get("gi")),
              "the audiobook row shows its books with their author and who reads them: " + item(row("audiobooks"), 0));
        // No two books are as wide or as tall: each says both, and where it starts in the row.
        boolean sizes = true;
        {
            double starts = 0;
            for (Object spine : row("audiobooks")) {
                double w = ((Number) ((Map<?, ?>) spine).get("w")).doubleValue();
                double hf = ((Number) ((Map<?, ?>) spine).get("hf")).doubleValue();
                sizes &= w >= 0.85 && w <= 1.95 && hf >= 0.8 && hf <= 1.0
                    && Math.abs(((Number) ((Map<?, ?>) spine).get("at")).doubleValue() - starts) < 0.001;
                starts += w + 0.1;
            }
            sizes &= starts > 12;
        }
        check(sizes, "every book says how wide and how tall it is, and where it starts");
        host.entity = map("state", "idle", "attributes", map("active_queue", "RINCON_1"));
        calls = host.maCalls.size();
        host.services.clear();
        ask("open", "audiobooks", String.valueOf(place(row("audiobooks"), "Book 5")));
        pause(1500);
        asked = new ArrayList<>(host.maCalls.subList(calls, host.maCalls.size()));
        List<?> chapters = (List<?>) album().get("tracks");
        check("Book 5".equals(album().get("name")) && "7 chapters \u00b7 48 min \u00b7 Reader 2".equals(album().get("meta"))
                  && chapters.size() == CHAPTERS && "Chapter 1".equals(item(chapters, 0).get("title"))
                  && "5:00".equals(item(chapters, 0).get("dur")) && Double.valueOf(0.0).equals(item(chapters, 0).get("at"))
                  && Double.valueOf(637.0).equals(item(chapters, 2).get("at")) && Double.valueOf(1011.0).equals(item(chapters, 2).get("end"))
                  && !item(chapters, 2).containsKey("uri") && album().get("sv") instanceof List,
              "a book that comes out lists its chapters with where each begins and ends in the book: " + album().get("meta")
                  + " " + item(chapters, 2));
        check(asked.contains("music/audiobooks/get_audiobook {item_id=b5, provider_instance_id_or_domain=library}")
                  && asked.contains("music/audiobooks/get_audiobook {item_id=v5, provider_instance_id_or_domain=filesystem_local}")
                  && asked.stream().noneMatch(call -> call.contains("_tracks")),
              "the book as the library keeps it names no chapters, so the copy its provider keeps is asked, and no album: " + join(asked));
        check(asked.contains("player_queues/play_media {queue_id=RINCON_1, media=library://audiobook/b5, option=replace}")
                  && host.services.isEmpty(),
              "a book that comes out plays where it was left, over the queue of the player and without a position to start at: " + join(asked));
        // A tap on the cover starts the book over.
        calls = host.maCalls.size();
        ask("press", "play");
        pause(500);
        asked = new ArrayList<>(host.maCalls.subList(calls, host.maCalls.size()));
        check(asked.contains("player_queues/play_media {queue_id=RINCON_1, media=library://audiobook/b5, option=replace, start_position=0.0}"),
              "a tap on the cover starts the book at its first chapter: " + join(asked));
        // A tap on a chapter starts the book where that chapter begins.
        calls = host.maCalls.size();
        ask("press", "track", "3");
        pause(500);
        asked = new ArrayList<>(host.maCalls.subList(calls, host.maCalls.size()));
        check(asked.contains("player_queues/play_media {queue_id=RINCON_1, media=library://audiobook/b5, option=replace, start_position=637.0}"),
              "a tap on a chapter starts the book at that chapter: " + join(asked));
        plugin.execute("close", map());
        pause(300);
        // A book that plays already is left alone. The player's entity names it as it names an album.
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_title", "Book 5",
                "media_content_id", "library://audiobook/b5", "media_duration", 2877, "media_position", 700));
        calls = host.maCalls.size();
        host.services.clear();
        ask("open", "audiobooks", "5");
        pause(1500);
        asked = new ArrayList<>(host.maCalls.subList(calls, host.maCalls.size()));
        check(Boolean.TRUE.equals(album().get("plays")) && host.services.isEmpty()
                  && asked.stream().noneMatch(call -> call.startsWith("player_queues/play_media")),
              "a book that plays already is left alone: " + asked);
        // While the book plays, the player only goes to the chapter that was tapped. The third chapter
        // begins at 637 seconds and the fourth at 1011.
        ask("press", "track", "3");
        pause(400);
        check(host.services.contains("media_seek {seek_position=637.0}"), "a tap on a chapter of the book that plays goes to its place: " + host.services);
        host.services.clear();
        ask("press", "next");
        pause(400);
        check(host.services.contains("media_seek {seek_position=1011.0}"), "next goes to the start of the chapter after the one that plays: " + host.services);
        host.services.clear();
        ask("press", "previous");
        pause(400);
        check(host.services.contains("media_seek {seek_position=637.0}"),
              "previous goes back to the start of the chapter that plays, which began a minute ago: " + host.services);
        host.services.clear();
        ask("press", "hold", "3");
        pause(200);
        check(!album().containsKey("ask"), "a chapter is not a track to play next or at the end: " + album().get("ask"));
        plugin.execute("close", map());
        pause(300);
        // Paused in the book, a tap on a chapter goes on playing there.
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_title", "Book 5",
                "media_content_id", "library://audiobook/b5", "media_duration", 2877, "media_position", 640));
        ask("open", "audiobooks", "5");
        pause(1500);
        host.services.clear();
        ask("press", "track", "2");
        pause(400);
        check(host.services.contains("media_play {}") && host.services.contains("media_seek {seek_position=300.0}"),
              "a chapter tapped while the book is paused goes on at that chapter: " + host.services);
        host.services.clear();
        ask("press", "previous");
        pause(400);
        check(host.services.contains("media_seek {seek_position=300.0}") && !host.services.contains("media_seek {seek_position=637.0}"),
              "previous at the start of a chapter goes to the chapter before: " + host.services);
        plugin.execute("close", map());
        pause(300);
        // A book that names no chapters, or that did not come, is one line: itself.
        host.entity = map("state", "idle", "attributes", map());
        ask("open", "audiobooks", "2");
        pause(1500);
        chapters = (List<?>) album().get("tracks");
        check(chapters.size() == 1 && "Book 2".equals(item(chapters, 0).get("title"))
                  && "48 min \u00b7 Reader 2".equals(album().get("meta")),
              "a book that names no chapters is one line, itself, and no number of chapters is said: " + album().get("meta"));
        plugin.execute("close", map());
        pause(300);
        // A book the library keeps with its chapters is asked once.
        calls = host.maCalls.size();
        ask("open", "audiobooks", "4");
        pause(1500);
        asked = new ArrayList<>(host.maCalls.subList(calls, host.maCalls.size()));
        chapters = (List<?>) album().get("tracks");
        check(chapters.size() == CHAPTERS
                  && asked.stream().filter(call -> call.startsWith("music/audiobooks/get_audiobook")).count() == 1,
              "a book that names its chapters as the library keeps it is asked once: " + join(asked));
        plugin.execute("close", map());
        pause(300);
        ask("open", "audiobooks", "9");
        pause(1500);
        chapters = (List<?>) album().get("tracks");
        check(chapters.size() == 1 && "Book 9".equals(item(chapters, 0).get("title")) && !Boolean.TRUE.equals(album().get("loading"))
                  && album().get("trouble") == null,
              "a book that did not come is one line too, and no trouble: " + album().get("meta") + " " + album().get("trouble"));
        plugin.execute("close", map());
        pause(300);
        host.entity = map("state", "idle", "attributes", map());
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30, "look", "Light", "server", ""));
        plugin.stop();

        pause(200);
    }
}
