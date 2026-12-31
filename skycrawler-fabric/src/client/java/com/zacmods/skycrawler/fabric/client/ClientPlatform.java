package com.zacmods.skycrawler.fabric.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The few things the shared client code needs from the mod loader. Fabric, NeoForge and Forge each install
 * their own {@link Hooks} before anything else on the client touches {@link RemoteKeys}.
 */
public final class ClientPlatform {
	public interface Hooks {
		/** True if the server we're playing on has Skycrawler and accepts {@code type}. */
		boolean canSend(CustomPacketPayload.Type<?> type);

		/** Sends a Skycrawler packet to the server. */
		void send(CustomPacketPayload payload);

		/** Makes (and, where the loader wants it, registers) the Controls screen category for the keys. */
		KeyMapping.Category keyCategory(Identifier id);

		/** Registers a key mapping so it shows in Controls and its binding is saved; returns it. */
		KeyMapping registerKey(KeyMapping key);
	}

	private static Hooks hooks;

	private ClientPlatform() {
	}

	public static void install(Hooks loaderHooks) {
		hooks = loaderHooks;
	}

	public static boolean canSend(CustomPacketPayload.Type<?> type) {
		return hooks().canSend(type);
	}

	public static void send(CustomPacketPayload payload) {
		hooks().send(payload);
	}

	static KeyMapping.Category keyCategory(Identifier id) {
		return hooks().keyCategory(id);
	}

	static KeyMapping registerKey(KeyMapping key) {
		return hooks().registerKey(key);
	}

	private static Hooks hooks() {
		if (hooks == null) {
			throw new IllegalStateException("Skycrawler's client loader hooks weren't installed");
		}
		return hooks;
	}
}
