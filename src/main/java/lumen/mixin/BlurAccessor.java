package lumen.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface BlurAccessor {
    @Accessor("postProcessorId") Identifier lumen$postId();
    @Invoker("setPostProcessor") void lumen$setPost(Identifier id);
}
