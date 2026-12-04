package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.world.World;

@Mixin(World.class)
public abstract class WorldMixin {
    /** Clear weather: the client world reports no rain/thunder. Server worlds are untouched. */
    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$noRain(float delta, CallbackInfoReturnable<Float> cir) {
        if (bimbimbambam$clear()) cir.setReturnValue(0f);
    }

    @Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$noThunder(float delta, CallbackInfoReturnable<Float> cir) {
        if (bimbimbambam$clear()) cir.setReturnValue(0f);
    }

    private boolean bimbimbambam$clear() {
        if (!((World) (Object) this).isClient()) return false;
        ModSettings s = BimbimbambamClient.settings();
        return s != null && s.features.clearWeather.enabled;
    }
}
