package com.zacmods.skitterfall.fabric.network;

import com.zacmods.skitterfall.fabric.Skitterfall;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: a Skitterfall control went down or up while the player held a Remote.
 * {@code input} is the ordinal of {@link com.zacmods.skitterfall.core.Input}. The server checks everything else
 * (that the player holds a linked Remote and is in range) itself.
 */
public record RemoteInputPayload(int input, boolean pressed) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<RemoteInputPayload> TYPE =
			new CustomPacketPayload.Type<>(Skitterfall.id("remote_input"));

	public static final StreamCodec<RegistryFriendlyByteBuf, RemoteInputPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, RemoteInputPayload::input,
			ByteBufCodecs.BOOL, RemoteInputPayload::pressed,
			RemoteInputPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
