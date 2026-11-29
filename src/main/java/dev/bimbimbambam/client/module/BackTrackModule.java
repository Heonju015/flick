package dev.bimbimbambam.client.module;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.BackTracker;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ServerPosRenderer;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.TickHistory;
import dev.bimbimbambam.client.ui.BackTrackSettingsScreen;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;

/** Holds the last-hit player back while it retreats; see {@link BackTracker}. */
public final class BackTrackModule implements Module {
    private static BackTrackModule instance;
    /** Players farther than this are not recorded for tick BackTrack (blocks). */
    private static final double TICK_RECORD_RANGE = 12.0;
    /** Past-tick outlines: the BackTrack color at this alpha. */
    private static final int TICK_OUTLINE_ALPHA = 0x70;

    private final ModSettings root;
    private final SettingsStore store;
    private final BackTracker tracker = new BackTracker();
    private final TickHistory ticks = new TickHistory();
    private final Set<Integer> seen = new HashSet<>();
    private ClientWorld tickWorld;
    private final BooleanSupplier playersFrozen;
    private final BooleanSupplier targetFrozen;

    /**
     * @param playersFrozen whether Lag is currently freezing players
     * @param targetFrozen whether Lag's freeze also owns the hit target (BackTrack then only tracks it)
     */
    public BackTrackModule(ModSettings root, SettingsStore store, BooleanSupplier playersFrozen, BooleanSupplier targetFrozen) {
        this.root = root;
        this.store = store;
        this.playersFrozen = playersFrozen;
        this.targetFrozen = targetFrozen;
        instance = this;
    }

    private BackTrackSettings settings() {
        return root.backtrack;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.backtrack");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.backtrack.desc");
    }

    @Override
    public Category category() {
        return Category.COMBAT;
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        settings().enabled = enabled;
        store.save(root);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.BACKTRACK_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new BackTrackSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        tracker.update(client, settings().enabled, settings().latencyMs, Util.getMeasuringTimeMs(),
                playersFrozen.getAsBoolean(), targetFrozen.getAsBoolean());
        recordTicks(client);
    }

    private boolean ticksActive() {
        return settings().enabled && settings().ticks > 0;
    }

    /** Stores each nearby player's server-side hitbox for this tick. */
    private void recordTicks(MinecraftClient client) {
        ClientPlayerEntity self = client.player;
        if (client.world != tickWorld || !ticksActive() || self == null || client.world == null) {
            ticks.clear();
            tickWorld = client.world;
            return;
        }
        seen.clear();
        double rangeSq = TICK_RECORD_RANGE * TICK_RECORD_RANGE;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == self || p.isRemoved() || !p.isAlive() || p.isSpectator()) continue;
            Vec3d pos = p.getTrackedPosition().getPos();
            if (pos.squaredDistanceTo(self.getEntityPos()) > rangeSq) continue;
            // +1: the newest box is this tick's, the rest are the configured past ticks.
            ticks.record(p.getId(), p.getDimensions(p.getPose()).getBoxAt(pos), settings().ticks + 1);
            seen.add(p.getId());
        }
        ticks.retain(seen);
    }

    /**
     * Called from {@code MinecraftClient.doAttack} HEAD. When the crosshair hits no entity but passes
     * through a stored past-tick hitbox within reach (and in front of any block it hits), points the
     * crosshair at that player so vanilla's attack goes to it.
     */
    public static void retargetAttack(MinecraftClient client) {
        BackTrackModule module = instance;
        if (module == null || !module.ticksActive() || module.ticks.isEmpty()) return;
        ClientPlayerEntity self = client.player;
        HitResult current = client.crosshairTarget;
        if (self == null || client.world == null || self.isSpectator()) return;
        if (current != null && current.getType() == HitResult.Type.ENTITY) return;

        Vec3d eye = self.getCameraPosVec(1f);
        double reach = self.getEntityInteractionRange();
        if (current != null && current.getType() == HitResult.Type.BLOCK) {
            reach = Math.min(reach, current.getPos().distanceTo(eye));
        }
        Vec3d end = eye.add(self.getRotationVec(1f).multiply(reach));
        TickHistory.Hit hit = module.ticks.raycast(eye, end, false);
        if (hit == null) return;
        Entity target = client.world.getEntityById(hit.entityId());
        if (!(target instanceof PlayerEntity) || target.isRemoved() || !target.isAlive()) return;
        client.crosshairTarget = new EntityHitResult(target, hit.pos());
    }

    /** Outlines every stored past-tick hitbox. */
    public void renderTicks(WorldRenderContext context) {
        if (!ticksActive() || !settings().renderTicks || ticks.isEmpty() || context.consumers() == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
        int color = (TICK_OUTLINE_ALPHA << 24) | (settings().serverPosColor & 0xFFFFFF);
        ticks.forEach((id, b) -> VertexRendering.drawOutline(context.matrices(), lines,
                VoxelShapes.cuboid(0, 0, 0, b.getLengthX(), b.getLengthY(), b.getLengthZ()),
                b.minX - cam.x, b.minY - cam.y, b.minZ - cam.z, color, 1f));
    }

    public static Entity delayedTarget() {
        BackTrackModule module = instance;
        return module == null ? null : module.tracker.delayedTarget();
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    public ServerPosRenderer serverPosRenderer() {
        return new ServerPosRenderer(this::serverPosBox, () -> settings().serverPosColor);
    }

    private Box serverPosBox() {
        return settings().enabled && settings().renderServerPos ? tracker.serverBox() : null;
    }

    /** Called from {@code ClientPlayerInteractionManager.attackEntity} HEAD. */
    public static void onAttack(Entity target) {
        BackTrackModule module = instance;
        if (module != null && module.settings().enabled) module.tracker.onAttack(target, Util.getMeasuringTimeMs());
    }

    public static Text delayedTargetName() {
        BackTrackModule module = instance;
        if (module == null) return null;
        PlayerEntity t = module.tracker.delayedTarget();
        return t == null ? null : t.getName();
    }
}
