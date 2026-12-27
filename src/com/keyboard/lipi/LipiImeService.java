package com.keyboard.lipi;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Lipi Keyboard IME. Layouts: English, Bengali Phonetic, Avro অভ্র
 * phonetic, বাংলা direct. Fully offline; no permissions requested.
 */
public class LipiImeService extends InputMethodService {

    private static final int PANEL_NONE = 0;
    private static final int PANEL_EMOJI = 1;
    private static final int PANEL_CLIPBOARD = 2;
    private static final int PANEL_THEMES = 3;
    private static final int PANEL_SETTINGS = 4;
    private static final int PANEL_EDIT = 5;
    private static final int PANEL_LAYOUTS = 6;
    private static final int PANEL_SYMBOLS = 7;
    private static final int PANEL_TOOLBOX = 8;

    private Prefs prefs;
    private Themes.Theme theme;
    private int layout = Prefs.LAYOUT_ENGLISH;
    private int panel = PANEL_NONE;
    private int shiftState = 0; // 0 off, 1 once, 2 caps lock
    private long lastShiftTap = 0;
    // Direct-commit word composition (see WordComposer): typed text is
    // real committed text from the first letter, never an uncommitted
    // composing region that an input restart can discard.
    private final WordComposer composer = new WordComposer();
    private final List<TextView> letterViews = new ArrayList<TextView>();
    private final List<KeyDef> letterDefs = new ArrayList<KeyDef>();
    private View shiftView;
    private KeyDef shiftDef;
    private boolean privateField = false;
    private boolean noSuggestionsField = false;
    private int editorAction = 0;
    private int editorImeOptions = 0;
    private String editorActionLabel = null;
    private boolean multiline = false;
    private int emojiCategory = 1;
    private int symbolsPage = 0; // v1.9.2 two-page symbols
    private boolean selectMode = false;
    private long lastSpaceCommit = 0;
    private final List<String> sessionClips = new ArrayList<String>();
    private ClipboardManager clipboard;
    private ClipboardManager.OnPrimaryClipChangedListener clipListener;

    private FrameLayout root;
    private LinearLayout mainLayout;
    private LinearLayout toolbar;
    private int bottomInsetPx = 0;

    // v1.3 smart suggestions + next-word prediction. Data loads on a
    // background thread; keypresses never wait for it.
    private final SmartSuggest smart = new SmartSuggest();
    private java.util.Map<String, java.util.Map<String, Integer>> personalPairs =
        new java.util.HashMap<String, java.util.Map<String, Integer>>();
    private String prevWord = "";
    private List<String> nextCandidates = new ArrayList<String>();
    private boolean showingNext = false;
    private final StringBuilder banglaWord = new StringBuilder();
    private boolean manualShiftOff = false;
    private boolean smartOn = true;
    private boolean autoCorrectOn = true;
    // Single-entry auto-correct display cache (per keypress path).
    private String autoCacheKey = null;
    private String autoCacheDisplay = null;
    // Backspace right after an auto-corrected space commit reverts
    // to the literal typed form (তোর␣ -> তর␣).
    private String pendingAutoLiteral = null;
    private String pendingAutoCorrected = null;
    private boolean nextWordOn = true;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // v1.2 speed: settings are cached in fields (loaded on start and on
    // rebuild) instead of SharedPreferences reads on every keypress.
    private boolean vibrationOn = true;
    private boolean soundOn = false;
    private boolean autoCapOn = true;
    private boolean doubleSpaceOn = true;
    private boolean numberRowOn = false;
    private boolean keyPopupOn = true;
    private boolean keyHintsOn = false; // v1.2.0 default OFF
    private int keyboardHeightLevel = Prefs.HEIGHT_NORMAL;
    private int oneHandedMode = Prefs.ONE_HAND_OFF;
    // v1.2.0 real emoji search: free-text query typed on Lipi's
    // own keys inside the emoji panel. It never touches the host
    // editor, is never learned, and is not persisted.
    private String emojiQuery = "";
    private boolean emojiSearchActive = false;
    private int emojiQueryLastAppend = 0;
    private TextView emojiSearchField;
    private TextView emojiClearBtn;
    private LinearLayout emojiGridBox;
    private List<TextShortcuts.Entry> shortcutsCache = new ArrayList<TextShortcuts.Entry>();
    private float density = 1f;
    private AudioManager audioManager;
    private final java.util.Map<String, String> learnedCache =
        new java.util.HashMap<String, String>();
    // Learned English words (v1.8), memory-cached like the above.
    private final java.util.Set<String> learnedEnglishCache =
        new java.util.LinkedHashSet<String>();
    private int lastBanglaCommitLength = 0;
    // v1.7 instant typing: strip refresh is posted after the letter
    // commit and coalesced, so suggestion work never delays a key.
    private boolean toolbarUpdateScheduled = false;
    private final Runnable toolbarUpdateRunnable = new Runnable() {
        @Override public void run() {
            toolbarUpdateScheduled = false;
            updateToolbar();
        }
    };
    // Single-entry suggestion-strip cache (per keypress path).
    private String stripCacheKey = null;
    private List<String> stripCacheValue = null;
    // Learned words preloaded into memory: no SharedPreferences
    // read on any keypress (v1.7).
    private boolean learnedLoaded = false;
    // Selection tracking so a letter needs no cursor-guard IPC:
    // onUpdateSelection tells us if the user tapped elsewhere.
    private int lastSelEnd = -1;
    // v1.9 selection tracking (select-all + backspace / typing).
    private int selStart = -1;
    private int selEnd = -1;
    private boolean personalPairsDirty = false;
    private int expectedSelEnd = -2; // -2 = unknown, accept any
    // Last committed character, tracked locally so বাংলা kar
    // decisions need no getTextBeforeCursor IPC per key.
    private char lastCommittedChar = 0;
    private String lastTwoChars = "";
    private boolean lastCharKnown = false;
    private View alternatesPopup = null;
    private final List<TextView> alternatesViews = new ArrayList<TextView>();
    private int alternatesSelected = -1;
    // v1.1.1 popup-above-key geometry (ROOT coordinates; the
    // popup is an overlay inside root, never a PopupWindow):
    // slide-to-select maps the finger to the visual grid cell.
    private boolean alternatesCommitReady = false;
    private int altPopupX, altPopupY, altKeyX, altKeyY;
    private int altCols, altCellW, altCellH, altPad;

    // Key-press popup bubble (Gboard-style), created once per rebuild.
    private TextView keyPopup;

    // Suggestion chips are reused across keypresses instead of building
    // new TextViews for every letter.
    private final List<TextView> suggestionChips = new ArrayList<TextView>();
    private TextView suggestionMore;
    private int toolbarMode = -1; // 0 tools, 1 suggestions

    private void loadSettings() {
        vibrationOn = prefs.vibration();
        soundOn = prefs.sound();
        autoCapOn = prefs.autoCap();
        doubleSpaceOn = prefs.doubleSpacePeriod();
        numberRowOn = prefs.numberRow();
        keyPopupOn = prefs.keyPopup();
        keyHintsOn = prefs.showKeyHints();
        keyboardHeightLevel = prefs.keyboardHeight();
        oneHandedMode = prefs.oneHanded();
        smartOn = prefs.smartSuggestions();
        autoCorrectOn = prefs.autoCorrect();
        nextWordOn = prefs.nextWord();
    }

    private void reloadLearnedCache() {
        learnedCache.clear();
        learnedCache.putAll(prefs.learnedWords());
        learnedEnglishCache.clear();
        for (String w : prefs.learnedEnglish().split(" ")) {
            if (!w.isEmpty()) learnedEnglishCache.add(w);
        }
        shortcutsCache = prefs.textShortcuts();
        learnedLoaded = true;
        stripCacheKey = null;
    }

    private String learnedCached(String roman) {
        // Memory only: preloaded on keyboard open, updated on learn.
        if (!learnedLoaded) reloadLearnedCache();
        return learnedCache.get(roman.toLowerCase());
    }

    /** Post a coalesced strip refresh after the current key commit. */
    private void scheduleToolbarUpdate() {
        if (toolbarUpdateScheduled) return;
        toolbarUpdateScheduled = true;
        handler.post(toolbarUpdateRunnable);
    }

    /** Record an editor edit we made, for selection tracking. */
    private void noteEdit(int deleteCount, String insert) {
        int base = expectedSelEnd >= 0 ? expectedSelEnd : lastSelEnd;
        if (base >= 0) {
            expectedSelEnd = Math.max(0,
                base - deleteCount + (insert == null ? 0 : insert.length()));
        }
        if (insert != null && !insert.isEmpty()) {
            lastCommittedChar = insert.charAt(insert.length() - 1);
            lastCharKnown = true;
            String joined = lastTwoChars + insert;
            lastTwoChars = joined.length() > 2
                ? joined.substring(joined.length() - 2) : joined;
        } else if (deleteCount > 0) {
            lastCharKnown = false;
            lastTwoChars = "";
        }
    }

