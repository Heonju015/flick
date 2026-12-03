package dev.bimbimbambam.client;

import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.ui.Ui;

/**
 * Menu / HUD colour themes. {@link #apply()} writes the palette into {@link Ui} and the category
 * colours; everything reads those at draw time, so switching is instant.
 */
public enum UiTheme {
    //            accent    accent2   panel     sidebar   surface   text      subtext   trackOff  onAccent  good      warn      combat    movement  render    misc
    BLUEBERRY(0x8FA8FF, 0xC6A2FF, 0x13151F, 0x0D0F17, 0xFFFFFF, 0xF1F3FB, 0x8E94AE, 0x2C3147, 0x10142A, 0x8FE3C1, 0xFF8FA3, 0xFF9EB8, 0xB9A2FF, 0x8FB8FF, 0x8FE3D0),
    MILKTEA  (0xE8B48A, 0xF2A7A0, 0x1D1916, 0x15120F, 0xFFFFFF, 0xF6EFE8, 0xA39588, 0x3A3029, 0x2A1C12, 0xB8D9A0, 0xF29B9B, 0xF2A7A0, 0xE8C28A, 0xA9C7A0, 0xC9B6E0),
    MINTCHOCO(0x7FE0C4, 0x7CC8F0, 0x131817, 0x0D1110, 0xFFFFFF, 0xEEF7F4, 0x88A39B, 0x2A3632, 0x0E2620, 0x7FE0C4, 0xFF9C9C, 0xFFA6B8, 0x9FD8F2, 0x7FE0C4, 0xD9C7A3),
    PEACH    (0xFFB38A, 0xFF9EB5, 0x1C1517, 0x140F11, 0xFFFFFF, 0xFBF1F2, 0xA8939A, 0x3A2C31, 0x2E1712, 0xA8E6C4, 0xFF8A9A, 0xFF9EB5, 0xFFC48A, 0xA6D8FF, 0xC9B3FF),
    LAVENDER (0xB8A4FF, 0xFFA6C9, 0x18161F, 0x110F17, 0xFFFFFF, 0xF5F2FB, 0x9A95B0, 0x34304A, 0x1E1630, 0x8FE3C1, 0xFF8FA3, 0xFFA6C9, 0xC4A8FF, 0x9CC9FF, 0xA8EBD6),
    CLOUD    (0x8A7CF0, 0xF08AB4, 0xF7F6FB, 0xEDEBF5, 0x000000, 0x2A2735, 0x7C7892, 0xDAD6E6, 0xFFFFFF, 0x3FB98C, 0xE0567A, 0xF08AB4, 0x9A88F2, 0x5FA3F0, 0x45C2A0);

    public final int accent, accent2, panel, sidebar, surface, text, subtext, trackOff, onAccent, good, warn;
    private final int[] categories;

    UiTheme(int accent, int accent2, int panel, int sidebar, int surface, int text, int subtext, int trackOff,
            int onAccent, int good, int warn, int combat, int movement, int render, int misc) {
        this.accent = accent;
        this.accent2 = accent2;
        this.panel = panel;
        this.sidebar = sidebar;
        this.surface = surface;
        this.text = text;
        this.subtext = subtext;
        this.trackOff = trackOff;
        this.onAccent = onAccent;
        this.good = good;
        this.warn = warn;
        this.categories = new int[] {combat, movement, render, misc};
    }

    public void apply() {
        Ui.ACCENT = accent;
        Ui.ACCENT_2 = accent2;
        Ui.PANEL = panel;
        Ui.SIDEBAR = sidebar;
        Ui.SURFACE = surface;
        Ui.TEXT = text;
        Ui.SUBTEXT = subtext;
        Ui.TRACK_OFF = trackOff;
        Ui.ON_ACCENT = onAccent;
        Ui.GOOD = good;
        Ui.WARN = warn;
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length && i < categories.length; i++) cats[i].color = categories[i];
    }
}
