package com.wajeeh.dictate;

import java.util.ArrayList;
import java.util.List;

/**
 * Which keyboards of this app are switched on. Only the switched OFF ids are saved, so a keyboard that is added later
 * is in the list by itself and is on. Plain Java, no Android classes.
 */
final class Keyboards {
    private Keyboards() { }

    static final String KEY = "kb_off";

    static boolean isOn(String off, String id) {
        return !("," + off + ",").contains("," + id + ",");
    }

    /** The new saved value after one keyboard is switched on or off. */
    static String set(String off, String id, boolean on) {
        StringBuilder sb = new StringBuilder();
        for (String x : off.split(","))
            if (!x.isEmpty() && !x.equals(id)) sb.append(sb.length() == 0 ? "" : ",").append(x);
        if (!on) sb.append(sb.length() == 0 ? "" : ",").append(id);
        return sb.toString();
    }

    /** The positions of the switched on keyboards. Never empty: if all are off (an old backup), all count as on. */
    static List<Integer> on(String off, String[] ids) {
        ArrayList<Integer> out = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) if (isOn(off, ids[i])) out.add(i);
        if (out.isEmpty()) for (int i = 0; i < ids.length; i++) out.add(i);
        return out;
    }

    /** The current keyboard if it is on, else the first one that is on. */
    static int usable(String off, String[] ids, int current) {
        List<Integer> l = on(off, ids);
        return l.contains(current) ? current : l.get(0);
    }

    /** The next switched on keyboard after the current one (the current one when it is the only one). */
    static int next(String off, String[] ids, int current) {
        List<Integer> l = on(off, ids);
        for (int i : l) if (i > current) return i;
        return l.get(0);
    }
}
