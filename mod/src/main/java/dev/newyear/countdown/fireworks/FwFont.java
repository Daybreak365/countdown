package dev.newyear.countdown.fireworks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 글자 불꽃("2027", "HAPPY NEW YEAR")용 5x7 점 글꼴. 점 하나가 별 하나가 된다.
 * 획이 끊겨 보이지 않도록 획 위의 점을 모두 쓰고, 글자 사이는 한 칸 띄운다.
 */
public final class FwFont {
    private FwFont() {}

    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    static {
        g('0', " ### ", "#   #", "#  ##", "# # #", "##  #", "#   #", " ### ");
        g('1', "  #  ", " ##  ", "  #  ", "  #  ", "  #  ", "  #  ", " ### ");
        g('2', " ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####");
        g('3', "#### ", "    #", "    #", " ### ", "    #", "    #", "#### ");
        g('4', "   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # ");
        g('5', "#####", "#    ", "#### ", "    #", "    #", "#   #", " ### ");
        g('6', " ### ", "#    ", "#    ", "#### ", "#   #", "#   #", " ### ");
        g('7', "#####", "    #", "   # ", "  #  ", " #   ", " #   ", " #   ");
        g('8', " ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### ");
        g('9', " ### ", "#   #", "#   #", " ####", "    #", "    #", " ### ");
        g('A', " ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #");
        g('B', "#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### ");
        g('C', " ### ", "#   #", "#    ", "#    ", "#    ", "#   #", " ### ");
        g('D', "#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### ");
        g('E', "#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#####");
        g('F', "#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#    ");
        g('G', " ### ", "#   #", "#    ", "# ###", "#   #", "#   #", " ### ");
        g('H', "#   #", "#   #", "#   #", "#####", "#   #", "#   #", "#   #");
        g('I', "#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "#####");
        g('J', "  ###", "   # ", "   # ", "   # ", "   # ", "#  # ", " ##  ");
        g('K', "#   #", "#  # ", "# #  ", "##   ", "# #  ", "#  # ", "#   #");
        g('L', "#    ", "#    ", "#    ", "#    ", "#    ", "#    ", "#####");
        g('M', "#   #", "## ##", "# # #", "# # #", "#   #", "#   #", "#   #");
        g('N', "#   #", "##  #", "# # #", "#  ##", "#   #", "#   #", "#   #");
        g('O', " ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ");
        g('P', "#### ", "#   #", "#   #", "#### ", "#    ", "#    ", "#    ");
        g('Q', " ### ", "#   #", "#   #", "#   #", "# # #", "#  # ", " ## #");
        g('R', "#### ", "#   #", "#   #", "#### ", "# #  ", "#  # ", "#   #");
        g('S', " ####", "#    ", "#    ", " ### ", "    #", "    #", "#### ");
        g('T', "#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ");
        g('U', "#   #", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ");
        g('V', "#   #", "#   #", "#   #", "#   #", "#   #", " # # ", "  #  ");
        g('W', "#   #", "#   #", "#   #", "# # #", "# # #", "## ##", "#   #");
        g('X', "#   #", "#   #", " # # ", "  #  ", " # # ", "#   #", "#   #");
        g('Y', "#   #", "#   #", " # # ", "  #  ", "  #  ", "  #  ", "  #  ");
        g('Z', "#####", "    #", "   # ", "  #  ", " #   ", "#    ", "#####");
        g('!', "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "     ", "  #  ");
        g('.', "     ", "     ", "     ", "     ", "     ", "     ", "  #  ");
        g('-', "     ", "     ", "     ", "#####", "     ", "     ", "     ");
        g('+', "     ", "  #  ", "  #  ", "#####", "  #  ", "  #  ", "     ");
        g('*', "     ", "# # #", " ### ", "#####", " ### ", "# # #", "     ");
        g('<', "   # ", "  #  ", " #   ", "#    ", " #   ", "  #  ", "   # ");
    }

    private static void g(char c, String... rows) {
        GLYPHS.put(c, rows);
    }

    public static boolean supports(char c) {
        return c == ' ' || GLYPHS.containsKey(Character.toUpperCase(c));
    }

    /** 줄바꿈('|', '\n')을 빼고 모든 글자를 이 점 글꼴로 그릴 수 있는지. 아니면 서버가 글꼴로 구워 점(dots)으로 보낸다. */
    public static boolean supportsAll(String text) {
        for (char ch : text.toCharArray()) if (ch != '|' && ch != '\n' && !supports(ch)) return false;
        return true;
    }

    /**
     * 글자의 점들. x 는 글줄 가운데가 0, y 는 글자 가운데가 0, 한 칸 = 1.
     * 여러 줄은 '\n' 또는 '|' 로 나눈다.
     */
    public static List<double[]> points(String text) {
        List<double[]> out = new ArrayList<>();
        String[] lines = text.toUpperCase(Locale.ROOT).replace('|', '\n').split("\n");
        double lineH = 9.0;
        double top = (lines.length - 1) * lineH / 2.0;
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            double width = line.length() * 6 - 1;
            double x0 = -width / 2.0;
            double yBase = top - li * lineH;
            for (int ci = 0; ci < line.length(); ci++) {
                String[] rows = GLYPHS.get(line.charAt(ci));
                if (rows == null) continue;
                for (int r = 0; r < 7; r++) {
                    for (int col = 0; col < 5; col++) {
                        if (rows[r].charAt(col) == '#') {
                            out.add(new double[]{x0 + ci * 6 + col, yBase + 3 - r});
                        }
                    }
                }
            }
        }
        return out;
    }

    /** 글줄의 가로 폭(칸). */
    public static double width(String text) {
        double w = 0;
        for (String line : text.replace('|', '\n').split("\n")) w = Math.max(w, line.length() * 6 - 1);
        return Math.max(1, w);
    }
}
