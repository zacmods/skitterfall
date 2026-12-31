package com.zacmods.skycrawler.forge;

import com.zacmods.skycrawler.fabric.Skycrawler;
import com.zacmods.skycrawler.fabric.SmokeTest;
import com.zacmods.skycrawler.fabric.block.ModBlocks;
import com.zacmods.skycrawler.fabric.block.entity.ModBlockEntities;
import com.zacmods.skycrawler.fabric.command.SkycrawlerCommands;
import com.zacmods.skycrawler.fabric.game.LoadedBases;
import com.zacmods.skycrawler.fabric.item.ModComponents;
import com.zacmods.skycrawler.fabric.item.ModItems;
import com.zacmods.skycrawler.fabric.network.ApplySetupPayload;
import com.zacmods.skycrawler.fabric.network.BigMessagePayload;
import com.zacmods.skycrawler.fabric.network.OpenSetupPayload;
import com.zacmods.skycrawler.fabric.network.RemoteActionPayload;
import com.zacmods.skycrawler.fabric.network.RemoteControl;
import com.zacmods.skycrawler.fabric.network.RemoteInputPayload;
import com.zacmods.skycrawler.fabric.network.SetupNetworking;
import com.zacmods.skycrawler.fabric.platform.Platform;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.RegisterEvent;

/** Forge's entrypoint: runs on both the client and the server when the mod loads. */
@Mod(Skycrawler.MOD_ID)
public final class SkycrawlerForge {
	/**
	 * All of Skycrawler's packets. Optional, so a player without Skycrawler can still join: they get titles
	 * and action-bar text instead of the big messages, as on Fabric and NeoForge. Each packet keeps its own
	 * id, and runs on the game thread.
	 */
	static final Channel<CustomPacketPayload> CHANNEL = ChannelBuilder.named(Skycrawler.id("main"))
			.networkProtocolVersion(1)
			.optional()
			.payloadChannel()
			.play()
			.clientbound()
			// Handled by client-only code, which a dedicated server never loads (these never arrive there).
			.addMain(BigMessagePayload.TYPE, BigMessagePayload.CODEC,
					(payload, context) -> SkycrawlerForgeClient.showBigMessage(payload))
			.addMain(OpenSetupPayload.TYPE, OpenSetupPayload.CODEC,
					(payload, context) -> SkycrawlerForgeClient.openSetup(payload))
			.serverbound()
			.addMain(ApplySetupPayload.TYPE, ApplySetupPayload.CODEC,
					(payload, context) -> SetupNetworking.apply(context.getSender(), payload))
			.addMain(RemoteInputPayload.TYPE, RemoteInputPayload.CODEC,
					(payload, context) -> RemoteControl.handleInput(context.getSender(), payload))
			.addMain(RemoteActionPayload.TYPE, RemoteActionPayload.CODEC,
					(payload, context) -> RemoteControl.handleAction(context.getSender(), payload))
			.build();

	public SkycrawlerForge(FMLJavaModLoadingContext context) {
		Platform.install(new Platform.Hooks() {
			@Override
			public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
				// The channel's packets come as a set: a player with Skycrawler has all of them.
				return player.connection != null && CHANNEL.isRemotePresent(player.connection.getConnection());
			}

			@Override
			public void send(ServerPlayer player, CustomPacketPayload payload) {
				CHANNEL.send(payload, PacketDistributor.PLAYER.with(player));
			}

			@Override
			public <T extends BlockEntity> BlockEntityType<T> blockEntityType(BiFunction<BlockPos, BlockState, T> factory,
					Block block) {
				return new BlockEntityType<>(factory::apply, Set.of(block));
			}
		});

		RegisterEvent.getBus(context.getModBusGroup()).addListener(SkycrawlerForge::register);
		BuildCreativeModeTabContentsEvent.BUS.addListener(SkycrawlerForge::addToCreativeTab);

		// While a Remote is held, left and right click belong to the game (see RemoteControl).
		// A listener that returns true cancels the event.
		PlayerInteractEvent.LeftClickBlock.BUS.addListener(
				(Predicate<PlayerInteractEvent.LeftClickBlock>) event -> RemoteControl.holdsRemote(event.getEntity()));
		AttackEntityEvent.BUS.addListener(
				(Predicate<AttackEntityEvent>) event -> RemoteControl.holdsRemote(event.getEntity()));
		PlayerInteractEvent.RightClickBlock.BUS.addListener((Predicate<PlayerInteractEvent.RightClickBlock>) event -> {
			if (!RemoteControl.blocksUse(event.getEntity(), event.getLevel(), event.getPos())) {
				return false;
			}
			event.setCancellationResult(InteractionResult.FAIL);
			return true;
		});
		PlayerInteractEvent.EntityInteractSpecific.BUS.addListener((Predicate<PlayerInteractEvent.EntityInteractSpecific>) event -> {
			if (!RemoteControl.holdsRemote(event.getEntity())) {
				return false;
			}
			event.setCancellationResult(InteractionResult.FAIL);
			return true;
		});

		RegisterCommandsEvent.BUS.addListener(event -> event.getDispatcher().register(SkycrawlerCommands.command()));
		ServerStoppedEvent.BUS.addListener(event -> LoadedBases.clear());

		if (SmokeTest.enable()) {
			ServerStartedEvent.BUS.addListener(event -> SmokeTest.onServerStarted(event.getServer()));
			TickEvent.ServerTickEvent.Post.BUS.addListener(event -> SmokeTest.onTick(event.server()));
		}

		if (FMLEnvironment.dist == Dist.CLIENT) {
			SkycrawlerForgeClient.initialize();
		}
		Skycrawler.LOGGER.info("Skycrawler loaded");
	}

	/**
	 * Forge opens each registry only while it posts that registry's event, so this is when the shared
	 * classes are first touched (which registers their fields): blocks, then items (the Game Base's item
	 * included), block entity types and the Remote's data component, each during its own registry's event.
	 */
	private static void register(RegisterEvent event) {
		if (event.getRegistryKey().equals(Registries.BLOCK)) {
			ModBlocks.initialize();
		} else if (event.getRegistryKey().equals(Registries.ITEM)) {
			ModItems.initialize();
		} else if (event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) {
			ModBlockEntities.initialize();
		} else if (event.getRegistryKey().equals(Registries.DATA_COMPONENT_TYPE)) {
			ModComponents.initialize();
		}
	}

	private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
			event.accept(ModItems.GAME_BASE);
			event.accept(ModItems.REMOTE);
		}
	}
}
