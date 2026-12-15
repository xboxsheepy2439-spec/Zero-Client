package lumen.mixin;

import lumen.Freecam;
import lumen.Lumen;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean thirdPerson;
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void lumen$freecam(World area, Entity focused, boolean third, boolean inverse, float delta, CallbackInfo ci) {
        if (!Lumen.FREECAM.on) return;
        Freecam.frame(focused, delta);
        setRotation(Freecam.yaw, Freecam.pitch);
        setPos(Freecam.pos.x, Freecam.pos.y, Freecam.pos.z);
        thirdPerson = true; // draws your own body
    }
}
