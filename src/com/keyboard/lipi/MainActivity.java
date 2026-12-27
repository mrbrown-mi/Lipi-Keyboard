package com.keyboard.lipi;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Map;

/**
 * Lipi Keyboard app page (Gboard-style grouped cards).
 *
 * First open / not set up: setup asking Step 1 Enable, Step 2
 * Select. After setup: "Lipi settings" grouped-card list —
 * Languages, Preferences, Theme, Corrections &amp; suggestions,
 * Emojis, Clipboard, Dictionary, About &amp; Licenses.
 * No rows for features Lipi does not have (no Glide, no GIFs).
 * The Try-it field lives at the top of Languages.
 */
public class MainActivity extends Activity {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_LANGUAGES = 1;
    private static final int PAGE_PREFERENCES = 2;
    private static final int PAGE_THEME = 3;
    private static final int PAGE_CORRECTIONS = 4;
    private static final int PAGE_EMOJI = 6;
    private static final int PAGE_CLIPBOARD = 7;
    private static final int PAGE_DICTIONARY = 8;
    private static final int PAGE_ABOUT = 9;

    private Prefs prefs;
    private Themes.Theme theme;
    private ScrollView scroll;
    private LinearLayout content;
    private int page = PAGE_HOME;
    private boolean setupBypassed = false;
    private String savedTryText = "";
    private EditText activeTryField = null;
    private int insetLeft = 0;
    private int insetTop = 0;
    private int insetRight = 0;
    private int insetBottom = 0;
    private Object backCallback = null;
    private boolean backCallbackRegistered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        applyContentPadding();
        scroll.addView(content);
        // targetSdk 36 enforces edge-to-edge on Android 15/16: keep
        // content clear of status bars, cutouts, and nav bars.
        scroll.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    insetLeft = bars.left;
                    insetTop = bars.top;
                    insetRight = bars.right;
                    insetBottom = bars.bottom;
                } else {
                    insetLeft = insets.getSystemWindowInsetLeft();
                    insetTop = insets.getSystemWindowInsetTop();
                    insetRight = insets.getSystemWindowInsetRight();
                    insetBottom = insets.getSystemWindowInsetBottom();
                }
                applyContentPadding();
                return insets;
            }
        });
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = new android.window.OnBackInvokedCallback() {
                @Override public void onBackInvoked() {
                    handleBack();
                }
            };
        }
        build();
    }

    private void applyContentPadding() {
        if (content == null) return;
        content.setPadding(
            insetLeft + dp(16),
            insetTop + dp(16),
            insetRight + dp(16),
            insetBottom + dp(32));
    }

    /** Register predictive-back callback only while on a sub-page so
     *  the system home back animation works normally on PAGE_HOME. */
    private void syncBackCallback() {
        if (Build.VERSION.SDK_INT < 33 || backCallback == null) return;
        android.window.OnBackInvokedCallback cb =
            (android.window.OnBackInvokedCallback) backCallback;
        boolean shouldIntercept = page != PAGE_HOME;
        if (shouldIntercept && !backCallbackRegistered) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            backCallbackRegistered = true;
        } else if (!shouldIntercept && backCallbackRegistered) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cb);
            backCallbackRegistered = false;
        }
    }

    private void handleBack() {
        if (page != PAGE_HOME) {
            navigateTo(PAGE_HOME);
        } else {
            finish();
        }
    }

    private void navigateTo(int target) {
        captureTryText();
        page = target;
        if (scroll != null) scroll.scrollTo(0, 0);
        build();
    }

    private void captureTryText() {
        if (activeTryField != null && activeTryField.getText() != null) {
            savedTryText = activeTryField.getText().toString();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        build(); // refresh enabled / selected state
    }

    @Override
    public void onBackPressed() {
        // Pre-predictive-back devices (API < 33).
        handleBack();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private Drawable ripple(Drawable base, float radiusDp) {
        int rippleColor = withAlpha(theme.dark ? 0xFFFFFFFF : 0xFF000000, 0x22);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor),
            base, rounded(0xFFFFFFFF, radiusDp));
    }

    private GradientDrawable swatchDrawable(int color, float radiusDp, boolean selected) {
        GradientDrawable d = rounded(color, radiusDp);
        d.setStroke(dp(selected ? 2.5f : 1.2f),
            selected ? theme.accent : withAlpha(theme.panelText, 0x55));
        return d;
    }

    private boolean systemDark() {
        int night = getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    @SuppressWarnings("deprecation")
    private void applySystemBars() {
        Window w = getWindow();
        if (w == null) return;
        w.setStatusBarColor(theme.bg);
        w.setNavigationBarColor(theme.bg);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = w.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(theme.dark ? 0 : mask, mask);
            }
        } else {
            int flags = w.getDecorView().getSystemUiVisibility();
            if (theme.dark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    private boolean isEnabled() {
        InputMethodManager imm =
            (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm == null) return false;
        List<InputMethodInfo> list = imm.getEnabledInputMethodList();
        for (InputMethodInfo info : list) {
            if (info.getPackageName().equals(getPackageName())) return true;
        }
        return false;
    }

    private boolean isSelected() {
        String current = Settings.Secure.getString(
            getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return current != null && current.startsWith(getPackageName() + "/");
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private void add(View v, int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMargin);
        content.addView(v, lp);
    }

    private TextView button(String label, boolean primary,
            View.OnClickListener listener) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(15.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(16), dp(14), dp(16), dp(14));
        btn.setTextColor(primary ? theme.accentText : theme.specialText);
        btn.setBackground(ripple(
            rounded(primary ? theme.accent : theme.specialBg, 16), 16));
        btn.setOnClickListener(listener);
        return btn;
    }

    // ---------------------------------------------------------------
    // Gboard-style grouped cards
    // ---------------------------------------------------------------

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = rounded(theme.panelBg, 20);
        bg.setStroke(Math.max(1, dp(0.75f)), withAlpha(theme.panelText, 0x18));
        g.setBackground(bg);
        g.setPadding(dp(4), dp(4), dp(4), dp(4));
        return g;
    }

    private void divider(LinearLayout g) {
        View d = new View(this);
        d.setBackgroundColor(withAlpha(theme.panelText, 0x1A));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(66);
        lp.rightMargin = dp(14);
        g.addView(d, lp);
    }

    private View iconBadge(int iconRes, String glyph) {
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(rounded(withAlpha(theme.specialBg, theme.dark ? 0xD0 : 0x99), 12));
        if (iconRes != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(iconRes);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            iv.setImageTintList(ColorStateList.valueOf(theme.panelText));
            int p = dp(8);
            iv.setPadding(p, p, p, p);
            badge.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            TextView ic = text(glyph, 16, theme.panelText, true);
            ic.setGravity(Gravity.CENTER);
            badge.addView(ic, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return badge;
    }

    private View cardRow(String icon, String title, String subtitle,
            View.OnClickListener listener) {
        return cardRow(0, icon, title, subtitle, false, listener);
    }

    private View cardRowNav(int iconRes, String glyph, String title,
            String subtitle, View.OnClickListener listener) {
        return cardRow(iconRes, glyph, title, subtitle, true, listener);
    }

    private View cardRow(int iconRes, String icon, String title, String subtitle,
            boolean showChevron, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(13), dp(14), dp(13));
        if (listener != null) {
            row.setBackground(ripple(rounded(0x00000000, 16), 16));
            row.setOnClickListener(listener);
        }
        if (iconRes != 0 || (icon != null && !icon.isEmpty())) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(40), dp(40));
            blp.rightMargin = dp(14);
            row.addView(iconBadge(iconRes, icon == null ? "" : icon), blp);
        } else if (icon != null) {
            // Keep alignment slot for unselected language rows
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(40), dp(40));
            slp.rightMargin = dp(14);
            row.addView(new View(this), slp);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16.5f, theme.panelText, false));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 13, withAlpha(theme.panelText, 0xB0), false);
            sub.setPadding(0, dp(2), 0, 0);
            texts.addView(sub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (showChevron) {
            TextView chev = text("\u203A", 22, withAlpha(theme.panelText, 0x80), false);
            chev.setPadding(dp(8), 0, 0, 0);
            row.addView(chev);
        }
        return row;
    }

    /** Crisp custom pill switch (track + thumb) instead of plain text ON/OFF. */
    private View pillSwitch(boolean checked) {
        FrameLayout track = new FrameLayout(this);
        track.setBackground(rounded(
            checked ? theme.accent : withAlpha(theme.panelText, 0x2E), 16));
        View thumb = new View(this);
        thumb.setBackground(rounded(
            checked ? theme.accentText : (theme.dark ? 0xFFE6E6E6 : 0xFFFFFFFF), 12));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(dp(20), dp(20));
        tlp.gravity = Gravity.CENTER_VERTICAL | (checked ? Gravity.END : Gravity.START);
        tlp.setMargins(dp(4), 0, dp(4), 0);
        track.addView(thumb, tlp);
        track.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(28)));
        return track;
    }

    private View toggleRow(String title, String subtitle, boolean value,
            final Runnable toggle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setBackground(ripple(rounded(0x00000000, 16), 16));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, theme.panelText, false));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 13, withAlpha(theme.panelText, 0xB0), false);
            sub.setPadding(0, dp(2), dp(8), 0);
            texts.addView(sub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(pillSwitch(value));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggle.run();
                build();
            }
        });
        return row;
    }

    private View segmentedRow(String title, String[] options, int selected,
            final IntConsumer onSelect) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(12), dp(16), dp(14));
        wrap.addView(text(title, 16, theme.panelText, false));
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(rounded(withAlpha(theme.specialBg, theme.dark ? 0xBB : 0xCC), 12));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean active = i == selected;
            TextView btn = text(options[i], 13.5f,
                active ? theme.accentText : theme.panelText, active);
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(dp(8), dp(8), dp(8), dp(8));
            btn.setBackground(active
                ? rounded(theme.accent, 10)
                : ripple(rounded(0x00000000, 10), 10));
            btn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    onSelect.accept(idx);
                    build();
                }
            });
            seg.addView(btn, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        wrap.addView(seg, slp);
        return wrap;
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private void header(String title, boolean back) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (back) {
            TextView arrow = text("\u2190", 20, theme.panelText, true);
            arrow.setGravity(Gravity.CENTER);
            arrow.setBackground(ripple(rounded(theme.panelBg, 22), 22));
            arrow.setContentDescription("Back");
            arrow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    navigateTo(PAGE_HOME);
                }
            });
            row.addView(arrow, new LinearLayout.LayoutParams(dp(44), dp(44)));
            View spacer = new View(this);
            row.addView(spacer, new LinearLayout.LayoutParams(dp(12), 1));
        }
        row.addView(text(title, 25, theme.panelText, true));
        add(row, 4);
    }

    private EditText tryField() {
        EditText test = new EditText(this);
        test.setHint("Try it here · এখানে লিখুন");
        test.setTextSize(16.5f);
        test.setTextColor(theme.keyText);
        test.setHintTextColor(withAlpha(theme.keyText, 0x88));
        GradientDrawable bg = rounded(theme.keyBg, 16);
        bg.setStroke(dp(1), withAlpha(theme.panelText, 0x26));
        test.setBackground(bg);
        test.setPadding(dp(14), dp(14), dp(14), dp(14));
        test.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        test.setMinLines(2);
        if (!savedTryText.isEmpty()) {
            test.setText(savedTryText);
            test.setSelection(savedTryText.length());
        }
        activeTryField = test;
        return test;
    }

    // ---------------------------------------------------------------
    // Pages
    // ---------------------------------------------------------------

    private void build() {
        captureTryText();
        activeTryField = null;
        theme = Themes.resolve(prefs.theme(), systemDark());
        applySystemBars();
        syncBackCallback();
        content.removeAllViews();
        content.setBackgroundColor(theme.bg);
        scroll.setBackgroundColor(theme.bg);

        boolean setupDone = isEnabled() && isSelected();
        if (!setupDone && !setupBypassed && page == PAGE_HOME) {
            buildSetup();
            return;
        }
        switch (page) {
            case PAGE_LANGUAGES: buildLanguages(); break;
            case PAGE_PREFERENCES: buildPreferences(); break;
            case PAGE_THEME: buildThemePage(); break;
            case PAGE_CORRECTIONS: buildCorrections(); break;
            case PAGE_EMOJI: buildEmoji(); break;
            case PAGE_CLIPBOARD: buildClipboard(); break;
            case PAGE_DICTIONARY: buildDictionary(); break;
            case PAGE_ABOUT: buildAbout(); break;
            default: buildSettingsHome(); break;
        }
    }

    private void buildSetup() {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setBackground(rounded(theme.panelBg, 24));
        hero.setPadding(dp(20), dp(24), dp(20), dp(24));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        hero.addView(logo, new LinearLayout.LayoutParams(dp(84), dp(84)));

        TextView title = text("Lipi Keyboard", 28, theme.panelText, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(12), 0, 0);
        hero.addView(title);

        TextView subtitle = text("লিপি কীবোর্ড · Offline Bangla & English",
            14.5f, withAlpha(theme.panelText, 0xCC), false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(4), 0, 0);
        hero.addView(subtitle);

        TextView privacyChip = text("Zero permissions · 100% offline", 12,
            theme.suggestionText, true);
        privacyChip.setBackground(rounded(withAlpha(theme.specialBg, 0xAA), 12));
        privacyChip.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(12);
        hero.addView(privacyChip, plp);
        add(hero, 6);

        boolean enabled = isEnabled();
        boolean selected = isSelected();
        add(text("Get started", 18, theme.panelText, true), 22);
        add(button(enabled ? "\u2713 Step 1 · Lipi is enabled"
                : "Step 1 · Enable Lipi Keyboard", !enabled,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(
                        Settings.ACTION_INPUT_METHOD_SETTINGS));
                }
            }), 10);
        add(button(selected ? "\u2713 Step 2 · Lipi is your keyboard"
                : "Step 2 · Select Lipi Keyboard", enabled && !selected,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    InputMethodManager imm = (InputMethodManager)
                        getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showInputMethodPicker();
                }
            }), 10);

        TextView hint = text("Tap \uD83C\uDF10 on the keyboard to switch keyboards, "
            + "or long-press the space bar for Lipi layouts.",
            13, withAlpha(theme.panelText, 0xB8), false);
        add(hint, 12);
        add(tryField(), 16);

        TextView skip = text("Open settings anyway", 14,
            theme.suggestionText, true);
        skip.setGravity(Gravity.CENTER);
        skip.setPadding(dp(12), dp(16), dp(12), dp(12));
        skip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                setupBypassed = true;
                build();
            }
        });
        add(skip, 6);
    }

    private View.OnClickListener goTo(final int target) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                navigateTo(target);
            }
        };
    }

    private void buildSettingsHome() {
        header("Lipi settings", false);

        TextView status = text(
            (isEnabled() && isSelected() ? "\u25CF Active keyboard · " : "\u25CB Setup incomplete · ")
                + Prefs.LAYOUT_NAMES[prefs.layout()],
            13, theme.suggestionText, true);
        status.setPadding(dp(2), dp(4), 0, 0);
        add(status, 0);

        LinearLayout g1 = group();
        g1.addView(cardRowNav(0, "অ/A", "Languages",
            Prefs.LAYOUT_NAMES[prefs.layout()] + " · 4 layouts",
            goTo(PAGE_LANGUAGES)));
        divider(g1);
        g1.addView(cardRowNav(R.drawable.ic_tool_settings, "", "Preferences",
            "Height, one-handed, haptics, hints",
            goTo(PAGE_PREFERENCES)));
        divider(g1);
        g1.addView(cardRowNav(R.drawable.ic_tool_theme, "", "Theme",
            Themes.NAMES[prefs.theme()],
            goTo(PAGE_THEME)));
        add(g1, 16);

        LinearLayout g2 = group();
        g2.addView(cardRowNav(0, "A\u2713", "Corrections & suggestions",
            "Auto-correct, next-word prediction",
            goTo(PAGE_CORRECTIONS)));
        divider(g2);
        g2.addView(cardRowNav(R.drawable.ic_tool_emoji, "", "Emojis",
            "Offline bilingual search & recents",
            goTo(PAGE_EMOJI)));
        add(g2, 14);

        int pinCount = prefs.pinnedClips().size();
        int dictCount = prefs.learnedWords().size()
            + prefs.learnedEnglishList().size()
            + prefs.textShortcuts().size();
        LinearLayout g3 = group();
        g3.addView(cardRowNav(R.drawable.ic_tool_clipboard, "", "Clipboard",
            pinCount > 0 ? pinCount + (pinCount == 1 ? " pinned clip" : " pinned clips")
                : "Pinned & session history",
            goTo(PAGE_CLIPBOARD)));
        divider(g3);
        g3.addView(cardRowNav(R.drawable.ic_tool_edit, "", "Dictionary & shortcuts",
            dictCount > 0 ? dictCount + " saved entries"
                : "Learned words & custom snippets",
            goTo(PAGE_DICTIONARY)));
        divider(g3);
        g3.addView(cardRowNav(0, "i", "About & Licenses", "Lipi Keyboard v1.2.0",
            goTo(PAGE_ABOUT)));
        add(g3, 14);
    }

    private void buildLanguages() {
        header("Languages", true);
        add(tryField(), 16);
        LinearLayout g = group();
        for (int i = 0; i < Prefs.LAYOUT_NAMES.length; i++) {
            final int target = i;
            if (i > 0) divider(g);
            boolean current = prefs.layout() == i;
            g.addView(cardRow(current ? "\u2713" : "",
                Prefs.LAYOUT_NAMES[i],
                null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        captureTryText();
                        prefs.setLayout(target);
                        build();
                    }
                }));
        }
        add(g, 14);
        TextView hint = text("On the keyboard, tap \uD83C\uDF10 or long-press "
            + "the space bar: Android's Change keyboard dialog shows "
            + "Lipi layouts with your other keyboards. If a Lipi "
            + "layout is missing there, enable it once in Android "
            + "settings below.", 13, withAlpha(theme.panelText, 0xB8), false);
        add(hint, 12);
        add(button("Enable Lipi layouts in Android settings", false,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        Intent i = new Intent(
                            Settings.ACTION_INPUT_METHOD_SUBTYPE_SETTINGS);
                        i.putExtra(Settings.EXTRA_INPUT_METHOD_ID,
                            getPackageName()
                                + "/.LipiImeService");
                        startActivity(i);
                    } catch (Exception e) {
                        startActivity(new Intent(
                            Settings.ACTION_INPUT_METHOD_SETTINGS));
                    }
                }
            }), 12);
    }

    private void buildPreferences() {
        header("Preferences", true);
        LinearLayout g1 = group();
        g1.addView(segmentedRow("Keyboard height", Prefs.HEIGHT_NAMES,
            prefs.keyboardHeight(), new IntConsumer() {
                @Override public void accept(int value) {
                    prefs.setKeyboardHeight(value);
                }
            }));
        divider(g1);
        g1.addView(segmentedRow("One-handed mode", Prefs.ONE_HAND_NAMES,
            prefs.oneHanded(), new IntConsumer() {
                @Override public void accept(int value) {
                    prefs.setOneHanded(value);
                }
            }));
        add(g1, 16);

        LinearLayout g = group();
        g.addView(toggleRow("Key hints", "Subtle digits on top row & long-press dots",
            prefs.showKeyHints(), new Runnable() {
                @Override public void run() {
                    prefs.setShowKeyHints(!prefs.showKeyHints());
                }
            }));
        divider(g);
        g.addView(toggleRow("Number row", "Always show a digit row above letters",
            prefs.numberRow(), new Runnable() {
                @Override public void run() {
                    prefs.setNumberRow(!prefs.numberRow());
                }
            }));
        divider(g);
        g.addView(toggleRow("Vibration", "Soft haptic tap on each key",
            prefs.vibration(), new Runnable() {
                @Override public void run() {
                    prefs.setVibration(!prefs.vibration());
                }
            }));
        divider(g);
        g.addView(toggleRow("Key popup", "Letter pops up above the key",
            prefs.keyPopup(), new Runnable() {
                @Override public void run() {
                    prefs.setKeyPopup(!prefs.keyPopup());
                }
            }));
        divider(g);
        g.addView(toggleRow("Key sound", null, prefs.sound(),
            new Runnable() {
                @Override public void run() { prefs.setSound(!prefs.sound()); }
            }));
        divider(g);
        g.addView(toggleRow("Auto-capitalise",
            "Capital letter at sentence start", prefs.autoCap(),
            new Runnable() {
                @Override public void run() {
                    prefs.setAutoCap(!prefs.autoCap());
                }
            }));
        divider(g);
        g.addView(toggleRow("Double-space for period", null,
            prefs.doubleSpacePeriod(), new Runnable() {
                @Override public void run() {
                    prefs.setDoubleSpacePeriod(!prefs.doubleSpacePeriod());
                }
            }));
        add(g, 14);
    }

    /** Mini live preview banner of the currently selected keyboard theme. */
    private View buildThemePreview(Themes.Theme t) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable outer = rounded(t.bg, 20);
        outer.setStroke(dp(1), withAlpha(theme.panelText, 0x26));
        box.setBackground(outer);
        box.setPadding(dp(10), dp(10), dp(10), dp(12));

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        String[] chips = {"ভালোবাসা", "বাংলা", "Lipi"};
        for (int i = 0; i < chips.length; i++) {
            TextView c = text(chips[i], 12.5f, t.suggestionText, i == 0);
            c.setGravity(Gravity.CENTER);
            if (i == 0) {
                c.setBackground(rounded(withAlpha(t.specialBg, 0x99), 8));
                c.setPadding(dp(8), dp(3), dp(8), dp(3));
            }
            strip.addView(c, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(strip);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] letters = {"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"};
        for (String l : letters) {
            TextView k = text(l, 12, t.keyText, false);
            k.setGravity(Gravity.CENTER);
            k.setBackground(rounded(t.keyBg, 6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(30), 1f);
            lp.setMargins(dp(2), dp(8), dp(2), dp(2));
            row.addView(k, lp);
        }
        box.addView(row);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        TextView sym = text("?১২৩", 11, t.specialText, false);
        sym.setGravity(Gravity.CENTER);
        sym.setBackground(rounded(t.specialBg, 6));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(30), 1.4f);
        slp.setMargins(dp(2), dp(4), dp(2), 0);
        bottom.addView(sym, slp);

        TextView sp = text(Themes.NAMES[prefs.theme()], 11.5f, t.spaceText, false);
        sp.setGravity(Gravity.CENTER);
        sp.setSingleLine(true);
        sp.setEllipsize(TextUtils.TruncateAt.END);
        sp.setBackground(rounded(t.spaceBg, 6));
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(0, dp(30), 4.2f);
        splp.setMargins(dp(2), dp(4), dp(2), 0);
        bottom.addView(sp, splp);

        TextView ent = text("\u21B5", 13, t.accentText, true);
        ent.setGravity(Gravity.CENTER);
        ent.setBackground(rounded(t.accent, 6));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(30), 1.4f);
        elp.setMargins(dp(2), dp(4), dp(2), 0);
        bottom.addView(ent, elp);
        box.addView(bottom);
        return box;
    }

    private void buildThemePage() {
        header("Theme", true);
        add(buildThemePreview(theme), 14);
        boolean dark = systemDark();
        for (int rowStart = 0; rowStart < Themes.NAMES.length;
                rowStart += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = rowStart;
                    i < Math.min(rowStart + 3, Themes.NAMES.length); i++) {
                final int target = i;
                final boolean sel = prefs.theme() == i;
                Themes.Theme preview = Themes.resolve(i, dark);
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER);
                card.setPadding(dp(6), dp(8), dp(6), dp(8));
                card.setBackground(sel
                    ? rounded(theme.specialBg, 16)
                    : ripple(rounded(0x00000000, 16), 16));

                FrameLayout swatchBox = new FrameLayout(this);
                swatchBox.setBackground(swatchDrawable(Themes.swatch(i, dark), 14, sel));
                // Mini key + accent color strip inside each theme card
                LinearLayout dots = new LinearLayout(this);
                dots.setOrientation(LinearLayout.HORIZONTAL);
                dots.setGravity(Gravity.CENTER);
                View dKey = new View(this);
                dKey.setBackground(rounded(preview.keyBg, 4));
                LinearLayout.LayoutParams d1 = new LinearLayout.LayoutParams(dp(18), dp(10));
                d1.rightMargin = dp(4);
                dots.addView(dKey, d1);
                View dAcc = new View(this);
                dAcc.setBackground(rounded(preview.accent, 4));
                dots.addView(dAcc, new LinearLayout.LayoutParams(dp(18), dp(10)));
                FrameLayout.LayoutParams dotsLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dotsLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                dotsLp.bottomMargin = dp(8);
                swatchBox.addView(dots, dotsLp);

                if (sel) {
                    TextView tick = text("\u2713", 18, Themes.swatchCheck(i, dark), true);
                    tick.setGravity(Gravity.CENTER);
                    FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                    tlp.topMargin = dp(6);
                    swatchBox.addView(tick, tlp);
                }
                card.addView(swatchBox, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));
                TextView name = text(Themes.NAMES[i], 12,
                    theme.panelText, sel);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setPadding(0, dp(6), 0, 0);
                card.addView(name);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.setTheme(target);
                        build();
                    }
                });
                LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(card, clp);
            }
            // Pad incomplete last row so cards keep equal width
            int rem = 3 - (Math.min(rowStart + 3, Themes.NAMES.length) - rowStart);
            for (int p = 0; p < rem; p++) {
                LinearLayout.LayoutParams emptyLp = new LinearLayout.LayoutParams(0, 1, 1f);
                emptyLp.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(new View(this), emptyLp);
            }
            add(row, rowStart == 0 ? 12 : 0);
        }
    }

    private void buildCorrections() {
        header("Corrections & suggestions", true);
        LinearLayout g = group();
        g.addView(toggleRow("Auto-correct",
            "Bengali Phonetic: tor types তোর. Tap তর in the "
            + "suggestions to keep your spelling",
            prefs.autoCorrect(), new Runnable() {
                @Override public void run() {
                    prefs.setAutoCorrect(!prefs.autoCorrect());
                }
            }));
        divider(g);
        g.addView(toggleRow("Smart suggestions",
            "Dictionary completions and spelling corrections while typing",
            prefs.smartSuggestions(), new Runnable() {
                @Override public void run() {
                    prefs.setSmartSuggestions(!prefs.smartSuggestions());
                }
            }));
        divider(g);
        g.addView(toggleRow("Next-word suggestions",
            "Predict the next word after space",
            prefs.nextWord(), new Runnable() {
                @Override public void run() {
                    prefs.setNextWord(!prefs.nextWord());
                }
            }));
        add(g, 18);
        TextView note = text("Suggestions work fully offline. Words "
            + "Lipi learns from your typing stay on this phone only "
            + "and are never learned from password fields.",
            13, withAlpha(theme.panelText, 0xB8), false);
        add(note, 12);
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager cm = (ClipboardManager)
            getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            // v1.2.0: mark Lipi's own settings copy (recent emoji,
            // pinned clip, source URL) so the keyboard never
            // captures it into session clipboard history. The
            // marker rides on the clip; a hash token in prefs is
            // the fallback if a phone strips clip extras.
            ClipData clip = ClipData.newPlainText(label, text);
            android.os.PersistableBundle extras =
                new android.os.PersistableBundle();
            extras.putBoolean(ClipboardPins.SELF_CLIP_EXTRA, true);
            clip.getDescription().setExtras(extras);
            prefs.markSelfCopiedClip(
                ClipboardPins.selfClipToken(text),
                System.currentTimeMillis());
            cm.setPrimaryClip(clip);
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void buildEmoji() {
        header("Emojis", true);
        LinearLayout g = group();
        g.addView(cardRow(R.drawable.ic_tool_emoji, "", "Offline Emoji Panel",
            "Tap the emoji icon on the keyboard toolbar, then tap "
            + "the search field to find emoji by English, Bangla, or "
            + "phonetic spelling — or use the quick tags.",
            false, null));
        add(g, 16);

        String recents = prefs.recentEmoji();
        if (recents != null && !recents.trim().isEmpty()) {
            add(text("Recent (tap to copy)", 15, theme.panelText, true), 18);
            LinearLayout rg = group();
            rg.setPadding(dp(10), dp(10), dp(10), dp(10));
            String[] items = recents.trim().split(" ");
            int perRow = 7;
            for (int i = 0; i < items.length; i += perRow) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int j = i; j < i + perRow; j++) {
                    if (j < items.length) {
                        final String em = items[j];
                        TextView tv = text(em, 22, theme.panelText, false);
                        tv.setGravity(Gravity.CENTER);
                        tv.setPadding(0, dp(6), 0, dp(6));
                        tv.setBackground(ripple(rounded(0x00000000, 10), 10));
                        tv.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                copyToClipboard("emoji", em);
                            }
                        });
                        row.addView(tv, new LinearLayout.LayoutParams(0, dp(44), 1f));
                    } else {
                        row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(44), 1f));
                    }
                }
                rg.addView(row);
            }
            add(rg, 8);
            add(button("Clear recent emoji", false,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.clearRecentEmoji();
                        build();
                    }
                }), 12);
        }
    }

    private void buildClipboard() {
        header("Clipboard", true);
        final List<String> pins = prefs.pinnedClips();
        LinearLayout g = group();
        g.addView(cardRow(R.drawable.ic_tool_clipboard, "", "Privacy-first Clipboard",
            "Pin clips in the keyboard to keep them on this phone. "
            + "Unpinned history lasts only while Lipi is open.",
            false, null));
        add(g, 16);

        if (!pins.isEmpty()) {
            add(text("Pinned clips (" + pins.size() + ")", 15, theme.panelText, true), 18);
            LinearLayout pg = group();
            for (int i = 0; i < pins.size(); i++) {
                final String clip = pins.get(i);
                if (i > 0) divider(pg);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(10), dp(8), dp(10));
                row.setBackground(ripple(rounded(0x00000000, 14), 14));
                TextView tv = text(clip, 14.5f, theme.panelText, false);
                tv.setMaxLines(3);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(tv, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView del = text("\u2715", 16, withAlpha(theme.panelText, 0xCC), true);
                del.setGravity(Gravity.CENTER);
                del.setBackground(ripple(rounded(theme.specialBg, 18), 18));
                del.setContentDescription("Delete pinned clip");
                del.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.setPinnedClips(ClipboardPins.unpin(prefs.pinnedClips(), clip));
                        build();
                    }
                });
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(36), dp(36));
                dlp.leftMargin = dp(8);
                row.addView(del, dlp);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        copyToClipboard("clip", clip);
                    }
                });
                pg.addView(row);
            }
            add(pg, 8);
            add(button("Delete all pinned clips", false,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.clearPinnedClips();
                        build();
                    }
                }), 12);
        }
    }

    private EditText styledInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setTextSize(15);
        et.setSingleLine(true);
        et.setTextColor(theme.keyText);
        et.setHintTextColor(withAlpha(theme.keyText, 0x88));
        GradientDrawable bg = rounded(theme.keyBg, 12);
        bg.setStroke(dp(1), withAlpha(theme.panelText, 0x26));
        et.setBackground(bg);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        return et;
    }

    private View deletableWordRow(String title, String subtitle,
            final Runnable onDelete) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(11), dp(10), dp(11));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 15.5f, theme.panelText, false));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 12.5f, withAlpha(theme.panelText, 0xB0), false);
            texts.addView(sub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView del = text("\u2715", 15, withAlpha(theme.panelText, 0xCC), true);
        del.setGravity(Gravity.CENTER);
        del.setBackground(ripple(rounded(theme.specialBg, 18), 18));
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onDelete.run();
                build();
            }
        });
        row.addView(del, new LinearLayout.LayoutParams(dp(34), dp(34)));
        return row;
    }

    private void buildDictionary() {
        header("Dictionary & shortcuts", true);

        // --- Text shortcuts / snippets ---
        add(text("Text shortcuts", 16, theme.panelText, true), 16);
        TextView sHint = text("Type a short trigger (e.g. \"salam\") to expand "
            + "it from the suggestion strip in any layout.",
            13, withAlpha(theme.panelText, 0xB0), false);
        add(sHint, 4);

        LinearLayout addCard = group();
        addCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        final EditText triggerIn = styledInput("Shortcut (e.g. salam)");
        final EditText expandIn = styledInput("Expands to (e.g. আসসালামু আলাইকুম)");
        addCard.addView(triggerIn);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(8);
        addCard.addView(expandIn, elp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(10);
        addCard.addView(button("Add shortcut", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = TextShortcuts.normalizeTrigger(triggerIn.getText().toString());
                String e = expandIn.getText().toString().trim();
                if (t.isEmpty() || e.isEmpty()) {
                    Toast.makeText(MainActivity.this,
                        "Enter both shortcut and phrase", Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.setTextShortcuts(TextShortcuts.put(
                    prefs.textShortcuts(), t, e));
                Toast.makeText(MainActivity.this,
                    "Saved shortcut: " + t, Toast.LENGTH_SHORT).show();
                build();
            }
        }), blp);
        add(addCard, 8);

        List<TextShortcuts.Entry> shortcuts = prefs.textShortcuts();
        if (!shortcuts.isEmpty()) {
            LinearLayout sg = group();
            for (int i = 0; i < shortcuts.size(); i++) {
                final TextShortcuts.Entry entry = shortcuts.get(i);
                if (i > 0) divider(sg);
                sg.addView(deletableWordRow(entry.expansion,
                    "trigger: " + entry.trigger, new Runnable() {
                        @Override public void run() {
                            prefs.setTextShortcuts(TextShortcuts.remove(
                                prefs.textShortcuts(), entry.trigger));
                        }
                    }));
            }
            add(sg, 10);
        }

        // --- Learned Bengali words ---
        Map<String, String> learned = prefs.learnedWords();
        add(text("Learned Bengali words (" + learned.size() + ")", 16, theme.panelText, true), 20);
        LinearLayout g = group();
        if (learned.isEmpty()) {
            g.addView(cardRow("", "No learned Bengali words yet",
                "When you tap a suggestion, Lipi remembers your choice on this phone only.",
                null));
        } else {
            boolean first = true;
            for (final Map.Entry<String, String> e : learned.entrySet()) {
                if (!first) divider(g);
                first = false;
                g.addView(deletableWordRow(e.getValue(),
                    "typed as " + e.getKey(), new Runnable() {
                        @Override public void run() {
                            prefs.removeLearnedWord(e.getKey());
                        }
                    }));
            }
        }
        add(g, 8);

        // --- Learned English words ---
        List<String> enLearned = prefs.learnedEnglishList();
        add(text("Learned English words (" + enLearned.size() + ")", 16, theme.panelText, true), 18);
        LinearLayout eg = group();
        if (enLearned.isEmpty()) {
            eg.addView(cardRow("", "No learned English words yet",
                "Tapping an English suggestion adds it here.", null));
        } else {
            for (int i = 0; i < enLearned.size(); i++) {
                final String word = enLearned.get(i);
                if (i > 0) divider(eg);
                eg.addView(deletableWordRow(word, null, new Runnable() {
                    @Override public void run() {
                        prefs.removeLearnedEnglish(word);
                    }
                }));
            }
        }
        add(eg, 8);

        if (!learned.isEmpty() || !enLearned.isEmpty()) {
            add(button("Clear all learned words", false,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.clearLearnedWords();
                        build();
                    }
                }), 12);
        }
        add(button("Clear learned next-word pairs", false,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.clearPersonalPairs();
                    Toast.makeText(MainActivity.this,
                        "Next-word pairs cleared", Toast.LENGTH_SHORT).show();
                    build();
                }
            }), 10);
    }

    private void buildAbout() {
        header("About & Licenses", true);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setBackground(rounded(theme.panelBg, 24));
        hero.setPadding(dp(20), dp(24), dp(20), dp(24));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        hero.addView(icon, new LinearLayout.LayoutParams(dp(88), dp(88)));
        TextView title = text("Lipi Keyboard · লিপি কীবোর্ড", 24,
            theme.panelText, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(14), 0, 0);
        hero.addView(title);
        TextView version = text("Version 1.2.0", 14,
            theme.suggestionText, true);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(4), 0, 0);
        hero.addView(version);
        TextView desc = text("A fully offline Bangla & English "
            + "keyboard.\nEnglish · Bengali Phonetic · Avro অভ্র · বাংলা",
            15, withAlpha(theme.panelText, 0xD8), false);
        desc.setGravity(Gravity.CENTER);
        desc.setPadding(0, dp(10), 0, 0);
        hero.addView(desc);
        add(hero, 16);

        LinearLayout g = group();
        g.addView(cardRow("\uD83D\uDD12", "Privacy",
            "Fully offline · zero permissions · no internet, "
            + "no ads, no analytics. Password fields get no "
            + "suggestions and no learning. Words Lipi learns "
            + "and clips you pin stay only on this phone; "
            + "delete them anytime in Dictionary / Clipboard.",
            null));
        divider(g);
        g.addView(cardRow("\uD83C\uDFE6", "Banking apps",
            "Some bank apps require Gboard or your phone's "
            + "built-in keyboard and may call other keyboards "
            + "untrusted. Tap \uD83C\uDF10 to switch before opening your "
            + "bank app, then switch back to Lipi after.",
            null));
        divider(g);
        g.addView(cardRow("\uD83D\uDCBB", "Source code",
            "github.com/mrbrown-mi/Lipi-Keyboard",
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/mrbrown-mi/"
                                + "Lipi-Keyboard")));
                    } catch (Exception e) {
                        copyToClipboard("url", "https://github.com/mrbrown-mi/Lipi-Keyboard");
                    }
                }
            }));
        divider(g);
        g.addView(cardRow("\u2696", "License",
            "Free software under the GNU General Public "
            + "License v3 (GPL-3.0).", null));
        add(g, 14);

        LinearLayout creditsGroup = group();
        TextView credits = text("Third-Party Licenses and Attributions\n\n1. Bengali Dictionary and Word Frequency Data\n\nAuthor: Minhas Kamal\nSource: https://github.com/MinhasKamal/BengaliDictionary\nLicense: GNU General Public License v3.0\n\n2. Bengali Next-Word Prediction Data\n\nSource: Bengali Wikipedia contributors\nLicense: Creative Commons Attribution-ShareAlike 4.0 International\nLicense URL: https://creativecommons.org/licenses/by-sa/4.0/\n\n3. English Word Frequency Data\n\nAuthor/Source: hermitdave/FrequencyWords\nSource: https://github.com/hermitdave/FrequencyWords\nLicense: Creative Commons Attribution-ShareAlike 4.0 International\nLicense URL: https://creativecommons.org/licenses/by-sa/4.0/\n\nAll third-party materials remain subject to their respective licenses.",
            13, withAlpha(theme.panelText, 0xE8), false);
        credits.setPadding(dp(18), dp(16), dp(18), dp(16));
        creditsGroup.addView(credits);
        add(creditsGroup, 14);

        TextView built = text("Built with Muse", 13,
            withAlpha(theme.panelText, 0xB0), false);
        built.setGravity(Gravity.CENTER);
        add(built, 16);
    }
}
