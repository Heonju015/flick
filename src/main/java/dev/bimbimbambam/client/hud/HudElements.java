package dev.bimbimbambam.client.hud;

import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.ui.HudEditorScreen;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

/** All movable HUD elements; each is drawn through Fabric's HUD registry (hidden while the editor is open). */
public final class HudElements {
    private static final List<HudElement> ALL = new ArrayList<>();

    private HudElements() {}

    public static void register(String id, HudElement e) {
        ALL.add(e);
        HudElementRegistry.addLast(Identifier.of("bimbimbambam", id), (ctx, counter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!e.hudEnabled() || client.player == null || client.options.hudHidden) return;
            if (client.currentScreen instanceof HudEditorScreen) return;
            int x = HudElement.originX(e, ctx.getScaledWindowWidth(), false);
            int y = HudElement.originY(e, ctx.getScaledWindowHeight(), false);
            HudElement.draw(e, ctx, x, y, false);
        });
    }

    public static List<HudElement> all() {
        return List.copyOf(ALL);
    }
}
