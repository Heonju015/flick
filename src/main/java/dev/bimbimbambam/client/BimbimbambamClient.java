package dev.bimbimbambam.client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.HitParticles;
import dev.bimbimbambam.client.feature.HitSound;
import dev.bimbimbambam.client.feature.FeatureSettings.AnimationConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.HitSoundConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.JumpCirclesConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.TitleSizeConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.UiSoundsConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.ViewModelConfig;
import dev.bimbimbambam.client.hud.JumpCircles;
import dev.bimbimbambam.client.feature.FeatureSettings.ChatConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.ClockConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.CrosshairConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.LowFireConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.HitParticlesConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.TimeConfig;
import dev.bimbimbambam.client.hud.HudRenderer;
import dev.bimbimbambam.client.hud.TargetAura;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.feature.AutoSprintModule;
import dev.bimbimbambam.client.module.feature.ZoomModule;
import dev.bimbimbambam.client.module.hud.ArmorHud;
import dev.bimbimbambam.client.module.hud.ArrayListHud;
import dev.bimbimbambam.client.module.hud.CoordsHud;
import dev.bimbimbambam.client.module.hud.HudModule;
import dev.bimbimbambam.client.module.hud.KeystrokesHud;
import dev.bimbimbambam.client.module.hud.PotionsHud;
import dev.bimbimbambam.client.module.hud.TargetHud;
import dev.bimbimbambam.client.module.hud.TextHud;
import dev.bimbimbambam.client.module.hud.WatermarkHud;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import dev.bimbimbambam.client.ui.Ui;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

/**
 * Keys are polled directly instead of registered as vanilla KeyBindings, so they
 * don't appear in Options > Controls. The menu key (P by default) opens
 * the click GUI, where every module and key is configured.
 */
public final class BimbimbambamClient implements ClientModInitializer {
    private static final DateTimeFormatter CLOCK_24 = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter CLOCK_12 = DateTimeFormatter.ofPattern("h:mm a");

    /** Read by mixins; null only before {@link #onInitializeClient} runs. */
    private static ModSettings current;
    private static HudRenderer hud;

    private final SettingsStore store = new SettingsStore();
    private final KeyEdge menuEdge = new KeyEdge();
    private ModSettings settings;
    private List<Module> modules;
    private List<HudModule<?>> hudElements;

    private static JumpCircles jumpCircles;

    public static JumpCircles jumpCircles() {
        return jumpCircles;
    }

    public static HudRenderer hud() {
        return hud;
    }

    public static ModSettings settings() {
        return current;
    }

