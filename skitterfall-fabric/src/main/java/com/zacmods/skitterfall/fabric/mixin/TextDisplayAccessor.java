package com.zacmods.skitterfall.fabric.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reaches TextDisplay's private setters (private in Minecraft). */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayAccessor {
	@Invoker("setText")
	void skitterfall$setText(Component text);

	@Invoker("setLineWidth")
	void skitterfall$setLineWidth(int width);

	@Invoker("setBackgroundColor")
	void skitterfall$setBackgroundColor(int argb);
}
