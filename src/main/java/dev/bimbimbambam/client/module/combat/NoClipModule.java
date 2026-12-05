package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.NoClipSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.util.math.Vec3d;

/**
 * NoClip. Your player skips block collision ({@code Entity.noClip}, set each tick before movement, the
 * same flag spectators use) and floats: WASD at {@link NoClipSettings#speed} in the camera's yaw, jump
 * up, sneak down, otherwise no gravity.
 *
 * <p>Server side (vanilla 1.21.11, from the movement handler): a move that ends inside blocks when you
 * started outside them is rejected and you are teleported back ("moved wrongly"), so walking into walls
 * from open air rubberbands. It goes through in singleplayer / your own LAN world, and where the server
 * already has you inside blocks. Floating in open air also trips vanilla's fly kick after ~4 s on
 * servers with flight off, and inside a block you take suffocation damage.
 * online: any detection = account ban, use an alt.
 */
public final class NoClipModule extends SimpleModule<NoClipSettings> {
    private static NoClipModule instance;

    public NoClipModule(ModSettings root, SettingsStore store) {
        super(root, store, "noclip", Category.MOVEMENT, s -> s.noclip, KeySlot.NOCLIP_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Slider(key("speed"), key("speed.desc"), 0.05, 2.0, 0.05, "%.2f",
                        () -> settings().speed, v -> settings().speed = v),
                new Opt.Slider(key("vertical"), key("vertical.desc"), 0.05, 2.0, 0.05, "%.2f",
                        () -> settings().verticalSpeed, v -> settings().verticalSpeed = v));
    }

    /** Read by the tickMovement mixin. */
    public static boolean active(ClientPlayerEntity player) {
        NoClipModule m = instance;
        return m != null && m.settings().enabled && player == MinecraftClient.getInstance().player
                && !player.hasVehicle();
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        if (client.player != null) client.player.setVelocity(Vec3d.ZERO);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientPlayerEntity p = client.player;
        if (!settings().enabled || p == null || p.hasVehicle()) return;
        GameOptions o = client.options;
        boolean screen = client.currentScreen != null;
        double f = screen ? 0 : (o.forwardKey.isPressed() ? 1 : 0) - (o.backKey.isPressed() ? 1 : 0);
        double s = screen ? 0 : (o.leftKey.isPressed() ? 1 : 0) - (o.rightKey.isPressed() ? 1 : 0);
        double up = screen ? 0 : (o.jumpKey.isPressed() ? 1 : 0) - (o.sneakKey.isPressed() ? 1 : 0);
        double len = Math.sqrt(f * f + s * s);
        double vx = 0, vz = 0;
        if (len > 0) {
            double yaw = Math.toRadians(p.getYaw());
            double sin = Math.sin(yaw), cos = Math.cos(yaw);
            f /= len;
            s /= len;
            vx = (s * cos - f * sin) * settings().speed;
            vz = (f * cos + s * sin) * settings().speed;
        }
        p.setVelocity(vx, up * settings().verticalSpeed, vz);
        p.fallDistance = 0;
    }
}
