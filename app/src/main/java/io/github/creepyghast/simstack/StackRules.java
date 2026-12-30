package io.github.creepyghast.simstack;

/** Policy shared by all SystemUI hosts. No Android dependencies. */
final class StackRules {
    static final String PACKAGE = "com.android.systemui";
    static final String GROUP = "simstack";
    static final String BAR = "status";
    static final String PANEL = "panel";
    static final int UNKNOWN = -2;
    static final int NO_SERVICE = -1;
    static final int NATIVE = 0, STATUS = 1, CONTROL = 2;

    static int mode(int host, boolean status, boolean panel, boolean builtIn) {
        return switch (host) {
            // Phone, lock screen and the temporary status bar during expansion.
            case 0, 1, 5 -> status && !builtIn ? STATUS : NATIVE;
            case 6 -> panel ? CONTROL : NATIVE;
            default -> NATIVE;
        };
    }

    static boolean validSub(int sub) {
        return sub >= 0 && sub != Integer.MAX_VALUE;
    }

    static boolean eligible(int count, int a, int b, int levelA, int levelB,
                            boolean airplane, boolean special) {
        return count == 2 && validSub(a) && validSub(b) && a != b
                && levelA >= NO_SERVICE && levelA <= 4 && levelB >= NO_SERVICE && levelB <= 4
                && !airplane && !special;
    }

    // During a SIM handover, keep the system order if neither sub matches.
    static boolean secondFirst(int subA, int subB, int data) {
        return validSub(data) && subB == data && subA != data;
    }

    static int level(int tag, int noService, int[] normal, int[] noVoice) {
        if (tag == 0) return UNKNOWN;
        if (tag == noService) return NO_SERVICE;
        for (int i = 0; i < 5; i++) {
            if (normal[i] == tag || noVoice[i] == tag) return i;
        }
        // Do not turn an unknown, satellite or vendor-specific icon into signal bars.
        return UNKNOWN;
    }

    static String network(CharSequence raw) {
        if (raw == null || raw.length() > 12) return "";
        String s = raw.toString().trim();
        return s.length() <= 8 ? s : "";
    }
}
