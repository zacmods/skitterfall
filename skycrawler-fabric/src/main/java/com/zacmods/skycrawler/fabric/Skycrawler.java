package com.zacmods.skycrawler.fabric;

import com.zacmods.skycrawler.fabric.block.ModBlocks;
import com.zacmods.skycrawler.fabric.block.entity.ModBlockEntities;
import com.zacmods.skycrawler.fabric.command.SkycrawlerCommands;
import com.zacmods.skycrawler.fabric.game.LoadedBases;
import com.zacmods.skycrawler.fabric.item.ModItems;
import com.zacmods.skycrawler.fabric.network.Popups;
import com.zacmods.skycrawler.fabric.network.RemoteControl;
import com.zacmods.skycrawler.fabric.network.SetupNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs on both the client and the server when the mod loads. */
public class Skycrawler implements ModInitializer {
	public static final String MOD_ID = "skycrawler";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModBlocks.initialize();
		ModItems.initialize();
		ModBlockEntities.initialize();
		RemoteControl.initialize();
		SetupNetworking.initialize();
		Popups.initialize();
		SkycrawlerCommands.register();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LoadedBases.clear());
		SmokeTest.registerIfEnabled();
		LOGGER.info("Skycrawler loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
