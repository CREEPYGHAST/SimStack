package io.github.creepyghast.simstack;

import static io.github.creepyghast.simstack.StackRules.*;

/** Plain Java 17+ tests. Run with tests/test.py. */
public class RulesTest {
    static int n;
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("Rules case " + (n + 1));
        n++;
    }

    public static void main(String[] args) {
        for (int role : new int[]{0, 1, 5}) {
            check(mode(role, true, false, false) == STATUS);
            check(mode(role, false, true, false) == NATIVE);
            check(mode(role, true, true, true) == NATIVE);
        }
        check(mode(6, false, true, true) == CONTROL);
        check(mode(6, true, false, false) == NATIVE);
        check(mode(6, false, true, false) == CONTROL);
        for (int role : new int[]{-1, 2, 3, 4, 7}) check(mode(role, true, true, false) == NATIVE);
        for (int i = -1; i <= 4; i++) {
            for (int j = -1; j <= 4; j++) check(eligible(2, 3, 7, i, j, false, false));
        }
        check(!eligible(1, 3, 7, 3, 2, false, false));
        check(!eligible(3, 3, 7, 3, 2, false, false));
        check(!eligible(2, 3, 3, 3, 2, false, false));
        check(!eligible(2, -1, 7, 3, 2, false, false));
        check(!eligible(2, 3, Integer.MAX_VALUE, 3, 2, false, false));
        check(!eligible(2, 3, 7, -2, 2, false, false));
        check(!eligible(2, 3, 7, 3, 5, false, false));
        check(!eligible(2, 3, 7, 3, 2, true, false));
        check(!eligible(2, 3, 7, 3, 2, false, true));
        check(secondFirst(3, 7, 7));
        check(!secondFirst(3, 7, 3));
        check(!secondFirst(3, 7, -1));
        int[] regular = {1,2,3,4,5}, noVoice = {6,7,8,9,10};
        for (int i = 0; i < 5; i++) {
            check(level(i+1, 11, regular, noVoice) == i);
            check(level(i+6, 11, regular, noVoice) == i);
        }
        check(level(11,11,regular,noVoice) == NO_SERVICE);
        check(level(12,11,regular,noVoice) == UNKNOWN);
        check(level(0,0,regular,noVoice) == UNKNOWN);
        check(network(null).isEmpty());
        check(network("  5G++ ").equals("5G++"));
        check(network("unknown carrier").isEmpty());
        System.out.println("PASS " + n + " policy checks");
    }
}
