package dev.newyear.countdown.casino;

import java.util.List;

/**
 * 섯다 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 파클·친치로와 같은 둥근 테이블에 국방색 담요를 깔았다.
 * 가운데는 판에 모인 칩, 눈사람 앞에 패를 쌓아 두고, 자리마다 패 세 장과 그 안쪽에 이번에 낸 칩, 바깥에 버튼이 있다.
 */
public final class SeotdaTable {
    private SeotdaTable() {}

    public static final int SEATS = ChinchiroTable.SEATS, SNOW = ChinchiroTable.SNOW, ALL = ChinchiroTable.ALL;
    public static final double TOP = FarkleTable.TOP;
    /** 화투 한 장, 장 사이 간격, 자리 중심에서 바깥으로, 공개한 장을 안쪽으로 내미는 거리. */
    public static final double CARD_W = 0.118, CARD_H = 0.182, CARD_STEP = 0.128, CARD_OUT = 0.01, SHOWN_IN = 0.055;
    /** 이번에 낸 칩의 자리, 패를 쌓아 둔 곳. */
    public static final double BET_OUT = -0.235, DECK_X = 0.22, DECK_Z = -0.80;
    /** 버튼: 크기, 간격, 자리 중심에서 바깥으로. */
    public static final double BTN_W = 0.172, BTN_D = 0.1, BTN_STEP = 0.182, BTN_OUT = 0.19;

    public static final TableShape SHAPE = new TableShape(FarkleTable.SOLID, FarkleTable.LEGS);
    public static final List<RouletteTable.Part> PARTS = FarkleTable.PARTS.stream().filter(p -> !tray(p)).toList();
    public static final List<RouletteTable.Part> HEAD = FarkleTable.HEAD;

    /** 파클의 주사위 판을 두른 금 테 (섯다에는 없다). */
    private static boolean tray(RouletteTable.Part p) {
        double out = FarkleTable.TRAY_OUT + 0.02;
        return p.y0() >= TOP - 0.005 && p.y1() <= TOP + FarkleTable.TRAY_H + 1e-4 && Math.hypot((p.x0() + p.x1()) / 2, (p.z0() + p.z1()) / 2) < out - 0.01
                && Math.max(Math.abs(p.x0()), Math.abs(p.x1())) < out && Math.max(Math.abs(p.z0()), Math.abs(p.z1())) < out;
    }

    /** 자리 s 의 k 번째 패의 가운데 {x, z}, in = 안쪽으로 내민 거리. */
    public static double[] card(int s, int k, double in) {
        return ChinchiroTable.seatPoint(s, (k - 1) * CARD_STEP, (s == SNOW ? CARD_OUT - 0.20 : CARD_OUT) - in);
    }

    public static double[] bet(int s) {
        return ChinchiroTable.seatPoint(s, 0, BET_OUT);
    }

    public static double[] buttonPos(int s, int k, int n) {
        return ChinchiroTable.seatPoint(s, (k - (n - 1) / 2.0) * BTN_STEP, BTN_OUT);
    }

    /** 로컬 점이 자리 s 의 n 개 버튼 중 몇 번째 위인지 (아니면 -1). */
    public static int buttonAt(int s, int n, double x, double y, double z) {
        if (n <= 0 || Math.abs(y - TOP) > 0.04) return -1;
        double[] p = ChinchiroTable.toSeat(s, x, z);
        if (Math.abs(p[1] - BTN_OUT) > BTN_D / 2 + 0.012) return -1;
        int i = (int) Math.round(p[0] / BTN_STEP + (n - 1) / 2.0);
        return i < 0 || i >= n ? -1 : i;
    }

    public static int seatAt(double x, double y, double z) {
        return Math.hypot(x, z) < 0.55 ? -1 : ChinchiroTable.seatAt(x, y, z);
    }
}
