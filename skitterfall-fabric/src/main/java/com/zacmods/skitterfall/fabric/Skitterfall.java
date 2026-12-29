package com.zacmods.skitterfall.fabric;

import com.zacmods.skitterfall.fabric.block.ModBlocks;
import com.zacmods.skitterfall.fabric.block.entity.ModBlockEntities;
import com.zacmods.skitterfall.fabric.command.SkitterfallCommands;
import com.zacmods.skitterfall.fabric.game.LoadedBases;
import com.zacmods.skitterfall.fabric.item.ModItems;
import com.zacmods.skitterfall.fabric.network.Popups;
import com.zacmods.skitterfall.fabric.network.RemoteControl;
import com.zacmods.skitterfall.fabric.network.SetupNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs on both the client and the server when the mod loads. */
public class Skitterfall implements ModInitializer {
	public static final String MOD_ID = "skitterfall";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModBlocks.initialize();
		ModItems.initialize();
		ModBlockEntities.initialize();
		RemoteControl.initialize();
		SetupNetworking.initialize();
		Popups.initialize();
		SkitterfallCommands.register();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LoadedBases.clear());
		SmokeTest.registerIfEnabled();
		LOGGER.info("Skitterfall loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
