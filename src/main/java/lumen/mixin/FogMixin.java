package lumen.mixin;

import lumen.Lumen;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.LavaFogModifier;
import net.minecraft.client.render.fog.WaterFogModifier;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({WaterFogModifier.class, LavaFogModifier.class})
public class FogMixin {
    @Inject(method = "applyStartEndModifier", at = @At("TAIL"))
    private void lumen$clear(FogData data, Camera camera, ClientWorld world, float distance, RenderTickCounter counter, CallbackInfo ci) {
        if (!Lumen.FOG.on) return;
        data.environmentalStart = 1000f;
        data.environmentalEnd = 2000f;
    }
}
