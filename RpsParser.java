package com.example.rpsstats;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure logic (no Minecraft classes) so it can be tested on its own.
 * Reads the KurdoRPS summary line, e.g.:
 *   [KurdoRPS] Picks: .Aland_King1087 (Rock) vs OrKurdo (Rock)
 */
public final class RpsParser {
	private RpsParser() {}

	public enum Move { ROCK, PAPER, SCISSORS }

	public enum Outcome { FIRST_WINS, SECOND_WINS, DRAW }

	public record Game(String firstName, Move firstMove, String secondName, Move secondMove) {
		public Outcome outcome() {
			if (firstMove == secondMove) return Outcome.DRAW;
			boolean firstWins =
				(firstMove == Move.ROCK && secondMove == Move.SCISSORS)
				|| (firstMove == Move.SCISSORS && secondMove == Move.PAPER)
				|| (firstMove == Move.PAPER && secondMove == Move.ROCK);
			return firstWins ? Outcome.FIRST_WINS : Outcome.SECOND_WINS;
		}
	}

	// A leading "." is the prefix Bedrock players get on Java servers; it is allowed here.
	private static final Pattern PICKS = Pattern.compile(
		"Picks:\\s*(\\.?[A-Za-z0-9_]{2,20})\\s*\\((Rock|Paper|Scissors)\\)\\s*vs\\s*(\\.?[A-Za-z0-9_]{2,20})\\s*\\((Rock|Paper|Scissors)\\)",
		Pattern.CASE_INSENSITIVE
	);

	/** Returns the game found in the message, or null if the message is not a result line. */
	public static Game parse(String message) {
		if (message == null) return null;
		Matcher m = PICKS.matcher(message);
		if (!m.find()) return null;
		return new Game(m.group(1), move(m.group(2)), m.group(3), move(m.group(4)));
	}

	private static Move move(String s) {
		return Move.valueOf(s.toUpperCase(Locale.ROOT));
	}

	/** Same player = same key, no matter the capitalisation or the Bedrock "." prefix. */
	public static String key(String name) {
		String n = name.trim();
		if (n.startsWith(".")) n = n.substring(1);
		return n.toLowerCase(Locale.ROOT);
	}
}