    @Override
    public void onInitializeClient() {
        settings = store.load();
        current = settings;
        Ui.applyTheme(settings.theme);

        hudElements = createHud();
        List<Module> list = new ArrayList<>();
        // Display order inside each tab follows this list.
        list.addAll(hudElements);
        list.add(new ConfigModule<>("notifications", Category.HUD, settings, store, s -> s.features.notifications));
        list.addAll(createVisual());
        list.add(new ZoomModule(settings, store));
        list.add(new ConfigModule<>("ui_sounds", Category.UTILITY, settings, store, s -> s.features.uiSounds,
                (UiSoundsConfig c) -> List.of(Option.integer("bimbimbambam.opt.volume", 0, 100, 10,
                        "bimbimbambam.opt.value.percent", () -> c.volume, v -> {
                            c.volume = v;
                            dev.bimbimbambam.client.feature.UiSounds.toggle(true);
                        }))));
        list.add(new AutoSprintModule(settings, store));
        list.add(new ConfigModule<>("chat_timestamps", Category.UTILITY, settings, store,
                s -> s.features.chatTimestamps, (ChatConfig c) -> List.of(
                        Option.bool("bimbimbambam.opt.24h", () -> c.twentyFourHour, v -> c.twentyFourHour = v),
                        Option.bool("bimbimbambam.opt.seconds", () -> c.seconds, v -> c.seconds = v))));
        modules = List.copyOf(list);

        hud = new HudRenderer(settings, hudElements);
        hud.register();
        ClientTickEvents.END_CLIENT_TICK.register(hud::tick);
        new TargetAura(settings).register();
        jumpCircles = new JumpCircles(settings);
        jumpCircles.register();

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient() && entity instanceof LivingEntity living) {
                ClientState.onAttack(living);
                HitParticles.onHit(settings, living);
                HitSound.onAttack(living);
            }
            return ActionResult.PASS;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientState.clearTarget());
        ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
    }

    private List<HudModule<?>> createHud() {
        List<HudModule<?>> hud = new ArrayList<>();
        hud.add(new WatermarkHud(settings, store));
        hud.add(new ArrayListHud(settings, store, () -> modules));
        hud.add(new TextHud<>("fps", "FPS", settings, store, s -> s.features.fps, "144",
                (client, c) -> String.valueOf(client.getCurrentFps())));
        hud.add(new TextHud<>("cps", "CPS", settings, store, s -> s.features.cps, "0 | 0", (client, c) -> {
            long now = net.minecraft.util.Util.getMeasuringTimeMs();
            return ClientState.LEFT_CPS.get(now) + " | " + ClientState.RIGHT_CPS.get(now);
        }));
        hud.add(new CoordsHud(settings, store));
        hud.add(new TextHud<>("ping", "PING", settings, store, s -> s.features.ping, "0ms", (client, c) -> {
            if (client.getNetworkHandler() == null) return null;
            PlayerListEntry e = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            return e == null ? "-" : e.getLatency() + "ms";
        }));
        hud.add(new TextHud<>("speed", "BPS", settings, store, s -> s.features.speed, "4.32", (client, c) -> {
            PlayerEntity p = client.player;
            double perTick = Math.hypot(p.getX() - p.lastX, p.getZ() - p.lastZ);
            return String.format("%.2f", perTick * 20);
        }));
        hud.add(new TextHud<>("clock", "", settings, store, s -> s.features.clock, "12:00",
                (client, c) -> LocalTime.now().format(c.twentyFourHour ? CLOCK_24 : CLOCK_12),
                (ClockConfig c) -> List.of(
                        Option.bool("bimbimbambam.opt.24h", () -> c.twentyFourHour, v -> c.twentyFourHour = v))));
        hud.add(new TextHud<>("server", "IP", settings, store, s -> s.features.server, "play.example.net",
                (client, c) -> {
                    ServerInfo info = client.getCurrentServerEntry();
                    if (info != null) return info.address;
                    return Text.translatable("bimbimbambam.hud.singleplayer").getString();
                }));
        hud.add(new KeystrokesHud(settings, store));
        hud.add(new ArmorHud(settings, store));
        hud.add(new PotionsHud(settings, store));
        hud.add(new TargetHud(settings, store));
        hud.add(new dev.bimbimbambam.client.module.hud.ScoreboardHud(settings, store));
        return hud;
    }

    private List<Module> createVisual() {
        return List.of(
                new ConfigModule<>("crosshair", Category.VISUAL, settings, store, s -> s.features.crosshair,
                        (CrosshairConfig c) -> List.of(
                                Option.choice("bimbimbambam.opt.style", CrosshairConfig.Style.values(),
                                        () -> c.style, v -> c.style = v),
                                Option.integer("bimbimbambam.opt.size", 1, 15, 1, "bimbimbambam.opt.value.px",
                                        () -> c.size, v -> c.size = v),
                                Option.integer("bimbimbambam.opt.gap", 0, 10, 1, "bimbimbambam.opt.value.px",
                                        () -> c.gap, v -> c.gap = v),
                                Option.integer("bimbimbambam.opt.thickness", 1, 4, 1, "bimbimbambam.opt.value.px",
                                        () -> c.thickness, v -> c.thickness = v),
                                Option.color("bimbimbambam.opt.color", () -> c.color, v -> c.color = v),
                                Option.bool("bimbimbambam.opt.outline", () -> c.outline, v -> c.outline = v),
                                Option.bool("bimbimbambam.opt.highlight_target", () -> c.highlightTarget,
                                        v -> c.highlightTarget = v))),
                new ConfigModule<>("target_aura", Category.VISUAL, settings, store, s -> s.features.targetAura,
                        (TargetAuraConfig c) -> List.of(
                                Option.choice("bimbimbambam.opt.style", TargetAuraConfig.Style.values(),
                                        () -> c.style, v -> c.style = v),
                                Option.integer("bimbimbambam.opt.speed", 25, 300, 25, "bimbimbambam.opt.value.percent",
                                        () -> c.speed, v -> c.speed = v),
                                Option.bool("bimbimbambam.opt.trail", () -> c.trail, v -> c.trail = v))),
                new ConfigModule<>("hit_particles", Category.VISUAL, settings, store, s -> s.features.hitParticles,
                        (HitParticlesConfig c) -> List.of(
                                Option.choice("bimbimbambam.opt.style", HitParticlesConfig.Style.values(),
                                        () -> c.style, v -> c.style = v),
                                Option.integer("bimbimbambam.opt.amount", 1, 40, 1, "bimbimbambam.opt.value.ticks",
                                        () -> c.amount, v -> c.amount = v),
                                Option.bool("bimbimbambam.opt.always_crit", () -> c.alwaysCrit,
                                        v -> c.alwaysCrit = v))),
                new ConfigModule<>("animations", Category.VISUAL, settings, store, s -> s.features.animations,
                        (AnimationConfig c) -> List.of(Option.choice("bimbimbambam.opt.style",
                                dev.bimbimbambam.client.feature.SwingAnimation.values(), () -> c.swing, v -> c.swing = v))),
                new ConfigModule<>("view_model", Category.VISUAL, settings, store, s -> s.features.viewModel,
                        (ViewModelConfig c) -> List.of(
                                Option.bool("bimbimbambam.opt.vm.edit_left", () -> c.editLeft, v -> c.editLeft = v),
                                Option.integer("bimbimbambam.opt.vm.x", -100, 100, 5, "bimbimbambam.opt.value.cm",
                                        () -> c.editing().offX, v -> c.editing().offX = v),
                                Option.integer("bimbimbambam.opt.vm.y", -100, 100, 5, "bimbimbambam.opt.value.cm",
                                        () -> c.editing().offY, v -> c.editing().offY = v),
                                Option.integer("bimbimbambam.opt.vm.z", -100, 100, 5, "bimbimbambam.opt.value.cm",
                                        () -> c.editing().offZ, v -> c.editing().offZ = v),
                                Option.integer("bimbimbambam.opt.vm.rot_x", -180, 180, 5, "bimbimbambam.opt.value.deg",
                                        () -> c.editing().rotX, v -> c.editing().rotX = v),
                                Option.integer("bimbimbambam.opt.vm.rot_y", -180, 180, 5, "bimbimbambam.opt.value.deg",
                                        () -> c.editing().rotY, v -> c.editing().rotY = v),
                                Option.integer("bimbimbambam.opt.vm.rot_z", -180, 180, 5, "bimbimbambam.opt.value.deg",
                                        () -> c.editing().rotZ, v -> c.editing().rotZ = v),
                                Option.integer("bimbimbambam.opt.size", 50, 200, 5, "bimbimbambam.opt.value.percent",
                                        () -> c.editing().scale, v -> c.editing().scale = v),
                                Option.bool("bimbimbambam.opt.vm.swing", () -> c.swing, v -> c.swing = v),
                                Option.integer("bimbimbambam.opt.vm.swing_ticks", 1, 12, 1, "bimbimbambam.opt.value.ticks",
                                        () -> c.swingTicks, v -> c.swingTicks = v))),
                new ConfigModule<>("hit_sound", Category.VISUAL, settings, store, s -> s.features.hitSound,
                        (HitSoundConfig c) -> List.of(
                                Option.choice("bimbimbambam.opt.sound", HitSoundConfig.Sound.values(), () -> c.sound, v -> {
                                    c.sound = v;
                                    HitSound.preview();
                                }),
                                Option.integer("bimbimbambam.opt.volume", 0, 100, 5, "bimbimbambam.opt.value.percent",
                                        () -> c.volume, v -> c.volume = v),
                                Option.choice("bimbimbambam.opt.timing", HitSoundConfig.Timing.values(),
                                        () -> c.timing, v -> c.timing = v),
                                Option.bool("bimbimbambam.opt.combo", () -> c.combo, v -> c.combo = v),
                                Option.bool("bimbimbambam.opt.players_only", () -> c.playersOnly,
                                        v -> c.playersOnly = v))),
                new ConfigModule<>("jump_circles", Category.VISUAL, settings, store, s -> s.features.jumpCircles,
                        (JumpCirclesConfig c) -> List.of(
                                Option.integer("bimbimbambam.opt.radius", 30, 300, 10, "bimbimbambam.opt.value.cm",
                                        () -> c.radius, v -> c.radius = v),
                                Option.integer("bimbimbambam.opt.lifetime", 200, 3000, 100, "bimbimbambam.opt.value.ms",
                                        () -> c.lifetimeMs, v -> c.lifetimeMs = v),
                                Option.choice("bimbimbambam.opt.color", JumpCirclesConfig.Color.values(),
                                        () -> c.color, v -> c.color = v),
                                Option.bool("bimbimbambam.opt.others", () -> c.others, v -> c.others = v))),
                new ConfigModule<>("title_size", Category.VISUAL, settings, store, s -> s.features.titleSize,
                        (TitleSizeConfig c) -> List.of(
                                Option.integer("bimbimbambam.opt.size", 20, 150, 5, "bimbimbambam.opt.value.percent",
                                        () -> c.scale, v -> c.scale = v),
                                Option.integer("bimbimbambam.opt.offset_y", -120, 120, 5, "bimbimbambam.opt.value.px",
                                        () -> c.offsetY, v -> c.offsetY = v))),
                new ConfigModule<>("fullbright", Category.VISUAL, settings, store, s -> s.features.fullbright),
                new ConfigModule<>("no_hurt_cam", Category.VISUAL, settings, store, s -> s.features.noHurtCam),
                new ConfigModule<>("low_fire", Category.VISUAL, settings, store, s -> s.features.lowFire,
                        (LowFireConfig c) -> List.of(Option.integer("bimbimbambam.opt.lower", 0, 60, 5,
                                "bimbimbambam.opt.value.percent", () -> c.lower, v -> c.lower = v))),
                new ConfigModule<>("clear_weather", Category.VISUAL, settings, store, s -> s.features.clearWeather),
                new ConfigModule<>("time_changer", Category.VISUAL, settings, store, s -> s.features.timeChanger,
                        (TimeConfig c) -> List.of(Option.integer("bimbimbambam.opt.time", 0, 23000, 1000,
                                "bimbimbambam.opt.value.ticks", () -> c.time, v -> c.time = v))));
    }

    private void onStartTick(MinecraftClient client) {
        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();

        // Modules tick first so an in-flight sequence advances before new presses are read.
        for (Module module : modules) module.onTick(client, inGame);

        boolean menu = menuEdge.update(isDown(client, settings.menuKey));
        if (inGame && menu) {
            for (Module module : modules) module.cancel(client);
            dev.bimbimbambam.client.feature.UiSounds.open();
            client.setScreen(new ClickGuiScreen(modules, hudElements, settings, store));
        }
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }
}
