/*
 * This file is part of HelaBasa.
 *
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3.
 *
 * HelaBasa is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with HelaBasa.  If not, see <https://www.gnu.org/licenses/>.
 *
 */

package helabasa.sinhala.keyboard;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * HelaBasa's Sinhala typing engine. Plain Java with no Android classes, so it can be compiled and tested anywhere
 * (see tools/engine-test).
 *
 * Each call gets the text just before the cursor and the key that was pressed, and answers with an {@link Edit}: how
 * many characters to delete before the cursor, then what to insert. What was typed earlier is read from the Sinhala
 * text itself, so moving the cursor, undoing or pasting cannot leave the engine in a wrong state. The only memory is
 * the previous key, used for "chh" (which needs to know that "ch" was already typed), and it is ignored whenever the
 * text before the cursor is no longer what the engine left there.
 *
 * Two typing schemes:
 * <ul>
 *   <li>Singlish (phonetic): a consonant key writes the consonant with al-lakuna (ක්), a vowel key then replaces the
 *       al-lakuna with the vowel sign (k + a = ක, k + i = කි). Vowels typed alone are independent vowels.</li>
 *   <li>Wijesekara (the national typewriter layout): keys write letters and vowel signs directly and the engine joins
 *       them, for example a kombuva typed before its consonant ends up after it.</li>
 * </ul>
 */
public final class SinhalaEngine {

    /** What to do to the text: delete {@code deleteBefore} characters before the cursor, then insert {@code insert}. */
    public static final class Edit {
        public final int deleteBefore;
        public final String insert;

        public Edit(int deleteBefore, String insert) {
            this.deleteBefore = deleteBefore;
            this.insert = insert;
        }

