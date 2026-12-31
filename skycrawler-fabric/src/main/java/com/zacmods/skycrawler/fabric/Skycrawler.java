package com.zacmods.skycrawler.fabric;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared by all three loaders: the mod id, its logger and {@link #id}. The entrypoints are
 * {@code SkycrawlerFabric} (Fabric), {@code SkycrawlerNeoForge} (NeoForge) and {@code SkycrawlerForge} (Forge).
 */
public final class Skycrawler {
	public static final String MOD_ID = "skycrawler";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private Skycrawler() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
