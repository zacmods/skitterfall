package com.zacmods.skycrawler.fabric.mixin;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reaches Display's private setters (private in Minecraft). */
@Mixin(Display.class)
public interface DisplayAccessor {
	@Invoker("setPosRotInterpolationDuration")
	void skycrawler$setPosRotInterpolationDuration(int ticks);

	@Invoker("setTransformation")
	void skycrawler$setTransformation(Transformation transformation);

	@Invoker("setBillboardConstraints")
	void skycrawler$setBillboardConstraints(Display.BillboardConstraints constraints);

	@Invoker("setViewRange")
	void skycrawler$setViewRange(float range);

	@Invoker("setBrightnessOverride")
	void skycrawler$setBrightnessOverride(Brightness brightness);
}
