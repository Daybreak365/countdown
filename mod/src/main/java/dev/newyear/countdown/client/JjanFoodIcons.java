package dev.newyear.countdown.client;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 안주 고르기의 그림: 마인크래프트 아이템처럼 그린 16×16 음식 아이콘 (안주 번호가 아니라 id 로 찾는다).
 * 바닐라 음식 아이템처럼 왼쪽 위에서 빛을 받고, 테두리는 검정 대신 그 음식의 어두운 색을 쓴다.
 * 그림 원본과 미리보기 생성기는 tools/jjan/anju_icons.py.
 */
final class JjanFoodIcons {
    /** 칸마다 ARGB (0 = 비움), [y][x]. */
    private static final Map<String, int[][]> ICONS = Map.ofEntries(
            Map.entry("chicken", icon(new Object[]{'D', 0x6b3a12, 'B', 0x9c5a1c, 'O', 0xc47a2c, 'Y', 0xe3a446, 'L', 0xf6d27e, 'w', 0xf7f0de, 'g', 0xd4c8aa, 'k', 0x8d8070},
                    "................", "........DDDD....", "......DDOYYOD...", ".....DOYLLYYOD..", "....DOYLYYOYOD..", "....DOYYYOYYOBD.", "...DBOYOYYYOYBD.", "...DBOYYYOYYOBD.", "...DBBOOYOOOBD..", "....DBBOOOOBBD..", "...kgDDBBBBDD...", "..kgwgkDDDD.....", ".kgwwgk.........", "kgwwgk..........", "kggkk...........", ".kk.............")),
            Map.entry("eggroll", icon(new Object[]{'D', 0x9a6f14, 'B', 0xc99a22, 'Y', 0xf0cc44, 'L', 0xfae79a, 'W', 0xfff6d0, 'g', 0x4f9a3a, 'G', 0x2f6e2a},
                    "................", "................", "...DDDDDD.......", "..DLLLLLYD......", ".DLWYYYYLYD.....", ".DLYBBBBYLD.....", ".DLYBgLBYLDDDDD.", ".DLYBLLBYLDLLLYD", ".DLYBBBBYDLWYYLD", ".DLYYYgYLDLYBBYD", ".DYLLLLLYDLYBGBD", "..DYYYYYDDLYBBYD", "...DDDDDD.DYYgYD", "..........DYYYYD", "...........DDDD.", "................")),
            Map.entry("peanuts", icon(new Object[]{'D', 0x6e4a22, 'B', 0xa7793f, 'T', 0xc99a5e, 'L', 0xe4bf84, 'W', 0xf2d9a8},
                    "................", "...DDDD.........", "..DLWLTD........", "..DLTBTD..DDDD..", "..DTTTBD.DLWLTD.", "...DTBD..DLTBTD.", "...DLTD..DTTTBD.", "..DLTTBD..DTBD..", "..DTBTBD..DLTD..", "..DTTTBD.DLTTBD.", "...DBBD..DTBTBD.", "....DD...DTTTBD.", "..........DBBD..", "...........DD...", "................", "................")),
            Map.entry("fries", icon(new Object[]{'f', 0xc9952a, 'F', 0xf2c94c, 'L', 0xfbe38a, 'r', 0x8e2219, 'R', 0xc0392b, 'P', 0xe0574a, 'w', 0xf4e7d0},
                    "....f..f...f....", "...fLf.Lf.fLf...", "...fLffLffLFf...", "..fLFfLFffLFff..", "..fLFfLFfLFFLf..", "..fLFfLFfLFFLf..", ".rRPPfLFfLFfRRr.", ".rRPPPPPPPPPRRr.", ".rRPPRRRRRRPRRr.", "..rRPRwwwwRPRr..", "..rRPRwRRwRPRr..", "..rRPRwwwwRPRr..", "..rRPRRRRRRPRr..", "...rRPPPPPPRr...", "...rRRRRRRRRr...", "....rrrrrrrr....")),
            Map.entry("nogari", icon(new Object[]{'D', 0x6e5a3e, 'B', 0xa88c64, 'T', 0xc9b089, 'L', 0xe4d3b2, 'W', 0xf2e8d2, 'k', 0x2a2018},
                    "................", "................", "................", "DD..............", "DBD....DDDDDD...", ".DBD.DDLWWWWLDD.", ".DBTDLWLLLLLLWLD", "..DBTLLTLTLTLLkD", "..DBTTTLTLTLTLLD", ".DBTDTTTTTTTTTD.", ".DBD.DDTBBBBTD..", "DBD....DDDDDD...", "DD..............", "................", "................", "................")),
            Map.entry("pajeon", icon(new Object[]{'D', 0x7c5220, 'B', 0xb07a30, 'Y', 0xe0b05a, 'L', 0xf0cd80, 'W', 0xf8e2a8, 'g', 0x4f9a3a, 'G', 0x2f6e2a, 'r', 0xc0392b},
                    "................", "................", ".....DDDDDD.....", "...DDLWWLLYDD...", "..DLWLgGYYrYBD..", ".DLWLLYgGLYYYBD.", ".DLLYrYYgGYLYBD.", "DLWYYYLYYYgGYYBD", "DLYgGYYYrLYYYYBD", "DLYYgGLYYYYgGYBD", ".DYYYYgGYLYYgGD.", ".DBYrYYYYYYYYBD.", "..DBBYYYgGYBBD..", "...DDBBBBBBDD...", ".....DDDDDD.....", "................")),
            Map.entry("tteokbokki", icon(new Object[]{'D', 0x8e1f12, 'R', 0xc8321e, 'P', 0xe2553a, 'L', 0xf07a5a, 'w', 0xe9ddc8, 'W', 0xfbf5ea, 's', 0xc9b8a0, 'p', 0x9a948c, 'q', 0xc7c2ba},
                    "................", "................", "................", "....DDDDDDDD....", "...DRWWWWWsRD...", "..DRPwwwwwsRRD..", "..DRRRRRRRRRPRD.", ".DRWWWWsRWWWWsD.", ".DRPwwwsRPwwwsRD", ".DRRRRLRRRRRRRD.", "..DRLWWWWWsRPD..", "..pDRwwwwwsRDp..", "pqqqDDDDDDDDqqqp", ".pqWWWWWWWWWWqp.", "..ppqqqqqqqqpp..", "....pppppppp....")),
            Map.entry("cheese", icon(new Object[]{'D', 0xa37a1a, 'B', 0xd6a52a, 'Y', 0xf7cf4a, 'L', 0xfde59a, 'h', 0xc9951f},
                    "................", "................", "............DD..", "..........DDLD..", "........DDLLYD..", "......DDLLYYYD..", "....DDLLYYYhYD..", "..DDLLYYhYYYYD..", ".DLLLYYYYYYYBD..", ".DBYYYYYYYhYBD..", ".DBYhhYYYYYYBD..", ".DBYhYYYYhhYBD..", ".DBYYYYYYYhYBD..", ".DBBBBBBBBBBBD..", ".DDDDDDDDDDDDD..", "................")),
            Map.entry("fruit", icon(new Object[]{'r', 0x8e1f1a, 'R', 0xc8302a, 'P', 0xec6a5a, 'b', 0x5a3a1a, 'l', 0x4f9a3a, 'v', 0x3e1f4e, 'V', 0x6e3a8a, 'U', 0x9a68b8, 'o', 0xb8661a, 'O', 0xf0922e, 'Q', 0xfcc06a, 'w', 0xfff0d0},
                    "................", "......b.l.......", ".....rbll.......", "...rrRbRrr......", "..rRPPRRRRr.....", "..rRPRRRRRr..v..", "..rRRRRRRRr.vVv.", "..rRRRRRRRrvVUVv", "...rRRRRRr.vVVvU", "....rrrrr.vUVvVv", "...ooooooovVUVv.", "..oOQQQQQOovVv..", ".oOQwQwQwQOo.v..", ".oOQQwQwQQOo....", "..oOOOOOOOo.....", "...ooooooo......")),
            Map.entry("odeng", icon(new Object[]{'k', 0x8a6a3a, 'K', 0xc9a46a, 'D', 0x8a5a26, 'B', 0xc48a4a, 'T', 0xdcaa6c, 'L', 0xf0cf98, 'b', 0x4e3420, 'n', 0x6e4a2c, 'N', 0x8e643c, 'y', 0xd8b46a, 'Y', 0xecd08e},
                    "..........kK....", ".........kK.....", "....DDDDDDDDD...", "...DLLLLLTTTBD..", "....DDDTkKBBDD..", "...DDDDDDDDDD...", "..DLLLLLTTTBD...", "...DDDTkKBBDD...", "..DDDDDDDDDD....", ".DLLLLLTTTBD....", "..DDDTkKBBDD....", "bbbbbbbbbbbbbbbb", "bNYYYYYYYYYYYYNb", ".bnNyYyYyYyYNnb.", "..bnnnnnnnnnnb..", "...bbbbbbbbbb...")),
            Map.entry("yakitori", icon(new Object[]{'k', 0x9a7a4a, 'K', 0xd8c094, 'd', 0x4a220c, 'D', 0x6e3414, 'M', 0x9a4c20, 'H', 0xd6904a, 'g', 0x3e7a2e, 'G', 0x6aa84f, 'E', 0xb8dc8a},
                    "............dd..", "...........dMHd.", "..........dMHMd.", "...........dMd..", ".........gGEg...", "........gGEg....", ".......dMHd.....", "......dMHMd.dd..", ".......dMdkdMHd.", "......kKk.dMHMd.", ".....kKk...dMd..", "....kKk...gGEg..", "...kKk...gGEg...", "..kKk...dMHd....", ".kKk...dMHMd....", "kKk.....dMd.....")),
            Map.entry("cupramen", icon(new Object[]{'s', 0xe8e6e0, 'S', 0xffffff, 'r', 0x8e2219, 'R', 0xc0392b, 'P', 0xe0574a, 'w', 0xc9c2b4, 'W', 0xf0ece4, 'n', 0xc9a24a, 'N', 0xf2d27a, 'L', 0xfbe7a8, 'l', 0x9a948c, 'f', 0xd6d2c8},
                    "....s....s......", ".....s..s..s....", "....s..s..s.....", "........ll......", "..lllllllfl.....", "..lNLNnNLNfl....", "..lLNnLNnNNfl...", "..wWWWWWWWWWw...", "..wRPPPPPPPRw...", "...wRPRRRPRw....", "...wRRWWWRRw....", "...wRRWRWRRw....", "...wWWWWWWWw....", "....wWWWWWw.....", "....wwwwwww.....", "................")),
            Map.entry("dubu", icon(new Object[]{'a', 0xa9a08a, 'A', 0xd9d2bf, 'T', 0xf6f2e6, 'W', 0xffffff, 'D', 0x8e1f12, 'R', 0xc8321e, 'P', 0xe86a4a, 'g', 0x3e7a2e, 'p', 0x9a948c, 'q', 0xc7c2ba},
                    "................", "................", ".....DDDD.......", "...DDRPRRDD.....", "..DRPRRgRPRD....", "..DRRPRRRPRD....", "...DDRRDRRD.....", ".aaaa.aaaa.aaaa.", "aWTTAaWTTAaWTTAa", "aTTTAaTTTAaTTTAa", "aTTTAaTTTAaTTTAa", "aAAAAaAAAAaAAAAa", ".aaaa.aaaa.aaaa.", "pqqqqqqqqqqqqqqp", ".ppppppppppppp..", "................")),
            Map.entry("nachos", icon(new Object[]{'D', 0x8e5a1a, 'B', 0xc9852a, 'Y', 0xf0b13a, 'L', 0xf8d06a, 'W', 0xfce6a0, 'r', 0x8e1f12, 'R', 0xc0392b, 'P', 0xe8654a, 'g', 0x4f9a3a},
                    "................", "......D.........", ".....DWD........", ".....DLLD.......", "....DLYYD.......", "....DLYBYD..D...", "...DLYYYYD.DWD..", "...DLYBYYYDDLLD.", "..DLYYYYYBDLYYD.", "..DDDDDDDDDLYYYD", ".DD.rrrrr.DLYBYD", "DWDrRPRgRrDDDDDD", "DLLDrRRRRr......", "DLYYDrrrr.......", "DDDDD...........", "................"))
    );