    // ---------------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------------

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        loadSettings();
        reloadLearnedCache();
        density = getResources().getDisplayMetrics().density;
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        layout = prefs.layout();
        clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipListener = new ClipboardManager.OnPrimaryClipChangedListener() {
            @Override public void onPrimaryClipChanged() {
                // Unpinned history: session-only, memory only.
                // Never capture while a password/private field
                // is focused. Pinned clips are explicit (panel).
                String text = currentClipText();
                // v1.2.0: Lipi's own settings tap-to-copy (recent
                // emoji, pinned clip, source URL) is marked and
                // must never be captured into session history.
                if (ClipboardPins.shouldCaptureClip(text, privateField,
                        currentClipMarkedSelf(),
                        prefs.selfCopiedClipToken(),
                        prefs.selfCopiedClipAt(),
                        System.currentTimeMillis(), sessionClips)) {
                    sessionClips.add(0, text);
                    while (sessionClips.size() > 10) sessionClips.remove(sessionClips.size() - 1);
                } else if (text != null && !text.isEmpty()
                        && !ClipboardPins.isSelfClip(text,
                            currentClipMarkedSelf(),
                            prefs.selfCopiedClipToken(),
                            prefs.selfCopiedClipAt(),
                            System.currentTimeMillis())) {
                    // A genuinely different clip replaced Lipi's
                    // own copy; the fallback guard is spent.
                    prefs.clearSelfCopiedClip();
                }
            }
        };
        if (clipboard != null) clipboard.addPrimaryClipChangedListener(clipListener);
        personalPairs = SmartSuggest.parsePersonal(prefs.personalPairs());
        // Load dictionary / frequency / bigram data off the main thread
        // so the first keypress is never blocked (v1.3 smoothness).
        // v1.9: English data (111 KB) loads first on its own
        // thread; it used to wait behind ~5 MB of Bengali data,
        // so early English typing had no real suggestions.
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    EnglishWords.load(getAssets().open("english.txt"));
                    handler.post(new Runnable() {
                        @Override public void run() { updateToolbar(); }
                    });
                } catch (Exception ignored) {
                }
            }
        }, "lipi-english").start();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    smart.load(getAssets().open("words.txt"),
                        getAssets().open("phonetic.txt"),
                        getAssets().open("bigrams.txt"),
                        getAssets().open("romanmap.txt"));
                    handler.post(new Runnable() {
                        @Override public void run() {
                            // v1.4: data arriving must refresh the
                            // strip with real candidates, not just
                            // redraw the stale pre-load list.
                            if (showingNext || !prevWord.isEmpty()) {
                                refreshNextCandidates();
                            }
                            updateToolbar();
                        }
                    });
                } catch (Exception ignored) {
                    // Suggestions fall back to the built-in dictionary.
                }
            }
        }, "lipi-data").start();
    }

    @Override
    public void onDestroy() {
        flushPersonalPairs();
        handler.removeCallbacksAndMessages(null);
        if (clipboard != null && clipListener != null) {
            clipboard.removePrimaryClipChangedListener(clipListener);
        }
        super.onDestroy();
    }

    @Override
    public View onCreateInputView() {
        root = new FrameLayout(this);
        // Alternates popup overlay sits above the top row over
        // the toolbar strip; never clip it to a child bounds.
        root.setClipChildren(false);
        root.setClipToPadding(false);
        // v1.3: keep the keyboard above the gesture/navigation area.
        // v1.2 sat too low and the gesture bar overlapped the space bar.
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                bottomInsetPx = insets.getSystemWindowInsetBottom();
                applyBottomPadding();
                return insets;
            }
        });
        rebuild();
        return root;
    }

    private void applyBottomPadding() {
        if (mainLayout == null) return;
        int pad = Math.max(dp(18), bottomInsetPx + dp(4));
        pad = Math.min(pad, dp(48));
        // v1.9.1: no side padding — edge keys' touch targets
        // reach the screen edge (missed-letter audit).
        mainLayout.setPadding(0, dp(3), 0, pad);
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        prefs = new Prefs(this);
        loadSettings();
        reloadLearnedCache();
        lastSelEnd = -1;
        expectedSelEnd = -2;
        lastCharKnown = false;
        layout = prefs.layout(); // English first, then last used layout
        panel = PANEL_NONE;
        symbolsPage = 0;
        emojiSearchActive = false;
        emojiQuery = "";
        // On a restart of the same field keep the word: its text is
        // already committed and the cursor is still after it. Only a
        // fresh field starts a new word.
        if (!restarting) {
            composer.finish();
            showingNext = false;
            prevWord = "";
            banglaWord.setLength(0);
        }
        shiftState = 0;
        manualShiftOff = false;
        selectMode = false;
        if (info != null) {
            detectFieldType(info);
            editorAction = info.imeOptions & EditorInfo.IME_MASK_ACTION;
            editorImeOptions = info.imeOptions;
            editorActionLabel = info.actionLabel == null ? null
                : info.actionLabel.toString();
            multiline = (info.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        } else {
            privateField = false;
            noSuggestionsField = false;
            editorAction = 0;
            editorImeOptions = 0;
            editorActionLabel = null;
            multiline = false;
        }
        maybeAutoCap();
        if (root != null) rebuild();
        syncSubtypeToLayout();
    }

    // ---------------------------------------------------------------
    // Changing keyboard vs changing Lipi layout (v1.9.2,
    // the user): globe tap keeps Android's own "Change
    // keyboard" dialog (v1.9.1; Lipi's 4 layouts are IME
    // subtypes in res/xml/method.xml, listed with Gboard/other
    // keyboards), while LONG-PRESS SPACEBAR opens Lipi's own
    // layout list to change between Lipi layouts — after
    // v1.9.1 he could not change the Lipi phonetic layout.
    // ---------------------------------------------------------------

    @Override
    public void onCurrentInputMethodSubtypeChanged(
            InputMethodSubtype newSubtype) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype);
        if (newSubtype == null || prefs == null) return;
        int target = Prefs.layoutForSubtype(
            0, newSubtype.getExtraValue());
        if (target < 0 || target == layout) return;
        switchLayout(target, false);
    }

    /** Switch Lipi layout, remember it, and optionally keep
     *  Android's subtype tick in step (layout-list picks). */
    private void switchLayout(int target, boolean syncSubtype) {
        commitComposingBest(false);
        layout = target;
        prefs.setLayout(layout);
        panel = PANEL_NONE;
        symbolsPage = 0;
        shiftState = 0;
        manualShiftOff = false;
        maybeAutoCap();
        if (root != null) rebuild();
        if (syncSubtype) syncSubtypeToLayout();
    }

    /** Long-press spacebar: Lipi's own layout list. */
    private void showLayoutList() {
        panel = PANEL_LAYOUTS;
        rebuild();
    }

    /** Globe tap: Android's own dialog. */
    private void showChangeKeyboardDialog() {
        commitComposingBest(false);
        InputMethodManager imm = (InputMethodManager)
            getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showInputMethodPicker();
        } else {
            Toast.makeText(this, "Keyboard picker unavailable",
                Toast.LENGTH_SHORT).show();
        }
    }

    private InputMethodInfo ownImeInfo(InputMethodManager imm) {
        for (InputMethodInfo info : imm.getInputMethodList()) {
            if (getPackageName().equals(info.getPackageName())) {
                return info;
            }
        }
        return null;
    }

    /** Keep Android's current subtype (the dialog's tick) in
     *  step with the layout chosen in Lipi's Languages page.
     *  Only when that subtype is enabled — after the v1.9.1
     *  update the new subtypes may need enabling once in
     *  Android settings (Languages page links there); until
     *  then the saved layout simply keeps working. */
    private void syncSubtypeToLayout() {
        if (Build.VERSION.SDK_INT < 28) return;
        try {
            InputMethodManager imm = (InputMethodManager)
                getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm == null) return;
            InputMethodSubtype current =
                imm.getCurrentInputMethodSubtype();
            if (current != null && Prefs.layoutForSubtype(
                    0, current.getExtraValue()) == layout) {
                return;
            }
            InputMethodInfo own = ownImeInfo(imm);
            if (own == null) return;
            for (InputMethodSubtype st
                    : imm.getEnabledInputMethodSubtypeList(own, true)) {
                if (Prefs.layoutForSubtype(0,
                        st.getExtraValue()) == layout) {
                    switchInputMethod(own.getId(), st);
                    return;
                }
            }
        } catch (Exception ignored) {
            // Picker still works; layout stays as saved.
        }
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        hideKeyPopup();
        flushPersonalPairs();
        // Nothing to commit: the word is already real text in the editor.
        // Keep the composer state so a finish/start restart cycle of the
        // same field continues the same word instead of splitting it.
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd,
            int newSelStart, int newSelEnd,
            int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd,
            newSelStart, newSelEnd, candidatesStart, candidatesEnd);
        // If the cursor is not where our own edits left it, the user
        // tapped elsewhere (or selected text): forget the composing
        // word instead of ever deleting somebody else's characters.
        // This replaces the per-letter cursor-guard IPC (v1.7 speed);
        // space/backspace/candidate commits still guard explicitly.
        selStart = newSelStart;
        selEnd = newSelEnd;
        if (newSelStart != newSelEnd) {
            // v1.9: a real selection always ends composition,
            // even when expectedSelEnd was unknown (-2).
            composer.finish();
            banglaWord.setLength(0);
            showingNext = false;
            lastCharKnown = false;
            scheduleToolbarUpdate();
        } else if (expectedSelEnd >= 0
                && newSelEnd != expectedSelEnd) {
            composer.finish();
            banglaWord.setLength(0);
            showingNext = false;
            lastCharKnown = false;
        }
        lastSelEnd = newSelEnd;
        expectedSelEnd = newSelEnd;
    }

    private void detectFieldType(EditorInfo info) {
        int type = info.inputType;
        int cls = type & InputType.TYPE_MASK_CLASS;
        int variation = type & InputType.TYPE_MASK_VARIATION;
        privateField = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            || (cls == InputType.TYPE_CLASS_NUMBER
                && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            || (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        noSuggestionsField = privateField
            || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            || variation == InputType.TYPE_TEXT_VARIATION_URI
            || cls == InputType.TYPE_CLASS_NUMBER
            || cls == InputType.TYPE_CLASS_PHONE;
    }

    private boolean systemDark() {
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    // ---------------------------------------------------------------
    // View construction
    // ---------------------------------------------------------------

    private int dp(float v) {
        return Math.round(v * density);
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    /** Key background with the visual gap as a drawable inset,
     *  so the key VIEW fills its whole cell (v1.9.1 missed
     *  letters: margins left 3dp/4dp dead gaps between keys
     *  where a tap hit nothing). Adds a subtle border for crisp
     *  Gboard-style key definition. */
    private InsetDrawable keyBackground(int color) {
        return keyBackground(color, false);
    }

    private InsetDrawable keyBackground(int color, boolean pressed) {
        int fill = pressed ? blendPressed(color) : color;
        GradientDrawable d = rounded(fill, 7);
        int strokeColor = theme.dark
            ? withAlpha(0xFFFFFFFF, pressed ? 0x33 : 0x16)
            : withAlpha(0xFF000000, pressed ? 0x2E : 0x1A);
        d.setStroke(Math.max(1, dp(0.75f)), strokeColor);
        return new InsetDrawable(d,
            dp(1.5f), dp(2), dp(1.5f), dp(2));
    }

    private int blendPressed(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        if (theme.dark) {
            r = Math.min(255, r + 26);
            g = Math.min(255, g + 26);
            b = Math.min(255, b + 26);
        } else {
            r = Math.max(0, r - 24);
            g = Math.max(0, g - 24);
            b = Math.max(0, b - 24);
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Lightweight key TextView that draws a tiny top-right digit
     *  hint (or long-press dot) with zero extra ViewGroup overhead. */
    private static class HintKeyView extends TextView {
        private final android.graphics.Paint hintPaint =
            new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private String cornerHint = null;
        private boolean showDot = false;
        private final float dp;

        HintKeyView(Context ctx, float density, int hintColor) {
            super(ctx);
            this.dp = density;
            hintPaint.setColor(hintColor);
            hintPaint.setTextSize(9.5f * density);
            hintPaint.setTextAlign(android.graphics.Paint.Align.RIGHT);
        }

        void setHints(String digitHint, boolean dotHint) {
            this.cornerHint = digitHint;
            this.showDot = dotHint;
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (cornerHint != null && !cornerHint.isEmpty()) {
                canvas.drawText(cornerHint, getWidth() - 5.5f * dp,
                    12.5f * dp, hintPaint);
            } else if (showDot) {
                canvas.drawCircle(getWidth() - 6.5f * dp,
                    8.5f * dp, 1.8f * dp, hintPaint);
            }
        }
    }

    /** Theme swatch with a contrasting border so a swatch whose colour
     *  matches the background (Deep Green on deep green, white on light)
     *  is still clearly visible. */
    private GradientDrawable swatchDrawable(int color, float radiusDp, boolean selected) {
        GradientDrawable d = rounded(color, radiusDp);
        d.setStroke(dp(selected ? 2.5f : 1.2f),
            selected ? theme.accent : withAlpha(theme.panelText, 0x55));
        return d;
    }

    /** Update letter case + shift key in place. Rebuilding the whole
     *  keyboard view on every keypress (v1.0) tore down the touched view
     *  mid-touch and could restart input, discarding typed text. */
    private int lastLabelShiftState = -1;

    private void refreshKeyLabels() {
        // v1.9: only relabel when shift state actually changed,
        // and only setText when the label differs — this used to
        // touch all ~26 letter views on every space/enter.
        if (shiftState == lastLabelShiftState && shiftView != null) {
            return;
        }
        lastLabelShiftState = shiftState;
        for (int i = 0; i < letterViews.size(); i++) {
            KeyDef k = letterDefs.get(i);
            char c = k.value.charAt(0);
            String label = String.valueOf(shiftState > 0
                ? Character.toUpperCase(c) : c);
            TextView tv = letterViews.get(i);
            if (!label.contentEquals(tv.getText())) tv.setText(label);
            // v1.1.1: English long-press variants follow shift
            // (À when shifted). Top-row keys keep their number.
            if (layout == Prefs.LAYOUT_ENGLISH && k.longDigit == null) {
                k.alternates = EnglishAlternates.forLetter(
                    c, shiftState > 0);
            }
        }
        if (shiftView != null) {
            int bg = shiftState > 0 ? theme.accent : theme.specialBg;
            int fg = shiftState > 0 ? theme.accentText : theme.specialText;
            shiftView.setBackground(keyBackground(bg));
            if (shiftView instanceof ImageView) {
                ((ImageView) shiftView).setImageTintList(
                    ColorStateList.valueOf(fg));
            }
        }
    }

    private View oneHandedRail() {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER);
        rail.setPadding(dp(4), dp(8), dp(4), dp(8));

        TextView expand = new TextView(this);
        expand.setText("\u21C4");
        expand.setTextSize(20);
        expand.setGravity(Gravity.CENTER);
        expand.setTextColor(theme.specialText);
        expand.setBackground(rounded(theme.specialBg, 14));
        expand.setContentDescription("Exit one-handed mode");
        expand.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                prefs.setOneHanded(Prefs.ONE_HAND_OFF);
                rebuild();
            }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(40), dp(44));
        elp.bottomMargin = dp(10);
        rail.addView(expand, elp);

        TextView flip = new TextView(this);
        flip.setText(oneHandedMode == Prefs.ONE_HAND_LEFT ? "\u203A" : "\u2039");
        flip.setTextSize(24);
        flip.setGravity(Gravity.CENTER);
        flip.setTextColor(theme.specialText);
        flip.setBackground(rounded(theme.specialBg, 14));
        flip.setContentDescription("Switch one-handed side");
        flip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                prefs.setOneHanded(oneHandedMode == Prefs.ONE_HAND_LEFT
                    ? Prefs.ONE_HAND_RIGHT : Prefs.ONE_HAND_LEFT);
                rebuild();
            }
        });
        rail.addView(flip, new LinearLayout.LayoutParams(dp(40), dp(44)));
        return rail;
    }

    private void rebuild() {
        if (root == null) return;
        letterViews.clear();
        letterDefs.clear();
        lastLabelShiftState = -1;
        shiftView = null;
        shiftDef = null;
        loadSettings();
        theme = Themes.resolve(prefs.theme(), systemDark());
        dismissAlternates();
        root.removeAllViews();
        handler.removeCallbacks(toolbarUpdateRunnable);
        toolbarUpdateScheduled = false;
        suggestionChips.clear();
        suggestionMore = null;
        toolbarMode = -1;
        root.setBackgroundColor(theme.bg);

        LinearLayout main = new LinearLayout(this);
        mainLayout = main;
        main.setOrientation(LinearLayout.VERTICAL);
        main.setBackgroundColor(theme.bg);
        applyBottomPadding(); // Gboard-range gap above gesture bar

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        main.addView(toolbar, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        updateToolbar();

        View content;
        switch (panel) {
            case PANEL_EMOJI: content = buildEmojiPanel(); break;
            case PANEL_CLIPBOARD: content = buildClipboardPanel(); break;
            case PANEL_THEMES: content = buildThemesPanel(); break;
            case PANEL_SETTINGS: content = buildSettingsPanel(); break;
            case PANEL_EDIT: content = buildEditPanel(); break;
            case PANEL_LAYOUTS: content = buildLayoutPanel(); break;
            case PANEL_SYMBOLS: content = buildSymbolsPanel(); break;
            case PANEL_TOOLBOX: content = buildToolboxPanel(); break;
            default: content = buildKeyboard(); break;
        }
        if (oneHandedMode != Prefs.ONE_HAND_OFF
                && (panel == PANEL_NONE || panel == PANEL_SYMBOLS)) {
            LinearLayout docked = new LinearLayout(this);
            docked.setOrientation(LinearLayout.HORIZONTAL);
            if (oneHandedMode == Prefs.ONE_HAND_RIGHT) {
                docked.addView(oneHandedRail(), new LinearLayout.LayoutParams(
                    dp(54), ViewGroup.LayoutParams.MATCH_PARENT));
                docked.addView(content, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                docked.addView(content, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                docked.addView(oneHandedRail(), new LinearLayout.LayoutParams(
                    dp(54), ViewGroup.LayoutParams.MATCH_PARENT));
            }
            main.addView(docked, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            main.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        root.addView(main, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Key popup bubble, above everything, hidden until a key is held.
        keyPopup = new TextView(this);
        keyPopup.setGravity(Gravity.CENTER);
        keyPopup.setTextSize(27);
        keyPopup.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        keyPopup.setSingleLine(true);
        GradientDrawable bubble = rounded(theme.keyBg, 16);
        bubble.setStroke(dp(1.2f), withAlpha(theme.accent, 0x66));
        keyPopup.setBackground(bubble);
        keyPopup.setTextColor(theme.keyText);
        keyPopup.setElevation(dp(8));
        keyPopup.setVisibility(View.INVISIBLE);
        // Never intercept a touch meant for the key underneath
        // (v1.7 missed-letter audit).
        keyPopup.setClickable(false);
        keyPopup.setFocusable(false);
        root.addView(keyPopup, new FrameLayout.LayoutParams(dp(50), dp(50)));
    }

    // Reused location arrays: no allocation per keypress (v1.9).
    private final int[] popupKeyLoc = new int[2];
    private final int[] popupRootLoc = new int[2];

    private void showKeyPopup(View key, String label) {
        showKeyPopup(key, label, false);
    }

    private void showKeyPopup(View key, String label,
            boolean force) {
        if (!keyPopupOn && !force) return;
        if (keyPopup == null || root == null || label == null || label.isEmpty()) return;
        keyPopup.setText(label);
        key.getLocationInWindow(popupKeyLoc);
        root.getLocationInWindow(popupRootLoc);
        int w = dp(50);
        int h = dp(50);
        int x = popupKeyLoc[0] - popupRootLoc[0]
            + key.getWidth() / 2 - w / 2;
        int maxX = Math.max(0, root.getWidth() - w);
        x = Math.max(0, Math.min(x, maxX)); // clamp q/p edge columns
        int y = popupKeyLoc[1] - popupRootLoc[1] - h - dp(2);
        if (y < 0) y = 0; // top row: bubble sits over the toolbar strip
        // v1.9 lag fix: translation only, instant alpha, popup
        // stays INVISIBLE (not GONE) and is never bringToFront()ed
        // — that forced a full keyboard measure/layout pass on
        // every single letter. It is added last in rebuild(), so
        // it is already front-most.
        keyPopup.setTranslationX(x);
        keyPopup.setTranslationY(y);
        keyPopup.setAlpha(1f);
        if (keyPopup.getVisibility() != View.VISIBLE) {
            keyPopup.setVisibility(View.VISIBLE);
        }
    }

    private void hideKeyPopup() {
        if (keyPopup != null
                && keyPopup.getVisibility() != View.INVISIBLE) {
            keyPopup.setVisibility(View.INVISIBLE);
        }
    }

    /** Toolbox button (v1.9.2): clean monochrome Gboard-style
     *  vector icon tinted to match the theme, replacing the
     *  colourful emoji-style glyphs (the user's screenshot).
     *  Active tool gets the special-key highlight behind it. */
    private ImageView toolbarButton(int iconRes, String description,
            final int targetPanel) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setImageTintList(ColorStateList.valueOf(
            Themes.toolboxTint(theme)));
        iv.setContentDescription(description);
        if (panel == targetPanel && targetPanel != PANEL_NONE) {
            iv.setBackground(rounded(theme.specialBg, 10));
        }
        iv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                panel = (panel == targetPanel) ? PANEL_NONE : targetPanel;
                if (panel != PANEL_EMOJI) emojiSearchActive = false;
                rebuild();
            }
        });
        return iv;
    }

    // Candidate kinds for the suggestion strip.
    private static final int CAND_COMPOSING = 0;
    private static final int CAND_NEXT = 1;
    private static final int CAND_BANGLA = 2;
    private int candidateKind = CAND_COMPOSING;

    private List<String> toolbarCandidates() {
        if (noSuggestionsField || panel != PANEL_NONE) return null;
        if (!composer.isEmpty()) {
            candidateKind = CAND_COMPOSING;
            return currentSuggestions();
        }
        if (showingNext && nextWordOn && !nextCandidates.isEmpty()) {
            candidateKind = CAND_NEXT;
            return nextCandidates;
        }
        if (Prefs.isBanglaDirect(layout)) {
            String bn = banglaWord.toString();
            String shortcut = (privateField || noSuggestionsField)
                ? null : TextShortcuts.find(shortcutsCache, bn);
            // v1.2.0: literal typed word keeps a visible slot
            // beside the shortcut expansion.
            List<String> out = SuggestionStrip
                .prependShortcutKeepingLiteral(shortcut,
                    SuggestionStrip.banglaCandidates(bn, smart, smartOn),
                    bn);
            if (!out.isEmpty()) {
                candidateKind = CAND_BANGLA;
                return out;
            }
        }
        return null;
    }

    private void updateToolbar() {
        if (toolbar == null) return;
        List<String> candidates = toolbarCandidates();
        boolean showSuggestions = candidates != null && !candidates.isEmpty();
        if (showSuggestions) {
            if (toolbarMode != 1) {
                toolbar.removeAllViews();
                suggestionChips.clear();
                // v1.1.0: 4-square window beside the suggestion
                // box opens the toolbox while typing.
                ImageView grid = new ImageView(this);
                grid.setImageResource(R.drawable.ic_grid);
                grid.setScaleType(ImageView.ScaleType.CENTER);
                grid.setImageTintList(ColorStateList.valueOf(
                    Themes.toolboxTint(theme)));
                grid.setContentDescription("Toolbox");
                grid.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        feedback(v);
                        panel = PANEL_TOOLBOX;
                        rebuild();
                    }
                });
                toolbar.addView(grid, new LinearLayout.LayoutParams(
                    dp(46), dp(44)));
                // 3 Bengali candidates + roman keep-option (v1.4;
                // v1.3 roman replaced the 3rd Bengali candidate).
                for (int i = 0; i < 4; i++) {
                    if (i > 0) {
                        View div = new View(this);
                        div.setBackgroundColor(withAlpha(theme.toolbarText, 0x22));
                        LinearLayout.LayoutParams dlp =
                            new LinearLayout.LayoutParams(Math.max(1, dp(0.75f)), dp(20));
                        dlp.gravity = Gravity.CENTER_VERTICAL;
                        toolbar.addView(div, dlp);
                    }
                    final int index = i;
                    TextView chip = new TextView(this);
                    chip.setTextSize(i == 0 ? 16.5f : 16f);
                    if (i == 0) {
                        chip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                        chip.setBackground(new InsetDrawable(
                            rounded(withAlpha(theme.specialBg, theme.dark ? 0xA8 : 0x80), 10),
                            dp(3), dp(6), dp(3), dp(6)));
                    }
                    chip.setGravity(Gravity.CENTER);
                    chip.setSingleLine(true);
                    chip.setPadding(dp(4), 0, dp(4), 0);
                    // v1.9: a long gibberish word ellipsizes inside
                    // its chip instead of overflowing the strip.
                    chip.setEllipsize(TextUtils.TruncateAt.END);
                    chip.setMaxLines(1);
                    chip.setTextColor(theme.suggestionText);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            feedback(v);
                            CharSequence text =
                                suggestionChips.get(index).getText();
                            if (text != null && text.length() > 0) {
                                if (candidateKind == CAND_NEXT) {
                                    commitNextWord(text.toString());
                                } else if (candidateKind == CAND_BANGLA) {
                                    commitBanglaCandidate(text.toString());
                                } else {
                                    commitCandidate(text.toString(), true);
                                }
                            }
                        }
                    });
                    suggestionChips.add(chip);
                    toolbar.addView(chip,
                        new LinearLayout.LayoutParams(0, dp(44), 1f));
                }
                toolbarMode = 1;
            }
            // Per keypress: only text/visibility change, no new views.
            for (int i = 0; i < suggestionChips.size(); i++) {
                TextView chip = suggestionChips.get(i);
                if (i < candidates.size()) {
                    // Only touch the view when text actually changes:
                    // no relayout stutter while typing (v1.3).
                    if (!candidates.get(i).contentEquals(chip.getText())) {
                        chip.setText(candidates.get(i));
                    }
                    if (chip.getVisibility() != View.VISIBLE) {
                        chip.setVisibility(View.VISIBLE);
                    }
                } else if (chip.getVisibility() != View.GONE) {
                    chip.setVisibility(View.GONE);
                }
            }
        } else if (toolbarMode != 0) {
            toolbar.removeAllViews();
            // Full Gboard-style toolbar, monochrome theme-tinted
            // icons (v1.9.2). Lipi tools only — no translate
            // (offline), no voice typing (v1.1.1: removed
            // completely; Lipi has no native voice typing).
            // Five tools share the row evenly: emoji, clipboard,
            // theme, edit, settings.
            int[][] tools = {
                {R.drawable.ic_tool_emoji, PANEL_EMOJI},
                {R.drawable.ic_tool_clipboard, PANEL_CLIPBOARD},
                {R.drawable.ic_tool_theme, PANEL_THEMES},
                {R.drawable.ic_tool_edit, PANEL_EDIT},
                {R.drawable.ic_tool_settings, PANEL_SETTINGS},
            };
            String[] toolNames = {"Emoji", "Clipboard", "Themes",
                "Text editing", "Settings"};
            for (int i = 0; i < tools.length; i++) {
                ImageView btn = toolbarButton(tools[i][0],
                    toolNames[i], tools[i][1]);
                toolbar.addView(btn, new LinearLayout.LayoutParams(0, dp(44), 1f));
            }
            toolbarMode = 0;
        }
    }

    private List<String> currentSuggestions() {
        String word = composer.roman();
        String learnedForKey = privateField ? null : learnedCached(word);
        String cacheKey = layout + "|" + word + "|" + learnedForKey
            + "|" + smart.isLoaded() + "|" + EnglishWords.isLoaded()
            + "|" + learnedEnglishCache.size()
            + "|" + shortcutsCache.size()
            + "|" + smartOn + "|" + autoCorrectOn
            + "|" + privateField + "|" + noSuggestionsField;
        if (cacheKey.equals(stripCacheKey) && stripCacheValue != null) {
            return stripCacheValue;
        }
        List<String> result = computeSuggestions(word, learnedForKey);
        stripCacheKey = cacheKey;
        stripCacheValue = result;
        return result;
    }

    private List<String> prependShortcut(String word, List<String> base) {
        if (privateField || noSuggestionsField) return base;
        String expansion = TextShortcuts.find(shortcutsCache, word);
        if (expansion == null) return base;
        // v1.2.0: the literal/roman keep-option must stay visible
        // in the 4-chip strip beside the expansion.
        return SuggestionStrip.prependShortcutKeepingLiteral(
            expansion, base, word);
    }

    private List<String> computeSuggestions(String word,
            String learnedForKey) {
        if (layout == Prefs.LAYOUT_ENGLISH) {
            // v1.8 English suggestions: completions + corrections,
            // gated by the same Smart suggestions toggle; password/
            // email/URL fields never reach here (toolbarCandidates
            // returns null for noSuggestionsField).
            List<String> out = new ArrayList<String>();
            if (!smartOn || privateField || noSuggestionsField) {
                return prependShortcut(word, out);
            }
            // v1.9: contraction leads the strip (cant -> can't
            // first, typed form second to tap back).
            String contraction = EnglishWords.contractionFor(word);
            if (contraction != null) {
                out.add(applyShiftCase(word, contraction));
            }
            out.add(word);
            for (String s : EnglishWords.suggest(
                    word, learnedEnglishCache, 3)) {
                if (out.size() >= 4) break;
                String cased = applyShiftCase(word, s);
                if (!out.contains(cased)) out.add(cased);
            }
            return prependShortcut(word, out);
        }
        int mode = layout == Prefs.LAYOUT_AVRO
            ? Transliteration.MODE_AVRO : Transliteration.MODE_GOOGLE;
        String learned = learnedForKey;
        // v1.4: strip logic lives in SuggestionStrip (unit-tested
        // through a simulated editor with the user's examples).
        return prependShortcut(word, SuggestionStrip.phoneticCandidates(
            word, mode, learned, smart, smartOn && !privateField,
            autoCorrectOn && layout == Prefs.LAYOUT_GOOGLE
                && !privateField && !noSuggestionsField));
    }

    /** Learn prev->next on this phone only; never private fields. */
    private void learnPair(String prev, String next) {
        if (privateField || noSuggestionsField || !nextWordOn) return;
        if (prev == null || next == null || prev.isEmpty() || next.isEmpty()) return;
        SmartSuggest.learnPair(personalPairs, prev, next);
        // v1.9: serializing up to 2000 pairs + SharedPreferences
        // write on every space was synchronous lag. Mark dirty;
        // flush on finish / debounced.
        personalPairsDirty = true;
        handler.removeCallbacks(flushPersonalRunnable);
        handler.postDelayed(flushPersonalRunnable, 4000);
    }

    private final Runnable flushPersonalRunnable = new Runnable() {
        @Override public void run() { flushPersonalPairs(); }
    };

    private void flushPersonalPairs() {
        if (!personalPairsDirty) return;
        personalPairsDirty = false;
        prefs.setPersonalPairs(
            SmartSuggest.serializePersonal(personalPairs));
    }

    private void refreshNextCandidates() {
        if (layout == Prefs.LAYOUT_ENGLISH) {
            // v1.9 English next-word (I -> am, am -> a/the...).
            nextCandidates = (nextWordOn && !privateField
                    && !noSuggestionsField)
                ? EnglishWords.nextWords(prevWord, personalPairs, 3)
                : new ArrayList<String>();
        } else {
            nextCandidates = SuggestionStrip.nextCandidates(prevWord,
                smart, personalPairs,
                nextWordOn && !privateField && !noSuggestionsField);
        }
        showingNext = !nextCandidates.isEmpty();
    }

    private void commitNextWord(String word) {
        if (getCurrentInputConnection() == null) return;
        learnPair(prevWord, word);
        commitDirect(word + " ");
        prevWord = word;
        banglaWord.setLength(0);
        refreshNextCandidates();
        maybeAutoCap();
        refreshKeyLabels();
        scheduleToolbarUpdate();
    }

    private void commitBanglaCandidate(String word) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (banglaWord.length() > 0) {
            // Only replace when the editor still ends with our word.
            CharSequence before =
                ic.getTextBeforeCursor(banglaWord.length(), 0);
            if (before != null
                    && before.toString().equals(banglaWord.toString())) {
                ic.deleteSurroundingText(banglaWord.length(), 0);
                noteEdit(banglaWord.length(), "");
            }
        }
        learnPair(prevWord, word);
        commitDirect(word + " ");
        prevWord = word;
        banglaWord.setLength(0);
        refreshNextCandidates();
        scheduleToolbarUpdate();
    }

    /** Last Bengali word before the cursor (for next-word after
     *  existing text / বাংলা space). */
    private String wordBeforeCursor() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence before = ic.getTextBeforeCursor(40, 0);
        if (before == null) return "";
        String text = before.toString().trim();
        int end = text.length();
        int start = end;
        while (start > 0) {
            char c = text.charAt(start - 1);
            if ((c >= '\u0980' && c <= '\u09FF')
                    || Character.isLetter(c) || c == '\'') start--;
            else break;
        }
        return text.substring(start, end);
    }

    private String applyShiftCase(String roman, String s) {
        if (s.isEmpty() || roman.isEmpty()) return s;
        if (s.equals("i")) return "I";
        if (s.startsWith("i'")) return "I" + s.substring(1);
        // Caps lock / all-caps typing: KEYB -> KEYBOARD.
        if (roman.length() > 1
                && roman.equals(roman.toUpperCase())) {
            return s.toUpperCase();
        }
        // Sentence start / shifted first letter: Keyb -> Keyboard.
        if (Character.isUpperCase(roman.charAt(0))) {
            return Character.toUpperCase(s.charAt(0)) + s.substring(1);
        }
        return s;
    }

    // ---------------------------------------------------------------
    // Keys
    // ---------------------------------------------------------------

    private static final int STYLE_NORMAL = 0;
    private static final int STYLE_SPECIAL = 1;
    private static final int STYLE_SPACE = 2;
    private static final int STYLE_ACCENT = 3;
    private static final int STYLE_ACCENT_TEXT = 4; // vowel row, ক্ষ

    private static class KeyDef {
        String label; String action; String value; float weight; int style;
        String[] alternates; int iconRes;
        String longDigit; // v1.9.1 top-row long-press number
        KeyDef(String label, String action, String value, float weight, int style) {
            this.label = label; this.action = action; this.value = value;
            this.weight = weight; this.style = style;
        }
        KeyDef alt(String... alts) { this.alternates = alts; return this; }
        KeyDef digit(String d) { this.longDigit = d; return this; }
        KeyDef icon(int res) { this.iconRes = res; this.label = ""; return this; }
    }

    private int scaledDp(int baseDp) {
        return Math.max(dp(30), Math.round(dp(baseDp) * Prefs.heightScale(keyboardHeightLevel)));
    }

    private LinearLayout keyRow(List<KeyDef> keys) {
        return keyRow(keys, 50);
    }

    private LinearLayout keyRow(List<KeyDef> keys, int heightDp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int rowHeightPx = scaledDp(heightDp);
        // v1.9.1 missed letters: key views fill their whole
        // cell with NO margins (the visual gap is a background
        // inset, see keyBackground). Before, 1.5dp side + 2dp
        // top/bottom margins left dead strips between keys
        // where a tap hit nothing and the letter was missed.
        KeyDef firstReal = null;
        KeyDef lastReal = null;
        for (KeyDef k : keys) {
            if (!k.action.equals("spacer")) {
                if (firstReal == null) firstReal = k;
                lastReal = k;
            }
        }
        for (KeyDef k : keys) {
            if (k.action.equals("spacer")) {
                // Half-key inset (Gboard geometry), but NOT dead:
                // a tap here types the nearest letter (a / l),
                // like Gboard's full-cell touch targets.
                final KeyDef neighbour =
                    (row.getChildCount() == 0) ? firstReal : lastReal;
                View spacer = new View(this);
                spacer.setOnTouchListener(new View.OnTouchListener() {
                    @Override public boolean onTouch(View v,
                            MotionEvent e) {
                        int masked = e.getActionMasked();
                        if ((masked == MotionEvent.ACTION_DOWN
                                || masked
                                    == MotionEvent.ACTION_POINTER_DOWN)
                                && neighbour != null) {
                            dismissAlternates();
                            onKey(neighbour);
                            feedback(v);
                        }
                        return true;
                    }
                });
                row.addView(spacer,
                    new LinearLayout.LayoutParams(0, rowHeightPx, k.weight));
                continue;
            }
            View tv = makeKey(k);
            if (k.action.equals("letter")) {
                letterViews.add((TextView) tv);
                letterDefs.add(k);
            } else if (k.action.equals("shift")) {
                shiftView = tv;
                shiftDef = k;
            }
            row.addView(tv,
                new LinearLayout.LayoutParams(0, rowHeightPx, k.weight));
        }
        return row;
    }

    private View makeKey(final KeyDef k) {
        final int bg, fg;
        switch (k.style) {
            case STYLE_SPECIAL: bg = theme.specialBg; fg = theme.specialText; break;
            case STYLE_SPACE: bg = theme.spaceBg; fg = theme.spaceText; break;
            case STYLE_ACCENT: bg = theme.accent; fg = theme.accentText; break;
            case STYLE_ACCENT_TEXT: bg = theme.keyBg; fg = theme.accent; break;
            default: bg = theme.keyBg; fg = theme.keyText; break;
        }
        final View tv;
        if (k.iconRes != 0) {
            // v1.9 centred icons: an ImageView with CENTER scale
            // type centres the drawable in the key exactly. The
            // old TextView compound drawable sat off-centre
            // (User report: shift/delete/enter not perfectly middle).
            ImageView iv = new ImageView(this);
            iv.setImageResource(k.iconRes);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            iv.setImageTintList(ColorStateList.valueOf(fg));
            iv.setBackground(keyBackground(bg));
            iv.setPadding(0, 0, 0, 0);
            iv.setContentDescription(k.action);
            tv = iv;
        } else {
            HintKeyView text = new HintKeyView(this, density,
                withAlpha(fg, theme.dark ? 0x99 : 0x7A));
            text.setText(k.label);
            text.setGravity(Gravity.CENTER);
            text.setSingleLine(true);
            text.setBackground(keyBackground(bg));
            text.setTextColor(fg);
            if (keyHintsOn && !k.action.equals("space")) {
                String dHint = (!numberRowOn && k.longDigit != null) ? k.longDigit : null;
                boolean dot = (dHint == null) && k.alternates != null
                    && k.alternates.length > 0
                    && (k.action.equals("bangla") || k.action.equals("direct")
                        || (k.action.equals("letter") && layout == Prefs.LAYOUT_AVRO));
                text.setHints(dHint, dot);
            }
            boolean bengaliLabel = k.label.length() > 0
                && k.label.charAt(0) >= '\u0980'
                && k.label.charAt(0) <= '\u09FF';
            text.setTextSize(k.action.equals("space") ? 15
                : k.label.startsWith("◌") || k.label.equals("্‌") ? 20
                : bengaliLabel && k.label.length() <= 3 ? 19
                : k.label.length() > 4 ? 13
                : (k.label.length() > 1 ? 15 : 20));
            tv = text;
        }
        final boolean waitForUp = k.action.equals("space")
            || k.action.equals("globe");
        tv.setOnTouchListener(new View.OnTouchListener() {
            // v1.7: every pointer counts. The old listener only
            // handled ACTION_DOWN, so a second thumb landing while
            // the first was still down (ACTION_POINTER_DOWN) was
            // ignored — the user's missed letters / double press.
            private final KeyTouchLogic touch =
                new KeyTouchLogic(waitForUp);
            private Runnable longPress;
            private Runnable repeat;
            private float downX;
            private float downY;
            private int swipeSteps;
            private boolean alternatesFired;
            private String[] touchAlternates;

            @Override public boolean onTouch(View v, MotionEvent e) {
                int masked = e.getActionMasked();
                int pointerId = e.getPointerId(e.getActionIndex());
                switch (masked) {
                    case MotionEvent.ACTION_DOWN:
                    case MotionEvent.ACTION_POINTER_DOWN: {
                        boolean firstPointer = touch.activeCount() == 0;
                        int decision = touch.onEvent(masked, pointerId);
                        if (decision == KeyTouchLogic.NONE
                                && !waitForUp) return true;
                        if (firstPointer) {
                            int pressBg = (k.action.equals("shift") && shiftState > 0)
                                ? theme.accent : bg;
                            v.setBackground(keyBackground(pressBg, true));
                            downX = e.getX(e.getActionIndex());
                            downY = e.getY(e.getActionIndex());
                            swipeSteps = 0;
                            // Snapshot now: a one-shot shift is
                            // consumed by this letter, and the
                            // label refresh would otherwise swap
                            // À variants back to à mid-hold.
                            touchAlternates = k.alternates;
                        }
                        dismissAlternates();
                        if (!waitForUp) {
                            // Instant: commit the letter FIRST, then
                            // haptic/popup. Nothing (feedback, popup
                            // geometry, suggestions) delays the text.
                            String popup = (k.action.equals("letter")
                                    || k.action.equals("bangla")
                                    || k.action.equals("direct"))
                                ? popupLabel(k) : null;
                            onKey(k);
                            feedback(v);
                            if (popup != null) showKeyPopup(v, popup);
                        } else {
                            feedback(v);
                        }
                        if (firstPointer && k.longDigit != null) {
                            // v1.9.1 long-press number (the user's
                            // screenshot: hold e, popup shows 3).
                            // The letter already typed instantly
                            // on touch-down; holding replaces it
                            // with the digit — never letter+digit.
                            // Quick tap = letter only, no waiting.
                            final View keyView = v;
                            longPress = new Runnable() {
                                @Override public void run() {
                                    touch.markLongFired();
                                    onAlternate(k, k.longDigit);
                                    feedback(keyView);
                                    showKeyPopup(keyView,
                                        k.longDigit, true);
                                }
                            };
                            handler.postDelayed(longPress, 350);
                        } else if (firstPointer
                                && touchAlternates != null
                                && touchAlternates.length > 0) {
                            final View keyView = v;
                            final String[] alts = touchAlternates;
                            longPress = new Runnable() {
                                @Override public void run() {
                                    touch.markLongFired();
                                    alternatesFired = true;
                                    hideKeyPopup();
                                    showAlternates(k, keyView, alts);
                                }
                            };
                            handler.postDelayed(longPress, 400);
                        } else if (firstPointer && waitForUp) {
                            // v1.9.2: long-press SPACEBAR opens
                            // Lipi's own layout list; long-press
                            // globe keeps Android's dialog.
                            // (Space swipe cancels this below,
                            // so cursor swipe still works.)
                            final boolean spaceKey =
                                k.action.equals("space");
                            longPress = new Runnable() {
                                @Override public void run() {
                                    touch.markLongFired();
                                    if (emojiSearchActive
                                            && panel == PANEL_EMOJI) {
                                        // Stay in emoji search; exit
                                        // search to switch layouts.
                                        return;
                                    }
                                    if (spaceKey) showLayoutList();
                                    else showChangeKeyboardDialog();
                                }
                            };
                            handler.postDelayed(longPress, 450);
                        }
                        if (firstPointer && k.action.equals("back")) {
                            repeat = new Runnable() {
                                @Override public void run() {
                                    if (touch.activeCount() == 0) return;
                                    doBackspace();
                                    handler.postDelayed(this, 50);
                                }
                            };
                            handler.postDelayed(repeat, 400);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_MOVE: {
                        if (k.action.equals("space")
                                && emojiSearchActive
                                && panel == PANEL_EMOJI) {
                            // Emoji search: space swipe must never
                            // move the host editor cursor.
                        } else if (k.action.equals("space")) {
                            int idx = e.findPointerIndex(pointerId);
                            if (idx < 0) idx = 0;
                            int steps = (int) ((e.getX(idx) - downX)
                                / dp(24));
                            while (swipeSteps < steps) {
                                moveCursor(1); swipeSteps++;
                            }
                            while (swipeSteps > steps) {
                                moveCursor(-1); swipeSteps--;
                            }
                            if (swipeSteps != 0) {
                                touch.markSwiped();
                                // A cursor swipe must never turn
                                // into the long-press dialog.
                                if (longPress != null) {
                                    handler.removeCallbacks(longPress);
                                    longPress = null;
                                }
                            }
                        } else if (alternatesFired
                                && alternatesPopup != null
                                && touchAlternates != null) {
                            // Slide to choose (v1.1.0, geometry
                            // v1.1.1): the finger's root position
                            // picks the visual grid cell above the
                            // key; release types it. Sliding along
                            // the key row picks the bottom row,
                            // sliding up picks rows above. No slide
                            // = popup stays for a tap, as before.
                            int idx = e.findPointerIndex(pointerId);
                            if (idx >= 0) {
                                float dx = e.getX(idx) - downX;
                                float dy = e.getY(idx) - downY;
                                if (Math.hypot(dx, dy) > dp(10)) {
                                    int sel = PopupGeometry.indexAt(
                                        altKeyX + (int) e.getX(idx),
                                        altKeyY + (int) e.getY(idx),
                                        altPopupX, altPopupY,
                                        touchAlternates.length, altCols,
                                        altCellW, altCellH, altPad);
                                    highlightAlternate(sel, true);
                                }
                            }
                        } else if (longPress != null) {
                            // Sliding off the key cancels alternates,
                            // so a slow drag never pops a menu that
                            // then eats the next tap.
                            int idx = e.findPointerIndex(pointerId);
                            if (idx >= 0
                                    && (Math.abs(e.getX(idx) - downX)
                                            > dp(18)
                                        || Math.abs(e.getY(idx) - downY)
                                            > dp(18))) {
                                handler.removeCallbacks(longPress);
                                longPress = null;
                            }
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_POINTER_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        int decision = touch.onEvent(masked, pointerId);
                        if (touch.activeCount() == 0) {
                            int restBg = (k.action.equals("shift") && shiftState > 0)
                                ? theme.accent : bg;
                            v.setBackground(keyBackground(restBg, false));
                            hideKeyPopup();
                            if (longPress != null) {
                                handler.removeCallbacks(longPress);
                                longPress = null;
                            }
                            if (repeat != null) {
                                handler.removeCallbacks(repeat);
                                repeat = null;
                            }
                        }
                        // Slide-select release types the chosen
                        // alternate exactly once.
                        if (alternatesFired
                                && alternatesCommitReady
                                && alternatesSelected >= 0
                                && touchAlternates != null
                                && alternatesSelected
                                    < touchAlternates.length) {
                            String alt =
                                touchAlternates[alternatesSelected];
                            dismissAlternates();
                            onAlternate(k, alt);
                        }
                        alternatesFired = false;
                        // Only space (swipe cursor) and globe act on
                        // lift; everything else fired on touch down.
                        if (decision == KeyTouchLogic.RELEASE_ACT) {
                            onKey(k);
                        }
                        return true;
                    }
                    default:
                        return false;
                }
            }
        });
        return tv;
    }

    private String popupLabel(KeyDef k) {
        if (k.action.equals("letter")) {
            char c = k.value.charAt(0);
            if (shiftState > 0) c = Character.toUpperCase(c);
            return String.valueOf(c);
        }
        if (k.action.equals("bangla")) return k.label; // ফলা/ঁ dotted form
        return k.value;
    }

    private void dismissAlternates() {
        if (alternatesPopup != null && alternatesPopup.getParent() == root) {
            root.removeView(alternatesPopup);
        }
        alternatesPopup = null;
        alternatesViews.clear();
        alternatesSelected = -1;
        alternatesCommitReady = false;
    }

    /** Highlight the alternate under the sliding finger.
     *  ready=false is the default highlight only (first
     *  alternate, like Gboard's à): releasing without sliding
     *  leaves the popup up for a tap instead of typing it. */
    private void highlightAlternate(int index, boolean ready) {
        alternatesSelected = index;
        alternatesCommitReady = ready;
        for (int i = 0; i < alternatesViews.size(); i++) {
            TextView tv = alternatesViews.get(i);
            boolean sel = i == index;
            tv.setBackground(rounded(sel ? theme.accent : theme.keyBg, 8));
            tv.setTextColor(sel ? theme.accentText : theme.keyText);
        }
    }

    /** Long-press alternates popup ABOVE the pressed key
     *  (v1.1.1). Rendered as an overlay INSIDE the keyboard
     *  root (FrameLayout margins in root coordinates), so
     *  its bottom edge is always above the key top and it
     *  can never flip below over the spacebar. The earlier
     *  PopupWindow version passed screen Y to
     *  showAtLocation(), whose offsets are IME-window
     *  relative; Android clamped it to the keyboard bottom
     *  (user screenshots: J/+/\u09a5/&/# popup below the key).
     *  Top-row keys (only the toolbar strip above them) get
     *  ONE full-height row of alternates distributed across
     *  the width: the old 2-row grid was squeezed into the
     *  strip and fractions clipped half-height (user
     *  screenshot: long-press 1). Other rows keep the grid,
     *  primary alternates on the bottom row nearest the
     *  finger. */
    private void showAlternates(final KeyDef k, View keyView,
            final String[] alts) {
        dismissAlternates();
        if (root == null) return;
        int count = alts.length;

        // Key bounds in ROOT coordinates (same space the
        // overlay is laid out and drawn in).
        int[] keyLoc = new int[2];
        int[] rootLoc = new int[2];
        keyView.getLocationInWindow(keyLoc);
        root.getLocationInWindow(rootLoc);
        altKeyX = keyLoc[0] - rootLoc[0];
        altKeyY = keyLoc[1] - rootLoc[1];
        boolean topRow = PopupGeometry.isTopRow(altKeyY, dp(46));
        altCols = PopupGeometry.columnsFor(count, altKeyY, dp(46));
        int rows = PopupGeometry.rows(count, altCols);
        int cellDp = count > 6 ? 44 : 46;
        // Crowded top row: ask for wide cells so fitInRoot
        // distributes the single row across the full width.
        int cellW = (topRow && count >= 7) ? dp(72) : dp(cellDp + 4);
        altPad = topRow ? dp(3) : dp(6);
        int[] fit = PopupGeometry.fitInRoot(
            altKeyX + keyView.getWidth() / 2, altKeyY,
            count, altCols, cellW, dp(54), altPad,
            root.getWidth(), dp(4), topRow ? dp(2) : dp(4));
        altPopupX = fit[0];
        altPopupY = fit[1];
        int popupW = fit[2];
        int popupH = fit[3];
        altCellW = fit[4];
        altCellH = fit[5];

        LinearLayout popup = new LinearLayout(this);
        popup.setOrientation(LinearLayout.VERTICAL);
        popup.setBackground(rounded(theme.panelBg, 14));
        popup.setPadding(altPad, altPad, altPad, altPad);
        popup.setElevation(dp(6));
        popup.setClipChildren(false);
        popup.setClipToPadding(false);
        // Only the alternate cells consume touches; the
        // container must not eat a tap meant for a key
        // (v1.9.1 missed-letter audit). A tap on another key
        // reaches that key, whose touch-down dismisses this
        // popup and types (no missed letter).
        popup.setClickable(false);
        popup.setFocusable(false);
        TextView[] cells = new TextView[count];
        for (int r = 0; r < rows; r++) {
            LinearLayout rowView = new LinearLayout(this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setClipChildren(false);
            rowView.setClipToPadding(false);
            int chunk = rows - 1 - r;
            int chunkSize = Math.min(altCols, count - chunk * altCols);
            for (int c = 0; c < chunkSize; c++) {
                final int index = chunk * altCols + c;
                final String alt = alts[index];
                TextView tv = new TextView(this);
                cells[index] = tv;
                tv.setText(alt);
                tv.setTextSize(altCellH >= dp(32) ? 19 : 16);
                tv.setSingleLine(true);
                tv.setGravity(Gravity.CENTER);
                tv.setTextColor(theme.keyText);
                tv.setBackground(rounded(theme.keyBg, 8));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    Math.max(1, altCellW - dp(4)),
                    Math.max(1, altCellH - dp(4)));
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                tv.setLayoutParams(lp);
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        feedback(v);
                        dismissAlternates();
                        onAlternate(k, alt);
                    }
                });
                rowView.addView(tv);
            }
            popup.addView(rowView);
        }
        alternatesViews.clear();
        for (TextView tv : cells) alternatesViews.add(tv);
        alternatesPopup = popup;

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
            popupW, popupH);
        flp.gravity = Gravity.TOP | Gravity.LEFT;
        flp.leftMargin = altPopupX;
        flp.topMargin = altPopupY;
        root.addView(popup, flp);
        highlightAlternate(0, false);
        // Never let a forgotten alternates menu eat later taps.
        final View shown = popup;
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (alternatesPopup == shown) dismissAlternates();
            }
        }, 3500);
    }

    private void onAlternate(KeyDef k, String alt) {
        if (emojiSearchActive && panel == PANEL_EMOJI) {
            // Replace the base character inside the search query
            // only; the host editor is never touched.
            int del = Math.min(emojiQueryLastAppend,
                emojiQuery.length());
            if (del > 0) {
                emojiQuery = emojiQuery.substring(
                    0, emojiQuery.length() - del);
            }
            appendEmojiQuery(alt);
            return;
        }
        // The base character already committed on touch down (v1.2 speed),
        // so a long-press alternate replaces it instead of appending.
        if (k.action.equals("direct")) {
            // Number/symbol key: replace the base symbol.
            InputConnection ic = getCurrentInputConnection();
            if (ic != null && k.value != null && !k.value.isEmpty()) {
                ic.deleteSurroundingText(k.value.length(), 0);
                noteEdit(k.value.length(), "");
            }
            commitDirect(alt);
            banglaWord.setLength(0);
        } else if (Prefs.isBanglaDirect(layout)) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null && lastBanglaCommitLength > 0) {
                ic.deleteSurroundingText(lastBanglaCommitLength, 0);
                noteEdit(lastBanglaCommitLength, "");
                if (banglaWord.length() >= lastBanglaCommitLength) {
                    banglaWord.setLength(banglaWord.length() - lastBanglaCommitLength);
                } else {
                    banglaWord.setLength(0);
                }
            }
            commitDirect(alt);
            banglaWord.append(alt);
            lastBanglaCommitLength = alt.length();
        } else if (k.action.equals("punct")) {
            InputConnection ic = getCurrentInputConnection();
            int delLen = (k.value != null && !k.value.isEmpty()) ? k.value.length() : 1;
            if (ic != null) {
                ic.deleteSurroundingText(delLen, 0);
                noteEdit(delLen, "");
            }
            commitDirect(alt);
        } else if (k.action.equals("letter")
                && layout == Prefs.LAYOUT_ENGLISH
                && !noSuggestionsField) {
            // v1.1.1 styled letter (à, ñ, ß...): replace the
            // base letter inside the composing word, so the
            // word continues (fà + ...), the strip keeps the
            // typed form, and nothing extra is learned: space
            // commits the typed word as-is. Guard: only if the
            // base letter is still the word's last letter.
            String roman = composer.roman();
            if (roman.isEmpty()
                    || Character.toLowerCase(
                        roman.charAt(roman.length() - 1))
                        != Character.toLowerCase(k.value.charAt(0))) {
                return;
            }
            composer.backspace(displayFn(), sink());
            composer.type(alt, displayFn(), sink());
            scheduleToolbarUpdate();
        } else if (k.action.equals("letter")
                && layout == Prefs.LAYOUT_ENGLISH && noSuggestionsField) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                ic.deleteSurroundingText(1, 0);
                noteEdit(1, "");
            }
            commitDirect(alt);
        } else {
            // Remove the base letter from the composing word, then apply
            // the alternate exactly as v1.1 did. v1.9.1 guard: if
            // another finger already typed past this letter, the
            // long-press must not delete somebody else's letter.
            String roman = composer.roman();
            if (roman.isEmpty()
                    || Character.toLowerCase(roman.charAt(roman.length() - 1))
                        != Character.toLowerCase(k.value.charAt(0))) {
                return;
            }
            composer.backspace(displayFn(), sink());
            if (isPhonetic() && "`^:$.,".contains(alt.substring(0, 1))) {
                guardComposing();
                composer.type(alt, displayFn(), sink());
                scheduleToolbarUpdate();
            } else if (isPhonetic() && alt.length() > 1
                    && alt.charAt(1) == '`') {
                // Avro t` style: roman sequence, keep composing.
                guardComposing();
                composer.type(alt, displayFn(), sink());
                scheduleToolbarUpdate();
            } else {
                commitComposingBest(false);
                commitDirect(alt);
            }
        }
        afterKey();
    }

    private void feedback(View v) {
        if (vibrationOn) {
            // Short, soft system keyboard tap. performHapticFeedback
            // needs no VIBRATE permission and respects the phone's
            // haptic-feedback setting (no IGNORE_GLOBAL_SETTING flag).
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        if (soundOn && audioManager != null) {
            audioManager.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.4f);
        }
    }

    // ---------------------------------------------------------------
    // Keyboard layouts
    // ---------------------------------------------------------------

    private boolean isPhonetic() {
        return layout == Prefs.LAYOUT_GOOGLE || layout == Prefs.LAYOUT_AVRO;
    }

    private View buildKeyboard() {
        LinearLayout kb = new LinearLayout(this);
        kb.setOrientation(LinearLayout.VERTICAL);
        if (Prefs.isBanglaDirect(layout)) {
            // v1.6 বাংলা direct layout (the user's reference).
            // v1.7 fix: this was `layout != LAYOUT_ENGLISH`, so
            // Bengali Phonetic and Avro অভ্র wrongly showed these
            // rows too. Only বাংলা is direct; the phonetic layouts
            // fall through to QWERTY below.
            // vowel row, then consonants in Bengali order. Five
            // letter rows at 44dp + 50dp bottom row keeps the total
            // height reasonable and keys thumb-sized.
            if (numberRowOn) kb.addView(numberRow());
            kb.addView(keyRow(banglaRow(BanglaLayout.VOWELS, true), 44));
            kb.addView(keyRow(banglaRow(BanglaLayout.ROW2, false), 44));
            kb.addView(keyRow(banglaRow(BanglaLayout.ROW3, false), 44));
            kb.addView(keyRow(banglaRow(BanglaLayout.ROW4, false), 44));
            List<KeyDef> row5 = banglaRow(BanglaLayout.ROW5, false);
            row5.add(new KeyDef("\u232B", "back", null, 1f, STYLE_SPECIAL)
                .icon(R.drawable.ic_backspace));
            kb.addView(keyRow(row5, 44));
        } else {
            if (numberRowOn) kb.addView(numberRow());
            kb.addView(keyRow(letterRow("qwertyuiop")));
            kb.addView(keyRow(withHalfKeyInsets(letterRow("asdfghjkl"))));
            List<KeyDef> row3 = new ArrayList<KeyDef>();
            row3.add(shiftKey(1.5f));
            for (char c : "zxcvbnm".toCharArray()) row3.add(letterKey(c));
            row3.add(new KeyDef("\u232B", "back", null, 1.5f, STYLE_SPECIAL).icon(R.drawable.ic_backspace));
            kb.addView(keyRow(row3));
        }
        kb.addView(bottomRow());
        return kb;
    }

    /** Gboard geometry: 9-key row inset by half a key on each side so
     *  its keys are the same width as the 10-key top row (v1.1 stretched
     *  them full width, which looked wrong). */
    private List<KeyDef> withHalfKeyInsets(List<KeyDef> keys) {
        List<KeyDef> out = new ArrayList<KeyDef>();
        out.add(new KeyDef("", "spacer", null, 0.5f, STYLE_NORMAL));
        out.addAll(keys);
        out.add(new KeyDef("", "spacer", null, 0.5f, STYLE_NORMAL));
        return out;
    }

    private LinearLayout numberRow() {
        List<KeyDef> keys = new ArrayList<KeyDef>();
        if (Prefs.symbolsUseBengali(layout)) {
            for (String d : new String[]{"১","২","৩","৪","৫","৬","৭","৮","৯","০"}) {
                KeyDef k = new KeyDef(d, "direct", d, 1f, STYLE_NORMAL);
                String[] alts = SymbolAlternates.forSymbol(d);
                if (alts != null) k.alt(alts);
                keys.add(k);
            }
        } else {
            for (char c : "1234567890".toCharArray()) {
                KeyDef k = new KeyDef(String.valueOf(c), "direct",
                    String.valueOf(c), 1f, STYLE_NORMAL);
                String[] alts = SymbolAlternates.forSymbol(k.value);
                if (alts != null) k.alt(alts);
                keys.add(k);
            }
        }
        LinearLayout row = keyRow(keys);
        for (int i = 0; i < row.getChildCount(); i++) {
            row.getChildAt(i).getLayoutParams().height = dp(40);
        }
        return row;
    }

    private KeyDef shiftKey(float weight) {
        String label = shiftState == 2 ? "⇪" : "⇧";
        int style = shiftState > 0 ? STYLE_ACCENT : STYLE_SPECIAL;
        return new KeyDef(label, "shift", null, weight, style).icon(R.drawable.ic_shift);
    }

    private List<KeyDef> letterRow(String letters) {
        List<KeyDef> keys = new ArrayList<KeyDef>();
        for (int i = 0; i < letters.length(); i++) {
            KeyDef k = letterKey(letters.charAt(i));
            // v1.9.1: long-press top row = number (q=1 .. p=0;
            // Bangla digits in Bengali Phonetic / Avro অভ্র).
            // Digit wins over accent alternates on e/i/o/u.
            if (letters.equals("qwertyuiop")) {
                String d = Prefs.topRowDigit(layout, i);
                if (layout == Prefs.LAYOUT_AVRO && k.alternates != null
                        && k.alternates.length > 0) {
                    String[] merged = new String[k.alternates.length + 1];
                    merged[0] = d;
                    System.arraycopy(k.alternates, 0, merged, 1, k.alternates.length);
                    k.alternates = merged;
                    k.longDigit = null;
                } else {
                    k.digit(d);
                    k.alternates = null;
                }
            }
            keys.add(k);
        }
        return keys;
    }

    private KeyDef letterKey(char c) {
        String label = shiftState > 0
            ? String.valueOf(Character.toUpperCase(c)) : String.valueOf(c);
        KeyDef k = new KeyDef(label, "letter", String.valueOf(c), 1f, STYLE_NORMAL);
        // Long-press alternates: Avro punctuation on a few keys, accents in English.
        if (layout == Prefs.LAYOUT_AVRO) {
            switch (c) {
                case 't': k.alt("t`"); break;
                case 'n': k.alt("^"); break;
                case 's': k.alt(":"); break;
                case 'd': k.alt("$"); break;
                case 'g': k.alt(",,"); break;
                case 'e': k.alt("`"); break;
                default: break;
            }
        } else if (layout == Prefs.LAYOUT_ENGLISH) {
            // v1.1.1 styled letters (a -> à á â ä æ ã å ā).
            // Top-row letters return null here and keep their
            // long-press number (letterRow sets the digit).
            String[] alts = EnglishAlternates.forLetter(
                c, shiftState > 0);
            if (alts != null) k.alt(alts);
        }
        return k;
    }

    private List<KeyDef> banglaRow(String[] row, boolean vowels) {
        List<KeyDef> keys = new ArrayList<KeyDef>();
        for (String key : row) keys.add(banglaKey(key, vowels));
        return keys;
    }

    private KeyDef banglaKey(String key, boolean vowel) {
        int style = (vowel || key.equals(BanglaLayout.KHA))
            ? STYLE_ACCENT_TEXT : STYLE_NORMAL;
        KeyDef k = new KeyDef(BanglaLayout.label(key), "bangla", key, 1f, style);
        String[] alts = BanglaLayout.longPressAlternates(key);
        if (alts != null && alts.length > 0) k.alt(alts);
        return k;
    }

    /** Enter key whose icon matches the editor action:
     *  search / send / done / next, else return arrow. */
    private KeyDef enterKey(float weight) {
        int action = EnterLogic.decide(editorAction,
            editorImeOptions, multiline, editorActionLabel);
        int icon = R.drawable.ic_enter;
        if (action == EnterLogic.SEARCH) icon = R.drawable.ic_search;
        else if (action == EnterLogic.SEND) icon = R.drawable.ic_send;
        else if (action == EnterLogic.DONE) icon = R.drawable.ic_done;
        else if (action == EnterLogic.NEXT
                || action == EnterLogic.GO) icon = R.drawable.ic_next;
        return new KeyDef("\u21B5", "enter", null, weight,
            STYLE_ACCENT).icon(icon);
    }

    private LinearLayout bottomRow() {
        List<KeyDef> keys = new ArrayList<KeyDef>();
        if (layout == Prefs.LAYOUT_BANGLA) {
            // Reference bottom row ?১২৩ , emoji বাংলা । enter, with
            // 🌐 kept so layout switching never disappears.
            keys.add(new KeyDef("?১২৩", "symbols", null, 1.35f, STYLE_SPECIAL));
            keys.add(new KeyDef(",", "punct", ",", 0.8f, STYLE_NORMAL)
                .alt(";", ":", "'"));
            keys.add(new KeyDef("\uD83D\uDE00", "emoji", null, 0.9f, STYLE_NORMAL));
            keys.add(new KeyDef("\uD83C\uDF10", "globe", null, 0.9f, STYLE_SPECIAL));
            keys.add(new KeyDef(Prefs.LAYOUT_SPACE_LABELS[layout],
                "space", null, 3.4f, STYLE_SPACE));
            keys.add(new KeyDef("।", "punct", "।", 0.8f, STYLE_NORMAL)
                .alt(".", "?", "!"));
            keys.add(enterKey(1.35f));
            return keyRow(keys);
        }
        keys.add(new KeyDef(Prefs.symbolsKeyLabel(layout),
            "symbols", null, 1.35f, STYLE_SPECIAL));
        keys.add(new KeyDef("\uD83C\uDF10", "globe", null, 0.95f, STYLE_SPECIAL));
        keys.add(new KeyDef(",", "punct", ",", 0.85f, STYLE_NORMAL).alt(";", ":", "'"));
        keys.add(new KeyDef(Prefs.LAYOUT_SPACE_LABELS[layout], "space", null, 4.1f, STYLE_SPACE));
        if (isPhonetic()) {
            keys.add(new KeyDef("।", "punct", "।", 0.85f, STYLE_NORMAL).alt(".", "?", "!"));
        } else {
            keys.add(new KeyDef(".", "punct", ".", 0.85f, STYLE_NORMAL).alt("?", "!"));
        }
        keys.add(enterKey(1.35f));
        return keyRow(keys);
    }

    /**
     * Symbols follow the selected layout (v1.6, refined v1.8):
     * English gets clean English symbols; Bengali Phonetic /
     * Avro অভ্র keep Bangla digits and । ৳ ং ঃ ঁ but no Bengali
     * letters (ক্ষ জ্ঞ ঋ ট, ফলা signs) — those are বাংলা-only;
     * বাংলা keeps the full Bengali panel. Rows live in Prefs
     * (unit-tested), shown two pages at a time (v1.9.2).
     */
    private View buildSymbolsPanel() {
        // v1.9.2 two pages (User report: half first, other half
        // after tapping =\<, like Gboard): 3 symbol rows +
        // bottom row, same height as the letter keyboard
        // instead of the old 5 tall rows. Page 2 repeats the
        // digit row, then the remaining signs; no character
        // from the v1.9.1 inventory is lost (unit-tested).
        LinearLayout kb = new LinearLayout(this);
        kb.setOrientation(LinearLayout.VERTICAL);
        String[] rows = Prefs.symbolPageRows(layout, symbolsPage);
        int rowH = Prefs.symbolRowHeightDp(layout);
        for (String r : rows) {
            List<KeyDef> keys = new ArrayList<KeyDef>();
            for (String sym : r.split(" ")) {
                String value = sym;
                if (sym.startsWith("\u25CC")) value = sym.substring(1);
                KeyDef k = new KeyDef(sym, "direct", value, 1f,
                    STYLE_NORMAL);
                String[] alts = SymbolAlternates.forSymbol(value);
                if (alts != null) k.alt(alts);
                keys.add(k);
            }
            kb.addView(keyRow(keys, rowH));
        }
        List<KeyDef> bottom = new ArrayList<KeyDef>();
        bottom.add(new KeyDef(Prefs.returnKeyLabel(layout), "abc", null, 1.2f, STYLE_SPECIAL));
        bottom.add(new KeyDef(Prefs.symbolsToggleLabel(layout, symbolsPage),
            "symbols_page", null, 1.0f, STYLE_SPECIAL));
        bottom.add(new KeyDef("\uD83C\uDF10", "globe", null, 0.9f, STYLE_SPECIAL));
        bottom.add(new KeyDef(Prefs.LAYOUT_SPACE_LABELS[layout], "space", null, 3.6f, STYLE_SPACE));
        bottom.add(new KeyDef("\u232B", "back", null, 1.1f, STYLE_SPECIAL).icon(R.drawable.ic_backspace));
        bottom.add(enterKey(1.35f));
        kb.addView(keyRow(bottom));
        return kb;
    }

    /** Lipi layout list (v1.9.2, long-press spacebar): clean
     *  names only, no icons/intros, \u2713 tick at the left of
     *  the current layout. Tapping another layout switches
     *  (and syncs the Android subtype); tapping the current
     *  one just closes back to the keys. 4 rows of 50dp =
     *  letter-keyboard height. */
    private View buildLayoutPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.setPadding(dp(6), 0, dp(6), 0);
        for (int i = 0; i < Prefs.LAYOUT_NAMES.length; i++) {
            final int target = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            if (i == layout) {
                item.setBackground(rounded(theme.specialBg, 14));
            }
            TextView tick = new TextView(this);
            tick.setText(Prefs.layoutListTick(i, layout));
            tick.setTextSize(18);
            tick.setGravity(Gravity.CENTER);
            tick.setTextColor(theme.suggestionText);
            item.addView(tick, new LinearLayout.LayoutParams(
                dp(52), ViewGroup.LayoutParams.MATCH_PARENT));
            TextView name = new TextView(this);
            name.setText(Prefs.LAYOUT_NAMES[i]);
            name.setTextSize(17);
            name.setTextColor(theme.panelText);
            item.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            name.setGravity(Gravity.CENTER_VERTICAL);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    feedback(v);
                    if (target == layout) {
                        panel = PANEL_NONE;
                        rebuild();
                    } else {
                        switchLayout(target, true);
                    }
                }
            });
            panelView.addView(item, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        }
        return panelView;
    }

    // ---------------------------------------------------------------
    // Panels
    // ---------------------------------------------------------------

    private TextView panelTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTextColor(theme.panelText);
        tv.setPadding(dp(10), dp(8), dp(10), dp(4));
        return tv;
    }

    /** v1.9 toolbox header: visible ← back button returning to
     *  the typing layout (ABC, or বাংলা keys in বাংলা layout),
     *  then the panel title. Every toolbox panel uses this. */
    private View panelHeader(String title) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), dp(6), dp(6), dp(2));
        TextView back = new TextView(this);
        back.setText(Prefs.toolboxBackLabel(layout));
        back.setTextSize(16);
        back.setGravity(Gravity.CENTER);
        back.setTextColor(theme.specialText);
        back.setBackground(rounded(theme.specialBg, 10));
        back.setPadding(dp(14), dp(8), dp(14), dp(8));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                panel = PANEL_NONE;
                rebuild();
            }
        });
        header.addView(back);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(16);
        tv.setTextColor(theme.panelText);
        tv.setPadding(dp(12), dp(8), dp(10), dp(8));
        header.addView(tv);
        return header;
    }

    private View buildThemesPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.addView(panelHeader("Themes · থিম"));
        // v1.1.0: theme cards in a 3-column grid like the
        // reference, scrollable, Deep Green Premium first.
        ScrollView scroll = new ScrollView(this);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(6), dp(2), dp(6), dp(6));
        boolean dark = systemDark();
        for (int rowStart = 0; rowStart < Themes.NAMES.length;
                rowStart += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = rowStart;
                    i < Math.min(rowStart + 3, Themes.NAMES.length); i++) {
                final int target = i;
                final boolean sel = i == prefs.theme();
                Themes.Theme preview = Themes.resolve(i, dark);
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER);
                card.setPadding(dp(6), dp(8), dp(6), dp(8));
                if (sel) {
                    card.setBackground(rounded(theme.specialBg, 14));
                }
                FrameLayout swatchBox = new FrameLayout(this);
                swatchBox.setBackground(swatchDrawable(Themes.swatch(i, dark), 14, sel));
                LinearLayout dots = new LinearLayout(this);
                dots.setOrientation(LinearLayout.HORIZONTAL);
                dots.setGravity(Gravity.CENTER);
                View dKey = new View(this);
                dKey.setBackground(rounded(preview.keyBg, 3));
                LinearLayout.LayoutParams d1 = new LinearLayout.LayoutParams(dp(16), dp(9));
                d1.rightMargin = dp(3);
                dots.addView(dKey, d1);
                View dAcc = new View(this);
                dAcc.setBackground(rounded(preview.accent, 3));
                dots.addView(dAcc, new LinearLayout.LayoutParams(dp(16), dp(9)));
                FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                dlp.bottomMargin = dp(6);
                swatchBox.addView(dots, dlp);
                if (sel) {
                    TextView tick = new TextView(this);
                    tick.setText("\u2713");
                    tick.setTextSize(17);
                    tick.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    tick.setTextColor(Themes.swatchCheck(i, dark));
                    FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                    tlp.topMargin = dp(4);
                    swatchBox.addView(tick, tlp);
                }
                card.addView(swatchBox, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
                TextView name = new TextView(this);
                name.setText(Themes.NAMES[i]);
                name.setTextSize(12);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setTextColor(theme.panelText);
                name.setPadding(0, dp(5), 0, 0);
                card.addView(name);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        feedback(v);
                        prefs.setTheme(target);
                        rebuild();
                    }
                });
                LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(card, clp);
            }
            grid.addView(row);
        }
        scroll.addView(grid);
        panelView.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(196)));
        return panelView;
    }

    /** Toolbox panel (4-square beside suggestions):
     *  Theme, Emoji, Text editing, Clipboard, Settings.
     *  No GIF/Sticker/Translate/voice typing (v1.1.1) —
     *  Lipi stays offline and has no native voice typing.
     *  \u2715 returns to typing. */
    private View buildToolboxPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), dp(6), dp(6), dp(2));
        TextView close = new TextView(this);
        close.setText("\u2715");
        close.setTextSize(18);
        close.setGravity(Gravity.CENTER);
        close.setTextColor(theme.specialText);
        close.setBackground(rounded(theme.specialBg, 10));
        close.setContentDescription("Back to typing");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                panel = PANEL_NONE;
                rebuild();
            }
        });
        header.addView(close, new LinearLayout.LayoutParams(dp(46), dp(42)));
        TextView title = new TextView(this);
        title.setText("Toolbox · টুলবক্স");
        title.setTextSize(16);
        title.setTextColor(theme.panelText);
        title.setPadding(dp(12), 0, 0, 0);
        header.addView(title);
        panelView.addView(header);

        String[][] tools = {
            {"Theme", "Emoji"},
            {"Text editing", "Clipboard"},
            {"Settings", null},
        };
        int[][] icons = {
            {R.drawable.ic_tool_theme, R.drawable.ic_tool_emoji},
            {R.drawable.ic_tool_edit, R.drawable.ic_tool_clipboard},
            {R.drawable.ic_tool_settings, 0},
        };
        int[][] targets = {
            {PANEL_THEMES, PANEL_EMOJI},
            {PANEL_EDIT, PANEL_CLIPBOARD},
            {PANEL_SETTINGS, -1},
        };
        for (int r = 0; r < tools.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 2; c++) {
                if (tools[r][c] == null) {
                    // Empty half-row slot: Settings keeps the
                    // same card width as the other tools.
                    row.addView(new View(this),
                        new LinearLayout.LayoutParams(0, dp(54), 1f));
                    continue;
                }
                final int target = targets[r][c];
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackground(rounded(theme.keyBg, 28));
                card.setPadding(dp(16), dp(10), dp(12), dp(10));
                ImageView iv = new ImageView(this);
                iv.setImageResource(icons[r][c]);
                iv.setScaleType(ImageView.ScaleType.CENTER);
                iv.setImageTintList(ColorStateList.valueOf(
                    Themes.toolboxTint(theme)));
                card.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
                TextView label = new TextView(this);
                label.setText(tools[r][c]);
                label.setTextSize(16);
                label.setTextColor(theme.keyText);
                label.setPadding(dp(10), 0, 0, 0);
                card.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView chevron = new TextView(this);
                chevron.setText("\u203A");
                chevron.setTextSize(20);
                chevron.setTextColor(theme.keyText);
                card.addView(chevron);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        feedback(v);
                        panel = target;
                        if (panel != PANEL_EMOJI) {
                            emojiSearchActive = false;
                        }
                        rebuild();
                    }
                });
                LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(0, dp(54), 1f);
                clp.setMargins(dp(6), dp(4), dp(6), dp(4));
                row.addView(card, clp);
            }
            panelView.addView(row);
        }
        return panelView;
    }

    private View pillSwitch(boolean checked) {
        FrameLayout track = new FrameLayout(this);
        track.setBackground(rounded(
            checked ? theme.accent : withAlpha(theme.panelText, 0x2E), 14));
        View thumb = new View(this);
        thumb.setBackground(rounded(
            checked ? theme.accentText : (theme.dark ? 0xFFE6E6E6 : 0xFFFFFFFF), 10));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(dp(18), dp(18));
        tlp.gravity = Gravity.CENTER_VERTICAL | (checked ? Gravity.END : Gravity.START);
        tlp.setMargins(dp(3), 0, dp(3), 0);
        track.addView(thumb, tlp);
        track.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(24)));
        return track;
    }

    private View choiceRow(String label, String valueLabel, final Runnable onTap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(16);
        name.setTextColor(theme.panelText);
        row.addView(name, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chip = new TextView(this);
        chip.setText(valueLabel);
        chip.setTextSize(13.5f);
        chip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        chip.setTextColor(theme.specialText);
        chip.setBackground(rounded(theme.specialBg, 10));
        chip.setPadding(dp(12), dp(5), dp(12), dp(5));
        row.addView(chip);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                onTap.run();
                rebuild();
            }
        });
        return row;
    }

    private View buildSettingsPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.addView(panelHeader("Settings · সেটিংস"));
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(choiceRow("Keyboard height",
            Prefs.HEIGHT_NAMES[prefs.keyboardHeight()], new Runnable() {
                @Override public void run() {
                    prefs.setKeyboardHeight((prefs.keyboardHeight() + 1) % 3);
                }
            }));
        list.addView(choiceRow("One-handed mode",
            Prefs.ONE_HAND_NAMES[prefs.oneHanded()], new Runnable() {
                @Override public void run() {
                    prefs.setOneHanded((prefs.oneHanded() + 1) % 3);
                }
            }));
        list.addView(settingRow("Key hints", prefs.showKeyHints(), new Runnable() {
            @Override public void run() { prefs.setShowKeyHints(!prefs.showKeyHints()); }
        }));
        list.addView(settingRow("Number row", prefs.numberRow(), new Runnable() {
            @Override public void run() { prefs.setNumberRow(!prefs.numberRow()); }
        }));
        list.addView(settingRow("Vibration", prefs.vibration(), new Runnable() {
            @Override public void run() { prefs.setVibration(!prefs.vibration()); }
        }));
        list.addView(settingRow("Key sound", prefs.sound(), new Runnable() {
            @Override public void run() { prefs.setSound(!prefs.sound()); }
        }));
        list.addView(settingRow("Auto-capitalise", prefs.autoCap(), new Runnable() {
            @Override public void run() { prefs.setAutoCap(!prefs.autoCap()); }
        }));
        list.addView(settingRow("Double-space for period", prefs.doubleSpacePeriod(), new Runnable() {
            @Override public void run() { prefs.setDoubleSpacePeriod(!prefs.doubleSpacePeriod()); }
        }));
        list.addView(settingRow("Smart suggestions", prefs.smartSuggestions(), new Runnable() {
            @Override public void run() { prefs.setSmartSuggestions(!prefs.smartSuggestions()); }
        }));
        list.addView(settingRow("Next-word suggestions", prefs.nextWord(), new Runnable() {
            @Override public void run() { prefs.setNextWord(!prefs.nextWord()); }
        }));
        list.addView(settingRow("Auto-correct", prefs.autoCorrect(), new Runnable() {
            @Override public void run() { prefs.setAutoCorrect(!prefs.autoCorrect()); }
        }));
        TextView open = new TextView(this);
        open.setText("Open Lipi app");
        open.setTextSize(15.5f);
        open.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        open.setGravity(Gravity.CENTER);
        open.setTextColor(theme.accentText);
        open.setBackground(rounded(theme.accent, 14));
        open.setPadding(dp(12), dp(12), dp(12), dp(12));
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                Intent intent = new Intent(LipiImeService.this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.setMargins(dp(10), dp(10), dp(10), dp(8));
        list.addView(open, olp);
        scroll.addView(list);
        panelView.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(216)));
        return panelView;
    }

    private View settingRow(String label, boolean value, final Runnable toggle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(16);
        name.setTextColor(theme.panelText);
        row.addView(name, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(pillSwitch(value));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                toggle.run();
                rebuild();
            }
        });
        return row;
    }

    /** Emoji panel (v1.2.0): categories, quick tags, and a real
     *  free-text search field. Tapping the field opens Lipi's own
     *  keys under the results; typing filters the grid offline
     *  (English, Bangla, or roman phonetic spelling) and never
     *  touches the host editor. Clear (✕) empties the query;
     *  ← Emoji / Done returns to browsing with the query kept. */
    private View buildEmojiPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        if (!emojiSearchActive) {
            LinearLayout tabs = new LinearLayout(this);
            tabs.setOrientation(LinearLayout.HORIZONTAL);
            // v1.9 visible back button (also keeps ABC bottom key).
            TextView emojiBack = new TextView(this);
            emojiBack.setText(Prefs.toolboxBackLabel(layout));
            emojiBack.setTextSize(14);
            emojiBack.setGravity(Gravity.CENTER);
            emojiBack.setTextColor(theme.specialText);
            emojiBack.setBackground(rounded(theme.specialBg, 10));
            emojiBack.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    feedback(v);
                    panel = PANEL_NONE;
                    emojiSearchActive = false;
                    rebuild();
                }
            });
            tabs.addView(emojiBack,
                new LinearLayout.LayoutParams(0, dp(42), 1.4f));
            for (int i = 0; i < EmojiData.CATEGORY_ICONS.length; i++) {
                final int cat = i;
                TextView tab = new TextView(this);
                tab.setText(EmojiData.CATEGORY_ICONS[i]);
                tab.setTextSize(17);
                tab.setGravity(Gravity.CENTER);
                if (i == emojiCategory && emojiQuery.isEmpty()) {
                    tab.setBackground(rounded(theme.specialBg, 10));
                }
                tab.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        feedback(v);
                        emojiQuery = "";
                        emojiCategory = cat;
                        rebuild();
                    }
                });
                tabs.addView(tab, new LinearLayout.LayoutParams(0, dp(42), 1f));
            }
            panelView.addView(tabs);
        }

        panelView.addView(emojiSearchBar());

        if (!emojiSearchActive) {
            // Quick-filter tags (offline bilingual EmojiSearch)
            android.widget.HorizontalScrollView tagScroll =
                new android.widget.HorizontalScrollView(this);
            tagScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout tagBar = new LinearLayout(this);
            tagBar.setOrientation(LinearLayout.HORIZONTAL);
            tagBar.setPadding(dp(6), dp(3), dp(6), dp(3));
            for (final String tag : EmojiSearch.QUICK_TAGS) {
                boolean active = tag.equals(emojiQuery);
                TextView chip = new TextView(this);
                chip.setText(tag);
                chip.setTextSize(12);
                chip.setTextColor(active ? theme.accentText : theme.panelText);
                chip.setBackground(rounded(active ? theme.accent : theme.specialBg, 12));
                chip.setPadding(dp(10), dp(4), dp(10), dp(4));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        feedback(v);
                        emojiQuery = tag.equals(emojiQuery) ? "" : tag;
                        rebuild();
                    }
                });
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.rightMargin = dp(5);
                tagBar.addView(chip, tlp);
            }
            tagScroll.addView(tagBar);
            panelView.addView(tagScroll);
        }

        ScrollView scroll = new ScrollView(this);
        emojiGridBox = new LinearLayout(this);
        emojiGridBox.setOrientation(LinearLayout.VERTICAL);
        fillEmojiGrid(emojiGridBox);
        scroll.addView(emojiGridBox);
        int gridDp = emojiSearchActive
            ? (Prefs.isBanglaDirect(layout) ? 88 : 104) : 132;
        panelView.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(gridDp)));

        if (emojiSearchActive) {
            panelView.addView(emojiSearchKeyboard());
        } else {
            List<KeyDef> bottom = new ArrayList<KeyDef>();
            bottom.add(new KeyDef(Prefs.returnKeyLabel(layout),
                "abc", null, 1.35f, STYLE_SPECIAL));
            bottom.add(new KeyDef("🌐", "globe", null, 0.95f, STYLE_SPECIAL));
            bottom.add(new KeyDef(Prefs.LAYOUT_SPACE_LABELS[layout], "space", null, 4.1f, STYLE_SPACE));
            bottom.add(new KeyDef("⌫", "back", null, 1.2f, STYLE_SPECIAL).icon(R.drawable.ic_backspace));
            bottom.add(enterKey(1.35f));
            panelView.addView(keyRow(bottom));
        }
        return panelView;
    }

    /** Search field row: 🔍 query (or placeholder) + ✕ clear. */
    private View emojiSearchBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(4), dp(6), dp(2));
        emojiSearchField = new TextView(this);
        emojiSearchField.setTextSize(15);
        emojiSearchField.setSingleLine(true);
        emojiSearchField.setEllipsize(TextUtils.TruncateAt.START);
        emojiSearchField.setGravity(Gravity.CENTER_VERTICAL);
        emojiSearchField.setPadding(dp(12), 0, dp(8), 0);
        GradientDrawable fieldBg = rounded(theme.keyBg, 12);
        if (emojiSearchActive) {
            fieldBg.setStroke(dp(1.5f), theme.accent);
        }
        emojiSearchField.setBackground(fieldBg);
        emojiSearchField.setContentDescription("Search emoji");
        emojiSearchField.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!emojiSearchActive) {
                    feedback(v);
                    emojiSearchActive = true;
                    rebuild();
                }
            }
        });
        bar.addView(emojiSearchField,
            new LinearLayout.LayoutParams(0, dp(40), 1f));
        emojiClearBtn = new TextView(this);
        emojiClearBtn.setText("✕");
        emojiClearBtn.setTextSize(16);
        emojiClearBtn.setGravity(Gravity.CENTER);
        emojiClearBtn.setTextColor(theme.specialText);
        emojiClearBtn.setBackground(rounded(theme.specialBg, 12));
        emojiClearBtn.setContentDescription("Clear emoji search");
        emojiClearBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                emojiQuery = "";
                emojiQueryLastAppend = 0;
                if (emojiSearchActive) {
                    refreshEmojiSearch();
                } else {
                    rebuild();
                }
            }
        });
        LinearLayout.LayoutParams clp =
            new LinearLayout.LayoutParams(dp(44), dp(40));
        clp.leftMargin = dp(6);
        bar.addView(emojiClearBtn, clp);
        updateEmojiSearchField();
        return bar;
    }

    private void updateEmojiSearchField() {
        if (emojiSearchField == null) return;
        if (emojiQuery.isEmpty()) {
            emojiSearchField.setText(
                "🔍  Search emoji · ইমোজি খুঁজুন");
            emojiSearchField.setTextColor(
                withAlpha(theme.keyText, 0x99));
        } else {
            emojiSearchField.setText("🔍  " + emojiQuery
                + (emojiSearchActive ? "▏" : ""));
            emojiSearchField.setTextColor(theme.keyText);
        }
        if (emojiClearBtn != null) {
            emojiClearBtn.setVisibility(emojiQuery.isEmpty()
                ? View.GONE : View.VISIBLE);
        }
    }

    /** Fill the grid for the current query / category / recents. */
    private void fillEmojiGrid(LinearLayout grid) {
        String data;
        if (!emojiQuery.trim().isEmpty()) {
            List<String> found =
                EmojiSearch.searchFreeText(emojiQuery, 64);
            StringBuilder sb = new StringBuilder();
            for (String e : found) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(e);
            }
            data = sb.toString();
        } else {
            data = emojiCategory == 0 ? prefs.recentEmoji()
                : EmojiData.CATEGORIES[emojiCategory];
        }
        if (data == null || data.trim().isEmpty()) {
            TextView empty = panelTitle(!emojiQuery.trim().isEmpty()
                ? "No emoji match for " + emojiQuery.trim()
                : "No recent emoji yet");
            grid.addView(empty);
            return;
        }
        String[] emojis = data.trim().split(" ");
        int perRow = 8;
        for (int i = 0; i < emojis.length; i += perRow) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < i + perRow; j++) {
                if (j < emojis.length) {
                    final String emoji = emojis[j];
                    TextView tv = new TextView(this);
                    tv.setText(emoji);
                    tv.setTextSize(24);
                    tv.setGravity(Gravity.CENTER);
                    tv.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            feedback(v);
                            commitComposingBest(false);
                            commitDirect(emoji);
                            prefs.addRecentEmoji(emoji);
                        }
                    });
                    row.addView(tv, new LinearLayout.LayoutParams(0, dp(44), 1f));
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(44), 1f));
                }
            }
            grid.addView(row);
        }
    }

    /** In-place refresh while typing a search: only the field
     *  text and grid change — the keys under the finger are
     *  never rebuilt mid-touch. */
    private void refreshEmojiSearch() {
        updateEmojiSearchField();
        if (emojiGridBox != null) {
            emojiGridBox.removeAllViews();
            fillEmojiGrid(emojiGridBox);
        }
    }

    /** Lipi's own keys for typing the search query, in the
     *  current layout (English / phonetic roman / বাংলা). */
    private View emojiSearchKeyboard() {
        LinearLayout kb = new LinearLayout(this);
        kb.setOrientation(LinearLayout.VERTICAL);
        if (Prefs.isBanglaDirect(layout)) {
            kb.addView(keyRow(banglaRow(BanglaLayout.VOWELS, true), 40));
            kb.addView(keyRow(banglaRow(BanglaLayout.ROW2, false), 40));
            kb.addView(keyRow(banglaRow(BanglaLayout.ROW3, false), 40));
            kb.addView(keyRow(banglaRow(BanglaLayout.ROW4, false), 40));
            List<KeyDef> row5 = banglaRow(BanglaLayout.ROW5, false);
            row5.add(new KeyDef("⌫", "back", null, 1f, STYLE_SPECIAL)
                .icon(R.drawable.ic_backspace));
            kb.addView(keyRow(row5, 40));
        } else {
            kb.addView(keyRow(letterRow("qwertyuiop"), 44));
            kb.addView(keyRow(withHalfKeyInsets(letterRow("asdfghjkl")), 44));
            List<KeyDef> row3 = new ArrayList<KeyDef>();
            row3.add(shiftKey(1.5f));
            for (char c : "zxcvbnm".toCharArray()) row3.add(letterKey(c));
            row3.add(new KeyDef("⌫", "back", null, 1.5f, STYLE_SPECIAL)
                .icon(R.drawable.ic_backspace));
            kb.addView(keyRow(row3, 44));
        }
        List<KeyDef> bottom = new ArrayList<KeyDef>();
        bottom.add(new KeyDef("← Emoji", "emoji_back", null, 1.5f, STYLE_SPECIAL));
        bottom.add(new KeyDef("🌐", "globe", null, 0.9f, STYLE_SPECIAL));
        bottom.add(new KeyDef(Prefs.LAYOUT_SPACE_LABELS[layout],
            "space", null, 3.6f, STYLE_SPACE));
        bottom.add(new KeyDef("⌫", "back", null, 1.1f, STYLE_SPECIAL)
            .icon(R.drawable.ic_backspace));
        bottom.add(new KeyDef("Done", "enter", null, 1.4f, STYLE_ACCENT));
        kb.addView(keyRow(bottom, 44));
        return kb;
    }

    private void exitEmojiSearch() {
        emojiSearchActive = false;
        rebuild();
    }

    /** Every key while emoji search is open edits ONLY the
     *  search query — the host editor text, suggestions and
     *  learning are never touched. */
    private void onEmojiSearchKey(KeyDef k) {
        String action = k.action;
        if (action.equals("letter")) {
            char c = k.value.charAt(0);
            boolean shiftWasOnce = shiftState == 1;
            if (shiftState > 0) c = Character.toUpperCase(c);
            if (shiftWasOnce) shiftState = 0;
            appendEmojiQuery(String.valueOf(c));
            if (shiftWasOnce) refreshKeyLabels();
        } else if (action.equals("bangla")) {
            char prev = emojiQuery.isEmpty() ? 0
                : emojiQuery.charAt(emojiQuery.length() - 1);
            String out = BanglaLayout.isVowelKey(k.value)
                ? BanglaLayout.vowelOutput(k.value, prev)
                : BanglaLayout.keyOutput(k.value, prev);
            if (out.startsWith("\b")) {
                // Hasanta + vowel: ক্ + ই = কি inside the query.
                emojiQuery = EmojiSearch.backspaceQuery(emojiQuery);
                out = out.substring(1);
            }
            appendEmojiQuery(out);
        } else if (action.equals("direct")
                || action.equals("punct")) {
            appendEmojiQuery(k.value);
        } else if (action.equals("shift")) {
            long now = System.currentTimeMillis();
            if (shiftState == 1 && now - lastShiftTap < 350) shiftState = 2;
            else if (shiftState == 2) shiftState = 0;
            else shiftState = shiftState == 1 ? 0 : 1;
            lastShiftTap = now;
            refreshKeyLabels();
        } else if (action.equals("back")) {
            emojiQuery = EmojiSearch.backspaceQuery(emojiQuery);
            emojiQueryLastAppend = 0;
            refreshEmojiSearch();
        } else if (action.equals("space")) {
            if (!emojiQuery.isEmpty()
                    && !emojiQuery.endsWith(" ")
                    && emojiQuery.length() < 40) {
                appendEmojiQuery(" ");
            }
        } else if (action.equals("enter")
                || action.equals("emoji_back")
                || action.equals("abc")) {
            exitEmojiSearch();
        } else if (action.equals("globe")) {
            emojiSearchActive = false;
            showChangeKeyboardDialog();
            rebuild();
        }
        // symbols / emoji / other actions: ignored in search.
    }

    private void appendEmojiQuery(String text) {
        if (text == null || text.isEmpty()) return;
        if (emojiQuery.length() + text.length() > 40) return;
        emojiQuery += text;
        emojiQueryLastAppend = text.length();
        refreshEmojiSearch();
    }

    private String currentClipText() {
        if (clipboard == null || !clipboard.hasPrimaryClip()) return null;
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return null;
        CharSequence text = clip.getItemAt(0).coerceToText(this);
        return text == null ? null : text.toString();
    }

    /** True when the primary clip carries Lipi's self marker
     *  (set by settings tap-to-copy, v1.2.0). */
    private boolean currentClipMarkedSelf() {
        if (clipboard == null || !clipboard.hasPrimaryClip()) return false;
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getDescription() == null) return false;
        android.os.PersistableBundle extras =
            clip.getDescription().getExtras();
        return extras != null
            && extras.getBoolean(ClipboardPins.SELF_CLIP_EXTRA, false);
    }

    private View buildClipboardPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.addView(panelHeader("Clipboard · ক্লিপবোর্ড"));
        TextView note = new TextView(this);
        note.setText("Pin a clip to keep it longer. Pinned clips "
            + "are saved only on this phone — delete anytime. "
            + "Unpinned history lasts only while Lipi is open.");
        note.setTextSize(12);
        note.setTextColor(theme.panelText);
        note.setAlpha(0.75f);
        note.setPadding(dp(10), 0, dp(10), dp(6));
        panelView.addView(note);

        final java.util.List<String> pinned = prefs.pinnedClips();
        List<String> clips = new ArrayList<String>();
        if (!privateField) {
            String current = currentClipText();
            // Lipi's own settings copy never shows as a recent
            // clip (a pinned clip still shows under Pinned).
            boolean selfClip = ClipboardPins.isSelfClip(current,
                currentClipMarkedSelf(), prefs.selfCopiedClipToken(),
                prefs.selfCopiedClipAt(), System.currentTimeMillis());
            if (current != null && !current.isEmpty() && !selfClip
                    && !pinned.contains(current)) clips.add(current);
            for (String c : sessionClips) {
                if (!clips.contains(c) && !pinned.contains(c)) {
                    clips.add(c);
                }
            }
        }

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        if (!pinned.isEmpty()) {
            list.addView(panelTitle("\uD83D\uDCCC Pinned"));
            for (String clip : pinned) {
                list.addView(clipRow(clip, true));
            }
        }
        if (!clips.isEmpty()) {
            LinearLayout recentHdr = new LinearLayout(this);
            recentHdr.setOrientation(LinearLayout.HORIZONTAL);
            recentHdr.setGravity(Gravity.CENTER_VERTICAL);
            recentHdr.addView(panelTitle("Recent"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView clearBtn = new TextView(this);
            clearBtn.setText("Clear");
            clearBtn.setTextSize(13);
            clearBtn.setTextColor(theme.suggestionText);
            clearBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
            clearBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    feedback(v);
                    sessionClips.clear();
                    rebuild();
                }
            });
            recentHdr.addView(clearBtn);
            list.addView(recentHdr);
            for (String clip : clips) {
                list.addView(clipRow(clip, false));
            }
        }
        if (pinned.isEmpty() && clips.isEmpty()) {
            list.addView(panelTitle("Nothing copied yet"));
        }
        scroll.addView(list);
        panelView.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(196)));
        return panelView;
    }

    /** One clipboard row: tap pastes; \uD83D\uDCCC pins/unpins;
     *  \u2715 deletes a pinned clip. */
    private View clipRow(final String clip, final boolean isPinned) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(theme.keyBg, 12));
        row.setPadding(dp(12), dp(6), dp(6), dp(6));
        TextView item = new TextView(this);
        item.setText(clip.length() > 120
            ? clip.substring(0, 120) + "\u2026" : clip);
        item.setTextSize(15);
        item.setTextColor(theme.keyText);
        item.setMaxLines(3);
        item.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(item, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pin = new TextView(this);
        pin.setText(isPinned ? "\uD83D\uDCCC" : "\uD83D\uDCCC\uFE0E");
        pin.setTextSize(18);
        pin.setGravity(Gravity.CENTER);
        pin.setAlpha(isPinned ? 1f : 0.45f);
        pin.setContentDescription(isPinned ? "Unpin" : "Pin");
        pin.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                java.util.List<String> pins = prefs.pinnedClips();
                pins = isPinned
                    ? ClipboardPins.unpin(pins, clip)
                    : ClipboardPins.pin(pins, clip);
                prefs.setPinnedClips(pins);
                rebuild();
            }
        });
        row.addView(pin, new LinearLayout.LayoutParams(dp(44), dp(44)));
        if (isPinned) {
            TextView del = new TextView(this);
            del.setText("\u2715");
            del.setTextSize(17);
            del.setGravity(Gravity.CENTER);
            del.setTextColor(theme.keyText);
            del.setContentDescription("Delete pinned clip");
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    feedback(v);
                    prefs.setPinnedClips(ClipboardPins.unpin(
                        prefs.pinnedClips(), clip));
                    rebuild();
                }
            });
            row.addView(del, new LinearLayout.LayoutParams(dp(44), dp(44)));
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                feedback(v);
                commitComposingBest(false);
                commitDirect(clip);
                panel = PANEL_NONE;
                rebuild();
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.setMargins(dp(8), dp(4), dp(8), dp(4));
        row.setLayoutParams(ilp);
        return row;
    }

    private View buildEditPanel() {
        LinearLayout panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.addView(panelHeader("Text editing · লেখা সম্পাদনা"));
        String[][] rows = {
            {"←", "↑", "↓", "→"},
            {"Select", "Copy", "Cut", "Paste"},
            {"Select all", "⌫", "ABC", "↵"},
        };
        for (String[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (final String label : r) {
                TextView btn = new TextView(this);
                btn.setText(label.equals("Select") && selectMode ? "Selecting ✓" : label);
                btn.setTextSize(16);
                btn.setGravity(Gravity.CENTER);
                btn.setTextColor(theme.keyText);
                btn.setBackground(rounded(
                    label.equals("Select") && selectMode ? theme.accent : theme.keyBg, 10));
                if (label.equals("Select") && selectMode) btn.setTextColor(theme.accentText);
                final boolean repeatable = label.equals("\u2190") || label.equals("\u2192")
                    || label.equals("\u2191") || label.equals("\u2193")
                    || label.equals("\u232B");
                if (repeatable) {
                    btn.setOnTouchListener(new View.OnTouchListener() {
                        private Runnable repeatTask;
                        @Override public boolean onTouch(View v, MotionEvent e) {
                            int act = e.getActionMasked();
                            if (act == MotionEvent.ACTION_DOWN) {
                                feedback(v);
                                onEditAction(label);
                                repeatTask = new Runnable() {
                                    @Override public void run() {
                                        onEditAction(label);
                                        handler.postDelayed(this, 65);
                                    }
                                };
                                handler.postDelayed(repeatTask, 380);
                                return true;
                            } else if (act == MotionEvent.ACTION_UP
                                    || act == MotionEvent.ACTION_CANCEL) {
                                if (repeatTask != null) {
                                    handler.removeCallbacks(repeatTask);
                                    repeatTask = null;
                                }
                                return true;
                            }
                            return false;
                        }
                    });
                } else {
                    btn.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            feedback(v);
                            onEditAction(label);
                        }
                    });
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(54), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                row.addView(btn, lp);
            }
            panelView.addView(row);
        }
        return panelView;
    }

    private void onEditAction(String label) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (label.equals("←")) moveCursor(-1);
        else if (label.equals("→")) moveCursor(1);
        else if (label.equals("↑")) sendKey(KeyEvent.KEYCODE_DPAD_UP);
        else if (label.equals("↓")) sendKey(KeyEvent.KEYCODE_DPAD_DOWN);
        else if (label.equals("Select")) {
            commitComposingBest(false);
            selectMode = !selectMode; rebuild();
        }
        else if (label.equals("Copy")) {
            commitComposingBest(false);
            ic.performContextMenuAction(android.R.id.copy);
            if (selectMode) { selectMode = false; rebuild(); }
        }
        else if (label.equals("Cut")) {
            commitComposingBest(false);
            ic.performContextMenuAction(android.R.id.cut);
            if (selectMode) { selectMode = false; rebuild(); }
        }
        else if (label.equals("Paste")) {
            commitComposingBest(false);
            ic.performContextMenuAction(android.R.id.paste);
        }
        else if (label.equals("Select all")) {
            commitComposingBest(false);
            ic.performContextMenuAction(android.R.id.selectAll);
        }
        else if (label.equals("⌫")) doBackspace();
        else if (label.equals("ABC")) { panel = PANEL_NONE; rebuild(); }
        else if (label.equals("↵")) doEnter();
    }

    private void sendKey(int keyCode) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        expectedSelEnd = -2;
        lastCharKnown = false;
        int meta = selectMode ? KeyEvent.META_SHIFT_ON : 0;
        long now = System.currentTimeMillis();
        ic.sendKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta));
        ic.sendKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta));
    }

    private void moveCursor(int direction) {
        if (emojiSearchActive && panel == PANEL_EMOJI) return;
        expectedSelEnd = -2;
        lastCharKnown = false;
        commitComposingBest(false);
        sendKey(direction < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
    }

    // ---------------------------------------------------------------
    // Key actions & composing text
    // ---------------------------------------------------------------

    private boolean hasSelection() {
        return selStart >= 0 && selEnd >= 0 && selStart != selEnd;
    }

    /** v1.9: typing replaces a selection. Reset composition and
     *  anchor expected cursor at the selection start so the new
     *  word tracks correctly from its first letter. */
    private void prepareForTypingOverSelection() {
        if (!hasSelection()) return;
        composer.finish();
        banglaWord.setLength(0);
        showingNext = false;
        prevWord = "";
        pendingAutoLiteral = null;
        pendingAutoCorrected = null;
        expectedSelEnd = selStart;
        lastSelEnd = selStart;
        selEnd = selStart;
        stripCacheKey = null;
    }

    private void onKey(KeyDef k) {
        if (emojiSearchActive && panel == PANEL_EMOJI) {
            onEmojiSearchKey(k);
            return;
        }
        String action = k.action;
        if (action.equals("letter") || action.equals("bangla")
                || action.equals("direct") || action.equals("punct")
                || action.equals("space") || action.equals("enter")) {
            prepareForTypingOverSelection();
        }
        if (!action.equals("back")) {
            pendingAutoLiteral = null;
            pendingAutoCorrected = null;
        }
        if (action.equals("letter")) {
            showingNext = false;
            char c = k.value.charAt(0);
            boolean shiftWasOnce = shiftState == 1;
            if (shiftState > 0) c = Character.toUpperCase(c);
            if (shiftWasOnce) shiftState = 0;
            if (noSuggestionsField && layout == Prefs.LAYOUT_ENGLISH) {
                // Email/URL/number/password fields: plain direct typing.
                commitDirect(String.valueOf(c));
            } else {
                // v1.7 instant: no cursor-guard IPC per letter.
                // onUpdateSelection forgets the word if the user
                // tapped elsewhere; space/backspace/candidate
                // commits still guard before replacing text.
                composer.type(String.valueOf(c), displayFn(), sink());
            }
            if (shiftWasOnce) refreshKeyLabels();
            // Strip work happens after the commit, coalesced.
            scheduleToolbarUpdate();
        } else if (action.equals("bangla")) {
            onBanglaKey(k.value);
        } else if (action.equals("emoji")) {
            panel = PANEL_EMOJI;
            rebuild();
        } else if (action.equals("direct")) {
            showingNext = false;
            commitComposingBest(false);
            commitDirect(k.value);
            // Bengali signs from the symbols panel continue the
            // current বাংলা word; anything else ends it.
            if (layout == Prefs.LAYOUT_BANGLA && banglaWord.length() > 0
                    && k.value.length() > 0
                    && k.value.charAt(0) >= '\u0980'
                    && k.value.charAt(0) <= '\u09FF') {
                banglaWord.append(k.value);
            } else {
                banglaWord.setLength(0);
            }
            afterKey();
        } else if (action.equals("shift")) {
            long now = System.currentTimeMillis();
            if (shiftState == 1 && now - lastShiftTap < 350) shiftState = 2;
            else if (shiftState == 2) shiftState = 0;
            else shiftState = shiftState == 1 ? 0 : 1;
            // A manual shift-off at sentence start is respected by
            // auto-capital until the next space/enter/new field.
            manualShiftOff = shiftState == 0;
            lastShiftTap = now;
            refreshKeyLabels();
        } else if (action.equals("back")) {
            doBackspace();
        } else if (action.equals("space")) {
            manualShiftOff = false;
            doSpace();
        } else if (action.equals("enter")) {
            manualShiftOff = false;
            doEnter();
        } else if (action.equals("globe")) {
            // v1.9.1: Android's own "Change keyboard" dialog,
            // same as Gboard (the user's screenshot) — Lipi
            // layouts are subtypes, listed with other keyboards.
            showChangeKeyboardDialog();
        } else if (action.equals("symbols")) {
            panel = PANEL_SYMBOLS;
            symbolsPage = 0;
            rebuild();
        } else if (action.equals("symbols_page")) {
            symbolsPage = symbolsPage == 0 ? 1 : 0;
            rebuild();
        } else if (action.equals("abc")) {
            panel = PANEL_NONE;
            emojiSearchActive = false;
            rebuild();
        } else if (action.equals("punct")) {
            showingNext = false;
            banglaWord.setLength(0);
            commitComposingBest(false);
            commitDirect(k.value);
            afterKey();
        }
    }

    private void afterKey() {
        scheduleToolbarUpdate();
    }

    private void onBanglaKey(String key) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // Tracked locally (v1.7): no editor IPC per বাংলা key.
        // Only the first key in a field with existing text reads it.
        char prev;
        if (lastCharKnown) {
            prev = lastCommittedChar;
        } else {
            CharSequence before = ic.getTextBeforeCursor(1, 0);
            prev = (before == null || before.length() == 0)
                ? 0 : before.charAt(0);
        }
        String out = BanglaLayout.isVowelKey(key)
            ? BanglaLayout.vowelOutput(key, prev)
            : BanglaLayout.keyOutput(key, prev);
        if (out.startsWith("\b")) {
            // Hasanta + vowel: ক্ + ই = কি (delete the hasanta).
            ic.deleteSurroundingText(1, 0);
            noteEdit(1, "");
            if (banglaWord.length() > 0) {
                banglaWord.deleteCharAt(banglaWord.length() - 1);
            }
            out = out.substring(1);
        }
        if (!out.isEmpty()) {
            ic.commitText(out, 1);
            noteEdit(0, out);
        }
        lastBanglaCommitLength = out.length();
        banglaWord.append(out);
        showingNext = false;
        scheduleToolbarUpdate();
    }

    // Reused on every keypress instead of allocating per letter.
    private final WordComposer.DisplayFn displayFnInstance =
        new WordComposer.DisplayFn() {
            @Override public String display(String roman) {
                if (layout == Prefs.LAYOUT_GOOGLE) {
                    // Learned choice wins: tapping the literal back
                    // (তর) teaches Lipi not to auto-correct tor again.
                    // v1.9.1: route learned through displayWord —
                    // a learned NON-word (সনার learned from an old
                    // commit) must not beat the confident correct
                    // word (sonar = সোনার) forever.
                    String learned = privateField ? null
                        : learnedCached(roman);
                    if (autoCorrectOn && smartOn && !privateField
                            && !noSuggestionsField) {
                        String key = roman + "|" + learned
                            + "|" + smart.isLoaded();
                        if (key.equals(autoCacheKey)) {
                            return autoCacheDisplay;
                        }
                        String display = SuggestionStrip.displayWord(
                            roman, learned, smart, smartOn, true);
                        autoCacheKey = key;
                        autoCacheDisplay = display;
                        return display;
                    }
                    if (learned != null) return learned;
                    return Transliteration.transliterate(
                        roman, Transliteration.MODE_GOOGLE);
                }
                if (layout == Prefs.LAYOUT_AVRO) {
                    return Transliteration.transliterate(
                        roman, Transliteration.MODE_AVRO);
                }
                return roman;
            }
        };

    private WordComposer.DisplayFn displayFn() { return displayFnInstance; }

    private final WordComposer.Sink sinkInstance = new WordComposer.Sink() {
        @Override public void replaceBeforeCursor(int deleteCount,
                                                  String insert) {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            if (deleteCount == 0) {
                // Pure append (English fast path): one editor call.
                if (!insert.isEmpty()) ic.commitText(insert, 1);
                noteEdit(0, insert);
                return;
            }
            ic.beginBatchEdit();
            try {
                ic.deleteSurroundingText(deleteCount, 0);
                if (!insert.isEmpty()) ic.commitText(insert, 1);
            } finally {
                ic.endBatchEdit();
            }
            noteEdit(deleteCount, insert);
        }
    };

    private WordComposer.Sink sink() { return sinkInstance; }

    /** If the cursor is no longer right after our word (user tapped
     *  elsewhere, editor changed text), forget the word so we never
     *  delete or replace somebody else's characters. */
    private void guardComposing() {
        if (!composer.hasDisplay()) return;
        // v1.9: selection tracking already proves the cursor is
        // right after our word (a tap elsewhere finishes the
        // composer in onUpdateSelection) — skip the IPC.
        if (expectedSelEnd >= 0 && !hasSelection()) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) { composer.finish(); return; }
        CharSequence before =
            ic.getTextBeforeCursor(composer.display().length(), 0);
        composer.verifyBeforeCursor(before);
    }

    private String bestCandidate() {
        String roman = composer.roman();
        if (roman.isEmpty()) return "";
        if (layout == Prefs.LAYOUT_ENGLISH) return roman;
        int mode = layout == Prefs.LAYOUT_AVRO
            ? Transliteration.MODE_AVRO : Transliteration.MODE_GOOGLE;
        if (layout == Prefs.LAYOUT_GOOGLE) {
            return displayFn().display(roman);
        }
        return Transliteration.transliterate(roman, mode);
    }

    private void commitCandidate(String candidate, boolean addSpace) {
        if (getCurrentInputConnection() == null) return;
        guardComposing();
        String roman = composer.roman();
        pendingAutoLiteral = null;
        pendingAutoCorrected = null;
        if (addSpace && layout == Prefs.LAYOUT_GOOGLE && autoCorrectOn
                && !privateField && !roman.isEmpty()) {
            String literal = Transliteration.transliterate(
                roman, Transliteration.MODE_GOOGLE);
            if (!candidate.equals(literal)
                    && candidate.equals(SuggestionStrip.autoCorrect(
                        roman, smart, smartOn))) {
                pendingAutoLiteral = literal;
                pendingAutoCorrected = candidate;
            }
        }
        boolean isShortcut = !privateField && !noSuggestionsField
            && candidate.equals(TextShortcuts.find(shortcutsCache, roman));
        if (!isShortcut && !privateField && isPhonetic() && !candidate.equals(roman)) {
            prefs.learn(roman, candidate);
            learnedCache.put(roman.toLowerCase(), candidate);
        }
        // v1.8: tapping an English suggestion learns that word
        // (never from password/email/URL fields).
        if (!isShortcut && !privateField && !noSuggestionsField
                && layout == Prefs.LAYOUT_ENGLISH
                && !candidate.equals(roman)) {
            prefs.learnEnglish(candidate);
            learnedEnglishCache.add(candidate.toLowerCase());
        }
        composer.commit(candidate, addSpace, sink());
        lastSpaceCommit = addSpace ? System.currentTimeMillis() : 0;
        if (isShortcut) {
            prevWord = "";
            showingNext = false;
        } else if (addSpace && isPhonetic()) {
            learnPair(prevWord, candidate);
            prevWord = candidate;
            refreshNextCandidates();
        } else if (addSpace && layout == Prefs.LAYOUT_ENGLISH) {
            // v1.9 English next-word: I -> am, am -> a/the.
            String word = candidate.toLowerCase();
            learnPair(prevWord, word);
            prevWord = word;
            refreshNextCandidates();
        } else {
            showingNext = false;
        }
        maybeAutoCap();
        refreshKeyLabels();
        scheduleToolbarUpdate();
    }

    private void commitComposingBest(boolean addSpace) {
        if (composer.isEmpty()) return;
        if (getCurrentInputConnection() == null) { composer.finish(); return; }
        guardComposing();
        if (composer.isEmpty()) return;
        composer.commit(bestCandidate(), addSpace, sink());
        scheduleToolbarUpdate();
    }

    private void commitDirect(String text) {
        prepareForTypingOverSelection();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(text, 1);
            noteEdit(0, text);
        }
    }

    private void doSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        guardComposing();
        if (!composer.isEmpty()) {
            commitCandidate(bestCandidate(), true);
            return;
        }
        // Double-space period (English).
        long now = System.currentTimeMillis();
        if (layout == Prefs.LAYOUT_ENGLISH && doubleSpaceOn
                && now - lastSpaceCommit < 500) {
            CharSequence before = ic.getTextBeforeCursor(2, 0);
            if (before != null && before.length() == 2
                    && before.charAt(1) == ' '
                    && Character.isLetterOrDigit(before.charAt(0))) {
                ic.deleteSurroundingText(1, 0);
                ic.commitText(". ", 1);
                noteEdit(1, ". ");
                lastSpaceCommit = 0;
                prevWord = "";
                showingNext = false;
                maybeAutoCap();
                refreshKeyLabels();
                scheduleToolbarUpdate();
                return;
            }
        }
        // বাংলা / existing text: finish the word, offer next words.
        String finished = banglaWord.length() > 0
            ? banglaWord.toString() : wordBeforeCursor();
        ic.commitText(" ", 1);
        noteEdit(0, " ");
        lastSpaceCommit = now;
        if (!finished.isEmpty()) {
            String word = layout == Prefs.LAYOUT_ENGLISH
                ? finished.toLowerCase() : finished;
            learnPair(prevWord, word);
            prevWord = word;
            banglaWord.setLength(0);
            refreshNextCandidates();
        } else {
            showingNext = false;
        }
        maybeAutoCap();
        refreshKeyLabels();
        scheduleToolbarUpdate();
    }

    private void doEnter() {
        showingNext = false;
        banglaWord.setLength(0);
        commitComposingBest(false);
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // v1.1.0: search/go/send/done/next perform the editor
        // action (browser search, chat send); a plain multiline
        // field with no action inserts a newline.
        int action = EnterLogic.decide(editorAction,
            editorImeOptions, multiline, editorActionLabel);
        if (action == EnterLogic.NEWLINE) {
            ic.commitText("\n", 1);
            noteEdit(0, "\n");
        } else {
            boolean handled = ic.performEditorAction(action);
            if (!handled) {
                // Fallback only when the app did not handle the
                // action: one hardware-style enter, never both.
                long now = System.currentTimeMillis();
                ic.sendKeyEvent(new KeyEvent(now, now,
                    KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0));
                ic.sendKeyEvent(new KeyEvent(now, now,
                    KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0));
            }
            expectedSelEnd = -2;
            lastCharKnown = false;
            // After send/search/go/done, minimize. Next/previous
            // keep the keyboard up for the next field.
            if (EnterLogic.hideAfter(action)) {
                requestHideSelf(0);
                return;
            }
        }
        maybeAutoCap();
        refreshKeyLabels();
        scheduleToolbarUpdate();
    }

    private void doBackspace() {
        if (emojiSearchActive && panel == PANEL_EMOJI) {
            emojiQuery = EmojiSearch.backspaceQuery(emojiQuery);
            emojiQueryLastAppend = 0;
            refreshEmojiSearch();
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        // v1.9 selection delete: deleteSurroundingText deletes
        // AROUND a selection, never the selection itself — that
        // is why select-all + backspace did nothing. Delete the
        // selection by committing empty text over it.
        boolean selection = hasSelection();
        if (!selection) {
            CharSequence selected = ic.getSelectedText(0);
            selection = selected != null && selected.length() > 0;
            if (selection && selStart < 0) selStart = 0;
        }
        if (selection) {
            int anchor = selStart >= 0 ? selStart : 0;
            composer.finish();
            banglaWord.setLength(0);
            showingNext = false;
            prevWord = "";
            pendingAutoLiteral = null;
            pendingAutoCorrected = null;
            ic.commitText("", 1);
            expectedSelEnd = anchor;
            lastSelEnd = anchor;
            selStart = anchor;
            selEnd = anchor;
            lastCharKnown = false;
            lastTwoChars = "";
            stripCacheKey = null;
            maybeAutoCap();
            refreshKeyLabels();
            scheduleToolbarUpdate();
            return;
        }
        lastCharKnown = false;
        lastTwoChars = "";
        expectedSelEnd = -2;
        // Undo auto-correct: backspace immediately after the space
        // that committed তোর restores the literal তর (with space).
        if (pendingAutoCorrected != null && composer.isEmpty()) {
            String committed = pendingAutoCorrected + " ";
            CharSequence before =
                ic.getTextBeforeCursor(committed.length(), 0);
            String literal = pendingAutoLiteral;
            pendingAutoLiteral = null;
            pendingAutoCorrected = null;
            if (before != null && before.toString().equals(committed)) {
                ic.beginBatchEdit();
                try {
                    ic.deleteSurroundingText(committed.length(), 0);
                    ic.commitText(literal + " ", 1);
                } finally {
                    ic.endBatchEdit();
                }
                prevWord = literal;
                showingNext = false;
                scheduleToolbarUpdate();
                return;
            }
        }
        if (showingNext) { showingNext = false; scheduleToolbarUpdate(); }
        guardComposing();
        if (!composer.isEmpty()) {
            composer.backspace(displayFn(), sink());
            if (composer.isEmpty()) {
                // Deleted back to sentence start: capital returns.
                maybeAutoCap();
                refreshKeyLabels();
            }
            scheduleToolbarUpdate();
            return;
        }
        // Delete one grapheme-ish unit: kar/sign alone, ড় as one,
        // or a consonant with its hasanta chain (ক্ষ, ক্ত).
        CharSequence before = ic.getTextBeforeCursor(16, 0);
        if (before == null || before.length() == 0) {
            ic.deleteSurroundingText(1, 0);
            banglaWord.setLength(0);
            return;
        }
        int delete = BanglaLayout.deleteLength(before);
        String deleted = before.subSequence(
            before.length() - Math.min(delete, before.length()),
            before.length()).toString();
        ic.deleteSurroundingText(delete, 0);
        if (banglaWord.length() >= deleted.length()
                && banglaWord.toString().endsWith(deleted)) {
            banglaWord.setLength(banglaWord.length() - deleted.length());
        } else if (layout == Prefs.LAYOUT_BANGLA) {
            banglaWord.setLength(0);
        }
        lastBanglaCommitLength = 0;
        maybeAutoCap();
        // v1.3 set shiftState here but never refreshed the labels,
        // so keys stayed lowercase after deleting the first letter.
        refreshKeyLabels();
        scheduleToolbarUpdate();
    }

    private void maybeAutoCap() {
        if (layout != Prefs.LAYOUT_ENGLISH) return;
        // v1.9: answer from locally tracked chars when known;
        // editor IPC only after deletes/unknown cursor moves.
        CharSequence before;
        if (lastCharKnown) {
            before = lastTwoChars;
        } else {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            before = ic.getTextBeforeCursor(2, 0);
        }
        shiftState = ShiftLogic.afterEdit(shiftState, before,
            autoCapOn, manualShiftOff, privateField);
    }
}
