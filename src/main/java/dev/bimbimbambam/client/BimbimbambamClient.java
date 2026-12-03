package dev.bimbimbambam.client;

import java.util.List;

import dev.bimbimbambam.client.module.AuraModule;
import dev.bimbimbambam.client.module.AutoMaceModule;
import dev.bimbimbambam.client.module.CrystalAuraModule;
import dev.bimbimbambam.client.module.HitSelectModule;
import dev.bimbimbambam.client.module.InventoryTotemModule;
import dev.bimbimbambam.client.module.JumpCirclesModule;
import dev.bimbimbambam.client.module.KeyStrokesModule;
import dev.bimbimbambam.client.module.NoSlowModule;
import dev.bimbimbambam.client.module.BackTrackModule;
import dev.bimbimbambam.client.module.CritModule;
import dev.bimbimbambam.client.module.KeepDistanceModule;
import dev.bimbimbambam.client.module.EspModule;
import dev.bimbimbambam.client.module.FlickModule;
import dev.bimbimbambam.client.module.KnockbackModule;
import dev.bimbimbambam.client.module.LagModule;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.PearlCatchModule;
import dev.bimbimbambam.client.module.PlayerFreezeModule;
import dev.bimbimbambam.client.module.PrinterModule;
import dev.bimbimbambam.client.module.SpearModule;
import dev.bimbimbambam.client.module.AnchorMacroModule;
import dev.bimbimbambam.client.module.AnimationModule;
import dev.bimbimbambam.client.module.ArrayListModule;
import dev.bimbimbambam.client.module.TargetAuraModule;
import dev.bimbimbambam.client.module.TargetHudModule;
import dev.bimbimbambam.client.hud.HudElements;
import dev.bimbimbambam.client.module.BlinkModule;
import dev.bimbimbambam.client.module.NoClipModule;
import dev.bimbimbambam.client.module.SafeAnchorModule;
import dev.bimbimbambam.client.module.ViewModelModule;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import dev.bimbimbambam.client.ui.ToggleToasts;
import dev.bimbimbambam.client.ui.UiFx;
import dev.bimbimbambam.client.ui.ProxyScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Keys are polled directly instead of registered as vanilla KeyBindings, so they
 * don't appear in Options > Controls. The menu key (P by default) opens
 * the click GUI, where every module and key is configured.
 */
public final class BimbimbambamClient implements ClientModInitializer {
    private final SettingsStore store = new SettingsStore();
    private final KeyEdge menuEdge = new KeyEdge();
    private ModSettings settings;
    private List<Module> modules;
    private KeyEdge[] toggleEdges;

