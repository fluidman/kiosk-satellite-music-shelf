// SPDX-License-Identifier: Apache-2.0
package io.github.fluidman.musicshelf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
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

    private static final String[] KINDS = {"albums", "playlists", "radios", "audiobooks", "podcasts"};
    private static final String[] COMMANDS = {
        "music/albums/library_items", "music/playlists/library_items", "music/radios/library_items",
        "music/audiobooks/library_items", "music/podcasts/library_items"
    };
    /**
     * What asks for the tracks of an item. The chapters of an audiobook are not tracks of their own:
     * they are places in the book, which come with the book itself, see readChapters. The episodes
     * of a podcast come as a list of their own, see SHOW_COMMANDS.
     */
    private static final String[] TRACK_COMMANDS = {
        "music/albums/album_tracks", "music/playlists/playlist_tracks", "music/radios/radio_tracks",
        "music/albums/album_tracks", ""
    };
    /** What asks for the episodes of a podcast, the newest first. Servers name the command differently. */
    private static final String[] SHOW_COMMANDS = {"music/podcasts/podcast_episodes", "music/podcasts/episodes"};
    /**
     * How many spines a page of the shelf holds at most, the ones that turn included, and how many
     * of a kind are read from Music Assistant at once. The view draws 50 spines per repeat, four of
     * them. A larger library stands on the pages behind it.
     */
    private static final int MAX_ITEMS = 200;
    /** How many podcasts a page of the shelf holds at most: a repeat draws 50 covers. */
    private static final int MAX_SHOWS = 50;
    /** The host takes 64 KB for all keys of a plugin together. */
    private static final int MAX_CHARS = 48000;
    /** How many of a kind are read at most, however large the library is. */
    private static final int MAX_LIBRARY = 5000;
    /**
     * How many pages of the library are read at once. Kiosk Satellite takes eight commands at once
     * from a plugin; the shelf reads the view, the cards, the player and the library's events beside.
     */
    private static final int LIBRARY_CALLS = 3;
    /** Rows of the track list at once, the two that turn the page included. */
    private static final int MAX_TRACKS = 100;
    /** How many tracks of an item are read at once, and kept at most, however long it is. */
    private static final int TRACK_PAGE = 500;
    private static final int MAX_ALL_TRACKS = 5000;
    /**
     * The two spines and the two lines that are no item: the last of a page turns to the next, the
     * first to the one before. They stand as URIs where an item has its own, so the template knows them.
     */
    private static final String MORE = "shelf://more";
    private static final String BACK = "shelf://back";
    /** What the turning spines are called by kind: More albums, Previous stations. */
    private static final String[] KIND_WORDS = {"albums", "playlists", "stations", "audiobooks", "podcasts"};
    /** What the rows are called on the switch of the view, by kind. */
    private static final String[] KIND_LABELS = {"ALBUMS", "PLAYLISTS", "RADIO", "AUDIOBOOKS", "PODCASTS"};
    /** The list of the rows closes by itself after this long. */
    private static final long MENU_MS = 8000L;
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

    /**
     * The owners that are services, as a playlist names its owner. A service's playlist shows its cover in
     * its cassette's label; a person's has none there.
     */
    private static final Set<String> SERVICE_OWNERS = new LinkedHashSet<>(Arrays.asList(
        "spotify", "qobuz", "tidal", "deezer", "apple music", "youtube", "youtube music", "amazon music",
        "jellyfin", "plexamp", "tunein", "soundcloud"));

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
    /** The symbol of an item whose genre is not known, one for each kind. Playlists are cassettes, audiobooks books. */
    private static final String[] KIND_ICONS = {"mdi:album", "mdi:cassette", "mdi:radio", "mdi:book-open-variant",
        "mdi:podcasting"};
    /**
     * While a playlist is out, the player is read this often, so that the tape of the cassette stands
     * where the track that plays is in the playlist.
     */
    private static final long TAPE_MS = 4000L;
    /** A cover on the podcast shelf that was tapped stands out until it is tapped again, or this long passed. */
    private static final long PICK_MS = 6000L;
    /** How many episodes the player's queue takes from the one that starts, on to the newest. */
    private static final int SHOW_QUEUE = 20;
    /**
     * How many episodes of a podcast are asked for at a time. An episode carries its show notes, so a
     * page of them is heavy, and Kiosk Satellite takes 512 KB for an answer.
     */
    private static final int SHOW_PAGE = 40;
    /** The smallest page of episodes that is asked for again where an answer was too large. */
    private static final int SHOW_FLOOR = 5;
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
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
    /** The rows that have content, as the library was read last. The switch of the view shows these alone. */
    private final List<String> rows = new ArrayList<>();
    /**
     * The list of the rows is open. Where the switch is too wide for the screen, the view shows one
     * row and a list of the others, which this says is open.
     */
    private boolean menu;
    private ScheduledFuture<?> menuShuts;
    /** Albums are read as summaries once the full records did not fit the answer. */
    private boolean slimAlbums;
    /** Podcasts are read as summaries in the same case, which may leave out their count of episodes. */
    private boolean slimShows;
    /** Which of SHOW_COMMANDS the server answers. */
    private int episodesCommand;
    /**
     * The episode of the podcast that is out that comes next, as the server names it: the oldest that
     * was not played to the end. The list reads the newest episodes first, a page at a time, so that
     * one may not be in it yet, or not in it at all.
     */
    private boolean nextIn;
    private String nextUri = "";
    /** The letter of the index that is on, and where the row starts in its page because of it. */
    private String letter = "";
    private int start;
    /** Where the page of the row that shows begins in the whole list of its kind. */
    private int from;
    /**
     * How many spines a page holds at most. A page stands shorter where the shelf and the item that
     * is out together are more than the host takes for the data of a plugin.
     */
    private int room = MAX_ITEMS;
    /** The rest of the library is still being read in pages behind the first page of each kind. */
    private boolean fetching;
    /** The pages of the library still to ask for, each a kind and an offset, and how many are asked for now. */
    private final List<int[]> waiting = new ArrayList<>();
    private int asking;
    private int firstLeft;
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
    /** How many pages of the library are still to come, those asked for already and those waiting to be. */
    private int callsLeft;
    private long loadedAt;
    private ScheduledFuture<?> settled;
    private ScheduledFuture<?> unfolding;
    /** The cover of the item that is out is still as narrow as its spine. */
    private ScheduledFuture<?> revealing;
    private ScheduledFuture<?> queueRead;
    /** The player is read now and then while a playlist is out. */
    private ScheduledFuture<?> tapeRead;
    /** What the cassette that is out waits for before it plays: the player's entity and its tracks, both read. */
    private boolean playerIn, tracksIn, began;
    private boolean playerOk;
    private Object playerReading;
    private ScheduledFuture<?> closesAt;
    private String loadError;
    /** What the template last asked for. The view shows it with the readings on. */
    private String last = "";
    /** The item that is out, or null. */
    private Map<String, Object> album;
    /** The host holds the data of the item that is out. */
    private boolean albumOut;
    /** Every track of the item that is out, and where the page of its list begins. */
    private final List<Map<String, Object>> allTracks = new ArrayList<>();
    private int tfrom;
    /** How long the tracks of the item that is out take together, and where its first tracks are on. */
    private long trackSeconds;
    private final List<Object> trackMappings = new ArrayList<>();
    /** The queue of the player as it was read, to show the tracks of the page in the order it plays them. */
    private final List<String> queueUris = new ArrayList<>();
    /** How long each track of the item that is out is, by its URI. */
    private final Map<String, Long> trackLengths = new HashMap<>();
    /** The ids the providers give the tracks of the item that is out, by the tracks' URIs as Music Assistant names them. */
    private final Map<String, Set<String>> trackIds = new HashMap<>();
    /**
     * Where each chapter of the audiobook that is out begins and ends, in seconds, as the lines of the
     * list say. The copy of the book on its provider, for where the book as the library keeps it
     * names no chapters.
     */
    private final List<Double> chapterStarts = new ArrayList<>();
    /** Whether the audiobook that is out names its chapters. One that does not is one line in the list. */
    private boolean namedChapters;
    private Map<?, ?> bookCopy;
    /**
     * Where the tape of a playlist that is out stands: the seconds of its tracks before the one that
     * plays, in the order the player plays them.
     */
    private long before;
    /** The item that is out did not fit beside the shelf with its tracks twice, so the order of the queue is left out. */
    private boolean queueDropped;
    /** The track list shows only its first lines until the view has drawn them so. */
    private ScheduledFuture<?> listing;
    /** How many tracks a page of the open item holds. Less than TRACK_PAGE where Kiosk Satellite took a page of that many as too large. */
    private int trackPage = TRACK_PAGE;
    /** The item that is out plays, or was started from here. It stays out, also once the player stops it. */
    private boolean played;
    /** Counts the items pulled out, so a late answer never lands on another one. */
    private int opened;
    /**
     * The podcast whose cover was tapped on the shelf and stands out. Null when none does.
     */
    private String picked;
    private ScheduledFuture<?> unpicks;

    /** How tall the shelf was said to be, from the plugin's storage. Zero where that says nothing. */
    private long keptShelf() {
        try {
            Path file = Paths.get(host.dataDirectory(), SHELF_FILE);
            String kept = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).trim();
            return Math.min(Math.max(whole(kept), 0), 4000);
        } catch (RuntimeException | IOException failed) {
            return 0;
        }
    }

    /** Takes how tall the shelf is, and keeps it, so that the covers stand right from the next start. */
    private void rememberShelf(long height) {
        if (height <= 0 || height == shelfHeight) return;
        shelfHeight = height;
        try {
            Path dir = Paths.get(host.dataDirectory());
            Files.createDirectories(dir);
            Files.write(dir.resolve(SHELF_FILE), Long.toString(height).getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException | IOException failed) {
            // Kept for this run only.
        }
    }
    /**
     * How tall the shelf is, as the drawing over it says when a spine or a cover is tapped. A cover
     * comes out with that, for an image cannot say how tall it is, and the covers of the podcasts
     * stand as magazines by it. It is kept in the plugin's own storage, so that they stand so from
     * the first, before any tap.
     */
    private long shelfHeight;
    private static final String SHELF_FILE = "shelf-height";

    public MusicShelfPlugin() {
        collator.setStrength(Collator.PRIMARY);
        for (String kind : KINDS) shelf.put(kind, new ArrayList<Map<String, Object>>());
    }

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        shelfHeight = keptShelf();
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
     * open/&lt;row&gt;/more and open/&lt;row&gt;/back turn to the next page of the row, or to the one before.
     * open/&lt;row&gt;/&lt;place&gt;/&lt;height&gt; pulls out the item at that place of the page that shows,
     * where the height is how tall the shelf is. A row that does not show, as a gesture may name
     * one, shows from its start first.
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
        if ("more".equals(second) || "back".equals(second)) {
            turn(which, "more".equals(second));
            return;
        }
        boolean jumping = second.length() == 1 && Character.isLetter(second.charAt(0));
        // A jump toggles the letter that is on, so a row keeps the one it has.
        if (jumping && !which.equals(tab)) {
            tab = which;
            letter = "";
            start = 0;
            menu(false);
        }
        if (jumping) jump(args.subList(1, args.size()));
        else pullOut(args);
    }

    /** Shows a row from its start, as choosing one of the shelf's rows does. The list of the rows closes. */
    private void showRow(String which) {
        tab = which;
        menu(false);
        letter = "";
        from = 0;
        start = 0;
        shelve();
        unfold();
        publishAlbum();
    }

    /**
     * The next page of a row, or the one before. The page that comes begins with the spine that turns
     * back, and ends with the one that turns forward where more items are.
     */
    private void turn(String which, boolean forward) {
        tab = which;
        menu(false);
        letter = "";
        List<Map<String, Object>> items = shelf.get(which);
        int next = forward ? pageEnd(which, from) : before(which);
        if (next == from || next >= items.size()) return;
        from = next;
        start = 0;
        shelve();
        publishAlbum();
        unfold();
    }

    /**
     * press/&lt;button&gt; runs a button of the shelf: refresh, play, track/&lt;number&gt;, hold/&lt;number&gt;,
     * cancel, playnext/&lt;number&gt;, append/&lt;number&gt;, previous, next, mute, volume/&lt;percent&gt;,
     * seek/&lt;seconds&gt;, shuffle, more, back, pick and rows. Each does what its name says; more and back turn
     * the page of the track list, pick is a tap on a cover of the podcast shelf, and rows opens and
     * closes the list of the rows.
     */
    private void press(List<String> args) {
        if (args.isEmpty()) return;
        List<String> rest = args.subList(1, args.size());
        switch (args.get(0)) {
            case "refresh":
                load();
                break;
            case "pick":
                pick(rest);
                break;
            case "play":
                // A tap on the cover: the item from its start. An audiobook goes on where it was left
                // unless the cover is tapped, which starts it over.
                playAlbum(album != null && "audiobooks".equals(album.get("tab")));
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
            case "more":
                turnTracks(true);
                break;
            case "back":
                turnTracks(false);
                break;
            case "rows":
                menu(!menu);
                break;
            default:
                break;
        }
    }

    /** The list of the rows opens or closes. Open, it closes by itself after a while. */
    private void menu(boolean open) {
        if (menuShuts != null) menuShuts.cancel(false);
        menuShuts = null;
        if (menu == open) return;
        menu = open;
        if (open) menuShuts = timer.schedule(this::shutMenu, MENU_MS, TimeUnit.MILLISECONDS);
        publishLibrary(loading);
    }

    private synchronized void shutMenu() {
        menuShuts = null;
        menu(false);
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
        if (menuShuts != null) menuShuts.cancel(false);
        menuShuts = null;
        menu = false;
        if (revealing != null) revealing.cancel(false);
        revealing = null;
        if (listing != null) listing.cancel(false);
        listing = null;
        if (queueRead != null) queueRead.cancel(false);
        queueRead = null;
        if (tapeRead != null) tapeRead.cancel(false);
        tapeRead = null;
        // The host is gone, so nothing is published anymore from here on.
        host = null;
        shelve();
        if (timer != null) timer.shutdownNow();
        timer = null;
        albumOut = false;
        room = MAX_ITEMS;
        shelfHeight = 0;
        episodesCommand = 0;
        shown = false;
        cardShown = 0;
        listening = false;
        found = "";
        looking = false;
        loading = false;
        fetching = false;
        waiting.clear();
        asking = 0;
        callsLeft = 0;
        firstLeft = 0;
        from = 0;
        tfrom = 0;
        allTracks.clear();
        queueUris.clear();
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

    /**
     * Reads the kinds from Music Assistant, a page at a time. The shelf stands as soon as each
     * kind has its first page; the rest of the library is read behind it. Nothing happens while an
     * earlier read is still running.
     */
    private void load() {
        if (host == null || loading || fetching) return;
        loading = true;
        fetching = true;
        loadError = null;
        from = 0;
        room = MAX_ITEMS;
        publishLibrary(true);
        callsLeft = 0;
        firstLeft = KINDS.length;
        for (int kind = 0; kind < KINDS.length; kind++) {
            shelf.get(KINDS[kind]).clear();
            loadKind(kind, 0);
        }
    }

    /**
     * Asks for a page of a kind, in the order asked for, at most LIBRARY_CALLS at once: Kiosk
     * Satellite takes eight commands at once from a plugin, and the shelf reads the player and the
     * view beside its library. So each kind's first page comes before any second one.
     */
    private void loadKind(int kind, int offset) {
        callsLeft++;
        waiting.add(new int[] {kind, offset});
        askNext();
    }

    private void askNext() {
        if (asking >= LIBRARY_CALLS || host == null || waiting.isEmpty()) return;
        final int[] page = waiting.remove(0);
        final int kind = page[0], offset = page[1];
        asking++;
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("limit", Integer.valueOf(MAX_ITEMS));
        args.put("offset", Integer.valueOf(offset));
        // An album's genre is only in its full record. A library too large for that comes as summaries.
        if (kind == 0) args.put("summary", Boolean.valueOf(slimAlbums));
        // A podcast's count of episodes is only in its full record, as the genre is.
        if (kind == 4) args.put("summary", Boolean.valueOf(slimShows));
        try {
            host.maCall(COMMANDS[kind], args, (ok, data, error) -> answered(kind, offset, ok, data, error));
        } catch (RuntimeException failed) {
            answered(kind, offset, false, null, failed.toString());
        }
    }

    /** A page came: the next one is asked for before this is looked at, so a second page a kind asks for stands behind the others. */
    private synchronized void answered(int kind, int offset, boolean ok, Object data, String error) {
        asking--;
        askNext();
        collected(kind, offset, ok, data, error);
    }

    private synchronized void collected(int kind, int offset, boolean ok, Object data, String error) {
        if (host == null) return;
        // A page asked for came, whatever it says. One it makes the plugin ask for counts from then.
        callsLeft--;
        if (ok) {
            int sent = list(data, "items").size();
            shelf.get(KINDS[kind]).addAll(extract(kind, data, MAX_LIBRARY - offset));
            // A full page says that more may come.
            if (sent >= MAX_ITEMS && offset + sent < MAX_LIBRARY) {
                loadKind(kind, offset + sent);
                return;
            }
        } else if (kind == 0 && !slimAlbums) {
            host.log("Music Shelf: the full albums did not load (" + error + "), reading summaries");
            slimAlbums = true;
            shelf.get("albums").clear();
            loadKind(0, 0);
            return;
        } else if (kind == 0) {
            // Albums are what the shelf is for. The other kinds may simply not exist on a server.
            loadError = describe(error);
        } else if (kind == 4 && !slimShows) {
            host.log("Music Shelf: the full podcasts did not load (" + error + "), reading summaries");
            slimShows = true;
            shelf.get("podcasts").clear();
            loadKind(4, 0);
            return;
        } else {
            host.log("Music Shelf: " + KINDS[kind] + " not loaded: " + error);
        }
        if (--firstLeft == 0) {
            // Each kind has its first page: the shelf stands, while the rest is still being read.
            loading = false;
            sort();
            keepRow();
            keepLetter();
            publishLibrary(false);
        }
        if (callsLeft > 0) return;
        fetching = false;
        loadedAt = System.currentTimeMillis();
        sort();
        keepRow();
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

    /** The answer of one library command: a list, at most cap items, or on older servers a map that holds it as "items". */
    private List<Map<String, Object>> extract(int kind, Object data, int cap) {
        List<?> items = list(data, "items");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : items) {
            if (out.size() >= cap) break;
            if (!(item instanceof Map)) continue;
            Map<?, ?> entry = (Map<?, ?>) item;
            String uri = text(entry.get("uri"));
            String name = text(entry.get("name"));
            if (uri.isEmpty() || name.isEmpty()) continue;
            String version = text(entry.get("version"));
            String title = version.isEmpty() ? name : name + " (" + version + ")";
            // An album names its artists, an audiobook its authors, a playlist its owner. An audiobook
            // without authors, and a podcast, names its publisher.
            String names = names(entry.get("artists") instanceof List ? entry.get("artists") : entry.get("authors"));
            if (names.isEmpty() && (kind == 3 || kind == 4)) names = text(entry.get("publisher"));
            if (names.isEmpty()) names = text(entry.get("owner"));
            String[] colors = PALETTE[Math.floorMod(uri.hashCode(), PALETTE.length)];
            String genre = kind == 0 ? genre(entry) : "";
            Map<String, Object> spine = new LinkedHashMap<>();
            spine.put("uri", uri);
            spine.put("name", clip(title, 80));
            spine.put("sub", clip(names, 80));
            // Who reads an audiobook, as its chapters say who wrote it.
            if (kind == 3 && !names(entry.get("narrators")).isEmpty()) {
                spine.put("nar", clip(names(entry.get("narrators")), 60));
            }
            if (kind == 3) {
                // A book stands as wide and as tall as its own, as on a real shelf, where no two are the
                // same: figured from its address, in parts of a standard spine and of the shelf's height.
                // A long book is a little thicker than a short one.
                int mix = Math.floorMod(uri.hashCode(), 1000);
                double hours = whole(entry.get("duration")) / 3600.0;
                spine.put("w", Double.valueOf(Math.round((0.85 + (mix % 7) * 0.11 + Math.min(0.4, hours * 0.02)) * 100) / 100.0));
                spine.put("hf", Double.valueOf(Math.round((0.80 + (mix / 7) % 6 * 0.04) * 100) / 100.0));
            }
            // How many episodes a podcast has, for the badge on its cover.
            if (kind == 4 && entry.get("total_episodes") instanceof Number) {
                spine.put("eps", Integer.valueOf(((Number) entry.get("total_episodes")).intValue()));
            }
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
            if (kind == 1 && SERVICE_OWNERS.contains(names.trim().toLowerCase(Locale.ROOT))) {
                spine.put("official", Boolean.TRUE);
            }
            // When it was added, for the order by recently added, which puts the whole library in order.
            String added = text(entry.get("date_added"));
            if (!added.isEmpty()) spine.put("da", added);
            // Under which letter of the index it stands, figured out once for the whole library: albums
            // and audiobooks by who made them, the others by their name.
            spine.put("l", firstLetter(kind == 0 || kind == 3 ? text(spine.get("sub")) : text(spine.get("name"))));
            out.add(spine);
        }
        return out;
    }

    /** The names in a list of artists, as an item names them: each a map with a name, or a name. */
    private static String names(Object artists) {
        StringBuilder names = new StringBuilder();
        if (artists instanceof List) {
            for (Object artist : (List<?>) artists) {
                String name = artist instanceof Map ? text(((Map<?, ?>) artist).get("name")) : text(artist);
                if (name.isEmpty()) continue;
                if (names.length() > 0) names.append(", ");
                names.append(name);
            }
        }
        return names.toString();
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
        if (ADDED.equals(order)) {
            // The pages came in the server's order: the whole library is put newest first here.
            Collections.sort(shelf.get("albums"), (a, b) -> text(a.get("da")).compareTo(text(b.get("da"))));
        } else {
            Comparator<Map<String, Object>> albums = "Name".equals(order) ? byName : (a, b) -> {
                int byArtist = collator.compare(text(a.get("sub")), text(b.get("sub")));
                return byArtist != 0 ? byArtist : byName.compare(a, b);
            };
            Collections.sort(shelf.get("albums"), albums);
        }
        Collections.sort(shelf.get("playlists"), byName);
        Collections.sort(shelf.get("radios"), byName);
        Collections.sort(shelf.get("podcasts"), byName);
        // Audiobooks by their author, as albums are by their artist, then by their title.
        Collections.sort(shelf.get("audiobooks"), (a, b) -> {
            int byAuthor = collator.compare(text(a.get("sub")), text(b.get("sub")));
            return byAuthor != 0 ? byAuthor : byName.compare(a, b);
        });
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

    /** After the library was read: which rows have content. The switch of the view shows these alone. */
    private void keepRow() {
        rows.clear();
        for (String kind : KINDS) if (!shelf.get(kind).isEmpty()) rows.add(kind);
    }

    /**
     * After the library or the row changed: the page still begins where the letter that is on has its
     * first item. A row that has no items while another has does not show: the first that has does.
     */
    private void keepLetter() {
        // While the first pages are still being read, a row is empty because it was cleared for that.
        if (!loading && shelf.get(tab).isEmpty()) {
            String filled = rows.isEmpty() ? null : rows.get(0);
            if (filled != null) {
                tab = filled;
                letter = "";
                from = 0;
                menu(false);
                shelve();
                publishAlbum();
            }
        }
        List<Map<String, Object>> items = shelf.get(tab);
        int place = firstWith(letter);
        if (!letter.isEmpty() && place < 0) letter = "";
        if (!letter.isEmpty()) from = place;
        if (from >= items.size()) from = 0;
        // A spine that turns back stands before every page but the first: the row begins past it.
        start = !letter.isEmpty() && from > 0 ? 1 : 0;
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
            if (with.equals(text(items.get(place).get("l")))) return place;
        }
        return -1;
    }

    /** The letters the index offers for the row that shows, so it leaves out the ones without an item. */
    private String letters() {
        StringBuilder out = new StringBuilder();
        for (Map<String, Object> item : shelf.get(tab)) {
            String found = text(item.get("l"));
            if (!found.isEmpty() && out.indexOf(found) < 0) out.append(found);
        }
        return out.toString();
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
     * as wide. A cover of a podcast cannot say that, so it takes what the drawing over the covers
     * said when one was tapped. Without either the view takes a guess.
     */
    private void pullOut(List<String> args) {
        if (args.size() < 2) return;
        String row = kind(args.get(0));
        if (!row.equals(tab)) {
            // A gesture may name another row than the shelf shows. That row shows from its start.
            showRow(row);
        }
        List<Map<String, Object>> items = shelf.get(row);
        // The place is where the spine stands in the page that shows, where a spine that turns back may be first.
        int place = (int) whole(args.get(1));
        int real = from + place - (from > 0 ? 1 : 0);
        if (!row.equals(tab) || place < 0 || real < from || real >= items.size()) return;
        shelve();
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : new String[] {"uri", "name", "sub", "nar", "img", "bg", "fg", "ac", "id", "p", "year", "sv",
                "official", "w", "eps"}) {
            if (items.get(real).containsKey(key)) out.put(key, items.get(real).get(key));
        }
        out.put("tab", row);
        out.put("i", Integer.valueOf(place));
        long height = args.size() > 2 ? whole(args.get(2)) : 0;
        if (height <= 0 && "podcasts".equals(row)) height = shelfHeight;
        if (height > 0) rememberShelf(height);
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
        // A radio station is only shown: it plays when one of its tracks is tapped.
        if (!"radios".equals(row)) cassette(out, ticket);
    }

    /**
     * press/pick/&lt;place&gt;/&lt;height&gt;: a cover on the shelf of the podcasts was tapped, where the place
     * is where it stands in the page that shows and the height is how tall the shelf is. The first
     * tap makes it stand out. The tap on the cover that stands out opens it, as its spine would.
     */
    private void pick(List<String> args) {
        if (host == null || args.isEmpty() || !"podcasts".equals(tab)) return;
        if (args.size() > 1) rememberShelf(whole(args.get(1)));
        List<Map<String, Object>> items = shelf.get("podcasts");
        int place = (int) whole(args.get(0));
        int real = from + place - (from > 0 ? 1 : 0);
        if (place < 0 || real < from || real >= items.size()) return;
        if (items.get(real).containsKey("more") || items.get(real).containsKey("back")) {
            turn("podcasts", items.get(real).containsKey("more"));
            return;
        }
        String uri = text(items.get(real).get("uri"));
        if (uri.isEmpty()) return;
        if (uri.equals(picked)) {
            pullOut(Arrays.asList("podcasts", args.get(0), args.size() > 1 ? args.get(1) : ""));
            return;
        }
        mark(uri);
        publishLibrary(loading);
    }

    /** The cover of that podcast stands out until it is tapped again, or a while passed. Null picks none. */
    private void mark(String uri) {
        if (unpicks != null) unpicks.cancel(false);
        unpicks = null;
        picked = uri;
        if (uri == null || timer == null) return;
        unpicks = timer.schedule(() -> unpick(uri), PICK_MS, TimeUnit.MILLISECONDS);
    }

    private synchronized void unpick(String uri) {
        unpicks = null;
        if (host == null || !uri.equals(picked)) return;
        picked = null;
        publishLibrary(loading);
    }

    /**
     * An item that comes out plays at once, a cassette as an album: once the player and its tracks
     * are read, as the track that plays tells whether it plays already. While a cassette is out the
     * player is read now and then, so that the tape stands where the playlist is.
     */
    private void cassette(Map<String, Object> out, int ticket) {
        if (tapeRead != null) tapeRead.cancel(false);
        tapeRead = null;
        if ("playlists".equals(out.get("tab"))) {
            tapeRead = timer.scheduleAtFixedRate(this::wind, TAPE_MS, TAPE_MS, TimeUnit.MILLISECONDS);
        }
        began = false;
        playerIn = false;
        tracksIn = false;
        nextIn = false;
        nextUri = "";
        if (host == null || player.isEmpty()) return;
        readEntity((ok, data, error) -> {
            playerOk = ok;
            playerReading = data;
            playerIn = true;
            begin(out, ticket);
        });
    }

    /** The cassette plays once the player and its tracks are both read. Once for the item that is out. */
    private synchronized void begin(Map<String, Object> out, int ticket) {
        if (began || !playerIn || !tracksIn || host == null || player.isEmpty()) return;
        // A podcast also waits for the episode that comes next, which is asked for with its first page.
        if (!nextIn && "podcasts".equals(out.get("tab"))) return;
        began = true;
        started(playerOk, playerReading, out, ticket);
    }

    /**
     * The item plays: it is started, or gone on with where it was paused. While the player plays it
     * already, nothing happens.
     */
    private synchronized void started(boolean ok, Object data, Map<String, Object> out, int ticket) {
        if (host == null || album != out || ticket != opened) return;
        String state = ok ? stateOf(data) : "";
        if (playsThis(data) && ("playing".equals(state) || "paused".equals(state))) {
            // It plays already, or waits paused: nothing is started. The queue says where the tape stands.
            if ("paused".equals(state)) call("media_play", Collections.<String, Object>emptyMap());
            played = true;
            sayPlays(true);
            readQueueSoon();
            if (tapeRead != null) wind();
            return;
        }
        playAlbum();
        // The item was asked for. The next reading of the player says whether it plays.
        sayPlays(true);
    }

    /** Reads the player for where the tape stands. */
    private void wind() {
        if (host == null || album == null) return;
        readEntity((ok, data, error) -> wound(ok, data));
    }

    /**
     * Where the tape of the playlist that is out stands: the tracks before the one that plays, in the
     * order the player plays them, which is the queue's where it is known. The view adds how far the
     * track that plays has got. The reading says too whether the player plays the playlist at all,
     * which the view cannot tell from the entity alone on every Music Assistant.
     */
    private synchronized void wound(boolean ok, Object data) {
        if (host == null || album == null || !"playlists".equals(album.get("tab")) || !ok) return;
        boolean plays = playsThis(data);
        String now = plain(text(attributes(data).get("media_content_id")));
        long stood = 0;
        boolean found = false;
        if (plays && !now.isEmpty()) {
            if (queueUris.isEmpty() || queueDropped) {
                for (Map<String, Object> track : allTracks) {
                    if (found) break;
                    found = sameTrack(text(track.get("uri")), now);
                    if (!found) stood += length(text(track.get("uri")));
                }
            } else {
                for (String uri : queueUris) {
                    if (found) break;
                    found = sameTrack(uri, now);
                    if (!found) stood += length(uri);
                }
            }
        }
        // A track the list does not know says nothing about where the tape is.
        if (!found || stood == before) {
            sayPlays(plays);
            return;
        }
        before = stood;
        album.put("before", Long.valueOf(before));
        album.put("plays", Boolean.valueOf(plays));
        publishAlbum();
    }

    private long length(String uri) {
        Long seconds = trackLengths.get(uri);
        return seconds == null ? 0 : seconds.longValue();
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

    /** The tracks of the item that is out, a page at a time. The list stands with the first page. */
    private void readTracks(Map<String, Object> out, int ticket) {
        trackSeconds = 0;
        trackMappings.clear();
        trackLengths.clear();
        trackIds.clear();
        trackPage = "podcasts".equals(out.get("tab")) ? SHOW_PAGE : TRACK_PAGE;
        chapterStarts.clear();
        bookCopy = null;
        readTracks(out, ticket, 0, true);
    }

    private void readTracks(Map<String, Object> out, int ticket, int offset, boolean first) {
        if ("audiobooks".equals(out.get("tab"))) {
            readChapters(out, ticket, 0);
            return;
        }
        int row = Arrays.asList(KINDS).indexOf(out.get("tab"));
        String where = text(out.get("p"));
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("item_id", text(out.get("id")));
        // A podcast is asked for as the library keeps it: its episodes are the library's as well.
        args.put("provider_instance_id_or_domain", where.isEmpty() || row == 4 ? "library" : where);
        // Albums and playlists are asked for by limit and offset. A radio station names its tracks whole.
        if (row != 2) {
            args.put("limit", Integer.valueOf(trackPage));
            if (offset > 0) args.put("offset", Integer.valueOf(offset));
        }
        String command = row == 4 ? SHOW_COMMANDS[episodesCommand] : TRACK_COMMANDS[row];
        try {
            host.maCall(command, args, (ok, data, error) -> tracks(ok, data, error, ticket, offset, first));
        } catch (RuntimeException failed) {
            tracks(false, null, failed.toString(), ticket, offset, first);
        }
    }

    /**
     * The chapters of the audiobook that is out. A book is one item to Music Assistant, and its
     * chapters are places in it, each with a name, a start and an end, which the book carries itself.
     * The book is asked for as the library keeps it first, and, where that one names no chapters, as
     * its provider has it.
     */
    private void readChapters(Map<String, Object> out, int ticket, int way) {
        if (host == null || album != out || ticket != opened) return;
        Map<String, Object> args = new LinkedHashMap<>();
        if (way == 0) {
            args.put("item_id", text(out.get("id")));
            String where = text(out.get("p"));
            args.put("provider_instance_id_or_domain", where.isEmpty() ? "library" : where);
        } else if (way == 1 && bookCopy != null) {
            args.put("item_id", text(bookCopy.get("item_id")));
            args.put("provider_instance_id_or_domain", text(bookCopy.get("provider_instance")));
        } else {
            tracks(false, null, "the audiobook names no chapters", ticket, 0, true);
            return;
        }
        askMusic("music/audiobooks/get_audiobook", args, (ok, data, error) -> {
            if (album != out || ticket != opened) return;
            if (ok && data instanceof Map && chapters((Map<?, ?>) data).isEmpty() && way == 0
                && list(data, "provider_mappings") instanceof List) {
                for (Object mapping : list(data, "provider_mappings")) {
                    if (mapping instanceof Map) {
                        bookCopy = (Map<?, ?>) mapping;
                        break;
                    }
                }
                if (bookCopy != null) {
                    readChapters(out, ticket, 1);
                    return;
                }
            }
            tracks(ok, data, error, ticket, 0, true);
        });
    }

    /** The chapters a book carries, as Music Assistant tells it, in its metadata. None where the book did not come. */
    private static List<?> chapters(Map<?, ?> book) {
        Object metadata = book == null ? null : book.get("metadata");
        return metadata instanceof Map && ((Map<?, ?>) metadata).get("chapters") instanceof List
            ? (List<?>) ((Map<?, ?>) metadata).get("chapters") : Collections.<Object>emptyList();
    }

    /** Asks Music Assistant, and takes a refusal to send as an answer that did not come. */
    private void askMusic(String command, Map<String, Object> args, PluginHost.CommandCallback callback) {
        try {
            host.maCall(command, args, callback);
        } catch (RuntimeException failed) {
            callback.onResult(false, null, failed.toString());
        }
    }

    private synchronized void tracks(boolean ok, Object data, String error, int ticket, int offset, boolean first) {
        if (host == null || album == null || ticket != opened) return;
        // A book that did not come is one line, itself. That is no trouble.
        if (!ok && first && "audiobooks".equals(album.get("tab"))) ok = true;
        if (!ok && first && "podcasts".equals(album.get("tab")) && episodesCommand + 1 < SHOW_COMMANDS.length
            && error != null && (error.startsWith("12") || error.startsWith("InvalidCommand"))) {
            // This server names the command for the episodes otherwise, as InvalidCommand says.
            episodesCommand++;
            readTracks(album, ticket, offset, first);
            return;
        }
        if (!ok) {
            if (error != null && error.startsWith("too_large") && trackPage > tooLargeFloor(album)) {
                // Kiosk Satellite takes 512 KB for an answer. Tracks that say much, as a service's do, are
                // more in a page of 500, and the episodes of a podcast, with their show notes, in a page
                // of 40: that page is asked for again, and the rest in half as many.
                trackPage /= 2;
                readTracks(album, ticket, offset, first);
                return;
            }
            if (!first) {
                // The list shows the pages that came.
                host.log("Music Shelf: the rest of the tracks did not load (" + error + ")");
                return;
            }
            album.put("loading", Boolean.FALSE);
            album.put("trouble", describe(error));
            publishAlbum();
            tracksIn = true;
            ready(album, ticket);
            return;
        }
        List<?> sent = list(data, "tracks");
        if (first) allTracks.clear();
        boolean book = "audiobooks".equals(album.get("tab"));
        boolean show = "podcasts".equals(album.get("tab"));
        if (book) chapterLines(ok && data instanceof Map ? (Map<?, ?>) data : null);
        else for (Object entry : sent) {
            if (!(entry instanceof Map) || allTracks.size() >= MAX_ALL_TRACKS) continue;
            Map<?, ?> track = (Map<?, ?>) entry;
            String title = text(track.get("name"));
            if (title.isEmpty()) continue;
            long length = whole(track.get("duration"));
            trackSeconds += length;
            trackLengths.put(text(track.get("uri")), Long.valueOf(length));
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("n", Integer.valueOf(allTracks.size() + 1));
            line.put("title", clip(title, 120));
            line.put("dur", clock(length));
            line.put("uri", text(track.get("uri")));
            if (show) {
                // Whether the episode was played to the end, and when it came out.
                if (Boolean.TRUE.equals(track.get("fully_played"))) line.put("played", Boolean.TRUE);
                String when = released(track.get("metadata"));
                if (!when.isEmpty()) line.put("when", when);
            }
            allTracks.add(line);
            if (track.get("provider_mappings") instanceof List) {
                for (Object mapping : (List<?>) track.get("provider_mappings")) {
                    if (!(mapping instanceof Map)) continue;
                    // The id its provider gives the track, as the player's entity names the track that plays.
                    String id = text(((Map<?, ?>) mapping).get("item_id"));
                    if (!id.isEmpty()) {
                        Set<String> ids = trackIds.get(text(track.get("uri")));
                        if (ids == null) {
                            ids = new LinkedHashSet<>();
                            trackIds.put(text(track.get("uri")), ids);
                        }
                        ids.add(id);
                    }
                    // Which services the item is on, and its best copy, are named by its tracks. The
                    // first tracks say enough.
                    if (first && trackMappings.size() < TRACK_PAGE) trackMappings.add(mapping);
                }
            }
        }
        StringBuilder meta = new StringBuilder();
        if (album.get("year") instanceof Number) meta.append(((Number) album.get("year")).intValue()).append(" \u00b7 ");
        // Who reads an audiobook stands after how long its chapters take. A book that names no
        // chapters is one line, itself, and no number of them is said.
        String word = book ? "chapter" : show ? "episode" : "track";
        if (!book || namedChapters) {
            meta.append(allTracks.size()).append(' ').append(word);
            if (allTracks.size() != 1) meta.append('s');
        }
        // How long the episodes of a podcast take together says nothing.
        if (trackSeconds > 0 && !show) {
            meta.append(meta.length() == 0 ? "" : " \u00b7 ").append(Math.round(trackSeconds / 60.0)).append(" min");
        }
        if (book && !text(album.get("nar")).isEmpty()) {
            meta.append(meta.length() == 0 ? "" : " \u00b7 ").append(text(album.get("nar")));
        }
        album.put("meta", meta.toString());
        // How long the tape of a playlist is, for the cassette it is shown as.
        if ("playlists".equals(album.get("tab"))) album.put("length", Long.valueOf(trackSeconds));
        String[] sources = sources(trackMappings);
        album.put("badge", sources[0]);
        album.put("q", sources[1]);
        if (!trackMappings.isEmpty()) album.put("sv", services(trackMappings));
        album.put("loading", Boolean.FALSE);
        // Every track is kept; the list shows them a page at a time.
        if (first) {
            tfrom = 0;
            queueUris.clear();
            album.remove("qorder");
        }
        album.remove("short");
        listed(ticket, 0);
        // The tape of a cassette stands where the track that plays is, once the list knows its tracks,
        // and the cassette plays once it knows whether the playlist plays already.
        if (first) {
            wind();
            tracksIn = true;
            ready(album, ticket);
        }
        // A full page says that more may come.
        if (sent.size() >= trackPage && allTracks.size() < MAX_ALL_TRACKS) readTracks(album, ticket, offset + sent.size(), false);
    }

    /** Below this many in a page an answer that was too large is taken as one the host cannot take. */
    private static int tooLargeFloor(Map<String, Object> album) {
        return "podcasts".equals(album.get("tab")) ? SHOW_FLOOR : TRACK_PAGE / 10;
    }

    /** The list stands. A podcast then asks for the episode that comes next first, once. */
    private void ready(Map<String, Object> out, int ticket) {
        if (!nextIn && "podcasts".equals(out.get("tab"))) readNext(out, ticket);
        else begin(out, ticket);
    }

    /**
     * Asks the server which episode of the podcast that is out comes next, the oldest that was not
     * played to the end, in an answer of one. Where it does not say, the list says, among the episodes
     * it has read.
     */
    private void readNext(Map<String, Object> out, int ticket) {
        if (host == null || album != out || ticket != opened) {
            nextIn = true;
            return;
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("item_id", text(out.get("id")));
        args.put("provider_instance_id_or_domain", "library");
        args.put("fully_played", Boolean.FALSE);
        args.put("sort_direction", "asc");
        args.put("limit", Integer.valueOf(1));
        askMusic(SHOW_COMMANDS[episodesCommand], args, (ok, data, error) -> {
            if (album != out || ticket != opened) return;
            for (Object entry : list(data, "items")) {
                String uri = entry instanceof Map ? text(((Map<?, ?>) entry).get("uri")) : "";
                if (!uri.isEmpty()) {
                    nextUri = uri;
                    break;
                }
            }
            nextIn = true;
            begin(out, ticket);
        });
    }

    /**
     * The lines of the list for the audiobook that is out: one for each chapter, with where the
     * chapter begins and ends in the book, in seconds. A book that names no chapters, or that did not
     * come, is one line: itself. Which services the book is on, and its best copy, are named by its
     * copies there, as an album's are by its tracks.
     */
    private void chapterLines(Map<?, ?> book) {
        chapterStarts.clear();
        List<?> found = chapters(book);
        namedChapters = !found.isEmpty();
        for (Object entry : found) {
            if (!(entry instanceof Map)) continue;
            double start = real(((Map<?, ?>) entry).get("start")), end = real(((Map<?, ?>) entry).get("end"));
            if (end < start) end = start;
            long length = Math.round(end - start);
            String title = text(((Map<?, ?>) entry).get("name"));
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("n", Integer.valueOf(allTracks.size() + 1));
            line.put("title", clip(title.isEmpty() ? "Chapter " + (allTracks.size() + 1) : title, 120));
            line.put("dur", clock(length));
            line.put("at", Double.valueOf(start));
            line.put("end", Double.valueOf(end));
            allTracks.add(line);
            chapterStarts.add(Double.valueOf(start));
            trackSeconds += length;
        }
        if (allTracks.isEmpty()) {
            long length = whole(book == null ? null : book.get("duration"));
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("n", Integer.valueOf(1));
            line.put("title", text(album.get("name")));
            line.put("dur", clock(length));
            allTracks.add(line);
            trackSeconds += length;
        }
        for (Object mapping : list(book, "provider_mappings")) {
            if (mapping instanceof Map && trackMappings.size() < TRACK_PAGE) trackMappings.add(mapping);
        }
    }

    /**
     * The page of the track list that shows: in the order of the item and, where the queue is known,
     * once more in the order the player plays it. The view shows the latter with shuffle on.
     */
    private boolean publishTracks() {
        if (album == null) return true;
        album.put("tracks", lines(allTracks));
        album.remove("qorder");
        List<Map<String, Object>> order = queueDropped ? Collections.<Map<String, Object>>emptyList() : queueOrder();
        if (!order.isEmpty()) album.put("qorder", lines(order));
        return publishAlbum();
    }

    /** A page of tracks: those from tfrom on, with a line that turns at each end where another page is. */
    private List<Map<String, Object>> lines(List<Map<String, Object>> all) {
        List<Map<String, Object>> out = new ArrayList<>();
        // The order of the queue may hold fewer tracks than the item, so its last page begins further back.
        int begin = Math.min(tfrom, Math.max(0, all.size() - 1));
        int capacity = MAX_TRACKS - (begin > 0 ? 1 : 0);
        boolean more = begin + capacity < all.size();
        int end = Math.min(all.size(), begin + capacity - (more ? 1 : 0));
        if (begin > 0) out.add(line(false));
        out.addAll(all.subList(begin, end));
        if (more) out.add(line(true));
        return out;
    }

    /** The line that is no track: the last of a page turns to the next, the first to the one before. */
    private static Map<String, Object> line(boolean more) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put(more ? "more" : "back", Boolean.TRUE);
        line.put("uri", more ? MORE : BACK);
        line.put("title", more ? "More tracks" : "Previous tracks");
        line.put("dur", "");
        return line;
    }

    /** The item's tracks in the order the player's queue plays them, each with its place in that order as ord. */
    private List<Map<String, Object>> queueOrder() {
        List<Map<String, Object>> out = new ArrayList<>();
        if (queueUris.isEmpty()) return out;
        Map<String, Map<String, Object>> byUri = new HashMap<>();
        for (Map<String, Object> track : allTracks) byUri.put(text(track.get("uri")), track);
        for (String uri : queueUris) {
            Map<String, Object> track = byUri.get(uri);
            if (track == null) continue;
            Map<String, Object> line = new LinkedHashMap<>(track);
            line.put("ord", Integer.valueOf(out.size() + 1));
            out.add(line);
        }
        return out;
    }

    /** press/more and press/back: the next page of the track list, or the one before. Its scroll starts over. */
    private synchronized void turnTracks(boolean forward) {
        if (host == null || album == null || allTracks.isEmpty()) return;
        int next = forward ? tfrom + MAX_TRACKS - 1 : Math.max(0, tfrom - (MAX_TRACKS - 1));
        if (next == tfrom || next >= allTracks.size()) return;
        armClose();
        tfrom = next;
        // A list shorter than the screen starts at its top, so the new page stands short first.
        album.put("short", Boolean.TRUE);
        if (listing != null) listing.cancel(false);
        shortPage(opened, 0);
    }

    /** The view has drawn the short list: the rest of the page follows, from its top. */
    private synchronized void listed(int ticket, int tries) {
        listing = null;
        if (ticket != opened || host == null || album == null) return;
        album.remove("short");
        if (publishTracks() || tries >= RETRIES) return;
        // Kiosk Satellite took too many changes this second. The rest of the page follows a moment later.
        listing = timer.schedule(() -> listed(ticket, tries + 1), RETRY_MS, TimeUnit.MILLISECONDS);
    }

    private synchronized void shortPage(int ticket, int tries) {
        if (ticket != opened || host == null || album == null) return;
        if (publishTracks() || tries >= RETRIES) {
            // The view has drawn the short list: the rest of the page follows.
            listing = timer.schedule(() -> listed(ticket, 0), UNFOLD_MS, TimeUnit.MILLISECONDS);
            return;
        }
        // Kiosk Satellite took too many changes this second. The short list follows a moment later.
        listing = timer.schedule(() -> shortPage(ticket, tries + 1), RETRY_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * ks://plugin/music-shelf/track/&lt;number&gt;: the item that is out plays from that track. An
     * audiobook plays from the place its chapter begins. A podcast plays that episode, and the ones
     * that came out after it.
     */
    private void playTrack(List<String> args) {
        if (album == null || player.isEmpty() || args.isEmpty()) return;
        armClose();
        if ("audiobooks".equals(album.get("tab"))) {
            playChapter((int) whole(args.get(0)) - 1);
            return;
        }
        if ("podcasts".equals(album.get("tab"))) {
            playShow(placeOf(args.get(0)));
            return;
        }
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

    /**
     * The audiobook that is out plays from the place chapter n begins, counting from 0. While the book
     * plays already, the player only goes there. Else the book starts there, on the queue the player's
     * entity names, for only Music Assistant starts a book at a place.
     */
    private void playChapter(int n) {
        if (n < 0 || n >= chapterStarts.size()) {
            playAlbum();
            return;
        }
        final double at = chapterStarts.get(n);
        played = true;
        readEntity((ok, data, error) -> {
            String state = ok ? stateOf(data) : "";
            if (ok && playsThis(data) && ("playing".equals(state) || "paused".equals(state))) {
                if ("paused".equals(state)) call("media_play", Collections.<String, Object>emptyMap());
                seekTo(at);
                return;
            }
            String queue = ok ? queueOf(data) : "";
            if (queue.isEmpty() || host == null) playThroughHomeAssistant();
            else playBook(queue, at);
        });
    }

    private void seekTo(double at) {
        call("media_seek", Collections.singletonMap("seek_position", (Object) Double.valueOf(Math.floor(at))));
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

    /** The whole item: an album or a playlist from the start, an audiobook where it was left. */
    private void playAlbum() {
        playAlbum(false);
    }

    /**
     * The whole item, through Home Assistant. An audiobook goes over Music Assistant's own queue
     * where the player has one: Music Assistant keeps where the book was left and goes on there, and
     * it starts a book at a given position only there. Without a queue the book goes through Home
     * Assistant, which plays it where it was left too.
     */
    private void playAlbum(boolean fromStart) {
        if (album == null) return;
        played = true;
        armClose();
        if ("audiobooks".equals(album.get("tab")) && !player.isEmpty()) {
            readEntity((ok, data, error) -> {
                String queue = ok ? queueOf(data) : "";
                if (queue.isEmpty() || host == null) playThroughHomeAssistant();
                else playBook(queue, fromStart ? 0.0 : -1.0);
            });
            return;
        }
        // A podcast plays with the episode that comes next, wherever its cover is tapped.
        if ("podcasts".equals(album.get("tab")) && !player.isEmpty()) {
            playShow(-1);
            return;
        }
        playThroughHomeAssistant();
    }

    private void playThroughHomeAssistant() {
        if (album == null) return;
        playThroughHomeAssistant(text(album.get("uri")));
    }

    /** The item that is out, or one episode of a podcast, through Home Assistant. */
    private void playThroughHomeAssistant(String uri) {
        if (album == null || uri.isEmpty()) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("media_content_id", uri);
        data.put("media_content_type", "music");
        call("play_media", data);
        readQueueSoon();
    }

    /**
     * The podcast that is out plays from the episode at that place of its list, the newest first,
     * and the queue of the player goes on with the newer ones after it, twenty at most. Without a
     * place it plays with the next episode to hear, as the server named it, or else with the oldest
     * episode that was not played to the end, and with the newest where every one was.
     */
    private void playShow(int at) {
        if (album == null) return;
        int first = at >= 0 && at < allTracks.size() ? at : -1;
        boolean named = first < 0 && !nextUri.isEmpty();
        if (named) first = placeOfUri(nextUri);
        if (first < 0 && !named && !allTracks.isEmpty()) first = nextUnheard();
        List<String> uris = new ArrayList<>();
        if (first >= 0) {
            for (int place = first; place >= 0 && uris.size() < SHOW_QUEUE; place--) {
                String uri = text(allTracks.get(place).get("uri"));
                if (!uri.isEmpty()) uris.add(uri);
            }
        } else if (named) {
            // The next episode is beyond the pages the list has read: it plays by itself.
            uris.add(nextUri);
        }
        if (uris.isEmpty()) return;
        played = true;
        armClose();
        if (player.isEmpty()) {
            playThroughHomeAssistant(uris.get(0));
            return;
        }
        readEntity((ok, data, error) -> {
            String queue = ok ? queueOf(data) : "";
            if (queue.isEmpty() || host == null) {
                playThroughHomeAssistant(uris.get(0));
                return;
            }
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("queue_id", queue);
            args.put("media", uris);
            args.put("option", "replace");
            askMusic("player_queues/play_media", args, (done, result, failure) -> {
                if (!done) playThroughHomeAssistant(uris.get(0));
                else failed(done, failure, "play_media");
                readQueueSoon();
            });
        });
    }

    /**
     * The oldest episode of the podcast that is out that was not played to the end, among the
     * episodes the list has read so far. The newest where every one was.
     */
    private int nextUnheard() {
        for (int place = allTracks.size() - 1; place >= 0; place--) {
            if (!Boolean.TRUE.equals(allTracks.get(place).get("played"))) return place;
        }
        return 0;
    }

    /** Where the episode with that uri stands in the list, or -1. */
    private int placeOfUri(String uri) {
        for (int place = 0; place < allTracks.size(); place++) {
            if (uri.equals(allTracks.get(place).get("uri"))) return place;
        }
        return -1;
    }

    /** Where the line with that number stands in the whole list, or -1. */
    private int placeOf(String number) {
        long which = whole(number);
        for (int place = 0; place < allTracks.size(); place++) {
            if (whole(allTracks.get(place).get("n")) == which) return place;
        }
        return -1;
    }

    /**
     * When an episode came out, as "18 Dec", or with its year where that is not this one. Empty
     * where the feed does not say.
     */
    private static String released(Object metadata) {
        Object date = metadata instanceof Map ? ((Map<?, ?>) metadata).get("release_date") : null;
        String iso = text(date);
        if (iso.length() < 10) return "";
        int month;
        int year;
        try {
            month = Integer.parseInt(iso.substring(5, 7));
            year = Integer.parseInt(iso.substring(0, 4));
        } catch (NumberFormatException notADate) {
            return "";
        }
        if (month < 1 || month > 12) return "";
        String day = iso.substring(8, 10);
        if (day.startsWith("0")) day = day.substring(1);
        String out = day + " " + MONTHS[month - 1];
        if (year != Calendar.getInstance().get(Calendar.YEAR)) out += " " + year;
        return out;
    }

    /**
     * The audiobook that is out on the queue of the player: where it was left, or at a place in it, in
     * seconds. Its first chapter begins at 0.
     */
    private void playBook(String queue, double at) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("queue_id", queue);
        args.put("media", text(album.get("uri")));
        args.put("option", "replace");
        if (at >= 0) args.put("start_position", Double.valueOf(Math.floor(at)));
        askMusic("player_queues/play_media", args, (ok, data, error) -> {
            if (!ok) playThroughHomeAssistant();
            else failed(ok, error, "play_media");
            readQueueSoon();
        });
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
        if (album != null && "audiobooks".equals(album.get("tab"))) {
            stepChapter("media_next_track".equals(service));
            return;
        }
        readEntity((ok, data, error) -> {
            if (ok && playsThis(data)) call(service, Collections.<String, Object>emptyMap());
        });
    }

    /**
     * Previous and next for the audiobook that is out: to the start of the chapter after the one that
     * plays, or to the start of the one that plays where it began more than five seconds ago, and
     * else to the chapter before it.
     */
    private void stepChapter(boolean forward) {
        if (player.isEmpty()) return;
        readEntity((ok, data, error) -> {
            if (!ok || !playsThis(data)) return;
            double at = real(attributes(data).get("media_position"));
            int n = chapterAt(at);
            double to = -1;
            if (forward) {
                if (n + 1 < chapterStarts.size()) to = chapterStarts.get(n + 1);
            } else if (n >= 0 && at - chapterStarts.get(n) > 5) to = chapterStarts.get(n);
            else to = n > 0 ? chapterStarts.get(n - 1) : 0;
            if (to >= 0) seekTo(to);
        });
    }

    /** The chapter of the audiobook that is out which holds a place in it, counting from 0. Before the first it is -1. */
    private int chapterAt(double at) {
        int n = -1;
        for (int i = 0; i < chapterStarts.size() && chapterStarts.get(i) <= at + 0.5; i++) n = i;
        return n;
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
            args.put("limit", Integer.valueOf(MAX_ALL_TRACKS));
            host.maCall("player_queues/items", args, (done, result, failure) -> queued(done, result, ticket));
        });
    }

    private synchronized void queued(boolean ok, Object result, int ticket) {
        if (!ok || host == null || album == null || ticket != opened) return;
        List<String> uris = new ArrayList<>();
        for (Object entry : list(result, "items")) {
            if (entry instanceof Map) uris.add(text(((Map<?, ?>) entry).get("uri")));
        }
        queueUris.clear();
        queueUris.addAll(uris);
        publishTracks();
        // The order the player plays may have changed, and with it where the tape stands.
        wind();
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

    /**
     * The SHELF pill: what plays of the item that is out stops, and the item goes back. Whether the
     * player plays it is told with the item's tracks, so that is asked before they are let go of.
     */
    private void stopAndShelve() {
        if (host == null || player.isEmpty()) {
            shelve();
            publishAlbum();
            return;
        }
        readEntity((ok, data, error) -> {
            // Where the player could not be read, an item that was started from here is stopped anyway:
            // that is what was asked for, and the next reading says whether it played.
            if (ok ? playsThis(data) : played) call("media_stop", Collections.<String, Object>emptyMap());
            shelve();
            publishAlbum();
        });
    }

    /** The URI of a track of the item that is out by its number in the whole list, or empty. */
    private String trackUri(String number) {
        if (album == null) return "";
        long which = whole(number);
        for (Map<String, Object> line : allTracks) {
            if (whole(line.get("n")) == which) return text(line.get("uri"));
        }
        return "";
    }

    /** Puts the item back. The page of the shelf gets its full width again. */
    private void shelve() {
        opened++;
        boolean wider = album != null && room < MAX_ITEMS;
        // A cover that stood out does so no longer, which the shelf hears of here.
        boolean stood = picked != null;
        album = null;
        played = false;
        mark(null);
        if (closesAt != null) closesAt.cancel(false);
        closesAt = null;
        if (revealing != null) revealing.cancel(false);
        revealing = null;
        if (listing != null) listing.cancel(false);
        listing = null;
        if (tapeRead != null) tapeRead.cancel(false);
        tapeRead = null;
        before = 0;
        allTracks.clear();
        trackLengths.clear();
        trackIds.clear();
        queueUris.clear();
        queueDropped = false;
        tfrom = 0;
        if (!wider && !stood) return;
        room = MAX_ITEMS;
        // What was out goes first: then the page has all the room the host takes.
        publishAlbum();
        publishLibrary(loading);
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
        // An item that plays, or was started from here, stays out.
        if (played) return;
        readEntity((ok, data, error) -> {
            if (!ok) {
                // The player could not be read. Nothing is decided on that: the item is asked for again later.
                armClose();
                return;
            }
            boolean plays = playsThis(data);
            if (plays) played = true;
            // Nothing of this item plays, so it goes back.
            if (!plays) {
                shelve();
                publishAlbum();
            }
        });
    }

    /**
     * The player plays the item that is out, so it stays out even while it is paused. Not every Music
     * Assistant names a playlist in the player's entity: there the track that plays says it, as the
     * entity names it.
     */
    private boolean playsThis(Object data) {
        if (album == null) return false;
        if (playsName(data, text(album.get("name")))) return true;
        // A playlist says it by the track that plays, as not every entity names it. An audiobook's
        // entity names the book itself. An episode of a podcast says it as a track does.
        if ("audiobooks".equals(album.get("tab"))) return playsBook(data);
        if (!"playlists".equals(album.get("tab")) && !"podcasts".equals(album.get("tab"))) return false;
        String now = plain(text(attributes(data).get("media_content_id")));
        if (now.isEmpty()) return false;
        for (Map<String, Object> track : allTracks) {
            if (sameTrack(text(track.get("uri")), now)) return true;
        }
        for (String uri : queueUris) {
            if (sameTrack(uri, now)) return true;
        }
        return namesTrack(data);
    }

    /**
     * Whether the player's entity names a track of the item by its title and its length: a track may
     * play under another id than the list knows it by, as another copy of it does. Three seconds of
     * length tell copies apart.
     */
    private boolean namesTrack(Object data) {
        String title = alike(clip(text(attributes(data).get("media_title")), 120));
        long length = whole(attributes(data).get("media_duration"));
        if (title.isEmpty() || length <= 0) return false;
        for (Map<String, Object> track : allTracks) {
            Long seconds = trackLengths.get(text(track.get("uri")));
            if (seconds != null && Math.abs(seconds.longValue() - length) <= 3 && title.equals(alike(text(track.get("title"))))) {
                return true;
            }
        }
        return false;
    }

    /** A title as another writing of it reads the same: in lower case, with single spaces. */
    private static String alike(String title) {
        return title.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    /**
     * Whether the player plays the playlist that is out, said to the view, which cannot tell it from
     * the entity alone. Published when it changes.
     */
    private void sayPlays(boolean plays) {
        if (album == null || plays == Boolean.TRUE.equals(album.get("plays"))) return;
        album.put("plays", Boolean.valueOf(plays));
        publishAlbum();
    }

    /**
     * A track as Music Assistant names it, library://track/3. The entity of a player names a track
     * with the instance of its provider, library--Ab12Cd34://track/3.
     */
    private static String plain(String uri) {
        int at = uri.indexOf("://");
        int cut = uri.indexOf("--");
        return at < 0 || cut < 0 || cut > at ? uri : uri.substring(0, cut) + uri.substring(at);
    }

    /**
     * Whether a track, as Music Assistant names it or as the queue does, is the one the player's entity
     * names: by its URI, or by the id its provider gives it. The entity may name a track of the library
     * by that id, spotify--CVoeqSu6://track/4Nbd…, where the library says library://track/37.
     */
    private boolean sameTrack(String candidate, String now) {
        String uri = plain(candidate);
        if (uri.equals(now)) return true;
        Set<String> ids = trackIds.get(uri);
        return ids != null && ids.contains(tail(now));
    }

    /** What a URI ends with, after its last slash. */
    private static String tail(String uri) {
        int at = uri.lastIndexOf('/');
        return at < 0 ? "" : uri.substring(at + 1);
    }

    /** Whether the player's entity names the audiobook that is out, by its address in the library or by its title. */
    private boolean playsBook(Object data) {
        Map<?, ?> attributes = attributes(data);
        return text(album.get("uri")).equals(plain(text(attributes.get("media_content_id"))))
            || (!text(album.get("name")).isEmpty() && text(album.get("name")).equalsIgnoreCase(text(attributes.get("media_title"))));
    }

    /**
     * Whether the player plays the item with that name. An album's name carries its version in brackets.
     * A podcast is named as the series of the episode that plays.
     */
    private static boolean playsName(Object data, String name) {
        if (name.isEmpty()) return false;
        String albumName = text(attributes(data).get("media_album_name"));
        String playlist = text(attributes(data).get("media_playlist"));
        String station = text(attributes(data).get("media_channel"));
        String series = text(attributes(data).get("media_series_title"));
        return (!albumName.isEmpty() && (name.equalsIgnoreCase(albumName) || name.startsWith(albumName + " (")))
            || (!playlist.isEmpty() && playlist.equalsIgnoreCase(name))
            || (!station.isEmpty() && station.equalsIgnoreCase(name))
            || (!series.isEmpty() && series.equalsIgnoreCase(name));
    }

    /** The shelf as the view reads it. False when Kiosk Satellite took too many changes this second. */
    private boolean publishLibrary(boolean busy) {
        if (host == null) return true;
        boolean taken = false;
        while (!taken) {
            Map<String, Object> data = new LinkedHashMap<>();
            // Only the page of the row that shows goes out: the host takes 64 KB for everything together.
            for (String kind : KINDS) {
                data.put(kind, kind.equals(tab) ? page(tab) : new ArrayList<Map<String, Object>>());
            }
            data.put("tab", tab);
            // The podcast whose cover stands out on the shelf, and how tall the shelf is, by which
            // the covers stand as magazines.
            if (picked != null) data.put("picked", picked);
            if (shelfHeight > 0 && "podcasts".equals(tab)) data.put("h", Long.valueOf(shelfHeight));
            // The rows that have content, each with its name on the switch, and how many letters the
            // longest name has: the view makes the list of the rows as wide as that. The row that
            // shows is among them, as a gesture may show a row that is empty.
            List<Object> switchRows = new ArrayList<>();
            int longest = 0;
            for (int kind = 0; kind < KINDS.length; kind++) {
                if (!rows.contains(KINDS[kind]) && !KINDS[kind].equals(tab)) continue;
                switchRows.add(Arrays.asList(KINDS[kind], KIND_LABELS[kind]));
                longest = Math.max(longest, KIND_LABELS[kind].length());
            }
            data.put("rows", switchRows);
            data.put("rowsLong", Integer.valueOf(longest));
            data.put("menu", Boolean.valueOf(menu));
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
                // A page too large for the host: half of it, and try again.
                if (room <= keeps()) {
                    host.log("Music Shelf: the library is too large to show: " + tooLarge.getMessage());
                    break;
                }
                room = Math.max(keeps(), room / 2);
            } catch (RuntimeException refused) {
                host.log("Music Shelf: the shelf could not be updated: " + refused);
                break;
            }
        }
        if (!taken) return false;
        if (loadError != null) {
            status("The shelf could not be loaded. " + loadError, true);
        } else if (shelf.get("albums").isEmpty() && shelf.get("playlists").isEmpty() && shelf.get("radios").isEmpty()
                && shelf.get("audiobooks").isEmpty() && shelf.get("podcasts").isEmpty()) {
            status(busy ? "Loading your music from Music Assistant..." : "Your Music Assistant library is empty", false);
        } else {
            status(shelf.get("albums").size() + " albums, " + shelf.get("playlists").size()
                + " playlists, " + shelf.get("radios").size() + " radio stations, "
                + shelf.get("audiobooks").size() + " audiobooks, " + shelf.get("podcasts").size() + " podcasts", false);
        }
        return true;
    }

    /**
     * The page of a kind that begins at from: as many of its items as fit, with a spine at each end
     * where another page is. A copy of each item goes out, without what only the plugin keeps.
     */
    private List<Map<String, Object>> page(String kind) {
        List<Map<String, Object>> full = shelf.get(kind);
        if (from >= full.size()) from = 0;
        int end = pageEnd(kind, from);
        List<Map<String, Object>> out = new ArrayList<>();
        if (from > 0) out.add(turning(kind, false));
        for (int place = from; place < end; place++) {
            Map<String, Object> item = new LinkedHashMap<>(full.get(place));
            item.remove("da");
            item.remove("l");
            out.add(item);
        }
        if (end < full.size()) out.add(turning(kind, true));
        // Where each spine of a row of books starts, in standard spines with a tenth of one between
        // two: no two of its spines are as wide, so the view cannot count places.
        if ("audiobooks".equals(kind)) {
            double at = 0;
            for (Map<String, Object> item : out) {
                item.put("at", Double.valueOf(Math.round(at * 100) / 100.0));
                at += (item.get("w") instanceof Number ? ((Number) item.get("w")).doubleValue() : 1) + 0.1;
            }
        }
        return out;
    }

    /** How many items a page of a kind holds at most. The covers of podcasts are drawn by a repeat, which takes 50. */
    private static int pageSize(String kind) {
        return "podcasts".equals(kind) ? MAX_SHOWS : MAX_ITEMS;
    }

    /**
     * Where the page of a kind that begins there ends: as many of its items as fit, and one less
     * where its last spine turns forward to the rest. The spines that turn count as spines: a page
     * holds 200 of them.
     */
    private int pageEnd(String kind, int begin) {
        List<Map<String, Object>> full = shelf.get(kind);
        int rows = Math.min(room, pageSize(kind) - (begin > 0 ? 1 : 0));
        int count = Math.max(1, Math.min(rows, fits(kind, begin)));
        if (begin + count < full.size() && count == rows && count > 1) count--;
        return Math.min(full.size(), begin + count);
    }

    /**
     * Where the page before the one that begins at from begins: the one that ends where that one
     * begins, as far back as a page reaches.
     */
    private int before(String kind) {
        int begin = Math.max(0, from - (pageSize(kind) - 1));
        while (begin < from && pageEnd(kind, begin) < from) begin++;
        return begin;
    }

    /** How many spines a page keeps at least: those up to the item that is out, which stays on its page. */
    private int keeps() {
        return album != null && album.get("i") instanceof Number ? ((Number) album.get("i")).intValue() + 1 : 1;
    }

    /** How many items of a kind fit on the page that begins there: a page, or what the host takes. */
    private int fits(String kind, int begin) {
        List<Map<String, Object>> full = shelf.get(kind);
        int end = begin, chars = 0;
        int most = pageSize(kind);
        while (end < full.size() && end - begin < most) {
            // The address of a cover of a podcast is long, and is counted on its own; that of the
            // others is within the rest.
            chars += text(full.get(end).get("uri")).length() + text(full.get(end).get("name")).length()
                + text(full.get(end).get("sub")).length() + 300
                + ("podcasts".equals(kind) ? text(full.get(end).get("img")).length() : 0);
            if (chars > MAX_CHARS && end > begin) break;
            end++;
        }
        return Math.max(1, end - begin);
    }

    /** The spine that is no item: the last of a page turns to the next, the first to the one before. */
    private static Map<String, Object> turning(String kind, boolean more) {
        Map<String, Object> spine = new LinkedHashMap<>();
        spine.put(more ? "more" : "back", Boolean.TRUE);
        spine.put("uri", more ? MORE : BACK);
        spine.put("name", (more ? "More " : "Previous ") + KIND_WORDS[Arrays.asList(KINDS).indexOf(kind)]);
        spine.put("sub", "");
        spine.put("gi", more ? "mdi:chevron-right" : "mdi:chevron-left");
        spine.put("sv", new ArrayList<String>());
        return spine;
    }

    /**
     * The item that is out as the view reads it, or that there is none. False when Kiosk Satellite
     * took too many changes this second, or when the item does not fit beside the shelf however short that stands.
     */
    private boolean publishAlbum() {
        if (host == null) return true;
        for (int tries = 0; ; tries++) {
            try {
                if (album == null) {
                    // Putting back what is not out is no change, which the host need not count.
                    if (albumOut) host.removeCardData(ALBUM);
                } else {
                    host.publishCardData(ALBUM, new LinkedHashMap<>(album));
                }
                albumOut = album != null;
                return true;
            } catch (IllegalArgumentException tooLarge) {
                if (tries >= RETRIES || !giveWay()) {
                    host.log("Music Shelf: the item does not fit beside the shelf: " + tooLarge.getMessage());
                    return false;
                }
            } catch (RuntimeException refused) {
                host.log("Music Shelf: the album could not be updated: " + refused);
                return false;
            }
        }
    }

    /**
     * The shelf gives way to the item that is out, which is more than the host takes beside it: half
     * of its page, and where that is not enough the order of the queue. False when nothing is left to give.
     */
    private boolean giveWay() {
        if (room > keeps()) {
            room = Math.max(keeps(), room / 2);
            return publishLibrary(loading);
        }
        if (album == null || queueDropped) return false;
        queueDropped = true;
        album.remove("qorder");
        return true;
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

    /** A number as Music Assistant tells it, as a double, also where it comes as text. */
    private static double real(Object value) {
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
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
