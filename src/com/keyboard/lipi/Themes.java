package com.keyboard.lipi;

/** Keyboard + app colour themes. Pure data, unit-testable. */
public final class Themes {

    public static final int DEEP_GREEN = 0;
    public static final int GOOGLE_LIGHT = 1;
    public static final int GOOGLE_DARK = 2;
    public static final int BLUE_YELLOW = 3;
    public static final int SYSTEM = 4;

    public static final String[] NAMES = {
        "Deep Green Premium", "Light", "Dark",
        "Blue & Yellow Premium", "System"
    };

    public static final class Theme {
        public final int bg;          // keyboard background
        public final int keyBg;       // normal key
        public final int keyText;
        public final int specialBg;   // shift / delete / 123
        public final int specialText;
        public final int spaceBg;
        public final int spaceText;
        public final int accent;      // enter / selected
        public final int accentText;
        public final int toolbarText;
        public final int suggestionText;
        public final int panelBg;
        public final int panelText;
        public final boolean dark;

        Theme(int bg, int keyBg, int keyText, int specialBg, int specialText,
              int spaceBg, int spaceText, int accent, int accentText,
              int toolbarText, int suggestionText, int panelBg, int panelText,
              boolean dark) {
            this.bg = bg; this.keyBg = keyBg; this.keyText = keyText;
            this.specialBg = specialBg; this.specialText = specialText;
            this.spaceBg = spaceBg; this.spaceText = spaceText;
            this.accent = accent; this.accentText = accentText;
            this.toolbarText = toolbarText; this.suggestionText = suggestionText;
            this.panelBg = panelBg; this.panelText = panelText; this.dark = dark;
        }
    }

    private static final Theme DEEP_GREEN_THEME = new Theme(
        0xFF073B2A, 0xFFFFF7E6, 0xFF17352B, 0xFF0D5C40, 0xFFFFF7E6,
        0xFFF4C542, 0xFF17352B, 0xFFE23B3B, 0xFFFFFFFF,
        0xFFFFF7E6, 0xFFF4C542, 0xFF0A4A34, 0xFFFFF7E6, true);

    private static final Theme GOOGLE_LIGHT_THEME = new Theme(
        0xFFEEF1F6, 0xFFFFFFFF, 0xFF17202B, 0xFFDCE3EE, 0xFF17202B,
        0xFFFFFFFF, 0xFF5F6B7A, 0xFF1769D6, 0xFFFFFFFF,
        0xFF3C4656, 0xFF1769D6, 0xFFFFFFFF, 0xFF17202B, false);

    private static final Theme GOOGLE_DARK_THEME = new Theme(
        0xFF1F2126, 0xFF34373E, 0xFFF2F3F5, 0xFF26282E, 0xFFF2F3F5,
        0xFF34373E, 0xFFB9BEC9, 0xFF8AB4F8, 0xFF10233F,
        0xFFF2F3F5, 0xFF8AB4F8, 0xFF26282E, 0xFFF2F3F5, true);

    private static final Theme BLUE_YELLOW_THEME = new Theme(
        0xFF071A3A, 0xFF1393F6, 0xFFFFFFFF, 0xFF102D5E, 0xFFFFFFFF,
        0xFFFFFFFF, 0xFF071A3A, 0xFFFFD83D, 0xFF071A3A,
        0xFFFFFFFF, 0xFFFFD83D, 0xFF0B2450, 0xFFFFFFFF, true);

    /** Resolve a stored theme id; SYSTEM follows the phone dark mode. */
    public static Theme resolve(int themeId, boolean systemDark) {
        switch (themeId) {
            case GOOGLE_LIGHT: return GOOGLE_LIGHT_THEME;
            case GOOGLE_DARK: return GOOGLE_DARK_THEME;
            case BLUE_YELLOW: return BLUE_YELLOW_THEME;
            case SYSTEM: return systemDark ? GOOGLE_DARK_THEME : GOOGLE_LIGHT_THEME;
            case DEEP_GREEN:
            default: return DEEP_GREEN_THEME;
        }
    }

    /** Swatch colour used in the theme picker. */
    public static int swatch(int themeId) {
        switch (themeId) {
            case GOOGLE_LIGHT: return 0xFFFFFFFF;
            case GOOGLE_DARK: return 0xFF34373E;
            case BLUE_YELLOW: return 0xFF1393F6;
            case SYSTEM: return 0xFF9AA3B2;
            default: return 0xFF073B2A;
        }
    }

    /** Check-mark colour that contrasts with the swatch itself
     *  (white check on a white swatch was invisible in v1.0). */
    public static int swatchCheck(int themeId) {
        switch (themeId) {
            case GOOGLE_LIGHT: return 0xFF17202B;
            case SYSTEM: return 0xFF17202B;
            default: return 0xFFFFFFFF;
        }
    }

    /** Toolbox icon tint (v1.9.2): clean monochrome Gboard-style
     *  icons coloured to match each theme, replacing the old
     *  colourful emoji-style toolbox glyphs. toolbarText is
     *  contrast-checked against both the toolbar background and
     *  the active-tool highlight in every theme. */
    public static int toolboxTint(Theme t) {
        return t.toolbarText;
    }

    private Themes() {}
}