    private JjanFoodIcons() {}

    /** palette = {글자, 0xRRGGBB, 글자, 0xRRGGBB, ...}, rows = 16 줄. */
    private static int[][] icon(Object[] palette, String... rows) {
        Map<Character, Integer> pal = new java.util.HashMap<>();
        for (int i = 0; i + 1 < palette.length; i += 2) pal.put((Character) palette[i], 0xFF000000 | (Integer) palette[i + 1]);
        int[][] px = new int[rows.length][];
        for (int y = 0; y < rows.length; y++) {
            px[y] = new int[rows[y].length()];
            for (int x = 0; x < rows[y].length(); x++) {
                Integer c = pal.get(rows[y].charAt(x));
                px[y][x] = c == null ? 0 : c;
            }
        }
        return px;
    }

    static boolean has(String id) {
        return ICONS.containsKey(id);
    }

    /** (x, y) 왼쪽 위에 한 칸 = scale 픽셀로 그린다. 모르는 안주면 false. */
    static boolean draw(GuiGraphicsExtractor ctx, String id, float x, float y, float scale) {
        int[][] px = ICONS.get(id);
        if (px == null) return false;
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().scale(scale, scale);
        for (int r = 0; r < px.length; r++) {
            int c = 0;
            while (c < px[r].length) {
                int argb = px[r][c];
                if (argb == 0) { c++; continue; }
                int end = c + 1;
                while (end < px[r].length && px[r][end] == argb) end++;
                ctx.fill(c, r, end, r + 1, argb);
                c = end;
            }
        }
        ctx.pose().popMatrix();
        return true;
    }
}
