package com.wajeeh.dictate;

import java.util.ArrayList;

/**
 * Takes the AI emoji out before the dictionary runs and puts them back afterwards, so that corrections
 * of two or more words still match.
 */
final class EmojiKeeper {
    interface Fix { String apply(String s); }

    final String plain;                                             // the words without emoji
    private final ArrayList<String> words = new ArrayList<>();
    private final ArrayList<String> emoji = new ArrayList<>();      // the emoji that follow each word
    private String lead = "";

    EmojiKeeper(String text) {
        for (String token : text.trim().split("\\s+")) {
            StringBuilder w = new StringBuilder(), e = new StringBuilder();
            boolean inEmoji = false;
            for (int i = 0; i < token.length(); ) {
                int c = token.codePointAt(i), len = Character.charCount(c);
                int next = i + len < token.length() ? token.codePointAt(i + len) : 0;
                boolean is = c >= 0x1F000 && c <= 0x1FAFF
                        || c >= 0x2600 && c <= 0x27BF || c >= 0x2B00 && c <= 0x2BFF || c >= 0x2300 && c <= 0x23FF
                        || c == 0xFE0F || c == 0x20E3 || next == 0xFE0F || next == 0x20E3
                        || inEmoji && (c == 0x200D || c >= 0xE0020 && c <= 0xE007F);
                (is ? e : w).appendCodePoint(c);
                inEmoji = is;
                i += len;
            }
            String word = w.toString();
            if (!word.isEmpty() && word.matches("[.,!?;:\u060C\u061B\u061F\u06D4\u0964]+") && !words.isEmpty()) {
                words.set(words.size() - 1, words.get(words.size() - 1) + word);
            } else if (!word.isEmpty()) {
                words.add(word);
                emoji.add("");
            }
            if (e.length() > 0) {
                if (words.isEmpty()) lead = join(lead, e.toString());
                else emoji.set(emoji.size() - 1, join(emoji.get(emoji.size() - 1), e.toString()));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String w : words) sb.append(sb.length() == 0 ? "" : " ").append(w);
        plain = sb.toString();
    }

    private static String join(String a, String b) {
        if (a.isEmpty()) return b;
        return a.endsWith(b) ? a : a + " " + b;
    }

    /** fixed = the dictionary result of plain; fix = the same dictionary, used to find where each word went. */
    String putBack(String fixed, Fix fix) {
        if (fixed.trim().isEmpty()) return lead;
        String[] out = fixed.trim().split("\\s+");
        ArrayList<String> a = new ArrayList<>();
        ArrayList<Integer> owner = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            for (String part : fix.apply(words.get(i)).trim().split("\\s+")) {
                a.add(part);
                owner.add(i);
            }
        }
        int n = a.size(), m = out.length;
        int[][] t = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--)
            for (int j = m - 1; j >= 0; j--)
                t[i][j] = a.get(i).equals(out[j]) ? t[i + 1][j + 1] + 1 : Math.max(t[i + 1][j], t[i][j + 1]);
        int[] at = new int[n];                                      // the place in out of each part, or -1
        java.util.Arrays.fill(at, -1);
        for (int i = 0, j = 0; i < n && j < m; ) {
            if (a.get(i).equals(out[j])) at[i++] = j++;
            else if (t[i + 1][j] >= t[i][j + 1]) i++;
            else j++;
        }
        String[] after = new String[m];
        java.util.Arrays.fill(after, "");
        for (int w = 0; w < words.size(); w++) {
            if (emoji.get(w).isEmpty()) continue;
            int p = -1, next = m;
            for (int i = 0; i < n; i++) {
                if (owner.get(i) == w) p = Math.max(p, at[i]);
                else if (owner.get(i) > w && at[i] >= 0) { next = at[i]; break; }
            }
            if (p < 0) p = Math.max(0, next - 1);                   // inside a corrected phrase: at its end
            after[p] = join(after[p], emoji.get(w));
        }
        StringBuilder sb = new StringBuilder(lead);
        for (int j = 0; j < m; j++) {
            String word = out[j];
            if (!after[j].isEmpty()) {
                int cut = word.length();
                while (cut > 0 && ".,!?;:\u060C\u061B\u061F\u06D4\u0964".indexOf(word.charAt(cut - 1)) >= 0) cut--;
                word = cut == 0 ? word + " " + after[j] : word.substring(0, cut) + " " + after[j] + word.substring(cut);
            }
            sb.append(sb.length() == 0 ? "" : " ").append(word);
        }
        return sb.toString();
    }
}
