package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.CoordsConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/** Block position, facing, and optionally the matching Overworld/Nether position. */
public final class CoordsHud extends HudModule<CoordsConfig> {
    private final List<String[]> lines = new ArrayList<>();

    public CoordsHud(ModSettings root, SettingsStore store) {
        super("coords", root, store, s -> s.features.coords);
    }

    @Override
    protected List<Option> extraOptions(CoordsConfig c) {
        return List.of(
                Option.bool("bimbimbambam.opt.facing", () -> c.facing, v -> c.facing = v),
                Option.bool("bimbimbambam.opt.other_dimension", () -> c.otherDimension, v -> c.otherDimension = v));
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        lines.clear();
        PlayerEntity p = client.player;
        if (p == null || client.world == null) {
            if (!preview) return null;
            lines.add(new String[] {"XYZ", "0 64 0"});
            if (config().facing) lines.add(new String[] {"F", "N (-Z)"});
        } else {
            int x = p.getBlockPos().getX(), y = p.getBlockPos().getY(), z = p.getBlockPos().getZ();
            lines.add(new String[] {"XYZ", x + " " + y + " " + z});
            if (config().facing) lines.add(new String[] {"F", facing(p.getHorizontalFacing())});
            if (config().otherDimension) {
                if (client.world.getRegistryKey() == World.NETHER) {
                    lines.add(new String[] {"OW", (x * 8) + " " + (z * 8)});
                } else if (client.world.getRegistryKey() == World.OVERWORLD) {
                    lines.add(new String[] {"NE", Math.floorDiv(x, 8) + " " + Math.floorDiv(z, 8)});
                }
            }
        }
        int labelW = 0, valueW = 0;
        for (String[] l : lines) {
            labelW = Math.max(labelW, tr.getWidth(l[0]));
            valueW = Math.max(valueW, tr.getWidth(l[1]));
        }
        return new Size(PAD + labelW + 5 + valueW + PAD, 3 + lines.size() * 10 + 1);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        drawBox(ctx, size.w(), size.h());
        int labelW = 0;
        for (String[] l : lines) labelW = Math.max(labelW, tr.getWidth(l[0]));
        int y = 3;
        for (int i = 0; i < lines.size(); i++) {
            String[] l = lines.get(i);
            ctx.drawText(tr, l[0], PAD, y, argb(themeColor(i * 0.12f), 1f), true);
            ctx.drawText(tr, l[1], PAD + labelW + 5, y, argb(TEXT, 1f), true);
            y += 10;
        }
    }

    private static String facing(Direction d) {
        return switch (d) {
            case NORTH -> "N (-Z)";
            case SOUTH -> "S (+Z)";
            case EAST -> "E (+X)";
            case WEST -> "W (-X)";
            default -> d.asString();
        };
    }
}
