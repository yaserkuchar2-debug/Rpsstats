package com.example.rpsstats;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Stores wins / losses / draws and move counts per player in config/rpsstats.json.
 * Saving happens on a background thread, at most once every few seconds, so the game never stalls.
 */
public final class RpsStats {
	private RpsStats() {}

	public static final class Record {
		public String name;
		public int wins;
		public int losses;
		public int draws;
		// How many times this player picked each move (counted from every result we saw).
		public int rock;
		public int paper;
		public int scissors;

		void addMove(RpsParser.Move move) {
			switch (move) {
				case ROCK -> rock++;
				case PAPER -> paper++;
				case SCISSORS -> scissors++;
			}
		}

		/** Win rate in percent, draws not counted. Returns -1 if there are no decisive games. */
		public int winRatePercent() {
			int decided = wins + losses;
			if (decided == 0) return -1;
			return Math.round(wins * 100f / decided);
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type MAP_TYPE = new TypeToken<Map<String, Record>>() {}.getType();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("rpsstats.json");
	private static final long SAVE_DELAY_SECONDS = 5;

	private static final Map<String, Record> records = new ConcurrentHashMap<>();

	// Goes up whenever any record changes, so the tooltip knows when its cached text is outdated.
	private static volatile int version = 0;

	// Ignore the exact same result line if it arrives twice within a short time.
	private static String lastLine = "";
	private static long lastLineTime = 0;

	private static boolean savePending = false;
	private static final ScheduledExecutorService IO = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "rpsstats-save");
		t.setDaemon(true);
		return t;
	});

	public static void load() {
		if (!Files.exists(FILE)) return;
		try {
			String json = Files.readString(FILE, StandardCharsets.UTF_8);
			Map<String, Record> loaded = GSON.fromJson(json, MAP_TYPE);
			if (loaded != null) records.putAll(loaded);
			version++;
		} catch (Exception e) {
			RpsStatsClient.LOGGER.error("Could not read {}", FILE, e);
		}
	}

	/** Writes the file now. Normally runs in the background; also runs when the game closes. */
	public static void saveNow() {
		String json;
		synchronized (RpsStats.class) {
			savePending = false;
			json = GSON.toJson(records, MAP_TYPE);
		}
		try {
			Files.writeString(FILE, json, StandardCharsets.UTF_8);
		} catch (Exception e) {
			RpsStatsClient.LOGGER.error("Could not write {}", FILE, e);
		}
	}

	private static void scheduleSave() {
		if (savePending) return;
		savePending = true;
		IO.schedule(RpsStats::saveNow, SAVE_DELAY_SECONDS, TimeUnit.SECONDS);
	}

	/** Called for every chat/system message. Records the result if it is a KurdoRPS result line. */
	public static synchronized void onMessage(String message) {
		RpsParser.Game game = RpsParser.parse(message);
		if (game == null) return;

		long now = System.currentTimeMillis();
		String line = game.firstName() + game.firstMove() + game.secondName() + game.secondMove();
		if (line.equals(lastLine) && now - lastLineTime < 3000) return;
		lastLine = line;
		lastLineTime = now;

		Record first = recordFor(game.firstName());
		Record second = recordFor(game.secondName());

		first.addMove(game.firstMove());
		second.addMove(game.secondMove());

		switch (game.outcome()) {
			case FIRST_WINS -> { first.wins++; second.losses++; }
			case SECOND_WINS -> { second.wins++; first.losses++; }
			case DRAW -> { first.draws++; second.draws++; }
		}

		version++;
		scheduleSave();
	}

	private static Record recordFor(String rawName) {
		String key = RpsParser.key(rawName);
		Record r = records.computeIfAbsent(key, k -> new Record());
		r.name = rawName.startsWith(".") ? rawName.substring(1) : rawName;
		return r;
	}

	/** Returns the player's record, or null if this player has never been seen. */
	public static Record get(String nameOrKey) {
		return records.get(RpsParser.key(nameOrKey));
	}

	public static int version() {
		return version;
	}
}
