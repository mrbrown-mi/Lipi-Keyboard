package com.keyboard.lipi;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

/** v1.1.1 tests: popup above key, English styled letters,
 *  banking only in About, voice typing removed everywhere. */
public class PopupTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void isTrue(String name, boolean cond) {
        if (cond) passed++;
        else { failed++; System.out.println("FAIL " + name); }
    }

    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)),
            StandardCharsets.UTF_8);
    }

    private static String section(String src, String from, String to) {
        int a = src.indexOf(from);
        int b = src.indexOf(to, a + 1);
        return (a < 0 || b < 0) ? "" : src.substring(a, b);
    }

    public static void main(String[] args) throws Exception {
        // ---- Popup overlay always above key, inside root ----
        // Root coordinates, density 3: root 1080 wide, toolbar
        // strip 49dp=147 above top row, row pitch 54dp=162.
        // Key tops per layout: English q/a/z, symbols 1/@/*,
        // \u09ac\u09be\u0982\u09b2\u09be vowel/\u0995/\u099f/\u09aa/\u09b8 (bottom-adjacent), phonetic
        // symbols same rows. Bottom (spacebar) row excluded:
        // it has no alternates.
        int rootW = 1080, pad = 18, margin = 12, gap = 12;
        int[] keyTops = {147, 309, 471, 633, 795};
        int[] counts = {1, 2, 4, 6, 8, 10};
        for (int top : keyTops) {
            for (int n : counts) {
                int cols = PopupGeometry.columns(n);
                int cellDp = n > 6 ? 44 : 46;
                int[] fit = PopupGeometry.fitInRoot(540, top, n, cols,
                    (cellDp + 4) * 3, 54 * 3, pad, rootW, margin, gap);
                int x = fit[0], y = fit[1], w = fit[2], h = fit[3];
                isTrue("overlay inside root top=" + top + " n=" + n,
                    y >= 0 && x >= margin && x + w <= rootW - margin);
                isTrue("overlay bottom above key top=" + top + " n=" + n,
                    y + h <= top - gap);
                isTrue("overlay size=grid top=" + top + " n=" + n,
                    w == cols * fit[4] + pad * 2
                    && h == PopupGeometry.rows(n, cols) * fit[5] + pad * 2);
            }
        }
        // Top row (keyTop = 46dp toolbar = 138px): ONE
        // full-height row, never the old squeezed 2-row grid
        // whose fractions clipped half-height (long-press 1).
        int toolbarH = 138, topPad = 9, topGap = 6;
        String[] digitKeys = {"1","2","3","4","5","6","7","8","9","0",
            "\u09e7","\u09e8","\u09e9","\u09ea","\u09eb",
            "\u09ec","\u09ed","\u09ee","\u09ef","\u09e6"};
        for (String dk : digitKeys) {
            String[] alts = SymbolAlternates.forSymbol(dk);
            int n = alts.length;
            int cols = PopupGeometry.columnsFor(n, toolbarH, toolbarH);
            isTrue("top digit " + dk + " single row cols=count",
                cols == n && PopupGeometry.rows(n, cols) == 1);
            int cellW = n >= 7 ? 216 : 150;
            int[] fit = PopupGeometry.fitInRoot(54, toolbarH, n, cols,
                cellW, 162, topPad, rootW, margin, topGap);
            isTrue("top digit " + dk + " full readable height, above",
                fit[5] >= 96 && fit[1] >= 0
                && fit[1] + fit[3] <= toolbarH - topGap
                && fit[3] == fit[5] + topPad * 2);
            if (n >= 7) {
                isTrue("top digit " + dk + " distributed full width",
                    fit[2] >= rootW - margin * 2 - 24
                    && fit[0] >= margin
                    && fit[0] + fit[2] <= rootW - margin);
            }
            boolean slideOk = true;
            for (int i = 0; i < n; i++) {
                int fx = fit[0] + topPad + i * fit[4] + fit[4] / 2;
                int fy = fit[1] + topPad + fit[5] / 2;
                if (PopupGeometry.indexAt(fx, fy, fit[0], fit[1],
                        n, cols, fit[4], fit[5], topPad) != i) {
                    slideOk = false;
                }
            }
            isTrue("top digit " + dk + " slide maps visual cells",
                slideOk);
        }
        // \u09ac\u09be\u0982\u09b2\u09be vowel row is top row too (\u0985 -> \u098b);
        // consonant row below it keeps the grid.
        isTrue("bangla vowel row top, single row",
            PopupGeometry.isTopRow(toolbarH, toolbarH)
            && PopupGeometry.columnsFor(1, toolbarH, toolbarH) == 1);
        isTrue("bangla consonant row not top, grid kept",
            !PopupGeometry.isTopRow(toolbarH + 162, toolbarH)
            && PopupGeometry.columnsFor(4, toolbarH + 162, toolbarH) == 4);
        // a-row accents regression: still 4 cols x 2 rows.
        isTrue("a accents still 4x2 grid",
            PopupGeometry.columnsFor(8, 309, toolbarH) == 4
            && PopupGeometry.rows(8, 4) == 2);
        int[] aFit = PopupGeometry.fitInRoot(180, 309, 8, 4,
            144, 162, pad, rootW, margin, gap);
        isTrue("a accents 2 rows fit above a-row",
            aFit[1] >= 0 && aFit[1] + aFit[3] <= 309 - gap);
        // Bottom-adjacent rows (z / \u09b8): popup above them,
        // nowhere near spacebar row below.
        int[] zFit = PopupGeometry.fitInRoot(540, 471, 8, 4,
            144, 162, pad, rootW, margin, gap);
        isTrue("z-row popup above, not over spacebar",
            zFit[1] + zFit[3] <= 471 - gap);
        int[] banglaFit = PopupGeometry.fitInRoot(540, 795, 4, 4,
            150, 162, pad, rootW, margin, gap);
        isTrue("bangla bottom-adjacent popup above",
            banglaFit[1] + banglaFit[3] <= 795 - gap);
        // Edge keys clamp horizontally, still above.
        int[] left = PopupGeometry.fitInRoot(54, 147, 8, 4,
            144, 162, pad, rootW, margin, gap);
        isTrue("overlay left edge clamped above",
            left[0] == margin && left[1] + left[3] <= 147 - gap);
        int[] right = PopupGeometry.fitInRoot(1026, 147, 8, 4,
            144, 162, pad, rootW, margin, gap);
        isTrue("overlay right edge clamped above",
            right[0] == rootW - right[2] - margin
            && right[1] + right[3] <= 147 - gap);
        // Narrow root: width shrinks, still clamped + above.
        int[] narrow = PopupGeometry.fitInRoot(160, 309, 10, 5,
            144, 162, pad, 960, margin, gap);
        isTrue("narrow root overlay fits",
            narrow[0] >= margin && narrow[0] + narrow[2] <= 960 - margin
            && narrow[1] + narrow[3] <= 309 - gap);
        // Slide mapping: finger at each visual cell centre of
        // the fitted a-accents overlay selects that alternate.
        for (int i = 0; i < 8; i++) {
            int[] cell = PopupGeometry.cellForIndex(i, 8, 4);
            int fx = aFit[0] + pad + cell[1] * aFit[4] + aFit[4] / 2;
            int fy = aFit[1] + pad + cell[0] * aFit[5] + aFit[5] / 2;
            isTrue("slide to visual cell " + i,
                PopupGeometry.indexAt(fx, fy, aFit[0], aFit[1],
                    8, 4, aFit[4], aFit[5], pad) == i);
        }

        // ---- Grid: primary chunk on bottom row (Gboard a) ----
        isTrue("cols 4->4", PopupGeometry.columns(4) == 4);
        isTrue("cols 8->4", PopupGeometry.columns(8) == 4);
        isTrue("cols 9->5", PopupGeometry.columns(9) == 5);
        isTrue("a bottom-left is index0 (à)",
            PopupGeometry.indexForCell(1, 0, 8, 4) == 0);
        isTrue("a top-left is index4 (æ)",
            PopupGeometry.indexForCell(0, 0, 8, 4) == 4);
        isTrue("a top-right is index7 (ā)",
            PopupGeometry.indexForCell(0, 3, 8, 4) == 7);
        for (int n = 1; n <= 10; n++) {
            int cols = PopupGeometry.columns(n);
            boolean roundtrip = true;
            for (int i = 0; i < n; i++) {
                int[] cell = PopupGeometry.cellForIndex(i, n, cols);
                if (PopupGeometry.indexForCell(cell[0], cell[1], n, cols) != i) {
                    roundtrip = false;
                }
            }
            isTrue("cell roundtrip n=" + n, roundtrip);
        }
        // Short top row clamps to its last alternate (n=7, cols=4).
        isTrue("short top row clamp",
            PopupGeometry.indexForCell(0, 3, 7, 4) == 6);

        // ---- Slide hit mapping matches visual cells ----
        // Popup at (100,200), cell 120x150, pad 18, a: 8 alts 4 cols.
        isTrue("slide bottom-left à",
            PopupGeometry.indexAt(130, 480, 100, 200, 8, 4, 120, 150, 18) == 0);
        isTrue("slide top-left æ",
            PopupGeometry.indexAt(130, 230, 100, 200, 8, 4, 120, 150, 18) == 4);
        isTrue("slide along key row below popup = bottom row",
            PopupGeometry.indexAt(370, 700, 100, 200, 8, 4, 120, 150, 18) == 2);
        isTrue("slide above popup = top row",
            PopupGeometry.indexAt(490, 50, 100, 200, 8, 4, 120, 150, 18) == 7);
        isTrue("slide far left clamps",
            PopupGeometry.indexAt(0, 480, 100, 200, 8, 4, 120, 150, 18) == 0);
        isTrue("slide far right clamps",
            PopupGeometry.indexAt(2000, 480, 100, 200, 8, 4, 120, 150, 18) == 3);

        // ---- English styled letters ----
        String[] a = EnglishAlternates.forLetter('a', false);
        isTrue("a variants exact",
            Arrays.equals(a, new String[]{
                "à", "á", "â", "ä", "æ", "ã", "å", "ā"}));
        String[] aUp = EnglishAlternates.forLetter('a', true);
        isTrue("A variants capital",
            Arrays.equals(aUp, new String[]{
                "À", "Á", "Â", "Ä", "Æ", "Ã", "Å", "Ā"}));
        String rows23 = "asdfghjklzxcvbnm";
        for (int i = 0; i < rows23.length(); i++) {
            char c = rows23.charAt(i);
            String[] v = EnglishAlternates.forLetter(c, false);
            String[] up = EnglishAlternates.forLetter(c, true);
            isTrue("variants for " + c, v != null && v.length > 0
                && up != null && up.length == v.length);
            boolean distinct = true;
            for (int j = 0; j < v.length; j++) {
                if (v[j].equals(String.valueOf(c))) distinct = false;
                for (int k = j + 1; k < v.length; k++) {
                    if (v[j].equals(v[k])) distinct = false;
                }
            }
            isTrue("variants distinct " + c, distinct);
        }
        isTrue("n has ñ first",
            EnglishAlternates.forLetter('n', false)[0].equals("ñ"));
        isTrue("c has ç first",
            EnglishAlternates.forLetter('c', false)[0].equals("ç"));
        isTrue("s has ß first, capital ẞ",
            EnglishAlternates.forLetter('s', false)[0].equals("ß")
            && EnglishAlternates.forLetter('s', true)[0].equals("ẞ"));
        // Top row keeps number long-press: no accents there.
        String top = "qwertyuiop";
        for (int i = 0; i < top.length(); i++) {
            char c = top.charAt(i);
            isTrue("top row no accents " + c,
                EnglishAlternates.forLetter(c, false) == null
                && EnglishAlternates.isTopRow(c));
            isTrue("top row digit preserved " + c,
                Prefs.topRowDigit(Prefs.LAYOUT_ENGLISH, i)
                    .equals(String.valueOf((i + 1) % 10)));
        }

        // ---- Source-surface checks (banking / voice / version) ----
        String main = read(
            "src/com/keyboard/lipi/MainActivity.java");
        String ime = read(
            "src/com/keyboard/lipi/LipiImeService.java");
        String readme = read("README.md");
        String home = section(main, "private void buildSettingsHome()",
            "private void buildLanguages()");
        String about = section(main, "private void buildAbout()",
            "Built with Muse");
        isTrue("settings home has no banking",
            !home.contains("Banking"));
        isTrue("about keeps banking note",
            about.contains("Banking apps"));
        isTrue("settings home has no voice row",
            !home.contains("Voice"));
        isTrue("no voice page/row in app",
            !main.contains("Voice typing")
            && !main.contains("PAGE_VOICE")
            && !main.contains("buildVoice"));
        isTrue("no voice tool in toolbar/toolbox",
            !ime.contains("ic_tool_voice")
            && !ime.contains("\"Voice typing\"")
            && !ime.contains("startVoiceTyping"));
        isTrue("toolbox has 5 tools",
            ime.contains("{\"Theme\", \"Emoji\"}")
            && ime.contains("{\"Text editing\", \"Clipboard\"}")
            && ime.contains("{\"Settings\", null}"));
        isTrue("readme has no voice claim",
            !readme.toLowerCase().contains("voice"));
        isTrue("version 1.2.0 in app, readme download stays 1.1.1",
            main.contains("Version 1.2.0")
            && main.contains("Lipi Keyboard v1.2.0")
            && readme.contains("releases/download/v1.1.1/LipiKeyboard.apk")
            && readme.contains("17 themes")
            && !main.contains("Version 1.1.1")
            && !main.contains("Lipi Keyboard v1.1.1"));
        String build = read("build.sh");
        isTrue("popup is in-root overlay, no PopupWindow",
            ime.contains("PopupGeometry.fitInRoot(")
            && ime.contains("PopupGeometry.columnsFor(count, altKeyY, dp(46))")
            && ime.contains("root.addView(popup, flp)")
            && ime.contains("flp.topMargin = altPopupY")
            && ime.contains("flp.leftMargin = altPopupX")
            && ime.contains("root.setClipChildren(false)")
            && !ime.contains("new PopupWindow")
            && !ime.contains("showAtLocation(root"));
        isTrue("versionCode 18, versionName 1.2.0",
            build.contains("--version-code 18 --version-name 1.2.0"));

        System.out.println("Popup tests: " + passed + " passed, "
            + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
