// SPDX-License-Identifier: Apache-2.0

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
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

    /** What the plugin is given: a library of 120 albums and 46 playlists, a player and a queue. */
    private static final class Fake implements PluginHost {
        final ScheduledExecutorService worker = Executors.newScheduledThreadPool(2);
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
                if (changes.size() >= 10) throw new IllegalStateException("Too many changes in a second");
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
            later(() -> callback.onResult(true, answer(command, args), null), 60);
        }

        @Override
        public void maSubscribe(String key, Map<String, Object> filter, CommandCallback callback) {
            follows.incrementAndGet();
            later(() -> callback.onResult(true, map(), null));
        }

        @Override
        public void publishCardData(String key, Map<String, Object> data) {
            counted();
            int size = 0;
            for (Map.Entry<String, Object> entry : data.entrySet()) {
                size += entry.getKey().length() + String.valueOf(entry.getValue()).length();
            }
            if (size > 60000) throw new IllegalArgumentException("Card data exceeds 64 KB");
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
                                                     "name", (char) ('A' + i % 26) + "rtist " + i,
                                                     "item_id", String.valueOf(i), "provider", "library");
                    if (genres != null) artist.put("metadata", map("genres", genres));
                    out.add(artist);
                }
                return out;
            }
            if (command.endsWith("library_items")) {
                libraryCalls.incrementAndGet();
                List<Object> out = new ArrayList<>();
                boolean albums = command.contains("albums");
                int count = albums ? 120 : command.contains("playlists") ? 46 : 0;
                for (int i = 0; i < count; i++) {
                    String artist = (char) ('A' + i % 26) + "rtist " + i;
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
                    out.add(albums
                        ? map("uri", "library://album/" + i, "name", "Album " + i,
                              "artists", Arrays.asList(map("name", artist)), "item_id", String.valueOf(i),
                              "provider", "library", "year", 1980 + i % 40,
                              "metadata", metadata,
                              "provider_mappings", Arrays.asList(map("provider_domain", "library", "audio_format",
                                  map("content_type", "audio/flac", "bit_depth", 24, "sample_rate", 96000))))
                        : map("uri", "library://playlist/" + i, "name", "Playlist " + i, "owner", "Nova",
                              "item_id", String.valueOf(i), "provider", "library"));
                }
                return out;
            }
            if (command.endsWith("_tracks")) {
                List<Object> out = new ArrayList<>();
                for (int i = 1; i <= 120; i++) {
                    out.add(map("name", "Track " + i, "duration", 200 + i, "uri", "library://track/" + i,
                                "provider_mappings", Arrays.asList(
                                    map("provider_domain", "spotify--someone", "audio_format",
                                        map("content_type", "audio/mpeg", "bit_rate", 320000)),
                                    map("provider_domain", "local", "audio_format",
                                        map("content_type", "audio/flac", "bit_depth", 16, "sample_rate", 44100)))));
                }
                return out;
            }
            if (command.equals("player_queues/items")) {
                List<Object> out = new ArrayList<>();
                for (String uri : Arrays.asList("library://track/3", "library://track/1", "library://track/2")) {
                    out.add(map("uri", uri));
                }
                return out;
            }
            return map();
        }
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) {
        Fake host = new Fake();
        MusicShelfPlugin plugin = new MusicShelfPlugin();
        Map<String, Object> settings = map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30,
                                           "server", "http://192.168.1.10:8095/");
        plugin.start(host, settings);
        pause(400);
        Map<String, Object> library = host.cards.get("library");
        List<Object> albums = (List<Object>) library.get("albums");
        check(albums.size() == 120, "120 albums published, got " + albums.size());
        Map<String, Object> first = (Map<String, Object>) albums.get(0);
        check("Artist 0".equals(first.get("sub")), "the first album is by Artist 0, got " + first.get("sub"));
        check(Arrays.asList("#8CCBFF").equals(first.get("sv")), "the services of a spine: " + first.get("sv"));
        check(Integer.valueOf(1).equals(library.get("window")), "the shelf is whole once loaded");
        check(host.libraryCalls.get() == 3, "three library reads, got " + host.libraryCalls);
        check("ABCDEFGHIJKLMNOPQRSTUVWXYZ".equals(library.get("letters")), "the letters: " + library.get("letters"));
        // What a card on a native dashboard cannot read from the settings comes with the library.
        check("media_player.kitchen".equals(library.get("player")) && Boolean.FALSE.equals(library.get("debug")),
              "the library names the player and the readings setting for a card: " + library.get("player") + ", " + library.get("debug"));
        // The covers: the server's picture proxy first, then a picture on the internet, else nothing.
        check("http://192.168.1.10:8095/imageproxy/front0?size=512&fmt=jpg".equals(first.get("img")),
              "a cover comes from the picture proxy: " + first.get("img"));
        check("https://i.scdn.co/image/1".equals(((Map<String, Object>) albums.get(place(albums, "Album 1"))).get("img")),
              "a cover on the internet: " + ((Map<String, Object>) albums.get(place(albums, "Album 1"))).get("img"));
        check(((Map<String, Object>) albums.get(place(albums, "Album 11"))).get("img") == null,
              "an album without a picture has no cover: " + ((Map<String, Object>) albums.get(place(albums, "Album 11"))).get("img"));
        Object guitar = null;
        for (Object album : albums) {
            if ("Artist 0".equals(((Map<String, Object>) album).get("sub"))) guitar = ((Map<String, Object>) album).get("gi");
        }
        check("mdi:guitar-electric".equals(guitar), "a rock album carries the guitar: " + guitar);
        // The albums without a genre of their own carry that of their artist.
        check("mdi:music-note".equals(((Map<String, Object>) albums.get(place(albums, "Album 7"))).get("gi")),
              "an album by a pop artist carries the note: " + ((Map<String, Object>) albums.get(place(albums, "Album 7"))).get("gi"));
        check("mdi:microphone-variant".equals(((Map<String, Object>) albums.get(place(albums, "Album 30"))).get("gi")),
              "an album by a hip hop artist carries the microphone: " + ((Map<String, Object>) albums.get(place(albums, "Album 30"))).get("gi"));
        check("mdi:album".equals(((Map<String, Object>) albums.get(place(albums, "Album 45"))).get("gi")),
              "an album by an artist without a genre keeps the album: " + ((Map<String, Object>) albums.get(place(albums, "Album 45"))).get("gi"));

        // The user comes to the view.
        plugin.onEvent("ks.navigation.view", map("view", "plugin_view", "id", "music-shelf/shelf"));
        pause(100);

        // A letter jump: the first few spines, then the rest of the row.
        plugin.execute("open", map("args", Arrays.asList("albums", "C")));
        library = host.cards.get("library");
        check("C".equals(library.get("letter")) && Integer.valueOf(0).equals(library.get("window")), "a jump starts narrow");
        int start = (Integer) library.get("start");
        check(((String) ((Map<String, Object>) albums.get(start)).get("sub")).startsWith("C"), "the row starts with the first artist under C");
        pause(600);
        check(Integer.valueOf(1).equals(host.cards.get("library").get("window")), "the rest of the row follows");
        plugin.execute("open", map("args", Arrays.asList("albums", "C")));
        check("".equals(host.cards.get("library").get("letter")) && Integer.valueOf(0).equals(host.cards.get("library").get("start")),
              "tapping the letter again shows the whole row");
        pause(500);
        plugin.execute("open", map("args", Arrays.asList("albums", "z")));
        check("Z".equals(host.cards.get("library").get("letter")), "a lower case letter works too");
        pause(500);

        // An album comes out. The spine said how tall the shelf is.
        plugin.execute("open", map("args", Arrays.asList("albums", String.valueOf(place(albums, "Album 7")), "272")));
        Map<String, Object> album = host.cards.get("album");
        check(album != null && Boolean.TRUE.equals(album.get("opening")) && Long.valueOf(272).equals(album.get("h")),
              "the item comes out with its cover still as narrow as its spine, 272 tall: " + album);
        pause(300);
        album = host.cards.get("album");
        check(album != null && "Album 7".equals(album.get("name")) && !album.containsKey("opening"),
              "Album 7 is out and its cover unfolds: " + album);
        check(Boolean.FALSE.equals(album.get("loading")) && ((List<?>) album.get("tracks")).size() == 100, "100 tracks are read");
        check("Spotify \u00b7 Local files".equals(album.get("badge")), "the badge: " + album.get("badge"));
        check("FLAC 16/44".equals(album.get("q")), "the quality: " + album.get("q"));
        check(((List<?>) album.get("sv")).size() == 2, "the colors: " + album.get("sv"));

        // Play from a track: Music Assistant starts the album there, on the player's queue.
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_title", "Old", "media_album_name", "Other"));
        plugin.execute("press", map("args", Arrays.asList("track", "3")));
        pause(1300);
        String started = host.maCalls.get(host.maCalls.size() - 2);
        check(started.contains("player_queues/play_media {queue_id=RINCON_1, media=library://album/7, start_item=library://track/3, option=replace}"),
              "play_media at the track: " + started);
        String read = host.maCalls.get(host.maCalls.size() - 1);
        check(read.startsWith("player_queues/items"), "the queue is read after a start: " + read);
        check(Arrays.asList("library://track/3", "library://track/1", "library://track/2").equals(host.cards.get("album").get("queue")),
              "the album carries the queue: " + host.cards.get("album").get("queue"));

        // Hold a track: the view asks, the answer adds it.
        plugin.execute("press", map("args", Arrays.asList("hold", "5")));
        pause(60);
        check(Integer.valueOf(5).equals(host.cards.get("album").get("ask")), "holding track 5 asks about it");
        plugin.execute("press", map("args", Arrays.asList("cancel")));
        pause(60);
        check(!host.cards.get("album").containsKey("ask"), "cancel dismisses the question");
        plugin.execute("press", map("args", Arrays.asList("hold", "5")));
        pause(60);
        plugin.execute("press", map("args", Arrays.asList("playnext", "5")));
        pause(60);
        check(host.maCalls.get(host.maCalls.size() - 1).endsWith("media=library://track/5, option=next}"),
              "play next: " + host.maCalls.get(host.maCalls.size() - 1));
        plugin.execute("press", map("args", Arrays.asList("append", "6")));
        pause(60);
        check(host.maCalls.get(host.maCalls.size() - 1).endsWith("media=library://track/6, option=add}"),
              "add to the end: " + host.maCalls.get(host.maCalls.size() - 1));

        // The play button.
        host.services.clear();
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 7"));
        plugin.execute("pause", map());
        pause(100);
        check(host.services.contains("media_pause {}"), "this album plays: pause, got " + host.services);
        host.services.clear();
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 7"));
        plugin.execute("pause", map());
        pause(100);
        check(host.services.contains("media_play {}"), "this album is paused: play, got " + host.services);
        host.services.clear();
        host.entity = map("state", "paused", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Something else"));
        plugin.execute("pause", map());
        pause(100);
        check(host.services.contains("play_media {media_content_id=library://album/7, media_content_type=music}"),
              "another album is paused: start this one, got " + host.services);
        host.services.clear();
        plugin.execute("press", map("args", Arrays.asList("next")));
        pause(100);
        check(host.services.isEmpty(), "next does nothing while another album plays");
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 7"));
        plugin.execute("press", map("args", Arrays.asList("next")));
        pause(100);
        check(host.services.contains("media_next_track {}"), "next skips within the album");

        // Volume, seeking, mute and shuffle.
        host.services.clear();
        plugin.execute("press", map("args", Arrays.asList("volume", "55")));
        plugin.execute("press", map("args", Arrays.asList("volume", "400")));
        plugin.execute("press", map("args", Arrays.asList("volume", "loud")));
        plugin.execute("press", map("args", Arrays.asList("seek", "83.9")));
        plugin.execute("press", map("args", Arrays.asList("mute")));
        plugin.execute("press", map("args", Arrays.asList("shuffle")));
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

        // A letter jump while an album is out puts it back first.
        plugin.execute("open", map("args", Arrays.asList("albums", String.valueOf(place(albums, "Album 5")), "290")));
        check(host.cards.containsKey("album") && Long.valueOf(290).equals(host.cards.get("album").get("h")),
              "another album comes out with the shelf's height: " + host.cards.get("album"));
        plugin.execute("open", map("args", Arrays.asList("albums", "B")));
        check(!host.cards.containsKey("album"), "a jump puts the item back");
        check("B".equals(host.cards.get("library").get("letter")), "and starts the row under B: " + host.cards.get("library").get("letter"));
        pause(600);

        // Without the server's address only covers on the internet can be loaded.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30, "server", ""));
        plugin.execute("press", map("args", Arrays.asList("refresh")));
        pause(400);
        albums = (List<Object>) host.cards.get("library").get("albums");
        check(((Map<String, Object>) albums.get(0)).get("img") == null,
              "without the address a cover on the server is not loaded, got " + ((Map<String, Object>) albums.get(0)).get("img"));
        check("https://i.scdn.co/image/1".equals(((Map<String, Object>) albums.get(place(albums, "Album 1"))).get("img")),
              "one on the internet still is: " + ((Map<String, Object>) albums.get(place(albums, "Album 1"))).get("img"));
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30,
                             "server", "http://192.168.1.10:8095/"));
        plugin.execute("press", map("args", Arrays.asList("refresh")));
        pause(400);
        albums = (List<Object>) host.cards.get("library").get("albums");
        check("http://192.168.1.10:8095/imageproxy/front0?size=512&fmt=jpg".equals(((Map<String, Object>) albums.get(0)).get("img")),
              "with the address the proxy serves it again, got " + ((Map<String, Object>) albums.get(0)).get("img"));

        // Without the address the plugin reads it off the player's entity: Home Assistant shows the
        // player's picture from Music Assistant's picture proxy, whose address names the server.
        host.entity = map("state", "idle", "attributes",
                          map("entity_picture", "http://192.168.1.10:8095/imageproxy/front9?size=512&fmt=jpg"));
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30, "server", ""));
        pause(1000);
        albums = (List<Object>) host.cards.get("library").get("albums");
        check("http://192.168.1.10:8095/imageproxy/front0?size=512&fmt=jpg".equals(((Map<String, Object>) albums.get(0)).get("img")),
              "the address is read off the player's entity, got " + ((Map<String, Object>) albums.get(0)).get("img"));
        // What the user set wins over what was found.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 30,
                             "server", "http://192.168.1.99:8095/"));
        pause(1000);
        albums = (List<Object>) host.cards.get("library").get("albums");
        check("http://192.168.1.99:8095/imageproxy/front0?size=512&fmt=jpg".equals(((Map<String, Object>) albums.get(0)).get("img")),
              "an address that is set wins, got " + ((Map<String, Object>) albums.get(0)).get("img"));
        // A picture from somewhere else names no server.
        host.entity = map("state", "idle", "attributes", map("entity_picture", "https://example.com/picture.png"));
        plugin.configure(map("player", "media_player.hall", "order", "Artist", "closeAfter", 30, "server", ""));
        pause(1000);
        albums = (List<Object>) host.cards.get("library").get("albums");
        check(((Map<String, Object>) albums.get(0)).get("img") == null,
              "a picture from somewhere else names no server, got " + ((Map<String, Object>) albums.get(0)).get("img"));

        // The look comes with the library, and changes at once when the user chooses another.
        check("Dark".equals(host.cards.get("library").get("look")),
              "the look is published, got " + host.cards.get("library").get("look"));
        plugin.configure(map("player", "media_player.hall", "order", "Artist", "closeAfter", 30,
                             "look", "Light"));
        check("Light".equals(host.cards.get("library").get("look")),
              "another look is published at once, got " + host.cards.get("library").get("look"));

        host.services.clear();
        List<?> playlists = (List<?>) host.cards.get("library").get("playlists");
        plugin.execute("open", map("args", Arrays.asList("playlists", "p")));
        check("playlists".equals(host.cards.get("library").get("tab")) && "P".equals(host.cards.get("library").get("letter")),
              "open with a row and a letter starts that row under the letter: " + host.cards.get("library").get("tab")
              + ", " + host.cards.get("library").get("letter"));
        pause(1000);
        plugin.execute("open", map("args", Arrays.asList("playlists", String.valueOf(place(playlists, "Playlist 2")))));
        pause(300);
        check("Playlist 2".equals(host.cards.get("album").get("name")), "Playlist 2 is out");
        plugin.execute("stop", map());
        pause(100);
        check(host.services.isEmpty(), "stop on a playlist nobody plays stops nothing, got " + host.services);

        // An item nobody plays goes back by itself. One that plays stays out.
        plugin.configure(map("player", "media_player.kitchen", "order", "Artist", "closeAfter", 1));
        host.entity = map("state", "idle", "attributes", map());
        plugin.execute("open", map("args", Arrays.asList("albums", String.valueOf(place(albums, "Album 9")))));
        pause(300);
        check(host.cards.containsKey("album"), "Album 9 is out");
        pause(1500);
        check(!host.cards.containsKey("album"), "and goes back after a second without a touch");
        host.entity = map("state", "playing", "attributes", map("active_queue", "RINCON_1", "media_album_name", "Album 4"));
        plugin.execute("open", map("args", Arrays.asList("albums", String.valueOf(place(albums, "Album 4")))));
        pause(1500);
        check(host.cards.containsKey("album"), "the album that plays stays out");
        host.entity = map("state", "idle", "attributes", map());
        pause(1500);
        check(host.cards.containsKey("album"), "and stays out after the player stopped it");
        plugin.execute("close", map());
        check(!host.cards.containsKey("album"), "close puts it back");
        plugin.execute("open", map("args", Arrays.asList("albums", String.valueOf(place(albums, "Album 1")))));
        check(host.cards.containsKey("album"), "Album 1 is out again");
        plugin.execute("open", map());
        check(!host.cards.containsKey("album"), "open alone puts it back");

        // Away from the view a gesture still works.
        plugin.onEvent("ks.navigation.view", map("view", "compass", "id", "home"));
        plugin.execute("open", map("args", Arrays.asList("albums", String.valueOf(place(albums, "Album 1")))));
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
        plugin.stop();
        pause(200);
        System.out.println(failed == 0 ? checks + " checks of the plugin passed" : failed + " of " + checks + " checks of the plugin failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
