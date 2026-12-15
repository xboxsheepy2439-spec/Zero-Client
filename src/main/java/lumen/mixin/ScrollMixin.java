package lumen.mixin;

import lumen.Freecam;
import lumen.Lumen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class ScrollMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void lumen$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (!Freecam.active || MinecraftClient.getInstance().currentScreen != null) return;
        Freecam.scroll(vertical);
        ci.cancel();
    }
}
