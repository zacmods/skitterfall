package com.zacmods.skycrawler.fabric.item;

import com.zacmods.skycrawler.fabric.Skycrawler;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Skycrawler's item data. Kept apart from {@link ModItems} because Forge takes data component types only
 * while it registers data component types, and items only while it registers items.
 */
public final class ModComponents {
	/** Which Game Base a Remote is linked to. */
	public static final DataComponentType<RemoteLink> REMOTE_LINK = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Skycrawler.id("remote_link"),
			DataComponentType.<RemoteLink>builder()
					.persistent(RemoteLink.CODEC)
					.networkSynchronized(RemoteLink.STREAM_CODEC)
					.build()
	);

	private ModComponents() {
	}

	/** Called by the loader when data component types may be registered; touching this class registers the field above. */
	public static void initialize() {
	}
}