        @Override
        public String toString() {
            return "Edit(delete=" + deleteBefore + ", insert=\"" + insert + "\")";
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // characters

    static final char HAL = '\u0DCA';           // al-lakuna
    static final char ZWJ = '\u200D';
    static final char ANUSVARA = '\u0D82';      // ං
    static final char VISARGA = '\u0D83';       // ඃ

    static final char AELA = '\u0DCF';          // ා
    static final char KETTI_AEDA = '\u0DD0';    // ැ
    static final char DIGA_AEDA = '\u0DD1';     // ෑ
    static final char KETTI_IS = '\u0DD2';      // ි
    static final char DIGA_IS = '\u0DD3';       // ී
    static final char KETTI_PAA = '\u0DD4';     // ු
    static final char DIGA_PAA = '\u0DD6';      // ූ
    static final char GAETTA = '\u0DD8';        // ෘ
    static final char DIGA_GAETTA = '\u0DF2';   // ෲ
    static final char KOMBUVA = '\u0DD9';       // ෙ
    static final char DIGA_KOMBUVA = '\u0DDA';  // ේ
    static final char KOMBU_DEKA = '\u0DDB';    // ෛ
    static final char KOMBUVA_AELA = '\u0DDC';  // ො
    static final char KOMBUVA_DIGA = '\u0DDD';  // ෝ
    static final char KOMBUVA_GAYA = '\u0DDE';  // ෞ
    static final char GAYANUKITTA = '\u0DDF';   // ෟ

    static boolean isConsonant(char c) {
        return c >= 0x0D9A && c <= 0x0DC6 && c != 0x0DB2 && c != 0x0DBC && c != 0x0DBE && c != 0x0DBF;
    }

    static boolean isIndependentVowel(char c) {
        return c >= 0x0D85 && c <= 0x0D96;
    }

    static boolean isPili(char c) {
        return (c >= 0x0DCF && c <= 0x0DDF) || c == 0x0DF2 || c == 0x0DF3;
    }

    static boolean isMark(char c) {
        return isPili(c) || c == HAL || c == ANUSVARA || c == VISARGA;
    }

    static boolean isKombuvaFamily(char c) {
        return c >= KOMBUVA && c <= KOMBUVA_GAYA;
    }

    private static char at(String text, int fromEnd) {
        int index = text.length() - fromEnd;
        return index >= 0 ? text.charAt(index) : 0;
    }

    private static String s(char c) {
        return String.valueOf(c);
    }

    private static Edit append(String text) {
        return new Edit(0, text);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Singlish

    private String lastTail = "";
    private char lastKey = 0;

    /** Handles one key of the Singlish layout. */
    public Edit singlish(String before, char key) {
        char previousKey = !lastTail.isEmpty() && before.endsWith(lastTail) ? lastKey : 0;
        Edit edit = singlishStep(before, key, previousKey);
        String after = before.substring(0, Math.max(0, before.length() - edit.deleteBefore)) + edit.insert;
        lastTail = after.length() > 6 ? after.substring(after.length() - 6) : after;
        lastKey = key;
        return edit;
    }

    private static Edit singlishStep(String before, char key, char previousKey) {
        char last = at(before, 1);
        char prev = at(before, 2);
        boolean afterHal = last == HAL && isConsonant(prev);

        // z is a prefix for the nasal letters: zg ඟ, zj ඦ, zd ඬ (zdh ඳ), zk ඤ, zh ඥ, and zn for the anusvara
        if (last == 'z') {
            switch (key) {
                case 'g': return new Edit(1, "ඟ" + HAL);
                case 'j': return new Edit(1, "ඦ" + HAL);
                case 'd': return new Edit(1, "ඬ" + HAL);
                case 'n': return new Edit(1, s(ANUSVARA));
                case 'k': return new Edit(1, "ඤ" + HAL);
                case 'h': return new Edit(1, "ඥ" + HAL);
                default: break;
            }
        }

        switch (key) {
            case 'a': case 'A': case 'i': case 'u': case 'e': case 'o': case 'R':
                if (key == 'R' && afterHal) return append("ර" + HAL);   // kRa = ක්ර (no joiner)
                return vowel(before, key, last, prev, afterHal);
            case 'x': return afterHal ? new Edit(1, s(ANUSVARA)) : append(s(ANUSVARA));
            case 'H': return afterHal ? new Edit(1, s(VISARGA)) : append(s(VISARGA));
            case 'X': return append("ඞ");
            case 'h': return aspirate(prev, afterHal, previousKey);
            case 'r':
                if (afterHal && prev != 'ර') return append("" + ZWJ + 'ර' + HAL);   // rakaransaya
                return append("ර" + HAL);
            case 'y':
                if (afterHal && prev != 'ය') return append("" + ZWJ + 'ය' + HAL);   // yansaya
                return append("ය" + HAL);
            case 'Y': return append("ය" + HAL);                                    // kYa = ක්ය (no joiner)
            default: break;
        }

        String letter = consonantFor(key);
        if (letter != null) return append(letter + HAL);
        return append(s(key));
    }

    private static String consonantFor(char key) {
        switch (key) {
            case 'k': return "ක";
            case 'K': return "ඛ";
            case 'g': return "ග";
            case 'G': return "ඝ";
            case 'c': return "ච";
            case 'C': return "ඡ";
            case 'j': return "ජ";
            case 'J': return "ඣ";
            case 't': return "ට";
            case 'T': return "ඨ";
            case 'd': return "ඩ";
            case 'D': return "ඪ";
            case 'n': return "න";
            case 'N': return "ණ";
            case 'p': return "ප";
            case 'P': return "ඵ";
            case 'b': return "බ";
            case 'B': return "ඹ";
            case 'm': return "ම";
            case 'l': return "ල";
            case 'L': return "ළ";
            case 'v': case 'V': case 'w': case 'W': return "ව";
            case 's': return "ස";
            case 'S': return "ෂ";
            case 'f': case 'F': return "ෆ";
            default: return null;
        }
    }

    /** h after a consonant makes the aspirated or dental form (t+h = ත, k+h = ඛ). */
    private static Edit aspirate(char prev, boolean afterHal, char previousKey) {
        if (!afterHal) return append("හ" + HAL);
        String made;
        switch (prev) {
            case 'ක': made = "ඛ"; break;
            case 'ග': made = "ඝ"; break;
            case 'ජ': made = "ඣ"; break;
            case 'ට': made = "ත"; break;
            case 'ඩ': made = "ද"; break;
            case 'ත': made = "ථ"; break;
            case 'ද': made = "ධ"; break;
            case 'ප': made = "ඵ"; break;
            case 'බ': made = "භ"; break;
            case 'ස': made = "ශ"; break;
            case 'ඬ': made = "ඳ"; break;
            case 'ච':
                // "ch" is still ච; a second h (chh) makes ඡ
                return previousKey == 'h' ? new Edit(2, "ඡ" + HAL) : new Edit(0, "");
            case 'ෂ':
                return new Edit(0, "");   // Sh is still ෂ
            default:
                return append("හ" + HAL);
        }
        return new Edit(2, made + HAL);
    }

    private static String vowelSign(char key) {
        switch (key) {
            case 'a': return "";
            case 'A': return s(KETTI_AEDA);
            case 'i': return s(KETTI_IS);
            case 'u': return s(KETTI_PAA);
            case 'e': return s(KOMBUVA);
            case 'o': return s(KOMBUVA_AELA);
            default: return null;
        }
    }

    private static String independentVowel(char key) {
        switch (key) {
            case 'a': return "අ";
            case 'A': return "ඇ";
            case 'i': return "ඉ";
            case 'u': return "උ";
            case 'e': return "එ";
            case 'o': return "ඔ";
            case 'R': return "ඍ";
            default: return "";
        }
    }

    private static Edit vowel(String before, char key, char last, char prev, boolean afterHal) {
        int n = before.length();

        if (afterHal) {
            // kru = කෘ: r after a consonant made ක්‍ර්, and u turns the whole thing into the gaetta-pilla
            if (key == 'u' && n >= 5 && at(before, 3) == ZWJ && prev == 'ර' && isConsonant(at(before, 5))) {
                return new Edit(4, s(GAETTA));
            }
            String sign = vowelSign(key);
            if (sign != null) return new Edit(1, sign);
        }

        // a consonant that already has its "a": only aa, ai and au continue the syllable
        if (isConsonant(last)) {
            if (key == 'a') return append(s(AELA));
            if (key == 'i') return append(s(KOMBU_DEKA));
            if (key == 'u') return append(s(KOMBUVA_GAYA));
            return append(independentVowel(key));
        }

        if (isPili(last)) {
            String joined = joinSign(last, key);
            if (joined != null) return new Edit(1, joined);
        } else if (isIndependentVowel(last)) {
            String joined = joinIndependent(last, key);
            if (joined != null) return new Edit(1, joined);
        }
        return append(independentVowel(key));
    }

    private static String joinSign(char previous, char key) {
        switch (previous) {
            case KETTI_IS: return key == 'i' ? s(DIGA_IS) : null;
            case KETTI_PAA: return key == 'u' ? s(DIGA_PAA) : null;
            case KOMBUVA: return key == 'e' ? s(DIGA_KOMBUVA) : null;
            case KOMBUVA_AELA:
                if (key == 'o') return s(KOMBUVA_DIGA);
                if (key == 'u') return s(KOMBUVA_GAYA);
                return null;
            case KETTI_AEDA: return key == 'a' || key == 'A' ? s(DIGA_AEDA) : null;
            case GAETTA: return key == 'u' ? s(DIGA_GAETTA) : null;
            default: return null;
        }
    }

    private static String joinIndependent(char previous, char key) {
        switch (previous) {
            case 'අ':
                if (key == 'a') return "ආ";
                if (key == 'i') return "ඓ";
                if (key == 'u') return "ඖ";
                return null;
            case 'ඇ': return key == 'a' || key == 'A' ? "ඈ" : null;
            case 'ඉ': return key == 'i' ? "ඊ" : null;
            case 'උ': return key == 'u' ? "ඌ" : null;
            case 'එ': return key == 'e' ? "ඒ" : null;
            case 'ඔ':
                if (key == 'o') return "ඕ";
                if (key == 'u') return "ඖ";
                return null;
            case 'ඍ': return key == 'u' ? "ඎ" : null;
            default: return null;
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Wijesekara

    private static final String RAKARANSAYA = "" + HAL + ZWJ + 'ර';
    private static final String YANSAYA = "" + HAL + ZWJ + 'ය';
    private static final String REPAYA = "" + 'ර' + HAL + ZWJ;

    private static final Map<String, String> WIJESEKARA = new LinkedHashMap<>();

    private static void w(String key, String letters) {
        WIJESEKARA.put(key, letters);
    }

    static {
        w("q", s(KETTI_PAA)); w("Q", s(DIGA_PAA));
        w("w", "අ"); w("W", "උ");
        w("e", s(KETTI_AEDA)); w("E", s(DIGA_AEDA));
        w("r", "ර"); w("R", "ඍ");
        w("t", "එ"); w("T", "ඔ");
        w("y", "හ"); w("Y", "ශ");
        w("u", "ම"); w("U", "ඹ");
        w("i", "ස"); w("I", "ෂ");
        w("o", "ද"); w("O", "ධ");
        w("p", "ච"); w("P", "ඡ");
        w("a", s(HAL)); w("A", s(GAYANUKITTA));
        w("s", s(KETTI_IS)); w("S", s(DIGA_IS));
        w("d", s(AELA)); w("D", s(GAETTA));
        w("f", s(KOMBUVA)); w("F", "ෆ");
        w("g", "ට"); w("G", "ඨ");
        w("h", "ය"); w("H", YANSAYA);
        w("j", "ව"); w("J", "ළු");
        w("k", "න"); w("K", "ණ");
        w("l", "ක"); w("L", "ඛ");
        w(";", "ත"); w(":", "ථ");
        w("x", s(ANUSVARA)); w("X", "ඞ");
        w("c", "ජ"); w("C", "ඣ");
        w("v", "ඩ"); w("V", "ඪ");
        w("b", "ඉ"); w("B", "ඊ");
        w("n", "බ"); w("N", "භ");
        w("m", "ප"); w("M", "ඵ");
        w(",", "ල"); w("<", "ළ");
        w(".", "ග"); w(">", "ඝ");
        w("1", RAKARANSAYA);
        w("2", REPAYA);
        w("3", s(VISARGA));
        w("4", "ඞ");
        w("5", "ඤ");
        w("6", "ඥ");
        w("7", "ඟ");
        w("8", "ඦ");
        w("9", "ඬ");
        w("0", "ඳ");
    }

    /** What each key of the Wijesekara layout types (also used for the key labels and the help list). */
    public static Map<String, String> wijesekaraTable() {
        return Collections.unmodifiableMap(WIJESEKARA);
    }

    /** Start of the letter group in front of the cursor (a consonant with its signs, ක්‍ර chains included), or -1. */
    private static int groupStart(String before) {
        int i = before.length();
        while (i > 0 && isMark(before.charAt(i - 1))) i--;
        if (i == 0) return -1;
        char base = before.charAt(i - 1);
        if (!isConsonant(base) && !isIndependentVowel(base)) return -1;
        int start = i - 1;
        while (start >= 3 && before.charAt(start - 1) == ZWJ && before.charAt(start - 2) == HAL && isConsonant(before.charAt(start - 3))) {
            start -= 3;
        }
        return start;
    }

    private static String joinWijesekara(char previous, String typed) {
        if (typed.length() != 1) return null;
        char t = typed.charAt(0);
        switch (previous) {
            case KOMBUVA:
                if (t == AELA) return s(KOMBUVA_AELA);
                if (t == HAL) return s(DIGA_KOMBUVA);
                if (t == GAYANUKITTA) return s(KOMBUVA_GAYA);
                return null;
            case KOMBUVA_AELA: return t == HAL ? s(KOMBUVA_DIGA) : null;
            case 'අ':
                if (t == AELA) return "ආ";
                if (t == KETTI_AEDA) return "ඇ";
                if (t == DIGA_AEDA) return "ඈ";
                return null;
            case 'උ': return t == GAYANUKITTA ? "ඌ" : null;
            case 'ඍ': return t == GAETTA ? "ඎ" : null;
            case 'එ': return t == HAL ? "ඒ" : null;
            case 'ඔ':
                if (t == HAL) return "ඕ";
                if (t == GAYANUKITTA) return "ඖ";
                return null;
            case GAETTA: return t == GAETTA ? s(DIGA_GAETTA) : null;
            default: return null;
        }
    }

    /** Handles one key of the Wijesekara layout. {@code key} is what the key types in English. */
    public static Edit wijesekara(String before, String key) {
        String typed = WIJESEKARA.get(key);
        if (typed == null) return append(key);

        int n = before.length();
        char last = at(before, 1);
        char beforeLast = at(before, 2);

        // rakaransaya / yansaya go between the consonant and a kombuva that is already there (ක + ෙ -> ක්‍රෙ)
        if (typed.equals(RAKARANSAYA) || typed.equals(YANSAYA)) {
            if (isKombuvaFamily(last) && isConsonant(beforeLast)) return new Edit(1, typed + last);
            return append(typed);
        }

        // repaya goes in front of the whole letter group
        if (typed.equals(REPAYA)) {
            int start = groupStart(before);
            if (start >= 0) return new Edit(n - start, REPAYA + before.substring(start));
            return append(typed);
        }

        // a kombuva typed first (Wijesekara order) waits in front; the next letter goes before it
        if (isKombuvaFamily(last) && !isConsonant(beforeLast) && !isIndependentVowel(beforeLast)) {
            if (last == KOMBUVA && typed.charAt(0) == KOMBUVA) return new Edit(1, s(KOMBU_DEKA));
            char first = typed.charAt(0);
            if (typed.length() == 1 && (isConsonant(first) || isIndependentVowel(first))) return new Edit(1, typed + last);
        }

        String joined = joinWijesekara(last, typed);
        if (joined != null) return new Edit(1, joined);
        return append(typed);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Backspace

    /** The shorter form a long vowel or sign goes back to, so it loses one step at a time. */
    private static String stepDown(char c) {
        switch (c) {
            case 'ආ': case 'ඇ': return "අ";
            case 'ඈ': return "ඇ";
            case 'ඊ': return "ඉ";
            case 'ඌ': return "උ";
            case 'ඎ': return "ඍ";
            case 'ඒ': case 'ඓ': return "එ";
            case 'ඕ': case 'ඖ': return "ඔ";
            case DIGA_IS: return s(KETTI_IS);
            case DIGA_PAA: return s(KETTI_PAA);
            case DIGA_GAETTA: return s(GAETTA);
            case DIGA_AEDA: return s(KETTI_AEDA);
            case DIGA_KOMBUVA: case KOMBU_DEKA: case KOMBUVA_AELA: case KOMBUVA_GAYA: return s(KOMBUVA);
            case KOMBUVA_DIGA: return s(KOMBUVA_AELA);
            default: return null;
        }
    }

    /** Erases one step before the cursor: a whole emoji, a long vowel one step, a joined letter with its joiner. */
    public static Edit backspace(String before) {
        int n = before.length();
        if (n == 0) return new Edit(1, "");
        char last = before.charAt(n - 1);

        if (last == '\uFE0F') return new Edit(n >= 3 && Character.isLowSurrogate(before.charAt(n - 2)) ? 3 : 2, "");
        if (Character.isLowSurrogate(last) && n >= 2) return new Edit(2, "");

        String down = stepDown(last);
        if (down != null) return new Edit(1, down);

        // ක්‍ර -> ක්  (do not leave the joiner behind)
        if (n >= 3 && before.charAt(n - 2) == ZWJ && before.charAt(n - 3) == HAL) return new Edit(2, "");
        return new Edit(1, "");
    }

    // ---------------------------------------------------------------------------------------------------------
    // Singlish help list for the settings screen: {what appears, what to type}. The tests type every line.

    public static final String[][] SINGLISH_HELP = {
            {"අ", "a"}, {"ආ", "aa"}, {"ඇ", "A"}, {"ඈ", "Aa, AA"}, {"ඉ", "i"}, {"ඊ", "ii"},
            {"උ", "u"}, {"ඌ", "uu"}, {"ඍ", "R"}, {"ඎ", "Ru"}, {"එ", "e"}, {"ඒ", "ee"},
            {"ඓ", "ai"}, {"ඔ", "o"}, {"ඕ", "oo"}, {"ඖ", "au, ou"},
            {"ක", "ka"}, {"ග", "ga"}, {"ච", "cha"}, {"ජ", "ja"}, {"ට", "ta"}, {"ඩ", "da"},
            {"ත", "tha"}, {"ද", "dha"}, {"න", "na"}, {"ණ", "Na"}, {"ප", "pa"}, {"බ", "ba"},
            {"ම", "ma"}, {"ය", "ya"}, {"ර", "ra"}, {"ල", "la"}, {"ළ", "La"}, {"ව", "wa, va"},
            {"ස", "sa"}, {"ශ", "sha"}, {"ෂ", "Sa, Sha"}, {"හ", "ha"}, {"ෆ", "fa"},
            {"ඛ", "kha"}, {"ඝ", "gha"}, {"ඡ", "chha"}, {"ඣ", "Ja"}, {"ඨ", "Ta"}, {"ඪ", "Da"},
            {"ථ", "thha"}, {"ධ", "dhha"}, {"ඵ", "pha"}, {"භ", "bha"},
            {"ඟ", "zga"}, {"ඦ", "zja"}, {"ඬ", "zda"}, {"ඳ", "zdha"}, {"ඤ", "zka"}, {"ඥ", "zha"}, {"ඹ", "Ba"}, {"ළු", "Lu"},
            {"ක", "ka"}, {"කා", "kaa"}, {"කැ", "kA"}, {"කෑ", "kAa, kAA"}, {"කි", "ki"}, {"කී", "kii"},
            {"කු", "ku"}, {"කූ", "kuu"}, {"කෘ", "kru"}, {"කෲ", "kruu"}, {"කෙ", "ke"}, {"කේ", "kee"},
            {"කෛ", "kai"}, {"කො", "ko"}, {"කෝ", "koo"}, {"කෞ", "kau"}, {"කඃ", "kaH"},
            {"කං", "kax, kazn"}, {"කඞ", "kaX"},
            {"ක්\u200Dය", "kya"}, {"ක්ය", "kYa"}, {"ක්\u200Dර", "kra"}, {"ක්ර", "kRa"}
    };
}

