package com.zacmods.skitterfall.fabric.client;

import com.zacmods.skitterfall.fabric.network.OpenSetupPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Runs on the client only. */
public class SkitterfallClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		RemoteKeys.initialize();
		BigMessages.initialize();
		ClientPlayNetworking.registerGlobalReceiver(OpenSetupPayload.TYPE,
				(payload, context) -> context.client().gui.setScreen(new SetupScreen(payload.pos(), payload.settings())));
	}
}
