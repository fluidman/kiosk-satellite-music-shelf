// SPDX-License-Identifier: Apache-2.0
package io.github.fluidman.musicshelf;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * The library of Music Assistant as spines on a shelf. The stage is the JSON template that
 * tools/stage.py writes. This class reads the library through the kiosk's own Music Assistant
 * connection and publishes it as card data: the albums, playlists and radio stations under
 * "library", and under "album" the one the user pulled out, with its tracks.
 *
 * The template calls back through dashboard links, ks://plugin/music-shelf/&lt;command&gt;/&lt;arg&gt;.
 * Everything the user touches on the album goes through them, so the plugin can tell when the
 * album was last touched and when to put it back.
 */
public final class MusicShelfPlugin implements KioskPlugin {
    private static final String VIEW = "music-shelf/shelf";
    private static final String LIBRARY = "library";
    private static final String ALBUM = "album";
    private static final String EVENTS = "library";
    private static final String ADDED = "Recently added";

    private static final String[] KINDS = {"albums", "playlists", "radios"};
    private static final String[] COMMANDS = {
        "music/albums/library_items", "music/playlists/library_items", "music/radios/library_items"
    };
    private static final String[] TRACK_COMMANDS = {
        "music/albums/album_tracks", "music/playlists/playlist_tracks", "music/radios/radio_tracks"
    };
    /** How many of each kind the shelf holds. The view draws 50 spines per repeat, four of them. */
    private static final int MAX_ITEMS = 200;
    /** The host takes 64 KB for all keys of a plugin together. */
    private static final int MAX_CHARS = 48000;
    /** Tracks shown for the item that is out. */
    private static final int MAX_TRACKS = 100;
    /** The library is read again when the view opens after this long. */
    private static final long FRESH_MS = 10 * 60 * 1000L;
    /** A scan adds many items in a row. The library is read again once no event came for this long. */
    private static final long SETTLE_MS = 4000L;
    /** Music Assistant needs a moment before the queue shows what was just started. */
    private static final long QUEUE_MS = 900L;
    /**
     * After a jump the shelf shows only its first few spines for this long, then the rest follows.
     * A scroll that is narrower than the screen sits at its start, so this brings a shelf that was
     * scrolled far to the right back to the left before the rest of the row appears.
     */
    private static final long UNFOLD_MS = 350L;
    /**
     * The cover of an item that comes out stands as narrow as the spine it came out of until the view
     * has drawn it so once. Then it unfolds to the height of the shelf, which the spine's tap names.
     */
    private static final long REVEAL_MS = 160L;
    /**
     * Kiosk Satellite takes ten changes of a plugin's data a second. A step whose data it refused
     * for that reason comes this much later, until it is taken.
     */
    private static final long RETRY_MS = 150L;
    private static final int RETRIES = 6;
    /**
     * Music Assistant keeps a genre on the artist, rarely on the album. When few albums have one of
     * their own, the artists are read for it, this many at a time to stay under the 512 KB of an answer.
     */
    private static final int ARTISTS_PAGE = 40;
    private static final int ARTIST_PAGES = 10;

    /** Spine colors: background, text and accent. An item keeps its colors because they come from its URI. */
    private static final String[][] PALETTE = {
        {"#23324D", "#F4EFE6", "#F2A93B"},
        {"#EFE6D3", "#1A1917", "#C0472F"},
        {"#2E4B3F", "#F1EFE2", "#E3C566"},
        {"#6E1E2E", "#F7E9EC", "#E58AA0"},
        {"#15151A", "#F6F6F2", "#4FC3F7"},
        {"#F3CF45", "#17130E", "#17130E"},
        {"#3A2F7D", "#EDEBFF", "#9AF0D8"},
        {"#D8D2C4", "#232323", "#2F6FA3"},
        {"#0E5A57", "#E3F3EE", "#F0B45A"},
        {"#B5502F", "#FFF1E0", "#2B2622"},
        {"#4B2A5E", "#F3E6FA", "#7FDDBE"},
        {"#59683A", "#F2F1DA", "#EE7A3C"}
    };
    /** Genre families: the family, its symbol and the words of a genre name that put an album into it. The first match wins. */
    private static final String[][] GENRES = {
        {"classical", "mdi:piano", "classical", "opera", "orchestr", "symphon", "chamber", "klassik"},
        {"jazz", "mdi:saxophone", "jazz", "swing", "big band"},
        {"hiphop", "mdi:microphone-variant", "hip hop", "hip-hop", "chillhop", "trip hop", "rap", "trap"},
        {"reggae", "mdi:music", "reggae", "ska"},
        {"world", "mdi:earth", "latin", "world", "afro", "bossa", "flamenco", "samba", "celtic", "volksmusik", "schlager"},
        {"folk", "mdi:guitar-acoustic", "country", "folk", "americana", "songwriter", "bluegrass"},
        {"soul", "mdi:account-voice", "soul", "funk", "r&b", "rnb", "blues", "gospel"},
        {"electronic", "mdi:disc", "electro", "dance", "techno", "house", "ambient", "trance", "drum", "edm", "dubstep", "synth", "downtempo", "lounge", "lo-fi", "lofi"},
        {"film", "mdi:movie", "soundtrack", "score", "film", "game", "musical"},
        {"spoken", "mdi:podcasting", "spoken", "podcast", "comedy", "audiobook", "h\u00f6rbuch", "speech", "kinderlied", "children", "h\u00f6rspiel"},
        {"rock", "mdi:guitar-electric", "rock", "metal", "punk", "grunge", "alternative", "indie", "emo", "hardcore"},
        {"pop", "mdi:music-note", "pop"}
    };
    /** The symbol of an item whose genre is not known, one for each kind. */
    private static final String[] KIND_ICONS = {"mdi:album", "mdi:playlist-music", "mdi:radio"};
    /** Each service: how Music Assistant names it, its color on a spine and its name on the badge. */
    private static final String[][] SERVICES = {
        {"library", "#8CCBFF", "Music Assistant"},
        {"spotify", "#5FD068", "Spotify"},
        {"local", "#B8B2AA", "Local files"},
        {"qobuz", "#A79BE8", "Qobuz"},
        {"tidal", "#8FA3B8", "Tidal"},
        {"deezer", "#F08CC8", "Deezer"},
        {"apple", "#F58A8A", "Apple Music"},
        {"youtube", "#F26D6D", "YouTube"},
        {"ytmusic", "#F26D6D", "YouTube Music"},
        {"amazon", "#6CC7F0", "Amazon Music"},
        {"jellyfin", "#A79BE8", "Jellyfin"},
        {"plexamp", "#E8A33D", "Plexamp"},
        {"tunein", "#F2A34B", "TuneIn"}
    };
    private static final String OTHER_SERVICE = "#A89888";
    /** What a codec of Music Assistant is called on a spine, such as FLAC 24/96. */
    private static final String[][] CODECS = {
        {"flac", "FLAC"}, {"mpeg", "MP3"}, {"ogg", "OGG"}, {"vorbis", "OGG"}, {"opus", "OPUS"},
        {"aac", "AAC"}, {"mp4", "AAC"}, {"m4a", "AAC"}, {"alac", "ALAC"}, {"wav", "WAV"},
        {"pcm", "PCM"}, {"aiff", "AIFF"}, {"wma", "WMA"}
    };

