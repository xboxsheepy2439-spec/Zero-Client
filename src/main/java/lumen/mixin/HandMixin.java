package lumen.mixin;

import lumen.Lumen;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(HeldItemRenderer.class)
public class HandMixin {
    @ModifyVariable(method = "renderFirstPersonItem", argsOnly = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", shift = At.Shift.AFTER))
    private MatrixStack lumen$viewModel(MatrixStack m) {
        Lumen.Module v = Lumen.VIEW;
        if (v.on) m.translate(v.get(0) / 100f, v.get(1) / 100f, v.get(2) / 100f);
        return m;
    }
}
