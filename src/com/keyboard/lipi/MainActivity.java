package com.keyboard.lipi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Map;

/**
 * Lipi Keyboard app page (v1.9.2, like Gboard settings).
 *
 * First open / not set up: setup asking Step 1 Enable, Step 2
 * Select. After setup: "Lipi settings" grouped-card list —
 * Languages, Preferences, Theme, Corrections &amp; suggestions,
 * Voice typing, Emojis, Clipboard, Dictionary, About &amp; Licenses.
 * No rows for features Lipi does not have (no Glide, no GIFs).
 * The Try-it field lives at the top of Languages.
 */
public class MainActivity extends Activity {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_LANGUAGES = 1;
    private static final int PAGE_PREFERENCES = 2;
    private static final int PAGE_THEME = 3;
    private static final int PAGE_CORRECTIONS = 4;
    private static final int PAGE_VOICE = 5;
    private static final int PAGE_EMOJI = 6;
    private static final int PAGE_CLIPBOARD = 7;
    private static final int PAGE_DICTIONARY = 8;
    private static final int PAGE_ABOUT = 9;

    private Prefs prefs;
    private Themes.Theme theme;
    private LinearLayout content;
    private int page = PAGE_HOME;
    private boolean setupBypassed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(20), dp(16), dp(32));
        scroll.addView(content);
        setContentView(scroll);
        // v1.5: targetSdk 36 uses predictive back — the system
        // back gesture/button no longer calls onBackPressed(), so
        // back from Languages exited the app on the user's phone.
        // Register the modern callback; when the keyboard is open
        // the IME consumes the first back to close itself, the
        // next back reaches here and returns to settings home.
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                new android.window.OnBackInvokedCallback() {
                    @Override public void onBackInvoked() {
                        handleBack();
                    }
                });
        }
        build();
    }

    private void handleBack() {
        if (page != PAGE_HOME) {
            page = PAGE_HOME;
            build();
        } else {
            finish();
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

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable swatchDrawable(int color, float radiusDp) {
        GradientDrawable d = rounded(color, radiusDp);
        d.setStroke(dp(2), theme.panelText);
        return d;
    }

    private boolean systemDark() {
        int night = getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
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
        return current != null && current.startsWith(getPackageName());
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
        btn.setTextSize(16);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(16), dp(14), dp(16), dp(14));
        btn.setTextColor(primary ? theme.accentText : theme.specialText);
        btn.setBackground(rounded(primary ? theme.accent : theme.specialBg, 14));
        btn.setOnClickListener(listener);
        return btn;
    }

    // ---------------------------------------------------------------
    // Gboard-style grouped cards
    // ---------------------------------------------------------------

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(rounded(theme.panelBg, 20));
        g.setPadding(dp(4), dp(4), dp(4), dp(4));
        return g;
    }

    private void divider(LinearLayout g) {
        View d = new View(this);
        d.setBackgroundColor(theme.specialBg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(64);
        lp.rightMargin = dp(12);
        g.addView(d, lp);
    }

    private View cardRow(String icon, String title, String subtitle,
            View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        TextView ic = text(icon, 20, theme.panelText, false);
        ic.setGravity(Gravity.CENTER);
        row.addView(ic, new LinearLayout.LayoutParams(dp(44),
            ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 17, theme.panelText, false));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 13, theme.panelText, false);
            sub.setAlpha(0.7f);
            texts.addView(sub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (listener != null) row.setOnClickListener(listener);
        return row;
    }

    private View toggleRow(String title, String subtitle, boolean value,
            final Runnable toggle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(13), dp(18), dp(13));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, theme.panelText, false));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 13, theme.panelText, false);
            sub.setAlpha(0.7f);
            texts.addView(sub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView state = text(value ? "ON" : "OFF", 14,
            value ? theme.accentText : theme.specialText, true);
        state.setGravity(Gravity.CENTER);
        state.setBackground(rounded(value ? theme.accent : theme.specialBg, 12));
        state.setPadding(dp(14), dp(5), dp(14), dp(5));
        row.addView(state);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggle.run();
                build();
            }
        });
        return row;
    }

    private void header(String title, boolean back) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (back) {
            TextView arrow = text("←", 20, theme.panelText, false);
            arrow.setGravity(Gravity.CENTER);
            arrow.setBackground(rounded(theme.panelBg, 24));
            arrow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    page = PAGE_HOME;
                    build();
                }
            });
            row.addView(arrow, new LinearLayout.LayoutParams(dp(44), dp(44)));
            View spacer = new View(this);
            row.addView(spacer, new LinearLayout.LayoutParams(dp(10), 1));
        }
        row.addView(text(title, 24, theme.panelText, false));
        add(row, 4);
    }

    private EditText tryField() {
        EditText test = new EditText(this);
        test.setHint("Try it here · এখানে লিখুন");
        test.setTextSize(17);
        test.setTextColor(theme.keyText);
        test.setHintTextColor((theme.keyText & 0x00FFFFFF) | 0x99000000);
        test.setBackground(rounded(theme.keyBg, 14));
        test.setPadding(dp(14), dp(14), dp(14), dp(14));
        test.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        test.setMinLines(2);
        return test;
    }

    // ---------------------------------------------------------------
    // Pages
    // ---------------------------------------------------------------

    private void build() {
        theme = Themes.resolve(prefs.theme(), systemDark());
        content.removeAllViews();
        content.setBackgroundColor(theme.bg);
        ((View) content.getParent()).setBackgroundColor(theme.bg);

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
            case PAGE_VOICE: buildVoice(); break;
            case PAGE_EMOJI: buildEmoji(); break;
            case PAGE_CLIPBOARD: buildClipboard(); break;
            case PAGE_DICTIONARY: buildDictionary(); break;
            case PAGE_ABOUT: buildAbout(); break;
            default: buildSettingsHome(); break;
        }
    }

    private void buildSetup() {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams logoLp =
            new LinearLayout.LayoutParams(dp(84), dp(84));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logoLp.topMargin = dp(12);
        content.addView(logo, logoLp);

        TextView title = text("Lipi Keyboard", 30, theme.panelText, true);
        title.setGravity(Gravity.CENTER);
        add(title, 14);
        TextView subtitle = text("লিপি কীবোর্ড · Type Bangla your way",
            15, theme.panelText, false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setAlpha(0.8f);
        add(subtitle, 2);

        boolean enabled = isEnabled();
        boolean selected = isSelected();
        add(text("Setup", 19, theme.panelText, true), 28);
        add(button(enabled ? "✓ Step 1 · Lipi is enabled"
                : "Step 1 · Enable Lipi Keyboard", !enabled,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(
                        Settings.ACTION_INPUT_METHOD_SETTINGS));
                }
            }), 10);
        add(button(selected ? "✓ Step 2 · Lipi is your keyboard"
                : "Step 2 · Select Lipi Keyboard", enabled && !selected,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    InputMethodManager imm = (InputMethodManager)
                        getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showInputMethodPicker();
                }
            }), 10);

        TextView hint = text("In any app, tap 🌐 on the keyboard to "
            + "change layout: English, Bengali Phonetic, Avro অভ্র or বাংলা.",
            13, theme.panelText, false);
        hint.setAlpha(0.75f);
        add(hint, 12);
        add(tryField(), 18);

        TextView skip = text("Open settings anyway", 14,
            theme.suggestionText, false);
        skip.setGravity(Gravity.CENTER);
        skip.setPadding(dp(12), dp(16), dp(12), dp(12));
        skip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                setupBypassed = true;
                build();
            }
        });
        add(skip, 8);
    }

    private View.OnClickListener goTo(final int target) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                page = target;
                build();
            }
        };
    }

    private void buildSettingsHome() {
        header("Lipi settings", false);

        LinearLayout g1 = group();
        g1.addView(cardRow("🌐", "Languages",
            "English, Bengali Phonetic, Avro অভ্র, বাংলা",
            goTo(PAGE_LANGUAGES)));
        divider(g1);
        g1.addView(cardRow("⚙", "Preferences", null,
            goTo(PAGE_PREFERENCES)));
        divider(g1);
        g1.addView(cardRow("🎨", "Theme", Themes.NAMES[prefs.theme()],
            goTo(PAGE_THEME)));
        add(g1, 18);

        LinearLayout g2 = group();
        g2.addView(cardRow("A✓", "Corrections & suggestions", null,
            goTo(PAGE_CORRECTIONS)));
        divider(g2);
        g2.addView(cardRow("🎤", "Voice typing", null, goTo(PAGE_VOICE)));
        divider(g2);
        g2.addView(cardRow("😀", "Emojis", null, goTo(PAGE_EMOJI)));
        add(g2, 14);

        LinearLayout g3 = group();
        g3.addView(cardRow("📋", "Clipboard", null, goTo(PAGE_CLIPBOARD)));
        divider(g3);
        g3.addView(cardRow("📖", "Dictionary", null,
            goTo(PAGE_DICTIONARY)));
        divider(g3);
        g3.addView(cardRow("ℹ", "About & Licenses", "Lipi Keyboard v1.0.0",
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
            // Tick at the left in the icon position, no circle icons.
            g.addView(cardRow(prefs.layout() == i ? "✓" : "",
                Prefs.LAYOUT_NAMES[i], null,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        prefs.setLayout(target);
                        build();
                    }
                }));
        }
        add(g, 14);
        TextView hint = text("On the keyboard, tap 🌐 or long-press "
            + "the space bar: Android's Change keyboard dialog shows "
            + "Lipi layouts with your other keyboards. If a Lipi "
            + "layout is missing there, enable it once in Android "
            + "settings below.", 13, theme.panelText, false);
        hint.setAlpha(0.75f);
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
        LinearLayout g = group();
        g.addView(toggleRow("Vibration", "Soft tap on each key",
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
        g.addView(toggleRow("Number row", null, prefs.numberRow(),
            new Runnable() {
                @Override public void run() {
                    prefs.setNumberRow(!prefs.numberRow());
                }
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
        add(g, 18);
    }

    private void buildThemePage() {
        header("Theme", true);
        LinearLayout g = group();
        for (int i = 0; i < Themes.NAMES.length; i++) {
            final int target = i;
            if (i > 0) divider(g);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), dp(12), dp(18), dp(12));
            TextView swatch = new TextView(this);
            swatch.setText(prefs.theme() == i ? "✓" : "");
            swatch.setGravity(Gravity.CENTER);
            swatch.setTextSize(16);
            swatch.setTextColor(Themes.swatchCheck(i));
            swatch.setBackground(swatchDrawable(Themes.swatch(i), 20));
            LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(dp(40), dp(40));
            slp.rightMargin = dp(14);
            row.addView(swatch, slp);
            row.addView(text(Themes.NAMES[i], 16, theme.panelText, false));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.setTheme(target);
                    build();
                }
            });
            g.addView(row);
        }
        add(g, 18);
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
            "Predict the next word after space, like Gboard",
            prefs.nextWord(), new Runnable() {
                @Override public void run() {
                    prefs.setNextWord(!prefs.nextWord());
                }
            }));
        add(g, 18);
        TextView note = text("Suggestions work fully offline. Words "
            + "Lipi learns from your typing stay on this phone only "
            + "and are never learned from password fields.",
            13, theme.panelText, false);
        note.setAlpha(0.75f);
        add(note, 12);
    }

    private void buildVoice() {
        header("Voice typing", true);
        LinearLayout g = group();
        g.addView(cardRow("🎤", "Voice typing",
            "Tap 🎤 on the keyboard toolbar. Lipi hands over to your "
            + "phone's voice keyboard — Lipi itself asks for no "
            + "microphone permission.",
            null));
        add(g, 18);
        add(button("Open keyboard settings", false,
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startActivity(new Intent(
                        Settings.ACTION_INPUT_METHOD_SETTINGS));
                }
            }), 12);
    }

    private void buildEmoji() {
        header("Emojis", true);
        LinearLayout g = group();
        String recents = prefs.recentEmoji();
        g.addView(cardRow("😀", "Emoji panel",
            "Tap 😀 on the keyboard toolbar. Recent emoji are kept "
            + "on this phone only.", null));
        if (recents != null && !recents.trim().isEmpty()) {
            divider(g);
            g.addView(cardRow("🕘", "Recent", recents, null));
        }
        add(g, 18);
        if (recents != null && !recents.trim().isEmpty()) {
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
        LinearLayout g = group();
        g.addView(cardRow("📋", "Clipboard",
            "Tap 📋 on the keyboard toolbar to paste. Clipboard "
            + "history is kept only while Lipi is open — nothing "
            + "is saved to disk.", null));
        add(g, 18);
    }

    private void buildDictionary() {
        header("Dictionary", true);
        Map<String, String> learned = prefs.learnedWords();
        LinearLayout g = group();
        if (learned.isEmpty()) {
            g.addView(cardRow("📖", "Learned words",
                "No learned words yet. When you tap a suggestion, "
                + "Lipi remembers your choice on this phone only.",
                null));
        } else {
            boolean first = true;
            for (Map.Entry<String, String> e : learned.entrySet()) {
                if (!first) divider(g);
                first = false;
                g.addView(cardRow("", e.getValue(),
                    "typed as " + e.getKey(), null));
            }
        }
        add(g, 18);
        if (!learned.isEmpty()) {
            add(button("Clear learned words", false,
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
                    build();
                }
            }), 10);
    }

    private void buildAbout() {
        header("About & Licenses", true);
        LinearLayout g = group();
        TextView about = text("Lipi Keyboard v1.0.0\n"
            + "Fully offline · no internet permission · no ads\n"
            + "Built with Muse\n"
            + "Free software under the GNU General Public "
            + "License v3 (GPL-3.0).\n\n"
            + "Smart suggestions use the Bengali word list and "
            + "phonetic frequency data from "
            + "MinhasKamal/BengaliDictionary "
            + "(github.com/MinhasKamal/BengaliDictionary), licensed "
            + "under the GNU General Public License v3.0 "
            + "(gnu.org/licenses/gpl-3.0).\n\n"
            + "Next-word suggestion data is derived from Bengali "
            + "Wikipedia contributors (bn.wikipedia.org), licensed "
            + "under Creative Commons Attribution-ShareAlike 4.0 "
            + "(creativecommons.org/licenses/by-sa/4.0). The derived "
            + "word-pair data is shared under the same CC BY-SA 4.0 "
            + "license.\n\n"
            + "English suggestion data is derived from "
            + "hermitdave/FrequencyWords (OpenSubtitles word "
            + "frequencies, github.com/hermitdave/FrequencyWords), "
            + "licensed under Creative Commons "
            + "Attribution-ShareAlike 4.0. The derived word list "
            + "is shared under the same CC BY-SA 4.0 license.\n\n"
            + "Words Lipi learns from your typing stay on this "
            + "phone only and are never learned from password fields.",
            13, theme.panelText, false);
        about.setAlpha(0.9f);
        about.setPadding(dp(18), dp(16), dp(18), dp(16));
        g.addView(about);
        add(g, 18);
    }
}
