package com.example.rpsstats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

public class RpsStatsClient implements ClientModInitializer {
	public static final String MOD_ID = "rpsstats";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		RpsStats.load();

		// Make sure the last games are written to disk when the game closes.
		Runtime.getRuntime().addShutdownHook(new Thread(RpsStats::saveNow, "rpsstats-shutdown"));

		// Server plugins like KurdoRPS send their messages as "game" (system) messages.
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				RpsStats.onMessage(message.getString());
			}
		});

		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> RpsTooltip.append(stack, lines));

		LOGGER.info("RPS Stats loaded");
	}
}
