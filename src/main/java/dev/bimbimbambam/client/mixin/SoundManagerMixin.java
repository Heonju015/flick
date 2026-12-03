package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.HitSoundModule;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundSystem;

/** Hit Sound: drops vanilla's attack sounds for your own hits when "mute vanilla" is on. */
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;",
            at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$muteAttack(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
        if (HitSoundModule.shouldMute(sound)) cir.setReturnValue(SoundSystem.PlayResult.NOT_STARTED);
    }
}
