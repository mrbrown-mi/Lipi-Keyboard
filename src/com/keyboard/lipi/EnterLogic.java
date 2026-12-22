package com.keyboard.lipi;

/** Enter-key editor-action decisions (v1.1.0). Pure, unit-tested.
 *  Action ids mirror EditorInfo.IME_ACTION_*. */
public final class EnterLogic {
    public static final int UNSPECIFIED = 0;
    public static final int NONE = 1;
    public static final int GO = 2;
    public static final int SEARCH = 3;
    public static final int SEND = 4;
    public static final int NEXT = 5;
    public static final int DONE = 6;
    public static final int PREVIOUS = 7;
    public static final int FLAG_NO_ENTER_ACTION = 0x40000000;
    public static final int NEWLINE = -1;

    private EnterLogic() {}

    /** Action to perform, or NEWLINE. An explicit editor action
     *  (search/go/send/done/next) wins even in a multiline field
     *  (chat send); IME_FLAG_NO_ENTER_ACTION or no action means
     *  the enter key inserts a newline. A custom action label
     *  (Search/Go/Send/Done/Next) is honoured when the action id
     *  itself is unspecified. */
    public static int decide(int action, int imeOptions,
            boolean multiline, String actionLabel) {
        if ((imeOptions & FLAG_NO_ENTER_ACTION) != 0) return NEWLINE;
        if (action >= GO && action <= PREVIOUS) return action;
        int labelled = actionForLabel(actionLabel);
        if (labelled != NEWLINE) return labelled;
        return NEWLINE;
    }

    public static int actionForLabel(String label) {
        if (label == null) return NEWLINE;
        String s = label.trim().toLowerCase();
        if (s.equals("search")) return SEARCH;
        if (s.equals("go")) return GO;
        if (s.equals("send")) return SEND;
        if (s.equals("done")) return DONE;
        if (s.equals("next")) return NEXT;
        return NEWLINE;
    }

    /** Minimize after send/search/go/done; stay for next/previous
     *  so the user can keep filling the form. */
    public static boolean hideAfter(int action) {
        return action == SEND || action == SEARCH
            || action == GO || action == DONE;
    }
}
