package lumen.mixin;

import lumen.Lumen;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class AspectMixin {
    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"))
    private void lumen$aspect(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        if (!Lumen.ASPECT.on) return;
        Matrix4f m = cir.getReturnValue();
        m.m00(m.m11() / (Lumen.ASPECT.get(0) / 100f));
    }
}
