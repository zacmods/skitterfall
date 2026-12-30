package com.zacmods.skycrawler.fabric.client;

import com.zacmods.skycrawler.fabric.network.OpenSetupPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Runs on the client only. */
public class SkycrawlerClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		RemoteKeys.initialize();
		BigMessages.initialize();
		ClientPlayNetworking.registerGlobalReceiver(OpenSetupPayload.TYPE,
				(payload, context) -> context.client().gui.setScreen(new SetupScreen(payload.pos(), payload.settings())));
	}
}