    private final Collator collator = Collator.getInstance();
    private final Map<String, List<Map<String, Object>>> shelf = new LinkedHashMap<>();
    /** Each artist's genre as the symbol of its family, by the artist's name in lower case. */
    private final Map<String, String> genres = new HashMap<>();

    private ScheduledExecutorService timer;
    private PluginHost host;
    private String order = "Artist";
    /** The look the user chose: Dark, Light, or Follow the kiosk. The view draws the stage with it. */
    private String look = "Dark";
    /** The Home Assistant entity of the player the user picked. */
    private String player = "";
    /** Where Music Assistant serves its pictures, such as http://192.168.1.10:8095, when the user said so. */
    private String server = "";
    /** The same, read off the player's entity in Home Assistant when the user did not say. Empty when that names none. */
    private String found = "";
    /** Whether the player's entity is being read for that address. */
    private boolean looking;
    /** Seconds without a touch before an item nobody plays goes back. 0 keeps it out. */
    private long closeAfter = 30;
    private String tab = "albums";
    /** Albums are read as summaries once the full records did not fit the answer. */
    private boolean slimAlbums;
    /** The letter of the index that is on, and where the row starts because of it. */
    private String letter = "";
    private int start;
    /** 0 right after a jump, while the shelf shows only its first few spines; 1 once the rest follows. */
    private int window = 1;
    /** Counts the jumps, so a row that was jumped again unfolds only once. */
    private int jumps;
    /** The view is on screen. */
    private boolean shown;
    /** How many cards of the plugin show on the native dashboards now. They have no view of their own. */
    private int cardShown;
    /** The "Show readings" setting, which a card cannot read: it is published with the library. */
    private boolean debug;
    /** Music Assistant's library events are subscribed. */
    private boolean listening;
    private boolean loading;
    private int callsLeft;
    private long loadedAt;
    private ScheduledFuture<?> settled;
    private ScheduledFuture<?> unfolding;
    /** The cover of the item that is out is still as narrow as its spine. */
    private ScheduledFuture<?> revealing;
    private ScheduledFuture<?> queueRead;
    private ScheduledFuture<?> closesAt;
    private String loadError;
    /** What the template last asked for. The view shows it with the readings on. */
    private String last = "";
    /** The item that is out, or null. */
    private Map<String, Object> album;
    /** The item that is out plays, or was started from here. It stays out, also once the player stops it. */
    private boolean played;
    /** Counts the items pulled out, so a late answer never lands on another one. */
    private int opened;

