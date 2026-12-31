package com.zacmods.skycrawler.neoforge;

import com.zacmods.skycrawler.fabric.Skycrawler;
import com.zacmods.skycrawler.fabric.client.BigMessages;
import com.zacmods.skycrawler.fabric.client.ClientPlatform;
import com.zacmods.skycrawler.fabric.client.RemoteKeys;
import com.zacmods.skycrawler.fabric.client.SetupScreen;
import com.zacmods.skycrawler.fabric.network.BigMessagePayload;
import com.zacmods.skycrawler.fabric.network.OpenSetupPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge's client entrypoint: runs on the client only, after {@link SkycrawlerNeoForge}. */
@Mod(value = Skycrawler.MOD_ID, dist = Dist.CLIENT)
public final class SkycrawlerNeoForgeClient {
	/** Filled when RemoteKeys creates its keys, then handed to NeoForge in RegisterKeyMappingsEvent. */
	private static final List<KeyMapping.Category> CATEGORIES = new ArrayList<>();
	private static final List<KeyMapping> KEYS = new ArrayList<>();

	public SkycrawlerNeoForgeClient(IEventBus modBus) {
		ClientPlatform.install(new ClientPlatform.Hooks() {
			@Override
			public boolean canSend(CustomPacketPayload.Type<?> type) {
				ClientPacketListener connection = Minecraft.getInstance().getConnection();
				return connection != null && connection.hasChannel(type);
			}

			@Override
			public void send(CustomPacketPayload payload) {
				ClientPacketDistributor.sendToServer(payload);
			}

			@Override
			public KeyMapping.Category keyCategory(Identifier id) {
				KeyMapping.Category category = new KeyMapping.Category(id);
				CATEGORIES.add(category);
				return category;
			}

			@Override
			public KeyMapping registerKey(KeyMapping key) {
				KEYS.add(key);
				return key;
			}
		});

		modBus.addListener((RegisterKeyMappingsEvent event) -> {
			RemoteKeys.initialize(); // creates the keys, which land in the lists above
			CATEGORIES.forEach(event::registerCategory);
			KEYS.forEach(event::register);
		});
		modBus.addListener((RegisterHudLayersEvent event) -> {
			event.registerBelow(VanillaHudLayers.CHAT, Skycrawler.id("remote_hint"), RemoteKeys::extractHint);
			event.registerBelow(VanillaHudLayers.CHAT, Skycrawler.id("big_messages"), BigMessages::extract);
		});
		modBus.addListener((RegisterClientPayloadHandlersEvent event) -> {
			event.register(BigMessagePayload.TYPE, (payload, context) -> BigMessages.show(payload));
			event.register(OpenSetupPayload.TYPE, (payload, context) ->
					Minecraft.getInstance().gui.setScreen(new SetupScreen(payload.pos(), payload.settings())));
		});
		// Start of the tick: before vanilla reads attack and use, so the Remote gets the clicks first.
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> RemoteKeys.onTick(Minecraft.getInstance()));
	}
}
