package dev.bimbimbambam.client.ui;

import java.util.concurrent.CompletableFuture;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ProxyManager;
import dev.bimbimbambam.client.ProxySettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/**
 * Proxy settings, opened from the button at the top right of the Multiplayer screen. Changes apply to the
 * next connection or server-list ping once saved; Cancel / Esc discards them.
 */
public final class ProxyScreen extends Screen {
    private static final int FIELD_W = 200;
    private static final int PORT_W = 56;
    private static final int GAP = 4;
    private static final int LABEL_COLOR = 0xFFA0A0A0;
    private static final int OK_COLOR = 0xFF55FF55;
    private static final int ERROR_COLOR = 0xFFFF5555;

    private final Screen parent;
    private final ModSettings root;
    private final SettingsStore store;

    // Edited copy; written back on Save.
    private boolean enabled;
    private ProxySettings.Type type;

    private TextFieldWidget hostField, portField, userField, passField;
    private ButtonWidget enabledButton, typeButton, testButton;
    private Text status = Text.empty();
    private int statusColor = LABEL_COLOR;
    private CompletableFuture<String> test;

    public ProxyScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.proxy.title"));
        this.parent = parent;
        this.root = root;
        this.store = store;
        this.enabled = root.proxy.enabled;
        this.type = root.proxy.type;
    }

    private int left() {
        return (width - (FIELD_W + GAP + PORT_W)) / 2;
    }

    @Override
    protected void init() {
        ProxySettings s = root.proxy;
        int x = left();
        int full = FIELD_W + GAP + PORT_W;
        int y = height / 2 - 78;

        enabledButton = addDrawableChild(ButtonWidget.builder(enabledLabel(), b -> {
            enabled = !enabled;
            b.setMessage(enabledLabel());
        }).dimensions(x, y, (full - GAP) / 2, 20).build());
        typeButton = addDrawableChild(ButtonWidget.builder(typeLabel(), b -> {
            type = type.next();
            b.setMessage(typeLabel());
        }).dimensions(x + (full + GAP) / 2, y, (full - GAP) / 2, 20).build());
        y += 36;

        // Re-init (resize) keeps what was typed.
        String host = hostField != null ? hostField.getText() : s.host;
        String port = portField != null ? portField.getText() : Integer.toString(s.port);
        String user = userField != null ? userField.getText() : s.username;
        String pass = passField != null ? passField.getText() : s.password;

        hostField = addDrawableChild(new TextFieldWidget(textRenderer, x, y, FIELD_W, 20, Text.translatable("bimbimbambam.gui.proxy.host")));
        hostField.setMaxLength(253);
        hostField.setText(host);
        hostField.setPlaceholder(Text.literal("127.0.0.1"));
        portField = addDrawableChild(new TextFieldWidget(textRenderer, x + FIELD_W + GAP, y, PORT_W, 20, Text.translatable("bimbimbambam.gui.proxy.port")));
        portField.setMaxLength(5);
        portField.setTextPredicate(t -> t.chars().allMatch(Character::isDigit));
        portField.setText(port);
        y += 36;

        userField = addDrawableChild(new TextFieldWidget(textRenderer, x, y, full, 20, Text.translatable("bimbimbambam.gui.proxy.username")));
        userField.setMaxLength(255);
        userField.setText(user);
        y += 36;

        passField = addDrawableChild(new TextFieldWidget(textRenderer, x, y, full, 20, Text.translatable("bimbimbambam.gui.proxy.password")));
        passField.setMaxLength(255);
        passField.addFormatter((text, start) -> OrderedText.styledForwardsVisitedString("*".repeat(text.length()), Style.EMPTY));
        passField.setText(pass);
        y += 40;

        int third = (full - 2 * GAP) / 3;
        testButton = addDrawableChild(ButtonWidget.builder(Text.translatable("bimbimbambam.gui.proxy.test"), b -> startTest())
                .dimensions(x, y, third, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("bimbimbambam.gui.proxy.save"), b -> save())
                .dimensions(x + third + GAP, y, third, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.cancel"), b -> close())
                .dimensions(x + 2 * (third + GAP), y, third, 20).build());
        setInitialFocus(hostField);
    }

    private Text enabledLabel() {
        return Text.translatable(enabled ? "bimbimbambam.gui.proxy.on" : "bimbimbambam.gui.proxy.off");
    }

    private Text typeLabel() {
        return Text.translatable("bimbimbambam.gui.proxy.type", type.name());
    }

    private void save() {
        String host = hostField.getText().trim();
        int port = ProxySettings.parsePort(portField.getText());
        if (enabled && host.isEmpty()) {
            setStatus(Text.translatable("bimbimbambam.gui.proxy.err_host"), ERROR_COLOR);
            return;
        }
        if (enabled && port < 0) {
            setStatus(Text.translatable("bimbimbambam.gui.proxy.err_port"), ERROR_COLOR);
            return;
        }
        ProxySettings s = root.proxy;
        s.enabled = enabled;
        s.type = type;
        s.host = host;
        if (port > 0) s.port = port;
        s.username = userField.getText();
        s.password = passField.getText();
        store.save(root);
        close();
    }

    /** Plain TCP reach test to the proxy itself; it does not prove the handshake or the credentials. */
    private void startTest() {
        String host = hostField.getText().trim();
        int port = ProxySettings.parsePort(portField.getText());
        if (host.isEmpty() || port < 0) {
            setStatus(Text.translatable(host.isEmpty() ? "bimbimbambam.gui.proxy.err_host" : "bimbimbambam.gui.proxy.err_port"), ERROR_COLOR);
            return;
        }
        testButton.active = false;
        setStatus(Text.translatable("bimbimbambam.gui.proxy.testing"), LABEL_COLOR);
        test = CompletableFuture.supplyAsync(() -> ProxyManager.testReachable(host, port));
    }

    @Override
    public void tick() {
        super.tick();
        if (test != null && test.isDone()) {
            String error = test.getNow("?");
            test = null;
            testButton.active = true;
            if (error == null) setStatus(Text.translatable("bimbimbambam.gui.proxy.reachable"), OK_COLOR);
            else setStatus(Text.translatable("bimbimbambam.gui.proxy.unreachable", error), ERROR_COLOR);
        }
    }

    private void setStatus(Text text, int color) {
        status = text;
        statusColor = color;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int x = left();
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 100, 0xFFFFFFFF);
        ctx.drawTextWithShadow(textRenderer, Text.translatable("bimbimbambam.gui.proxy.host"), x, hostField.getY() - 11, LABEL_COLOR);
        ctx.drawTextWithShadow(textRenderer, Text.translatable("bimbimbambam.gui.proxy.port"), portField.getX(), portField.getY() - 11, LABEL_COLOR);
        ctx.drawTextWithShadow(textRenderer, Text.translatable("bimbimbambam.gui.proxy.username"), x, userField.getY() - 11, LABEL_COLOR);
        ctx.drawTextWithShadow(textRenderer, Text.translatable("bimbimbambam.gui.proxy.password"), x, passField.getY() - 11, LABEL_COLOR);
        ctx.drawCenteredTextWithShadow(textRenderer, status, width / 2, testButton.getY() + 28, statusColor);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }
}
