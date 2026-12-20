package dev.newyear.countdown.fireworks;

import java.util.Base64;

/**
 * 그림·글자 불꽃의 점 목록. 서버가 글자(한글 등)·그림을 점으로 구워 대본 cue 의 "dots" 문자열로 보내면,
 * 클라이언트는 이것만 풀어 같은 모양을 터뜨린다 (클라이언트마다 글꼴이 달라도 모양이 같다).
 *
 * <p>형식: base64( [종류 1=한 색 / 2=점마다 색] [개수 hi] [개수 lo] 그리고 점마다 [x][y]([r][g][b]) ).
 * x 는 오른쪽, y 는 위쪽이 +인 칸 좌표(-127..127).</p>
 */
public final class FwDots {
    /** 한 발에 쓸 수 있는 점 수. 별 하나가 점 하나다. */
    public static final int MAX = 1200;

    public final int n;
    public final byte[] x, y;
    /** 점마다 0xRRGGBB, null 이면 cue 의 색. */
    public final int[] rgb;

    public FwDots(int n, byte[] x, byte[] y, int[] rgb) {
        this.n = n;
        this.x = x;
        this.y = y;
        this.rgb = rgb;
    }

    private double[] frame;

    /** 칸 좌표의 [가운데 x, 가운데 y, 더 긴 쪽 길이(칸)]. */
    public double[] frame() {
        if (frame != null) return frame;
        if (n == 0) return frame = new double[]{0, 0, 1};
        int x0 = 999, x1 = -999, y0 = 999, y1 = -999;
        for (int i = 0; i < n; i++) {
            x0 = Math.min(x0, x[i]);
            x1 = Math.max(x1, x[i]);
            y0 = Math.min(y0, y[i]);
            y1 = Math.max(y1, y[i]);
        }
        return frame = new double[]{(x0 + x1) / 2.0, (y0 + y1) / 2.0, Math.max(1, Math.max(x1 - x0 + 1, y1 - y0 + 1))};
    }

    public String encode() {
        int per = rgb == null ? 2 : 5;
        byte[] b = new byte[3 + n * per];
        b[0] = (byte) (rgb == null ? 1 : 2);
        b[1] = (byte) (n >> 8);
        b[2] = (byte) n;
        for (int i = 0, o = 3; i < n; i++, o += per) {
            b[o] = x[i];
            b[o + 1] = y[i];
            if (rgb != null) {
                b[o + 2] = (byte) (rgb[i] >> 16);
                b[o + 3] = (byte) (rgb[i] >> 8);
                b[o + 4] = (byte) rgb[i];
            }
        }
        return Base64.getEncoder().encodeToString(b);
    }

    /** 대본의 dots 문자열을 푼다. 형식이 틀리면 IllegalArgumentException. */
    public static FwDots decode(String s) {
        byte[] b = Base64.getDecoder().decode(s);
        if (b.length < 3 || (b[0] != 1 && b[0] != 2)) throw new IllegalArgumentException("dots 형식 오류");
        boolean color = b[0] == 2;
        int n = ((b[1] & 255) << 8) | (b[2] & 255);
        int per = color ? 5 : 2;
        if (n > MAX || b.length != 3 + n * per) throw new IllegalArgumentException("dots 길이 오류");
        byte[] x = new byte[n], y = new byte[n];
        int[] rgb = color ? new int[n] : null;
        for (int i = 0, o = 3; i < n; i++, o += per) {
            x[i] = b[o];
            y[i] = b[o + 1];
            if (color) rgb[i] = ((b[o + 2] & 255) << 16) | ((b[o + 3] & 255) << 8) | (b[o + 4] & 255);
        }
        return new FwDots(n, x, y, rgb);
    }
}
