package dev.newyear.countdown.fireworks;

import java.util.Locale;

/**
 * 불꽃 종류와 기본값. 대본(cue)에서 값을 주지 않으면 여기 값을 쓴다.
 *
 * <p>단위는 블록·초. size 는 터진 반지름, height 는 발사대 위로 터지는 높이(지상 효과는 오르는 최고 높이),
 * life 는 별이 타는 시간, tau 는 공기 저항 시간 상수(작을수록 빨리 멈춘다), fall 은 다 느려진 뒤 떨어지는 속도,
 * trail 은 꼬리 길이(초), sparkFall 은 꼬리 불티가 처지는 가속도, glitter 는 반짝이 불티를 흘리는지.</p>
 */
public enum ShellType {
    //              ground  size  height count life  tau   fall  trail trailI sparkF glit  color     head  bright
    PEONY(          false,  32,   105,   130,  1.9,  0.55, 5.0,  0.14, 0.50,  0.0, false, "red",     1.00, 1.00),
    CHRYSANTHEMUM(  false,  34,   108,   120,  2.1,  0.60, 5.0,  0.55, 0.62,  2.0, false, "red",     0.95, 1.00),
    DAHLIA(         false,  38,   112,    54,  2.4,  0.70, 4.0,  0.70, 0.70,  2.0, false, "orange",  1.30, 1.10),
    WILLOW(         false,  36,   115,   100,  5.2,  0.42, 2.8,  2.00, 0.55,  3.5, true,  "gold",    0.70, 0.60),
    KAMURO(         false,  40,   118,   150,  4.2,  0.48, 3.4,  1.50, 0.65,  3.0, true,  "gold",    0.75, 0.70),
    BROCADE(        false,  38,   112,   110,  2.9,  0.55, 4.0,  1.00, 0.70,  2.5, true,  "gold",    0.85, 0.80),
    PALM(           false,  40,   105,     8,  3.0,  1.15, 6.0,  1.30, 1.00,  4.0, true,  "gold",    1.80, 1.20),
    RING(           false,  30,   105,    48,  1.9,  0.55, 5.0,  0.15, 0.50,  0.0, false, "aqua",    1.00, 1.05),
    SATURN(         false,  34,   110,    70,  2.0,  0.55, 5.0,  0.18, 0.50,  0.0, false, "purple",  1.00, 1.00),
    CROSSETTE(      false,  36,   105,    12,  1.0,  0.80, 5.0,  0.45, 0.80,  2.0, false, "white",   1.20, 1.20),
    CRACKLE(        false,  34,   108,    70,  1.1,  0.55, 5.0,  0.35, 0.60,  2.0, false, "gold",    0.80, 0.80),
    STROBE(         false,  32,   112,    80,  3.0,  0.60, 2.5,  0.00, 0.00,  0.0, false, "white",   0.95, 1.40),
    HORSETAIL(      false,  30,    95,    40,  3.2,  0.70, 7.0,  1.60, 0.75,  4.0, true,  "gold",    0.90, 0.80),
    SALUTE(         false,  10,    95,    36,  0.22, 0.25, 3.0,  0.10, 0.80,  0.0, false, "white",   0.70, 1.60),
    SHAPE(          false,  30,   110,     0,  2.6,  0.60, 0.9,  0.20, 0.40,  0.0, false, "pink",    1.00, 1.10),
    COMET(          true,    0,    70,     1,  0.0,  0.00, 0.0,  0.45, 0.90,  3.0, true,  "gold",    1.40, 1.30),
    FAN(            true,    0,    60,     7,  0.0,  0.00, 0.0,  0.45, 0.90,  3.0, true,  "gold",    1.20, 1.20),
    MINE(           true,   18,    45,    40,  1.6,  0.90, 9.0,  0.50, 0.70,  2.0, false, "green",   0.90, 1.00);

    public final boolean ground;
    public final double size, height;
    public final int count;
    public final double life, tau, fall, trail, trailIntensity, sparkFall;
    public final boolean glitter;
    public final String color;
    public final double headScale, brightness;

    ShellType(boolean ground, double size, double height, int count, double life, double tau, double fall,
              double trail, double trailIntensity, double sparkFall, boolean glitter, String color, double headScale, double brightness) {
        this.ground = ground;
        this.size = size;
        this.height = height;
        this.count = count;
        this.life = life;
        this.tau = tau;
        this.fall = fall;
        this.trail = trail;
        this.trailIntensity = trailIntensity;
        this.sparkFall = sparkFall;
        this.glitter = glitter;
        this.color = color;
        this.headScale = headScale;
        this.brightness = brightness;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ShellType byId(String id) {
        if (id == null) return null;
        String k = id.trim().toLowerCase(Locale.ROOT);
        for (ShellType t : values()) if (t.id().equals(k)) return t;
        // 다른 이름으로도 찾는다
        return switch (k) {
            case "모란", "peonies" -> PEONY;
            case "국화", "chrys", "mum" -> CHRYSANTHEMUM;
            case "버들" -> WILLOW;
            case "가무로" -> KAMURO;
            case "야자" -> PALM;
            case "고리" -> RING;
            case "토성" -> SATURN;
            case "십자" -> CROSSETTE;
            case "타닥", "dragon", "dragon_eggs" -> CRACKLE;
            case "섬광", "report", "bang" -> SALUTE;
            case "모양", "text", "heart" -> SHAPE;
            case "혜성" -> COMET;
            case "부채", "cake" -> FAN;
            case "지상", "ground" -> MINE;
            case "말꼬리" -> HORSETAIL;
            case "깜빡이" -> STROBE;
            case "왕관", "crown" -> BROCADE;
            default -> null;
        };
    }

    /** 공중에서 터지기까지 오르는 시간(초). 실제 포탄처럼 높을수록 길다. */
    public static double liftTime(double height) {
        return 1.2 + Math.max(10.0, height) / 55.0;
    }
}