    public MusicShelfPlugin() {
        collator.setStrength(Collator.PRIMARY);
        for (String kind : KINDS) shelf.put(kind, new ArrayList<Map<String, Object>>());
    }

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        timer = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "music-shelf");
            thread.setDaemon(true);
            return thread;
        });
        apply(settings);
        lookForServer();
        try {
            host.subscribe("navigation.view");
            host.executeCommand("getNavigationView", Collections.emptyMap(), (ok, data, error) -> {
                if (ok && data instanceof Map) navigated((Map<?, ?>) data);
            });
        } catch (RuntimeException | LinkageError olderHost) {
            host.log("Music Shelf: navigation events unavailable: " + olderHost);
        }
        try {
            host.subscribe("dashboard.cards");
            readCards();
        } catch (RuntimeException | LinkageError olderHost) {
            host.log("Music Shelf: dashboard card events unavailable: " + olderHost);
        }
        load();
    }

    @Override
    public synchronized void configure(Map<String, Object> settings) {
        if (host == null) return;
        String before = order;
        String shown = look;
        long waited = closeAfter;
        String had = base();
        apply(settings);
        lookForServer();
        if (closeAfter != waited) armClose();
        if (!had.equals(base())) {
            // The covers come from another address now, so the library is read again.
            load();
            return;
        }
        // Another look is drawn at once; the shelf stands as it did.
        if (before.equals(order) && shown.equals(look)) return;
        // That order needs the dates the server sends, so the albums are read again.
        if (ADDED.equals(order) || ADDED.equals(before)) {
            load();
            return;
        }
        sort();
        keepLetter();
        publishLibrary(loading);
    }

    /**
     * What the template's links name, and what a gesture or Home Assistant can run: open, stop, close,
     * pause and press. The shelf's own buttons run as press/&lt;button&gt;.
     */
    @Override
    public synchronized void execute(String command, Map<String, Object> arguments) {
        if (host == null) return;
        List<String> args = strings(arguments);
        last = command + " " + args;
        switch (command) {
            case "open":
                show(args);
                break;
            case "close":
                shelve();
                publishAlbum();
                break;
            case "stop":
                stopAndShelve();
                break;
            case "pause":
                playOrPause();
                break;
            case "press":
                press(args);
                break;
            default:
                throw new IllegalArgumentException("Unknown command: " + command);
        }
    }

    /**
     * open alone puts an item that is out back, and shows the shelf. open/&lt;row&gt; shows that row.
     * open/&lt;row&gt;/&lt;letter&gt; starts the row with the items under that letter.
     * open/&lt;row&gt;/&lt;place&gt;/&lt;height&gt; pulls out the item at that place, where the height is how
     * tall the shelf is.
     */
    private void show(List<String> args) {
        if (args.isEmpty()) {
            // An item that is out goes back.
            shelve();
            publishAlbum();
            return;
        }
        String which = kind(args.get(0));
        if (args.size() < 2) {
            showRow(which);
            return;
        }
        String second = args.get(1);
        boolean jumping = second.length() == 1 && Character.isLetter(second.charAt(0));
        // A jump toggles the letter that is on, so a row keeps the one it has.
        if (jumping && !which.equals(tab)) {
            tab = which;
            letter = "";
            start = 0;
        }
        if (jumping) jump(args.subList(1, args.size()));
        else pullOut(args);
    }

    /** Shows a row from its start, as choosing one of the shelf's rows does. */
    private void showRow(String which) {
        tab = which;
        letter = "";
        start = 0;
        shelve();
        unfold();
        publishAlbum();
    }

    /**
     * press/&lt;button&gt; runs a button of the shelf: refresh, play, track/&lt;number&gt;, hold/&lt;number&gt;,
     * cancel, playnext/&lt;number&gt;, append/&lt;number&gt;, previous, next, mute, volume/&lt;percent&gt;,
     * seek/&lt;seconds&gt; and shuffle. Each does what its name says.
     */
    private void press(List<String> args) {
        if (args.isEmpty()) return;
        List<String> rest = args.subList(1, args.size());
        switch (args.get(0)) {
            case "refresh":
                load();
                break;
            case "play":
                playAlbum();
                break;
            case "track":
                playTrack(rest);
                break;
            case "hold":
                ask(rest);
                break;
            case "cancel":
                answer(null, rest);
                break;
            case "playnext":
                answer("next", rest);
                break;
            case "append":
                answer("add", rest);
                break;
            case "previous":
                step("media_previous_track");
                break;
            case "next":
                step("media_next_track");
                break;
            case "mute":
                toggleMute();
                break;
            case "volume":
                volume(rest);
                break;
            case "seek":
                seek(rest);
                break;
            case "shuffle":
                toggleShuffle();
                break;
            default:
                break;
        }
    }

    @Override
    public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (host == null || payload == null) return;
        if ("ks.navigation.view".equals(event)) {
            navigated(payload);
        } else if ("ks.dashboard.cards".equals(event)) {
            // How many cards show changed. The event does not say to what.
            readCards();
        } else if (("ks.ma.subscription." + EVENTS).equals(event)) {
            String type = String.valueOf(payload.get("type"));
            if ("event".equals(type) || "reconnected".equals(type)) libraryChanged();
        }
    }

    @Override
    public synchronized void stop() {
        // KS has already revoked the host and ended every subscription.
        cancel();
        if (unfolding != null) unfolding.cancel(false);
        unfolding = null;
        if (revealing != null) revealing.cancel(false);
        revealing = null;
        if (queueRead != null) queueRead.cancel(false);
        queueRead = null;
        shelve();
        if (timer != null) timer.shutdownNow();
        timer = null;
        host = null;
        shown = false;
        cardShown = 0;
        listening = false;
        found = "";
        looking = false;
        loading = false;
        callsLeft = 0;
    }

    private void apply(Map<String, Object> settings) {
        Object value = settings.get("order");
        order = value instanceof String ? (String) value : "Artist";
        Object chosen = settings.get("look");
        look = chosen instanceof String ? (String) chosen : "Dark";
        Object picked = settings.get("player");
        String next = picked instanceof String ? (String) picked : "";
        if (!next.equals(player)) {
            // Another player: its picture names another server, or none.
            found = "";
            looking = false;
        }
        player = next;
        Object where = settings.get("server");
        server = where instanceof String ? ((String) where).trim().replaceAll("/+$", "") : "";
        debug = Boolean.TRUE.equals(settings.get("debug"));
        closeAfter = settings.get("closeAfter") == null
            ? 30 : Math.max(0, Math.min(300, whole(settings.get("closeAfter"))));
    }

    /** The user came to the view or left it. While it shows, the library is followed live. */
    private void navigated(Map<?, ?> view) {
        boolean next = "plugin_view".equals(view.get("view")) && VIEW.equals(view.get("id"));
        if (next == shown) return;
        boolean watched = watched();
        shown = next;
        if (!shown) {
            // The next visit starts at the shelf.
            cancel();
            shelve();
            publishAlbum();
        }
        audience(watched);
    }

    /** How many cards of the plugin show on the native dashboards now. */
    private void readCards() {
        if (host == null) return;
        try {
            host.executeCommand("getCardState", Collections.emptyMap(), (ok, data, error) -> cardState(ok, data));
        } catch (RuntimeException failed) {
            cardState(false, null);
        }
    }

    private synchronized void cardState(boolean ok, Object data) {
        Object count = ok && data instanceof Map ? ((Map<?, ?>) data).get("shown") : null;
        int next = count instanceof Number ? ((Number) count).intValue() : 0;
        if (next == cardShown) return;
        boolean watched = watched();
        cardShown = next;
        audience(watched);
    }

    /**
     * The view or a card came up or went away. While one of them shows, the library is followed
     * live, and what came up after a while gets the library read again first.
     */
    private void audience(boolean wasWatched) {
        if (host == null) return;
        boolean is = watched();
        if (is && !wasWatched && !loading && System.currentTimeMillis() - loadedAt > FRESH_MS) load();
        if (is && !listening) {
            listening = true;
            Map<String, Object> filter = new LinkedHashMap<>();
            filter.put("events", Arrays.asList("media_item_added", "media_item_updated", "media_item_deleted"));
            host.maSubscribe(EVENTS, filter, (ok, data, error) -> subscribed(ok, error));
        } else if (!is && listening) {
            // The subscription would keep the kiosk's connection to Music Assistant open.
            listening = false;
            try {
                host.maUnsubscribe(EVENTS);
            } catch (RuntimeException ended) {
                host.log("Music Shelf: library events ended: " + ended);
            }
        }
    }

    /** Whether the view or a card of the plugin shows now. */
    private boolean watched() {
        return shown || cardShown > 0;
    }

    private synchronized void subscribed(boolean ok, String error) {
        if (ok || host == null) return;
        listening = false;
        host.log("Music Shelf: library events unavailable: " + error);
    }

    private void libraryChanged() {
        if (!watched()) return;
        cancel();
        settled = timer.schedule(this::load, SETTLE_MS, TimeUnit.MILLISECONDS);
    }

    private void cancel() {
        if (settled == null) return;
        settled.cancel(false);
        settled = null;
    }

    /** Reads the three kinds from Music Assistant. Nothing happens while an earlier read is still running. */
    private void load() {
        if (host == null || loading) return;
        loading = true;
        loadError = null;
        publishLibrary(true);
        callsLeft = KINDS.length;
        for (int kind = 0; kind < KINDS.length; kind++) loadKind(kind);
    }

    private void loadKind(int kind) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("limit", MAX_ITEMS);
        args.put("offset", 0);
        // An album's genre is only in its full record. A library too large for that comes as summaries.
        if (kind == 0) args.put("summary", Boolean.valueOf(slimAlbums));
        try {
            host.maCall(COMMANDS[kind], args, (ok, data, error) -> collected(kind, ok, data, error));
        } catch (RuntimeException failed) {
            collected(kind, false, null, failed.toString());
        }
    }

    private synchronized void collected(int kind, boolean ok, Object data, String error) {
        if (host == null) return;
        if (ok) {
            shelf.get(KINDS[kind]).clear();
            shelf.get(KINDS[kind]).addAll(extract(kind, data));
        } else if (kind == 0 && !slimAlbums) {
            host.log("Music Shelf: the full albums did not load (" + error + "), reading summaries");
            slimAlbums = true;
            callsLeft++;
            loadKind(0);
        } else if (kind == 0) {
            // Albums are what the shelf is for. The other kinds may simply not exist on a server.
            loadError = describe(error);
        } else {
            host.log("Music Shelf: " + KINDS[kind] + " not loaded: " + error);
        }
        if (--callsLeft > 0) return;
        loading = false;
        loadedAt = System.currentTimeMillis();
        sort();
        keepLetter();
        publishLibrary(false);
        readArtists();
        lookForServer();
    }

    /**
     * The albums without a genre of their own take the genre of their artist. The artists are read
     * when less than a third of the albums names one, which is how Music Assistant usually has it.
     */
    private void readArtists() {
        genres.clear();
        if (host == null || !needArtists()) return;
        readArtists(0);
    }

    private boolean needArtists() {
        List<Map<String, Object>> albums = shelf.get("albums");
        int own = 0;
        for (Map<String, Object> album : albums) {
            if (!KIND_ICONS[0].equals(album.get("gi"))) own++;
        }
        return !albums.isEmpty() && own * 3 < albums.size();
    }

    private void readArtists(int page) {
        if (host == null) return;
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("limit", Integer.valueOf(ARTISTS_PAGE));
        args.put("offset", Integer.valueOf(page * ARTISTS_PAGE));
        // A genre is only in the full record of an artist.
        args.put("summary", Boolean.FALSE);
        try {
            host.maCall("music/artists/library_items", args, (ok, data, error) -> artists(ok, data, error, page));
        } catch (RuntimeException failed) {
            artists(false, null, failed.toString(), page);
        }
    }

    private synchronized void artists(boolean ok, Object data, String error, int page) {
        if (host == null) return;
        if (!ok) {
            host.log("Music Shelf: the genres of the artists did not load (" + error + ")");
            return;
        }
        List<?> items = list(data, "items");
        for (Object item : items) {
            if (!(item instanceof Map)) continue;
            String family = genre((Map<?, ?>) item);
            String artist = text(((Map<?, ?>) item).get("name")).toLowerCase(Locale.ROOT);
            if (!family.isEmpty() && !artist.isEmpty()) genres.put(artist, family);
        }
        if (items.size() >= ARTISTS_PAGE && page + 1 < ARTIST_PAGES) {
            readArtists(page + 1);
            return;
        }
        // The shelf shows meanwhile. Its spines get their symbols now.
        boolean changed = false;
        for (Map<String, Object> album : shelf.get("albums")) {
            if (!KIND_ICONS[0].equals(album.get("gi"))) continue;
            String family = genreOfArtist(text(album.get("sub")));
            if (family.isEmpty()) continue;
            album.put("gi", family);
            changed = true;
        }
        if (changed) publishLibrary(loading);
    }

    /** The family of the first of these artists, as the album names them, whose genre is known. */
    private String genreOfArtist(String names) {
        for (String artist : names.split(", ")) {
            String family = genres.get(artist.toLowerCase(Locale.ROOT));
            if (family != null) return family;
        }
        return "";
    }

    /** The answer of one library command: a list, or on older servers a map that holds it as "items". */
    private List<Map<String, Object>> extract(int kind, Object data) {
        List<?> items = list(data, "items");
        if (kind == 0 && ADDED.equals(order)) {
            List<Map<?, ?>> raw = new ArrayList<>();
            for (Object item : items) if (item instanceof Map) raw.add((Map<?, ?>) item);
            raw.sort((a, b) -> text(b.get("date_added")).compareTo(text(a.get("date_added"))));
            items = raw;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        int chars = 0;
        for (Object item : items) {
            if (out.size() >= MAX_ITEMS || chars > MAX_CHARS) break;
            if (!(item instanceof Map)) continue;
            Map<?, ?> entry = (Map<?, ?>) item;
            String uri = text(entry.get("uri"));
            String name = text(entry.get("name"));
            if (uri.isEmpty() || name.isEmpty()) continue;
            String version = text(entry.get("version"));
            String title = version.isEmpty() ? name : name + " (" + version + ")";
            StringBuilder names = new StringBuilder();
            if (entry.get("artists") instanceof List) {
                for (Object artist : (List<?>) entry.get("artists")) {
                    String artistName = artist instanceof Map ? text(((Map<?, ?>) artist).get("name")) : text(artist);
                    if (artistName.isEmpty()) continue;
                    if (names.length() > 0) names.append(", ");
                    names.append(artistName);
                }
            } else if (entry.get("owner") instanceof String) {
                names.append(text(entry.get("owner")));
            }
            String[] colors = PALETTE[Math.floorMod(uri.hashCode(), PALETTE.length)];
            String genre = kind == 0 ? genre(entry) : "";
            Map<String, Object> spine = new LinkedHashMap<>();
            spine.put("uri", uri);
            spine.put("name", clip(title, 80));
            spine.put("sub", clip(names.toString(), 80));
            spine.put("bg", colors[0]);
            spine.put("fg", colors[1]);
            spine.put("ac", colors[2]);
            spine.put("img", image(entry));
            if (entry.get("year") instanceof Number) {
                spine.put("year", Integer.valueOf(((Number) entry.get("year")).intValue()));
            }
            // What the command for the tracks of this item needs.
            spine.put("id", text(entry.get("item_id")));
            spine.put("p", text(entry.get("provider")));
            spine.put("gi", genre.isEmpty() ? KIND_ICONS[kind] : genre);
            spine.put("sv", services(entry.get("provider_mappings")));
            out.add(spine);
            chars += uri.length() + title.length() + names.length() + 300;
        }
        return out;
    }

    /**
     * The cover as an address. Music Assistant names the pictures of an item in its metadata, each
     * with a path and the id of its copy on the server's image proxy. The proxy comes first, as the
     * kiosk does it: it serves a kiosk that does not reach the internet too. Without the server's
     * address only a path that is a web address can be used. Null when there is nothing to show.
     */
    private String image(Map<?, ?> entry) {
        Object metadata = entry.get("metadata");
        Object pictures = metadata instanceof Map ? ((Map<?, ?>) metadata).get("images") : null;
        Map<?, ?> front = null;
        Map<?, ?> first = null;
        if (pictures instanceof List) {
            for (Object picture : (List<?>) pictures) {
                if (!(picture instanceof Map)) continue;
                if (first == null) first = (Map<?, ?>) picture;
                if ("front".equals(text(((Map<?, ?>) picture).get("type")))) {
                    front = (Map<?, ?>) picture;
                    break;
                }
            }
        }
        Map<?, ?> picture = front != null ? front : first;
        if (picture == null) return null;
        String proxy = text(picture.get("proxy_id"));
        if (!proxy.isEmpty() && !base().isEmpty()) {
            return clip(base() + "/imageproxy/" + proxy + "?size=512&fmt=jpg", 500);
        }
        String path = text(picture.get("path"));
        return path.startsWith("http") ? clip(path, 500) : null;
    }

    /** The address the covers are loaded from: the one the user set, else the one read off the player's entity. */
    private String base() {
        return server.isEmpty() ? found : server;
    }

    /**
     * Where Music Assistant serves its pictures, when the user did not say. Home Assistant shows the
     * player's picture from Music Assistant's own picture proxy, whose address names the server.
     */
    private synchronized void lookForServer() {
        if (host == null || !server.isEmpty() || looking || player.isEmpty()) return;
        looking = true;
        readEntity((ok, data, error) -> foundServer(ok ? text(attributes(data).get("entity_picture")) : ""));
    }

    private synchronized void foundServer(String picture) {
        looking = false;
        if (host == null || !server.isEmpty()) return;
        int at = picture.indexOf("/imageproxy/");
        String address = picture.startsWith("http") && at >= 8 ? picture.substring(0, at) : "";
        // A picture from somewhere else names no server. One that was found stays found.
        if (address.isEmpty() || address.equals(found)) return;
        found = address;
        // The covers of the library come from the proxy from now on, so it is read again.
        load();
    }

    /**
     * The symbol of the item's first genre that belongs to a family, or an empty string when there is
     * none or none of them is known. Music Assistant names a genre as text or as a map with a name.
     */
    private static String genre(Map<?, ?> entry) {
        Object named = entry.get("metadata") instanceof Map ? ((Map<?, ?>) entry.get("metadata")).get("genres") : entry.get("genres");
        if (!(named instanceof List)) return "";
        for (Object one : (List<?>) named) {
            String name = (one instanceof Map ? text(((Map<?, ?>) one).get("name")) : text(one)).toLowerCase(Locale.ROOT);
            for (String[] family : GENRES) {
                for (int word = 2; word < family.length; word++) {
                    if (name.contains(family[word])) return family[1];
                }
            }
        }
        return "";
    }

    /** A color for each service the item is on, in the order Music Assistant lists them. */
    private static List<String> services(Object mappings) {
        Set<String> out = new LinkedHashSet<>();
        if (mappings instanceof List) {
            for (Object mapping : (List<?>) mappings) {
                String domain = domain(mapping);
                if (!domain.isEmpty() && out.size() < 4) out.add(service(domain));
            }
        }
        return new ArrayList<>(out);
    }

    /** The service of a provider mapping, such as "spotify" of "spotify--someone". Empty when it names none. */
    private static String domain(Object mapping) {
        if (!(mapping instanceof Map)) return "";
        Map<?, ?> provider = (Map<?, ?>) mapping;
        String name = text(provider.get("provider_domain"));
        if (name.isEmpty()) name = text(provider.get("provider_instance"));
        int cut = name.indexOf("--");
        return cut > 0 ? name.substring(0, cut) : name;
    }

    private static String service(String domain) {
        String bare = domain.toLowerCase(Locale.ROOT);
        for (String[] known : SERVICES) {
            if (bare.startsWith(known[0])) return known[1];
        }
        return OTHER_SERVICE;
    }

    /** Of a list of provider mappings: the services by name, joined for the badge, and the best audio quality among them. */
    private static String[] sources(List<?> mappings) {
        Set<String> names = new LinkedHashSet<>();
        String best = "";
        long bestScore = 0;
        for (Object mapping : mappings) {
            String domain = domain(mapping).toLowerCase(Locale.ROOT);
            if (domain.isEmpty()) continue;
            String named = domain;
            for (String[] known : SERVICES) {
                if (domain.startsWith(known[0])) {
                    named = known[2];
                    break;
                }
            }
            names.add(named);
            Object format = ((Map<?, ?>) mapping).get("audio_format");
            long score = quality(format).isEmpty() ? 0 : score(format);
            if (score > bestScore) {
                bestScore = score;
                best = quality(format);
            }
        }
        StringBuilder joined = new StringBuilder();
        for (String name : names) {
            if (joined.length() > 0) joined.append(" \u00b7 ");
            joined.append(name);
        }
        return new String[] {joined.toString(), best};
    }

    /** How good a copy sounds: its bit depth times its sample rate, or else its bit rate. */
    private static long score(Object format) {
        if (!(format instanceof Map)) return 0;
        Map<?, ?> f = (Map<?, ?>) format;
        long depth = whole(f.get("bit_depth")), rate = whole(f.get("sample_rate"));
        return depth * rate > 0 ? depth * rate : whole(f.get("bit_rate"));
    }

    /** The audio quality of a copy, such as "FLAC 24/96" or "MP3 320". Empty when the server does not say. */
    private static String quality(Object format) {
        if (!(format instanceof Map)) return "";
        Map<?, ?> f = (Map<?, ?>) format;
        String type = text(f.get("content_type")).toLowerCase(Locale.ROOT);
        String codec = type.substring(type.indexOf('/') + 1);
        if (codec.startsWith("x-")) codec = codec.substring(2);
        for (String[] known : CODECS) {
            if (codec.startsWith(known[0])) {
                codec = known[1];
                break;
            }
        }
        if (codec.isEmpty()) return "";
        long depth = whole(f.get("bit_depth")), rate = whole(f.get("sample_rate")), bits = whole(f.get("bit_rate"));
        if (depth > 0 && rate > 0) return codec + " " + depth + "/" + Math.round(rate / 1000.0);
        if (bits > 0) return codec + " " + Math.round(bits / 1000.0);
        return codec.toUpperCase(Locale.ROOT);
    }

    /** Alphabetical, the way the device's language sorts. The second line is the artist of an album. */
    private void sort() {
        Comparator<Map<String, Object>> byName = (a, b) -> collator.compare(text(a.get("name")), text(b.get("name")));
        if (!ADDED.equals(order)) {
            Comparator<Map<String, Object>> albums = "Name".equals(order) ? byName : (a, b) -> {
                int byArtist = collator.compare(text(a.get("sub")), text(b.get("sub")));
                return byArtist != 0 ? byArtist : byName.compare(a, b);
            };
            Collections.sort(shelf.get("albums"), albums);
        }
        Collections.sort(shelf.get("playlists"), byName);
        Collections.sort(shelf.get("radios"), byName);
    }

    /** ks://plugin/music-shelf/letter/&lt;A&gt;: the row starts with the items whose artist or name begin so. */
    private void jump(List<String> args) {
        String picked = args.isEmpty() ? "" : args.get(0).toUpperCase(Locale.ROOT);
        if (picked.length() != 1 || picked.charAt(0) < 'A' || picked.charAt(0) > 'Z') return;
        // Tapping the letter that is on shows the whole row again.
        letter = picked.equals(letter) ? "" : picked;
        keepLetter();
        // The row starts over, so the item that is out goes back first.
        shelve();
        publishAlbum();
        unfold();
    }

    /** After the library or the row changed: the letter that is on still names where the row starts. */
    private void keepLetter() {
        start = firstWith(letter);
        if (start < 0) {
            letter = "";
            start = 0;
        }
    }

    /** The row starts over at its left: its first few spines, then the rest a moment later. */
    private void unfold() {
        rowStarts(0);
    }

    private synchronized void rowStarts(int tries) {
        final int ticket = ++jumps;
        if (unfolding != null) unfolding.cancel(false);
        window = 0;
        if (!publishLibrary(loading)) {
            // Kiosk Satellite took too many changes this second. The row starts over a moment later.
            if (tries < RETRIES) {
                unfolding = timer.schedule(() -> rowStarts(tries + 1), RETRY_MS, TimeUnit.MILLISECONDS);
            } else {
                window = 1;
            }
            return;
        }
        unfolding = timer.schedule(() -> rest(ticket, 0), UNFOLD_MS, TimeUnit.MILLISECONDS);
    }

    private synchronized void rest(int ticket, int tries) {
        unfolding = null;
        if (ticket != jumps || host == null) return;
        window = 1;
        if (publishLibrary(loading) || tries >= RETRIES) return;
        // Kiosk Satellite took too many changes this second. The rest of the row follows a moment later.
        unfolding = timer.schedule(() -> rest(ticket, tries + 1), RETRY_MS, TimeUnit.MILLISECONDS);
    }

    /** Where the items with that letter begin in the row that shows, or -1. Albums go by artist. */
    private int firstWith(String with) {
        if (with.isEmpty()) return 0;
        List<Map<String, Object>> items = shelf.get(tab);
        for (int place = 0; place < items.size(); place++) {
            if (with.equals(firstLetter(key(items.get(place))))) return place;
        }
        return -1;
    }

    /** The letters the index offers for the row that shows, so it leaves out the ones without an item. */
    private String letters() {
        StringBuilder out = new StringBuilder();
        for (Map<String, Object> item : shelf.get(tab)) {
            String found = firstLetter(key(item));
            if (!found.isEmpty() && out.indexOf(found) < 0) out.append(found);
        }
        return out.toString();
    }

    /** What an item is found by: the artist of an album, else its name. */
    private String key(Map<String, Object> item) {
        String by = "albums".equals(tab) ? text(item.get("sub")) : "";
        return by.isEmpty() ? text(item.get("name")) : by;
    }

    /** The letter an item is under, as the index writes it. Empty for anything but A to Z. */
    private static String firstLetter(String of) {
        if (of.isEmpty()) return "";
        String plain = Normalizer.normalize(of.substring(0, 1), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
        return plain.length() == 1 && plain.charAt(0) >= 'A' && plain.charAt(0) <= 'Z' ? plain : "";
    }

    /**
     * ks://plugin/music-shelf/open/&lt;row&gt;/&lt;place&gt;/&lt;height&gt;: the item at that place of that shelf row
     * comes out. The height is how tall the shelf is, which the spine's tap names: the cover is made
     * as wide. Without it the view takes a guess.
     */
    private void pullOut(List<String> args) {
        if (args.size() < 2) return;
        String row = kind(args.get(0));
        int place = (int) whole(args.get(1));
        List<Map<String, Object>> items = shelf.get(row);
        if (place < 0 || place >= items.size()) return;
        shelve();
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : new String[] {"uri", "name", "sub", "img", "bg", "fg", "ac", "id", "p", "year", "sv"}) {
            if (items.get(place).containsKey(key)) out.put(key, items.get(place).get(key));
        }
        out.put("tab", row);
        out.put("i", Integer.valueOf(place));
        long height = args.size() > 2 ? whole(args.get(2)) : 0;
        if (height > 0) out.put("h", Long.valueOf(Math.min(height, 4000)));
        // The view draws the cover as narrow as the spine it came out of, then it unfolds.
        out.put("opening", Boolean.TRUE);
        out.put("loading", Boolean.TRUE);
        album = out;
        publishAlbum();
        armClose();
        final int ticket = opened;
        revealing = timer.schedule(() -> unfolded(ticket, 0), REVEAL_MS, TimeUnit.MILLISECONDS);
        readTracks(out, ticket);
    }

    /** The view has drawn the narrow cover: the item that is out may unfold. */
    private synchronized void unfolded(int ticket, int tries) {
        revealing = null;
        if (ticket != opened || host == null || album == null) return;
        album.remove("opening");
        if (publishAlbum() || tries >= RETRIES) return;
        // Kiosk Satellite took too many changes this second. Without this the cover would stay narrow.
        revealing = timer.schedule(() -> unfolded(ticket, tries + 1), RETRY_MS, TimeUnit.MILLISECONDS);
    }

    private void readTracks(Map<String, Object> out, int ticket) {
        int row = Arrays.asList(KINDS).indexOf(out.get("tab"));
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("item_id", text(out.get("id")));
        args.put("provider_instance_id_or_domain", text(out.get("p")).isEmpty() ? "library" : text(out.get("p")));
        args.put("limit", MAX_TRACKS);
        try {
            host.maCall(TRACK_COMMANDS[row], args, (ok, data, error) -> tracks(ok, data, error, ticket));
        } catch (RuntimeException failed) {
            tracks(false, null, failed.toString(), ticket);
        }
    }

    private synchronized void tracks(boolean ok, Object data, String error, int ticket) {
        if (host == null || album == null || ticket != opened) return;
        if (!ok) {
            album.put("loading", Boolean.FALSE);
            album.put("trouble", describe(error));
            publishAlbum();
            return;
        }
        List<Map<String, Object>> tracks = new ArrayList<>();
        List<Object> mappings = new ArrayList<>();
        long seconds = 0;
        for (Object entry : list(data, "tracks")) {
            if (!(entry instanceof Map) || tracks.size() >= MAX_TRACKS) continue;
            Map<?, ?> track = (Map<?, ?>) entry;
            String title = text(track.get("name"));
            if (title.isEmpty()) continue;
            long length = whole(track.get("duration"));
            seconds += length;
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("n", Integer.valueOf(tracks.size() + 1));
            line.put("title", clip(title, 120));
            line.put("dur", clock(length));
            line.put("uri", text(track.get("uri")));
            tracks.add(line);
            if (track.get("provider_mappings") instanceof List) {
                mappings.addAll((List<?>) track.get("provider_mappings"));
            }
        }
        StringBuilder meta = new StringBuilder();
        if (album.get("year") instanceof Number) meta.append(((Number) album.get("year")).intValue()).append(" \u00b7 ");
        meta.append(tracks.size()).append(tracks.size() == 1 ? " track" : " tracks");
        if (seconds > 0) meta.append(" \u00b7 ").append(Math.round(seconds / 60.0)).append(" min");
        album.put("meta", meta.toString());
        album.put("tracks", tracks);
        // Which services the item is on, and its best copy, are named by its tracks.
        String[] sources = sources(mappings);
        album.put("badge", sources[0]);
        album.put("q", sources[1]);
        if (!mappings.isEmpty()) album.put("sv", services(mappings));
        album.put("loading", Boolean.FALSE);
        publishAlbum();
    }

    /** ks://plugin/music-shelf/track/&lt;number&gt;: the item that is out plays from that track. */
    private void playTrack(List<String> args) {
        if (album == null || player.isEmpty() || args.isEmpty()) return;
        armClose();
        String trackUri = trackUri(args.get(0));
        if (trackUri.isEmpty()) {
            playAlbum();
            return;
        }
        // Home Assistant plays the whole item. Music Assistant can also start it at one track,
        // on the queue the player's entity names.
        final String media = text(album.get("uri"));
        played = true;
        readEntity((ok, data, error) -> queue(ok ? queueOf(data) : "", media, trackUri, "replace"));
    }

    /** press/hold/&lt;number&gt;: the template asks whether to play it next or at the end. */
    private void ask(List<String> args) {
        if (album == null || args.isEmpty() || trackUri(args.get(0)).isEmpty()) return;
        armClose();
        album.put("ask", Integer.valueOf((int) whole(args.get(0))));
        publishAlbum();
    }

    /** press/cancel, press/playnext/&lt;number&gt; and press/append/&lt;number&gt; answer that question. */
    private void answer(String option, List<String> args) {
        if (album == null) return;
        armClose();
        album.remove("ask");
        publishAlbum();
        if (option == null || args.isEmpty() || player.isEmpty()) return;
        String trackUri = trackUri(args.get(0));
        if (trackUri.isEmpty()) return;
        readEntity((ok, data, error) -> queue(ok ? queueOf(data) : "", trackUri, null, option));
    }

    /** Plays media on the player's queue through Music Assistant, or the whole item through Home Assistant. */
    private void queue(String queue, String media, String trackUri, String option) {
        if (host == null) return;
        if (queue.isEmpty()) {
            if (trackUri == null) playAlbum();
            else status("The player has no Music Assistant queue to add to", true);
            return;
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("queue_id", queue);
        args.put("media", media);
        if (trackUri != null) args.put("start_item", trackUri);
        args.put("option", option);
        try {
            host.maCall("player_queues/play_media", args, (ok, data, error) -> {
                if (!ok && "replace".equals(option)) playAlbum();
                else failed(ok, error, "play_media");
                readQueueSoon();
            });
        } catch (RuntimeException exception) {
            if ("replace".equals(option)) playAlbum();
            else failed(false, exception.toString(), "play_media");
        }
    }

    /** The whole item from the start, through Home Assistant. */
    private void playAlbum() {
        if (album == null) return;
        played = true;
        armClose();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("media_content_id", text(album.get("uri")));
        data.put("media_content_type", "music");
        call("play_media", data);
        readQueueSoon();
    }

    /**
     * The play button of the item that is out. It pauses what plays, goes on with the item where it
     * was paused, and starts the item when the player plays something else or nothing.
     */
    private void playOrPause() {
        armClose();
        if (album == null || player.isEmpty()) {
            call("media_play_pause", Collections.<String, Object>emptyMap());
            return;
        }
        readEntity((ok, data, error) -> {
            if (!ok) {
                call("media_play_pause", Collections.<String, Object>emptyMap());
            } else if ("playing".equals(stateOf(data))) {
                call("media_pause", Collections.<String, Object>emptyMap());
            } else if ("paused".equals(stateOf(data)) && playsThis(data)) {
                call("media_play", Collections.<String, Object>emptyMap());
            } else {
                playAlbum();
            }
        });
    }

    /** Previous and next skip within the item that is out. While the player plays something else they do nothing. */
    private void step(String service) {
        armClose();
        readEntity((ok, data, error) -> {
            if (ok && playsThis(data)) call(service, Collections.<String, Object>emptyMap());
        });
    }

    private void toggleMute() {
        armClose();
        readEntity((ok, data, error) -> {
            boolean muted = ok && Boolean.TRUE.equals(attributes(data).get("is_volume_muted"));
            call("volume_mute", Collections.singletonMap("is_volume_muted", (Object) Boolean.valueOf(!muted)));
        });
    }

    private void toggleShuffle() {
        armClose();
        readEntity((ok, data, error) -> {
            boolean on = ok && Boolean.TRUE.equals(attributes(data).get("shuffle"));
            String queue = ok ? queueOf(data) : "";
            if (host == null) return;
            if (queue.isEmpty()) {
                call("shuffle_set", Collections.singletonMap("shuffle", (Object) Boolean.valueOf(!on)));
            } else {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("queue_id", queue);
                args.put("shuffle_enabled", Boolean.valueOf(!on));
                host.maCall("player_queues/shuffle", args, (done, result, failure) -> failed(done, failure, "shuffle"));
            }
            // With shuffle on, the item shows its tracks in the order the queue plays them.
            readQueueSoon();
        });
    }

    /** The queue of the player, a moment after something was started. */
    private void readQueueSoon() {
        if (host == null) return;
        if (queueRead != null) queueRead.cancel(false);
        queueRead = timer.schedule(this::readQueue, QUEUE_MS, TimeUnit.MILLISECONDS);
    }

    private synchronized void readQueue() {
        if (host == null || album == null || player.isEmpty()) return;
        final int ticket = opened;
        readEntity((ok, data, error) -> {
            String queue = ok ? queueOf(data) : "";
            if (queue.isEmpty() || host == null) return;
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("queue_id", queue);
            args.put("limit", 300);
            host.maCall("player_queues/items", args, (done, result, failure) -> queued(done, result, ticket));
        });
    }

    private synchronized void queued(boolean ok, Object result, int ticket) {
        if (!ok || host == null || album == null || ticket != opened) return;
        List<String> uris = new ArrayList<>();
        for (Object entry : list(result, "items")) {
            if (entry instanceof Map) uris.add(text(((Map<?, ?>) entry).get("uri")));
        }
        album.put("queue", uris);
        publishAlbum();
    }

    private static String stateOf(Object data) {
        return data instanceof Map ? text(((Map<?, ?>) data).get("state")) : "";
    }

    /** The Music Assistant queue a Music Assistant player's entity names. */
    private static String queueOf(Object data) {
        return text(attributes(data).get("active_queue"));
    }

    private static Map<?, ?> attributes(Object data) {
        Object attributes = data instanceof Map ? ((Map<?, ?>) data).get("attributes") : null;
        return attributes instanceof Map ? (Map<?, ?>) attributes : Collections.emptyMap();
    }

    /** Reads the player's entity in Home Assistant. data is {entityId, status, state, attributes, ...}. */
    private void readEntity(PluginHost.CommandCallback then) {
        if (host == null || player.isEmpty()) {
            then.onResult(false, null, "No player");
            return;
        }
        Map<String, Object> read = new LinkedHashMap<>();
        read.put("entityId", player);
        try {
            host.executeCommand("getHaEntityState", read, then);
        } catch (RuntimeException failed) {
            then.onResult(false, null, failed.toString());
        }
    }

    private void volume(List<String> args) {
        Double percent = number(args);
        if (percent != null) {
            double level = Math.max(0.0, Math.min(1.0, percent / 100.0));
            call("volume_set", Collections.singletonMap("volume_level", (Object) Double.valueOf(level)));
        }
    }

    private void seek(List<String> args) {
        Double place = number(args);
        if (place != null && place >= 0) {
            call("media_seek", Collections.singletonMap("seek_position", (Object) Double.valueOf(Math.floor(place))));
        }
    }

    /** A service of the player's entity in Home Assistant. A touch: the item stays out a while longer. */
    private void call(String service, Map<String, Object> data) {
        if (host == null || player.isEmpty()) return;
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", "call_service");
        message.put("domain", "media_player");
        message.put("service", service);
        message.put("service_data", data);
        message.put("target", Collections.singletonMap("entity_id", player));
        try {
            host.haCall(message, (ok, result, error) -> failed(ok, error, service));
        } catch (RuntimeException exception) {
            failed(false, exception.toString(), service);
        }
        armClose();
    }

    private synchronized void failed(boolean ok, String error, String service) {
        if (ok || host == null) return;
        host.status(service + " failed: " + error, true);
    }

    private void status(String message, boolean error) {
        if (host != null) host.status(message, error);
    }

    /** The SHELF pill: what plays of the item that is out stops, and the item goes back. */
    private void stopAndShelve() {
        final String name = album == null ? "" : text(album.get("name"));
        readEntity((ok, data, error) -> {
            if (ok && playsName(data, name)) call("media_stop", Collections.<String, Object>emptyMap());
        });
        shelve();
        publishAlbum();
    }

    /** The URI of a track of the item that is out by its number in the list, or empty. */
    private String trackUri(String number) {
        if (album == null) return "";
        Object lines = album.get("tracks");
        int which = (int) whole(number);
        return lines instanceof List && which >= 1 && which <= ((List<?>) lines).size()
            && ((List<?>) lines).get(which - 1) instanceof Map
            ? text(((Map<?, ?>) ((List<?>) lines).get(which - 1)).get("uri")) : "";
    }

    /** Puts the item back. */
    private void shelve() {
        opened++;
        album = null;
        played = false;
        if (closesAt != null) closesAt.cancel(false);
        closesAt = null;
        if (revealing != null) revealing.cancel(false);
        revealing = null;
    }

    /** The item goes back by itself once nobody touched it for a while. */
    private void armClose() {
        if (closesAt != null) closesAt.cancel(false);
        closesAt = null;
        if (album == null || played || closeAfter <= 0) return;
        closesAt = timer.schedule(this::shelveWhenIdle, closeAfter * 1000L, TimeUnit.MILLISECONDS);
    }

    private synchronized void shelveWhenIdle() {
        closesAt = null;
        if (host == null || album == null) return;
        readEntity((ok, data, error) -> {
            boolean plays = ok && playsThis(data);
            if (plays) played = true;
            // Nothing of this item plays, so it goes back. Otherwise it stays out a while longer.
            if (!plays) {
                shelve();
                publishAlbum();
            } else {
                armClose();
            }
        });
    }

    /** The player plays the item that is out, so it stays out even while it is paused. */
    private boolean playsThis(Object data) {
        return album != null && playsName(data, text(album.get("name")));
    }

    /** Whether the player plays the item with that name. An album's name carries its version in brackets. */
    private static boolean playsName(Object data, String name) {
        if (name.isEmpty()) return false;
        String albumName = text(attributes(data).get("media_album_name"));
        String playlist = text(attributes(data).get("media_playlist"));
        String station = text(attributes(data).get("media_channel"));
        return (!albumName.isEmpty() && (name.equalsIgnoreCase(albumName) || name.startsWith(albumName + " (")))
            || (!playlist.isEmpty() && playlist.equalsIgnoreCase(name))
            || (!station.isEmpty() && station.equalsIgnoreCase(name));
    }

    /** The shelf as the view reads it. False when Kiosk Satellite took too many changes this second. */
    private boolean publishLibrary(boolean busy) {
        if (host == null) return true;
        Map<String, List<Map<String, Object>>> lists = shelf;
        boolean taken = false;
        while (!taken) {
            Map<String, Object> data = new LinkedHashMap<>();
            for (String kind : KINDS) data.put(kind, new ArrayList<>(lists.get(kind)));
            data.put("tab", tab);
            data.put("letter", letter);
            data.put("start", Integer.valueOf(start));
            data.put("window", Integer.valueOf(window));
            data.put("letters", letters());
            data.put("loading", busy ? Boolean.TRUE : Boolean.FALSE);
            data.put("error", loadError);
            data.put("last", last);
            // A card on a native dashboard does not read the plugin's settings, so these come along.
            data.put("player", player);
            data.put("look", look);
            data.put("debug", Boolean.valueOf(debug));
            if (debug) data.put("at", base());
            try {
                host.publishCardData(LIBRARY, data);
                taken = true;
            } catch (IllegalArgumentException tooLarge) {
                // A huge library: keep the first half of each kind and try again.
                if (lists.get("albums").size() <= 1 && lists.get("playlists").size() <= 1) {
                    host.log("Music Shelf: the library is too large to show: " + tooLarge.getMessage());
                    break;
                }
                Map<String, List<Map<String, Object>>> half = new LinkedHashMap<>();
                for (String kind : KINDS) {
                    List<Map<String, Object>> list = lists.get(kind);
                    half.put(kind, new ArrayList<>(list.subList(0, list.size() / 2)));
                }
                lists = half;
            } catch (RuntimeException refused) {
                host.log("Music Shelf: the shelf could not be updated: " + refused);
                break;
            }
        }
        if (!taken) return false;
        if (loadError != null) {
            status("The shelf could not be loaded. " + loadError, true);
        } else if (shelf.get("albums").isEmpty() && shelf.get("playlists").isEmpty() && shelf.get("radios").isEmpty()) {
            status(busy ? "Loading your music from Music Assistant..." : "Your Music Assistant library is empty", false);
        } else {
            status(shelf.get("albums").size() + " albums, " + shelf.get("playlists").size()
                + " playlists, " + shelf.get("radios").size() + " radio stations", false);
        }
        return true;
    }

    /** The item that is out as the view reads it, or that there is none. False when Kiosk Satellite took too many changes this second. */
    private boolean publishAlbum() {
        if (host == null) return true;
        try {
            if (album == null) {
                host.removeCardData(ALBUM);
            } else {
                host.publishCardData(ALBUM, new LinkedHashMap<>(album));
            }
            return true;
        } catch (RuntimeException refused) {
            host.log("Music Shelf: the album could not be updated: " + refused);
            return false;
        }
    }

    private static String describe(String error) {
        String code = text(error);
        int cut = code.indexOf(':');
        if (cut > 0) code = code.substring(0, cut);
        switch (code) {
            case "not_configured":
                return "Music Assistant is not set up on this kiosk. Open Settings > Media Player and enter the server address and a token.";
            case "auth_invalid":
                return "Music Assistant refused the kiosk's token. Check it under Settings > Media Player.";
            case "unreachable":
            case "timeout":
            case "connection_lost":
                return "Music Assistant did not answer. Is the server online?";
            case "not_allowed":
                return "This Kiosk Satellite release does not let plugins read the Music Assistant library.";
            default:
                return "Music Assistant: " + (code.isEmpty() ? "unknown error" : code);
        }
    }

    /** A list as the server sent it: itself, or under a key of the map that wraps it. */
    private static List<?> list(Object data, String key) {
        if (data instanceof List) return (List<?>) data;
        if (data instanceof Map && ((Map<?, ?>) data).get(key) instanceof List) return (List<?>) ((Map<?, ?>) data).get(key);
        return Collections.emptyList();
    }

    /** The arguments of a dashboard link: args holds the parts after the command. */
    private static List<String> strings(Map<String, Object> arguments) {
        List<String> out = new ArrayList<>();
        if (arguments == null || !(arguments.get("args") instanceof List)) return out;
        for (Object part : (List<?>) arguments.get("args")) {
            if (part instanceof String && !((String) part).isEmpty()) out.add((String) part);
        }
        return out;
    }

    private static String kind(String value) {
        for (String kind : KINDS) if (kind.equals(value)) return kind;
        return "albums";
    }

    /** A number as the link gives it, such as "12" or "0.5", or null. */
    private static Double number(List<String> args) {
        if (args.isEmpty()) return null;
        try {
            return Double.valueOf(args.get(0));
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /** A number as the server or the link gives it, as a whole number, 0 when it is none. */
    private static long whole(Object value) {
        if (value instanceof Number) return ((Number) value).longValue();
        if (value instanceof String) {
            try {
                return (long) Double.parseDouble((String) value);
            } catch (NumberFormatException notANumber) {
                return 0;
            }
        }
        return 0;
    }

    private static String clock(long seconds) {
        return seconds <= 0 ? "" : seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private static String text(Object value) {
        return value instanceof String ? (String) value : "";
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
