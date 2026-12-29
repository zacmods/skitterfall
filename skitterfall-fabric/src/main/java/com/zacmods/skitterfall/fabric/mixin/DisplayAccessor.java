package com.zacmods.skitterfall.fabric.mixin;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reaches Display's private setters (private in Minecraft). */
@Mixin(Display.class)
public interface DisplayAccessor {
	@Invoker("setPosRotInterpolationDuration")
	void skitterfall$setPosRotInterpolationDuration(int ticks);

	@Invoker("setTransformation")
	void skitterfall$setTransformation(Transformation transformation);

	@Invoker("setBillboardConstraints")
	void skitterfall$setBillboardConstraints(Display.BillboardConstraints constraints);

	@Invoker("setViewRange")
	void skitterfall$setViewRange(float range);

	@Invoker("setBrightnessOverride")
	void skitterfall$setBrightnessOverride(Brightness brightness);
}
