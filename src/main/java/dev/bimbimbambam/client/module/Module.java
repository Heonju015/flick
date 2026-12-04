package dev.bimbimbambam.client.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * A feature listed in the click GUI. Left-click toggles {@link #setEnabled},
 * right-click opens {@link #createSettingsScreen}.
 */
public interface Module {
    Text name();

    Text description();

    /** Click-GUI tab. Flick and Spear predate tabs and stay under COMBAT. */
    default Category category() {
        return Category.COMBAT;
    }

    boolean isEnabled();

    /** Called from the GUI; implementations persist the change themselves. */
    void setEnabled(boolean enabled);

    /** @param parent the screen to return to on Back / ESC */
    Screen createSettingsScreen(Screen parent);

    /**
     * Runs every client tick, menu open or not.
     * @param inGame true when a world is loaded, no screen is open and the window has focus
     */
    void onTick(MinecraftClient client, boolean inGame);

    /** Abort anything in flight; called when the GUI opens. */
    void cancel(MinecraftClient client);
}
