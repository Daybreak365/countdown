package dev.newyear.countdown.casino;

import java.util.List;

/**
 * 겨울 카지노의 공통 생김새. 모든 카지노 블록(룰렛·돌림판·블랙잭·포커·바카라·다이사이·크랩스·파클·친치로·슬롯머신)이 이 팔레트와 장식을 쓴다.
 *
 * <ul>
 *   <li>몸체: 짙은 호두나무 (밝은 결 / 기본 / 어두운 받침)</li>
 *   <li>쿠션·난간: 버건디 가죽</li>
 *   <li>장식 선·테두리·발판: 금 (그늘진 곳은 짙은 금, 축·나사 머리는 놋쇠)</li>
 *   <li>안내판·전광판 화면: 검푸른 판</li>
 *   <li>겨울 표시: 위에 쌓인 눈, 호랑가시 잎과 빨간 열매, 금 상감 눈송이</li>
 *   <li>펠트: 게임마다 다르되 같은 깊이의 차가운 색 (룰렛 겨울밤 파랑, 블랙잭 상록, 포커 청록, 파클 남보라, 바카라 눈구름 회청, 다이사이 자두, 크랩스 남색, 포켓볼 얼음 파랑). 친치로만 다다미</li>
 * </ul>
 */
public final class CasinoStyle {
    private CasinoStyle() {}

    public static final int WALNUT = 0xFF3B2618, WALNUT_DARK = 0xFF2A1A10, WALNUT_EDGE = 0xFF54361F;
    public static final int LEATHER = 0xFF5C1D24, LEATHER_HI = 0xFF73292F, LEATHER_DARK = 0xFF461519;
    public static final int GOLD = 0xFFE8C46A, GOLD_DARK = 0xFFB8913A, BRASS = 0xFFC9A04A;
    public static final int SNOW = 0xFFF4F8FC, SNOW_SHADE = 0xFFDDE7F1, ICE = 0xB8BFE6FF;
    public static final int HOLLY = 0xFF2F7A3A, BERRY = 0xFFD7263A;
    public static final int SCREEN = 0xFF141A22;
    public static final int FELT_ROULETTE = 0xFF1D4F73, FELT_BLACKJACK = 0xFF1E5A3F, FELT_POKER = 0xFF17505A, FELT_FARKLE = 0xFF372E63,
            FELT_BACCARAT = 0xFF2B3A50, FELT_CHINCHIRO = 0xFF56603A,
            FELT_SICBO = 0xFF4A2340, FELT_CRAPS = 0xFF22356B, FELT_POOL = 0xFF2A6A94;

    public static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        l.add(new RouletteTable.Part((float) Math.min(xa, xb), (float) Math.min(ya, yb), (float) Math.min(za, zb),
                (float) Math.max(xa, xb), (float) Math.max(ya, yb), (float) Math.max(za, zb), tex, color, false));
    }

    /** 누워 있는 호랑가시 한 가지 (잎 셋, 열매 둘). (cx, cz) 가 열매 자리, y 는 놓이는 면, flip = ±1 은 잎이 펼쳐지는 쪽. */
    public static void holly(List<RouletteTable.Part> l, double cx, double y, double cz, double flip) {
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(-60 + k * 60);
            double lx = cx + Math.sin(a) * 0.05 * flip, lz = cz + Math.cos(a) * 0.015;
            p(l, lx - 0.035, y, lz - 0.014, lx + 0.035, y + 0.008, lz + 0.014, "jjan_white", HOLLY);
        }
        p(l, cx - 0.012, y + 0.006, cz - 0.004, cx + 0.004, y + 0.02, cz + 0.012, "jjan_white", BERRY);
        p(l, cx + 0.004, y + 0.006, cz - 0.008, cx + 0.02, y + 0.02, cz + 0.008, "jjan_white", BERRY);
    }

    /** 앞(+z)을 보고 세로 면에 붙은 호랑가시 한 가지. (cx, cy) 가 열매 자리, z 는 붙는 면. */
    public static void hollyFront(List<RouletteTable.Part> l, double cx, double cy, double z) {
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(-60 + k * 60);
            double lx = cx + Math.sin(a) * 0.05, ly = cy + Math.cos(a) * 0.015;
            p(l, lx - 0.035, ly - 0.014, z, lx + 0.035, ly + 0.014, z + 0.008, "jjan_white", HOLLY);
        }
        p(l, cx - 0.012, cy - 0.012, z + 0.006, cx + 0.004, cy + 0.004, z + 0.02, "jjan_white", BERRY);
        p(l, cx + 0.004, cy - 0.008, z + 0.006, cx + 0.02, cy + 0.008, z + 0.02, "jjan_white", BERRY);
    }

    /** 위에 쌓인 눈 한 무더기: 바닥 판 (x0..x1, z0..z1) 과 가운데 조금 작은 윗덩이. */
    public static void snow(List<RouletteTable.Part> l, double x0, double y, double z0, double x1, double z1, double h) {
        p(l, x0, y, z0, x1, y + h, z1, "jjan_fabric", SNOW);
        double ix = (x1 - x0) * 0.22, iz = (z1 - z0) * 0.22;
        p(l, x0 + ix, y + h, z0 + iz, x1 - ix, y + h * 1.6, z1 - iz, "jjan_fabric", SNOW_SHADE);
    }
}
