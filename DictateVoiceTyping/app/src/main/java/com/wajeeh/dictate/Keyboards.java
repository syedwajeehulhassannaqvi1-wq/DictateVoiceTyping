package com.wajeeh.dictate;

import java.util.ArrayList;
import java.util.List;

/**
 * Which keyboards of this app are switched on. For the older keyboards only the switched OFF ids are saved, so they are
 * on by default. The keyboards of NewKeyboards are off by default: for them "+id" is saved when they are switched on.
 * Plain Java, no Android classes.
 */
final class Keyboards {
    private Keyboards() { }

    static final String KEY = "kb_off";

    static boolean isOn(String off, String id) {
        if (NewKeyboards.isNew(id)) return ("," + off + ",").contains(",+" + id + ",");
        return !("," + off + ",").contains("," + id + ",");
    }

    /** The new saved value after one keyboard is switched on or off. */
    static String set(String off, String id, boolean on) {
        StringBuilder sb = new StringBuilder();
        for (String x : off.split(","))
            if (!x.isEmpty() && !x.equals(id) && !x.equals("+" + id)) sb.append(sb.length() == 0 ? "" : ",").append(x);
        boolean isNew = NewKeyboards.isNew(id);
        if (on == isNew) sb.append(sb.length() == 0 ? "" : ",").append(isNew ? "+" + id : id);
        return sb.toString();
    }

    /** The positions of the switched on keyboards. Never empty: if all are off (an old backup), the older ones count as on. */
    static List<Integer> on(String off, String[] ids) {
        ArrayList<Integer> out = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) if (isOn(off, ids[i])) out.add(i);
        if (out.isEmpty()) for (int i = 0; i < ids.length; i++) if (!NewKeyboards.isNew(ids[i])) out.add(i);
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
