package com.zacmods.skycrawler.fabric.block.entity;

import com.zacmods.skycrawler.fabric.Skycrawler;
import com.zacmods.skycrawler.fabric.block.ModBlocks;
import com.zacmods.skycrawler.fabric.platform.Platform;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
	public static final BlockEntityType<GameBaseBlockEntity> GAME_BASE = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Skycrawler.id("game_base"),
			Platform.blockEntityType(GameBaseBlockEntity::new, ModBlocks.GAME_BASE)
	);

	private ModBlockEntities() {
	}

	/** Called by the loader when block entity types may be registered; touching this class registers the field above. */
	public static void initialize() {
	}
}
