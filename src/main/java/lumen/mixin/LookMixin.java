package lumen.mixin;

import lumen.Freecam;
import lumen.Lumen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class LookMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void lumen$look(double dx, double dy, CallbackInfo ci) {
        if (!Freecam.active || (Object) this != MinecraftClient.getInstance().player) return;
        Freecam.look(dx, dy);
        ci.cancel();
    }
}
