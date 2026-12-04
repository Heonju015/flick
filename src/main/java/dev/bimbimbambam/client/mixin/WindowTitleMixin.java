package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;

/** Window title "bambam <version> · 1.21.11" instead of "Minecraft* 1.21.11". */
@Mixin(MinecraftClient.class)
public abstract class WindowTitleMixin {
    @Inject(method = "getWindowTitle", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$title(CallbackInfoReturnable<String> cir) {
        String version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
        cir.setReturnValue("bambam " + version + " · " + SharedConstants.getGameVersion().name());
    }
}
