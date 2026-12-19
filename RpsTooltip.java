package com.example.rpsstats;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Adds the win rate to the tooltip of any item whose text contains a known player's name.
 *
 * A tooltip is rebuilt every frame while you hover, so the result is cached: the name search only
 * runs again when the tooltip text or the saved stats change.
 */
public final class RpsTooltip {
	private RpsTooltip() {}

	private static final Pattern WORD = Pattern.compile("\\.?[A-Za-z0-9_]{2,20}");
	private static final int MAX_LINES = 6;

	private static String cachedKey = "";
	private static int cachedVersion = -1;
	private static List<Text> cachedExtra = List.of();

	public static void append(ItemStack stack, List<Text> lines) {
		if (stack.isEmpty() || lines.isEmpty()) return;

		int count = Math.min(lines.size(), MAX_LINES);
		boolean rpsHead = stack.isOf(Items.PLAYER_HEAD) && inRpsScreen();

		StringBuilder key = new StringBuilder();
		for (int i = 0; i < count; i++) {
			key.append(lines.get(i).getString()).append('\n');
		}
		key.append(rpsHead);

		String keyString = key.toString();
		int version = RpsStats.version();

		if (version != cachedVersion || !keyString.equals(cachedKey)) {
			cachedExtra = compute(lines, count, rpsHead);
			cachedKey = keyString;
			cachedVersion = version;
		}

		if (!cachedExtra.isEmpty()) {
			lines.addAll(cachedExtra);
		}
	}

	private static List<Text> compute(List<Text> lines, int count, boolean rpsHead) {
		// Collect every known player mentioned in the first few tooltip lines.
		Set<String> known = new LinkedHashSet<>();
		for (int i = 0; i < count; i++) {
			Matcher m = WORD.matcher(lines.get(i).getString());
			while (m.find()) {
				if (RpsStats.get(m.group()) != null) known.add(m.group());
			}
		}

		List<Text> extra = new ArrayList<>();
		for (String name : known) {
			RpsStats.Record r = RpsStats.get(name);
			extra.add(format(r));
			extra.add(formatMoves(r));
		}

		// A player head in an RPS menu with nobody known: say so, so you can tell the mod is working.
		if (extra.isEmpty() && rpsHead) {
			extra.add(Text.literal("RPS: no games recorded yet").formatted(Formatting.GRAY));
		}
		return extra;
	}

	private static boolean inRpsScreen() {
		Screen screen = MinecraftClient.getInstance().currentScreen;
		if (!(screen instanceof HandledScreen<?>)) return false;
		return screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("rps");
	}

	/** Second line, e.g. "Picks: rock=1 | paper=0 | scissors=7", with the most used move highlighted. */
	private static Text formatMoves(RpsStats.Record r) {
		int max = Math.max(r.rock, Math.max(r.paper, r.scissors));
		return Text.literal("Picks: ")
			.formatted(Formatting.GRAY)
			.append(moveText("rock", r.rock, max))
			.append(Text.literal(" | ").formatted(Formatting.DARK_GRAY))
			.append(moveText("paper", r.paper, max))
			.append(Text.literal(" | ").formatted(Formatting.DARK_GRAY))
			.append(moveText("scissors", r.scissors, max));
	}

	private static Text moveText(String name, int count, int max) {
		boolean favorite = max > 0 && count == max;
		return Text.literal(name + "=" + count).formatted(favorite ? Formatting.YELLOW : Formatting.GRAY);
	}

	private static Text format(RpsStats.Record r) {
		int rate = r.winRatePercent();
		String rateText = rate < 0 ? "-" : rate + "%";
		Formatting color = rate < 0 ? Formatting.GRAY : rate >= 50 ? Formatting.GREEN : Formatting.RED;
		return Text.literal("RPS " + r.name + ": " + rateText + "  (" + r.wins + "W " + r.losses + "L " + r.draws + "D)")
			.formatted(color);
	}
}
