package dev.newyear.countdown.fireworks;

/**
 * 대본의 불꽃 한 발. 값이 NaN/null 이면 {@link ShellType} 기본값을 쓴다.
 *
 * <p>좌표는 발사장 기준: x = 관객이 볼 때 오른쪽(+)/왼쪽(-), z = 관객에게서 멀어지는 쪽(+), h = 발사대 위 높이.
 * t 는 공중 불꽃이면 <b>터지는 시각</b>, 지상 효과(comet·fan·mine)면 <b>시작 시각</b>이다(쇼 시작 기준 초).
 * 오르는 시간만큼 먼저 쏘아 올리므로 박자에 맞출 때는 터지는 순간만 생각하면 된다.</p>
 */
public final class Cue {
    public int index;
    public double t;
    public ShellType type;
    public double x, z;
    public double h = Double.NaN;
    public double size = Double.NaN;
    public float[] color, color2, change, pistil;
    public int count;
    public double life = Double.NaN;
    /** 발사 기울기(도, 수직에서). azimuth 는 기울이는 방향: 0 = 오른쪽, 90 = 먼 쪽, 180 = 왼쪽, -90 = 관객 쪽. */
    public double tilt, azimuth;
    /** fan 의 펼침 각(도). */
    public double spread = Double.NaN;
    /** ring·saturn·shape 의 기울기(도). ring/saturn: 0 = 관객을 정면으로 보는 둥근 고리, 90 = 옆으로 누운 선. shape: 화면 안 회전. */
    public double angle = Double.NaN;
    public double lift = Double.NaN;
    public boolean crackle, strobe, whistle, tail;
    public Boolean glitter;
    public double intensity = 1.0;
    public long seed;
    public String text, shape;
    /** 서버가 구운 그림·글자 점 (shape 일 때 text·shape 보다 먼저). */
    public FwDots dots;

    public double height() {
        return Double.isNaN(h) ? type.height : h;
    }

    public double radius() {
        if (!Double.isNaN(size)) return size;
        // 그림은 칸이 많으므로 크기를 주지 않았으면 칸 수에 맞춰 키운다 (점 사이가 너무 붙지 않게)
        if (dots != null) return Math.max(type.size, Math.min(90, dots.frame()[2] * 1.1));
        return type.size;
    }

    public double liftSeconds() {
        if (type.ground) return 0;
        return Double.isNaN(lift) ? ShellType.liftTime(height()) : Math.max(0.3, lift);
    }

    /** 쏘아 올리는(지상 효과는 시작하는) 시각. */
    public double launchTime() {
        return t - liftSeconds();
    }

    public double burnSeconds() {
        return Double.isNaN(life) ? type.life : Math.max(0.1, life);
    }

    /** 빛이 남아 있을 수 있는 마지막 시각(연기 제외)의 넉넉한 추정. */
    public double visualEnd() {
        double burn = burnSeconds();
        if (type == ShellType.CROSSETTE) burn *= 2.4;
        if (type.ground) burn = 6.0;
        return t + burn + type.trail + (crackle || type == ShellType.CRACKLE ? 0.8 : 0) + 1.0;
    }

    public Cue copy() {
        Cue c = new Cue();
        c.index = index;
        c.t = t;
        c.type = type;
        c.x = x;
        c.z = z;
        c.h = h;
        c.size = size;
        c.color = color;
        c.color2 = color2;
        c.change = change;
        c.pistil = pistil;
        c.count = count;
        c.life = life;
        c.tilt = tilt;
        c.azimuth = azimuth;
        c.spread = spread;
        c.angle = angle;
        c.lift = lift;
        c.crackle = crackle;
        c.strobe = strobe;
        c.whistle = whistle;
        c.tail = tail;
        c.glitter = glitter;
        c.intensity = intensity;
        c.seed = seed;
        c.text = text;
        c.shape = shape;
        c.dots = dots;
        return c;
    }
}