    @Override
    public void onInitializeClient() {
        settings = store.load();
        settings.theme.apply(settings);
        ProxyManager.init(settings.proxy);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof MultiplayerScreen) addProxyButton(screen, width);
        });
        // New modules are registered here, in display order.
        EspModule esp = new EspModule(settings, store);
        LagModule lag = new LagModule(settings, store);
        BackTrackModule backTrack = new BackTrackModule(settings, store);
        SpearModule spear = new SpearModule(settings, store);
        PrinterModule printer = new PrinterModule(settings, store);
        AuraModule aura = new AuraModule(settings, store);
        KeyStrokesModule keyStrokes = new KeyStrokesModule(settings, store);
        JumpCirclesModule jumpCircles = new JumpCirclesModule(settings, store);
        SafeAnchorModule safeAnchor = new SafeAnchorModule(settings, store);
        BlinkModule blink = new BlinkModule(settings, store);
        TargetHudModule targetHud = new TargetHudModule(settings, store);
        TargetAuraModule targetAura = new TargetAuraModule(settings, store);
        ArrayListModule arrayList = new ArrayListModule(settings, store);
        dev.bimbimbambam.client.module.ScoreboardModule scoreboard = new dev.bimbimbambam.client.module.ScoreboardModule(settings, store);
        modules = List.of(new FlickModule(settings, store), spear, lag, backTrack,
                new KnockbackModule(settings, store), new AutoMaceModule(settings, store),
                new CritModule(settings, store), aura, new HitSelectModule(settings, store),
                new CrystalAuraModule(settings, store), new AnchorMacroModule(settings, store, safeAnchor), safeAnchor,
                new InventoryTotemModule(settings, store),
                new KeepDistanceModule(settings, store), blink, new NoClipModule(settings, store),
                new NoSlowModule(settings, store), new PearlCatchModule(settings, store), esp,
                new ViewModelModule(settings, store), new AnimationModule(settings, store), new PlayerFreezeModule(settings, store),
                keyStrokes, targetHud, targetAura, arrayList, scoreboard,
                new dev.bimbimbambam.client.module.CrosshairModule(settings, store),
                new dev.bimbimbambam.client.module.TitleSizeModule(settings, store), jumpCircles,
                new dev.bimbimbambam.client.module.HitSoundModule(settings, store), printer);
        toggleEdges = new KeyEdge[modules.size()];
        for (int i = 0; i < toggleEdges.length; i++) toggleEdges[i] = new KeyEdge();

        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(backTrack.realPosRenderer()::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(
                new ServerPosRenderer(lag::serverPosBox, () -> LagSettings.SERVER_POS_COLOR)::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ctx -> spear.onFrame(MinecraftClient.getInstance()));
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ctx -> printer.onFrame(MinecraftClient.getInstance()));
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ctx -> aura.onFrame(MinecraftClient.getInstance()));
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(jumpCircles::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(targetAura::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(
                new ServerPosRenderer(blink::startBox, () -> BlinkSettings.START_POS_COLOR)::render);
        HudElementRegistry.addLast(Identifier.of("bimbimbambam", "esp"), esp::renderHud);
        arrayList.setModules(modules);
        HudElements.register("keystrokes", keyStrokes);
        HudElements.register("targethud", targetHud);
        HudElements.register("arraylist", arrayList);
        HudElements.register("scoreboard", scoreboard);
        HudElementRegistry.addLast(Identifier.of("bimbimbambam", "toggles"), ToggleToasts::render);
        UiFx.settings = settings;
        ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (Module module : modules) module.onEndTick(client);
        });
    }

    private void onStartTick(MinecraftClient client) {
        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();

        // Modules tick first so an in-flight sequence advances before new presses are read.
        for (Module module : modules) module.onTick(client, inGame);

        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            KeySlot slot = module.toggleKey();
            boolean pressed = toggleEdges[i].update(slot != null && isDown(client, slot.get(settings)));
            if (inGame && pressed) toggle(client, module);
        }

        boolean menu = menuEdge.update(isDown(client, settings.menuKey));
        if (inGame && menu) {
            for (Module module : modules) module.cancel(client);
            client.setScreen(new ClickGuiScreen(modules, settings, store));
        }
    }

    /** Proxy button at the top right of the Multiplayer (server list) screen. */
    private void addProxyButton(net.minecraft.client.gui.screen.Screen screen, int width) {
        ProxySettings p = settings.proxy;
        Text label = Text.translatable(p.active() ? "bimbimbambam.gui.proxy.button_on" : "bimbimbambam.gui.proxy.button_off");
        ButtonWidget button = ButtonWidget.builder(label,
                        b -> MinecraftClient.getInstance().setScreen(new ProxyScreen(screen, settings, store)))
                .dimensions(width - 106, 6, 100, 20)
                .tooltip(Tooltip.of(p.active() ? Text.literal(p.type.name() + " " + p.host + ":" + p.port)
                        : Text.translatable("bimbimbambam.gui.proxy.button_tip")))
                .build();
        Screens.getButtons(screen).add(button);
    }

    private static void toggle(MinecraftClient client, Module module) {
        module.setEnabled(!module.isEnabled());
        UiFx.toggle(module.isEnabled());
        ToggleToasts.show(module);
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }
}
