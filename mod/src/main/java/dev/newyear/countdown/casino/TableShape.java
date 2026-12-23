package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 여러 칸을 차지하는 테이블의 단단한 부분을 칸마다 자른 충돌·선택 모양 (CasinoTableBlock 이 쓴다).
 * 좌표는 테이블 로컬 블록 단위: 원점은 기준(마스터) 칸의 바닥 중심, 정면(놓은 사람 쪽)이 +Z, 보는 사람 오른쪽이 +X.
 */
public final class TableShape {
    /** 칸 범위 (부속 블록의 상태 값이 이 범위를 담는다). */
    public static final int MIN_X = -2, MAX_X = 2, MIN_Z = -2, MAX_Z = 1, MAX_Y = 3;

    /** 단단한 부분 {x0, y0, z0, x1, y1, z1}. */
    private final List<double[]> solid;
    /** 설치할 때 아래가 단단해야 하는 자리 {x, z}. */
    private final double[][] legs;
    private final List<int[]> cells = new ArrayList<>();
    private final Map<Long, VoxelShape> shapes = new HashMap<>();
    /** 가장 뒤쪽 칸 (긴 레인은 MIN_Z 보다 멀리 뻗는다). */
    public final int minZ;

    public TableShape(List<double[]> solid, double[][] legs) {
        this(solid, legs, MIN_Z);
    }

    /** minZ = MIN_Z 가 아니면 부속 블록이 LongTablePartBlock 이 된다. */
    public TableShape(List<double[]> solid, double[][] legs, int minZ) {
        this.minZ = minZ;
        this.solid = List.copyOf(solid);
        this.legs = legs;
        for (double[] b : solid) {
            if (b[0] < MIN_X - 0.5 || b[3] > MAX_X + 0.5 || b[2] < minZ - 0.5 || b[5] > MAX_Z + 0.5 || b[1] < 0 || b[4] > MAX_Y + 1)
                throw new IllegalArgumentException("테이블이 부속 블록이 담는 칸 범위를 벗어난다");
        }
        for (int x = MIN_X; x <= MAX_X; x++)
            for (int y = 0; y <= MAX_Y; y++)
                for (int z = minZ; z <= MAX_Z; z++)
                    if (!(x == 0 && y == 0 && z == 0) && occupies(x, y, z)) cells.add(new int[]{x, y, z});
    }

    /** 기준 칸을 뺀, 구조물이 차지하는 칸들. */
    public List<int[]> partCells() {
        return cells;
    }

    public double[][] legs() {
        return legs;
    }

    public boolean occupies(int x, int y, int z) {
        for (double[] b : solid) {
            if (Math.min(b[3], x + 0.5) - Math.max(b[0], x - 0.5) > 1e-4 && Math.min(b[4], y + 1) - Math.max(b[1], y) > 1e-4
                    && Math.min(b[5], z + 0.5) - Math.max(b[2], z - 0.5) > 1e-4) return true;
        }
        return false;
    }

    /** 이 칸의 충돌·선택 모양 (블록 좌표 0..1, facing 으로 회전). */
    public synchronized VoxelShape shape(int lx, int ly, int lz, Direction facing) {
        long key = (((long) (lx + 8) * 8 + ly) * 32 + (lz + 24)) * 4 + facing.get2DDataValue();
        return shapes.computeIfAbsent(key, k -> build(lx, ly, lz, facing));
    }

    private VoxelShape build(int lx, int ly, int lz, Direction facing) {
        VoxelShape out = Shapes.empty();
        for (double[] b : solid) {
            double x0 = Math.max(b[0], lx - 0.5), x1 = Math.min(b[3], lx + 0.5);
            double z0 = Math.max(b[2], lz - 0.5), z1 = Math.min(b[5], lz + 0.5);
            double y0 = Math.max(b[1], ly), y1 = Math.min(b[4], ly + 1);
            if (x1 - x0 < 1e-4 || z1 - z0 < 1e-4 || y1 - y0 < 1e-4) continue;
            double[] r = RouletteTable.rotate(x0 - (lx - 0.5), x1 - (lx - 0.5), z0 - (lz - 0.5), z1 - (lz - 0.5), facing);
            out = Shapes.or(out, Shapes.box(r[0], y0 - ly, r[2], r[1], y1 - ly, r[3]));
        }
        return out.isEmpty() ? Shapes.box(0.3, 0, 0.3, 0.7, 0.1, 0.7) : out.optimize();
    }
}
