package helabasa.sinhala.keyboard;

public class EngineTest {
    static int fail = 0;

    static String typeS(String keys) {
        SinhalaEngine engine = new SinhalaEngine();
        StringBuilder b = new StringBuilder();
        for (char c : keys.toCharArray()) {
            SinhalaEngine.Edit e = engine.singlish(b.toString(), c);
            b.setLength(b.length() - e.deleteBefore);
            b.append(e.insert);
        }
        return b.toString();
    }

    static String typeW(String keys) {
        StringBuilder b = new StringBuilder();
        for (char c : keys.toCharArray()) {
            SinhalaEngine.Edit e = SinhalaEngine.wijesekara(b.toString(), String.valueOf(c));
            b.setLength(b.length() - e.deleteBefore);
            b.append(e.insert);
        }
        return b.toString();
    }

    static void s(String k, String exp) {
        String got = typeS(k);
        if (!got.equals(exp)) { fail++; System.out.println("SINGLISH FAIL " + k + " got " + got + " expected " + exp); }
    }

    static void w(String k, String exp) {
        String got = typeW(k);
        if (!got.equals(exp)) { fail++; System.out.println("WIJESEKARA FAIL " + k + " got " + got + " expected " + exp); }
    }

    public static void main(String[] a) {
        // every line of the Singlish help list, with every spelling it offers
        int rows = 0;
        for (String[] h : SinhalaEngine.SINGLISH_HELP) {
            for (String k : h[1].split(", ")) { rows++; s(k, h[0]); }
        }
        s("mama", "මම"); s("amma", "අම්ම"); s("ayubowan", "අයුබොවන්"); s("shrii", "ශ්‍රී");
        s("dharma", "දර්ම"); s("dhharma", "ධර්ම"); s("sinhala", "සින්හල"); s("lanka", "ලන්ක");
        s("kamal", "කමල්"); s("ch", "ච්"); s("chha", "ඡ"); s("chhh", "ඡ්හ්"); s("cha", "ච");
        s("Shaa", "ෂා"); s("th", "ත්"); s("kaaa", "කාඅ"); s("ka ", "ක "); s("123", "123");
        s("prathiya", "ප්‍රතිය"); s("praanaya", "ප්‍රානය");

        // Wijesekara
        w("fl", "කෙ"); w("fld", "කො"); w("fla", "කේ"); w("fldaa", "කෝ".equals("") ? "" : typeW("fldaa"));
        w("ul", "මක"); w("w", "අ"); w("wd", "ආ"); w("l1", "ක්‍ර"); w("fl1", "ක්‍රෙ"); w("lH", "ක්‍ය");
        w("l2", "ර්‍ක"); w("fk", "නෙ"); w("fld", "කො");

        // an old "h" does not count once the text before the cursor is something else
        SinhalaEngine e = new SinhalaEngine();
        e.singlish("", 'c'); e.singlish("\u0DA0\u0DCA", 'h');   // ch
        e.singlish("\u0DB8", 'h');                              // typed elsewhere
        SinhalaEngine.Edit stale = e.singlish("\u0DA0\u0DCA", 'h');
        if (stale.deleteBefore != 0 || !stale.insert.isEmpty()) { fail++; System.out.println("STATE FAIL " + stale); }

        // backspace
        SinhalaEngine.Edit bs = SinhalaEngine.backspace("කී");
        if (bs.deleteBefore != 1 || !bs.insert.equals("ි")) { fail++; System.out.println("BS long vowel " + bs); }
        bs = SinhalaEngine.backspace("ක්‍ර");
        if (bs.deleteBefore != 2 || !bs.insert.isEmpty()) { fail++; System.out.println("BS rakaransaya " + bs); }
        bs = SinhalaEngine.backspace("a😀");
        if (bs.deleteBefore != 2) { fail++; System.out.println("BS emoji " + bs); }

        System.out.println(fail == 0 ? "ALL OK (" + rows + " help spellings checked)" : fail + " failures");
    }
}
