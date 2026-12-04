package dev.bimbimbambam.client.mixin;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.ChatConfig;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    /** Chat timestamps: prefixes each new line; addMessage(Text) delegates here too. */
    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Text bimbimbambam$timestamp(Text message) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.chatTimestamps.enabled) return message;
        ChatConfig c = s.features.chatTimestamps;
        String pattern = (c.twentyFourHour ? "HH:mm" : "h:mm") + (c.seconds ? ":ss" : "") + (c.twentyFourHour ? "" : " a");
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern(pattern));
        return Text.empty().append(Text.literal("[" + time + "] ").formatted(Formatting.GRAY)).append(message);
    }
}
