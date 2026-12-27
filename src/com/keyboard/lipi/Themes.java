package com.keyboard.lipi;

/** Keyboard + app colour themes. Pure data, unit-testable. */
public final class Themes {

    public static final int DEEP_GREEN = 0;
    public static final int GOOGLE_LIGHT = 1;
    public static final int GOOGLE_DARK = 2;
    public static final int BLUE_YELLOW = 3;
    public static final int SYSTEM = 4;
    // v1.1.0 colour themes beside Deep Green Premium (ids 0-4
    // unchanged so a saved theme choice is preserved).
    public static final int DYNAMIC = 5;
    public static final int SUNSET = 6;
    public static final int RED = 7;
    public static final int GREEN = 8;
    public static final int TEAL = 9;
    public static final int BLUE = 10;
    public static final int CYAN = 11;
    public static final int PURPLE = 12;
    public static final int PINK = 13;
    public static final int ORANGE = 14;
    public static final int SLATE_DARK = 15;
    public static final int OCEAN_DARK = 16;

    public static final String[] NAMES = {
        "Deep Green Premium", "Light", "Dark",
        "Blue & Yellow Premium", "System", "Dynamic Color",
        "Sunset Premium", "Red Premium", "Green Premium",
        "Teal Premium", "Blue Premium", "Cyan Premium",
        "Purple Premium", "Pink Premium", "Orange Premium",
        "Slate Dark", "Ocean Dark"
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


    private static Theme colour(int bg,int key,int keyText,int special,
            int space,int spaceText,int accent,int accentText,
            int toolbar,int suggestion,int panel,boolean dark){
        return new Theme(bg,key,keyText,special,toolbar,space,spaceText,
            accent,accentText,toolbar,suggestion,panel,toolbar,dark);
    }
    private static final Theme DYNAMIC_LIGHT = colour(
        0xFFF3EFFF,0xFFFFFFFF,0xFF241B3A,0xFFDDD2F7,0xFFFFFFFF,0xFF5B4A86,
        0xFF6C3CE9,0xFFFFFFFF,0xFF35245E,0xFF5B21B6,0xFFFFFFFF,false);
    private static final Theme DYNAMIC_DARK = colour(
        0xFF211A33,0xFF372C52,0xFFF4EFFF,0xFF2B2142,0xFF372C52,0xFFCDBFF5,
        0xFFC4B5FD,0xFF241B3A,0xFFF4EFFF,0xFFC4B5FD,0xFF2B2142,true);
    private static final Theme SUNSET_THEME = colour(
        0xFFFFE8D6,0xFFFFFFFF,0xFF3A2415,0xFFF6C89F,0xFFFFFFFF,0xFF8A5A33,
        0xFFD9480F,0xFFFFFFFF,0xFF5C3317,0xFFC2410C,0xFFFFFFFF,false);
    private static final Theme RED_THEME = colour(
        0xFF8F1D22,0xFFFFF1F1,0xFF4A0E12,0xFF6E1419,0xFFFFD166,0xFF4A0E12,
        0xFFB71C1C,0xFFFFFFFF,0xFFFFF1F1,0xFFFFD166,0xFF7A181E,true);
    private static final Theme GREEN_THEME = colour(
        0xFF2E7D32,0xFFFFFFFF,0xFF12351A,0xFF1B5E20,0xFFFFF9C4,0xFF12351A,
        0xFF1B5E20,0xFFFFFFFF,0xFFFFFFFF,0xFFFFF176,0xFF256B2A,true);
    private static final Theme TEAL_THEME = colour(
        0xFF00695C,0xFFFFFFFF,0xFF06332E,0xFF004D40,0xFFE0F2F1,0xFF06332E,
        0xFF004D40,0xFFFFFFFF,0xFFFFFFFF,0xFFFFF176,0xFF00594E,true);
    private static final Theme BLUE_THEME = colour(
        0xFF1565C0,0xFFFFFFFF,0xFF0B2A4A,0xFF0D47A1,0xFFE3F2FD,0xFF0B2A4A,
        0xFF0D47A1,0xFFFFFFFF,0xFFFFFFFF,0xFFFFF176,0xFF1256A3,true);
    private static final Theme CYAN_THEME = colour(
        0xFFB2EBF2,0xFFFFFFFF,0xFF06333B,0xFF80DEEA,0xFFFFFFFF,0xFF336B73,
        0xFF00838F,0xFFFFFFFF,0xFF06333B,0xFF006978,0xFFFFFFFF,false);
    private static final Theme PURPLE_THEME = colour(
        0xFF4A148C,0xFFF3E5F5,0xFF2A0A4A,0xFF38006B,0xFFFFD54F,0xFF2A0A4A,
        0xFF6A1B9A,0xFFFFFFFF,0xFFFFFFFF,0xFFFFE082,0xFF3D1073,true);
    private static final Theme PINK_THEME = colour(
        0xFFFCE4EC,0xFFFFFFFF,0xFF4A1225,0xFFF8BBD0,0xFFFFFFFF,0xFF8E3A5B,
        0xFFC2185B,0xFFFFFFFF,0xFF5C1730,0xFFAD1457,0xFFFFFFFF,false);
    private static final Theme ORANGE_THEME = colour(
        0xFFD65F00,0xFFFFFFFF,0xFF3E2723,0xFFA64A00,0xFFFFF3E0,0xFF3E2723,
        0xFF263238,0xFFFFFFFF,0xFFFFFFFF,0xFFFFF3E0,0xFFD65F00,true);
    private static final Theme SLATE_THEME = colour(
        0xFF263238,0xFF37474F,0xFFFFFFFF,0xFF1C262B,0xFF37474F,0xFFCFD8DC,
        0xFF80CBC4,0xFF10201D,0xFFFFFFFF,0xFF80CBC4,0xFF1E2A30,true);
    private static final Theme OCEAN_THEME = colour(
        0xFF062A3A,0xFF0E4258,0xFFFFFFFF,0xFF04202E,0xFF0E4258,0xFFB2DFDB,
        0xFFFFD83D,0xFF062A3A,0xFFFFFFFF,0xFFFFF176,0xFF08344A,true);

    /** Resolve a stored theme id; SYSTEM follows the phone dark mode. */
    public static Theme resolve(int themeId, boolean systemDark) {
        switch (themeId) {
            case GOOGLE_LIGHT: return GOOGLE_LIGHT_THEME;
            case GOOGLE_DARK: return GOOGLE_DARK_THEME;
            case BLUE_YELLOW: return BLUE_YELLOW_THEME;
            case SYSTEM: return systemDark ? GOOGLE_DARK_THEME : GOOGLE_LIGHT_THEME;
            case DYNAMIC: return systemDark ? DYNAMIC_DARK : DYNAMIC_LIGHT;
            case SUNSET: return SUNSET_THEME;
            case RED: return RED_THEME;
            case GREEN: return GREEN_THEME;
            case TEAL: return TEAL_THEME;
            case BLUE: return BLUE_THEME;
            case CYAN: return CYAN_THEME;
            case PURPLE: return PURPLE_THEME;
            case PINK: return PINK_THEME;
            case ORANGE: return ORANGE_THEME;
            case SLATE_DARK: return SLATE_THEME;
            case OCEAN_DARK: return OCEAN_THEME;
            case DEEP_GREEN:
            default: return DEEP_GREEN_THEME;
        }
    }

    /** Swatch colour used in the theme picker. */
    public static int swatch(int themeId) {
        return swatch(themeId, false);
    }

    /** Swatch colour respecting phone dark mode for SYSTEM / DYNAMIC. */
    public static int swatch(int themeId, boolean systemDark) {
        if (themeId == SYSTEM) return systemDark ? 0xFF434956 : 0xFF9AA3B2;
        return resolve(themeId, systemDark).bg;
    }

    /** Check-mark colour that contrasts with the swatch itself
     *  (white check on a white swatch was invisible in v1.0). */
    public static int swatchCheck(int themeId) {
        return swatchCheck(themeId, false);
    }

    /** Contrast-checked tick colour respecting phone dark mode. */
    public static int swatchCheck(int themeId, boolean systemDark) {
        if (themeId == SYSTEM) return systemDark ? 0xFFFFFFFF : 0xFF17202B;
        if (themeId == DYNAMIC) return systemDark ? 0xFFFFFFFF : 0xFF17202B;
        switch (themeId) {
            case GOOGLE_LIGHT:
            case SUNSET: case CYAN: case PINK:
                return 0xFF17202B;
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
