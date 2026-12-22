package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 장식이 실제로 그려지는 범위 (기준 칸의 북서쪽 아래 구석이 원점, 칸 단위). 설치 전 미리보기와 문서·검사가 함께 쓴다. */
public final class DecorExtent {
    private DecorExtent() {}

    /** 그랜드 샹들리에의 몸통 높이 (Body 가 0 이면 지름에 맞춰). */
    public static double grandBody(CompoundTag d) {
        int b = d.getIntOr("Body", 0);
        return b > 0 ? b : d.getIntOr("Size", 11) * 0.55;
    }

    public static AABB of(BlockState s, CompoundTag d) {
        DecorDef def = ((DecorBlock) s.getBlock()).def;
        double w = d.getIntOr("Width", 1), h = d.getIntOr("Height", 1), n = d.getIntOr("Size", 1), px = 1 / 16.0;
        String mount = DecorBlock.get(s, "mount");
        if (DecorBlock.get(s, "piece").equals("fill") || DecorBlock.get(s, "piece").equals("lamp")) return new AABB(0, 0, 0, 1, 1, 1);
        // {오른쪽 x0, 아래 y0, 뒤 z0, x1, y1, z1}: 앞면을 마주 볼 때. z 는 벽 0 → 앞 1
        double[] b = switch (def.id) {
            case "neon_sign", "countdown_board", "jackpot_board", "hanok_plaque" -> board(mount, w, h, d.getIntOr("Drop", 0) * px, 0.14, 0.3);
            case RankBoards.ID -> {
                boolean crown = d.getBooleanOr("Crown", true);
                double f = RankLayout.frame(w, h), top = f + RankLayout.crest(w, crown), y = RankLayout.bottom(mount, w, h, d.getIntOr("Drop", 0) * px, crown), side = w / 2 + f;
                yield mount.equals("wall") ? new double[]{0.5 - side, y - f, 0, 0.5 + side, y + h + top, 0.42} : mount.equals("ceiling") ? new double[]{0.5 - side, y - f, 0.25, 0.5 + side, 1, 0.75} : new double[]{0.5 - side, 0, 0.1, 0.5 + side, y + h + top, 0.9};
            }
            case "tower_clock" -> new double[]{0.5 - n / 2, 0.5 - n / 2, 0, 0.5 + n / 2, 0.5 + n / 2, d.getIntOr("Depth", 8) * px + 0.05 + n * 0.02};
            case "arched_window" -> {
                double t = w * d.getIntOr("Count", 1), x = DecorFill.left((int) t);
                yield new double[]{x - 0.2, d.getBooleanOr("Sill", true) ? -0.15 : 0, 0.3, x + t + 0.2, h + (d.getBooleanOr("Hood", true) ? 0.3 : 0.05), 0.95};
            }
            case "arched_doorway" -> {
                double x = DecorFill.left((int) w), e = d.getIntOr("Band", 14) * px, z = d.getIntOr("Depth", 1);
                yield new double[]{x - e - 0.12, 0, 0.5 - z / 2 - 0.12, x + w + e + 0.12, h + e + 0.3, 0.5 + z / 2 + 0.2};
            }
            case "roof_spire" -> round(d.getStringOr("Style", "").equals("vane") ? 0.95 : 0.2 + d.getIntOr("Thick", 3) * 0.1, 0, h);
            case "tree_topper" -> round(n / 2, 0, n);
            case "curtain_lights" -> new double[]{0.5 - w / 2, 0.9 - d.getIntOr("Length", 4), mount.equals("wall") ? 0 : 0.4, 0.5 + w / 2, 1, mount.equals("wall") ? 0.25 : 0.6};
            case "snowflake_light" -> mount.equals("wall") ? new double[]{0.5 - n / 2, 0.5 - n / 2, 0, 0.5 + n / 2, 0.5 + n / 2, 0.35} : round(n / 2, 1 - d.getIntOr("Drop", 8) * px - n, 1);
            case "giant_bow" -> new double[]{0.5 - n * 0.52, 0.5 - n * 0.68, 0, 0.5 + n * 0.52, 0.5 + n * 0.34, 0.1 + n * 0.2};
            case "fountain" -> round(n / 2, 0, Math.max(1, d.getBooleanOr("Frozen", false) || d.getIntOr("Flow", 3) > 0 ? d.getIntOr("Jet", 4) + 0.6 : 1));
            case "searchlight" -> round(0.6, 0, 1.6);
            case "mirror" -> new double[]{0.5 - w / 2, 0.5 - h / 2, 0, 0.5 + w / 2, 0.5 + h / 2, 0.2};
            case "decorative_statue" -> {
                double t = d.getIntOr("Tall", 4) / 2.0, p = DecorFill.pedestal(d);
                double[] z = DecorFill.statue(d.getStringOr("Kind", ""));
                // 돌린 각도만큼 넓어진 조각과 받침 (좌우 반전은 가운데 대칭이라 그대로다)
                double a = Integer.parseInt(DecorBlock.get(s, "turn")) * Math.PI / 8, c = Math.cos(a), n1 = Math.sin(a);
                double[] q = DecorFill.base(d);
                double x = Math.max(q[0], z[0] * t / 2), k = Math.max(q[1], z[1] * t / 2);
                yield new double[]{0.5 - x * c - k * n1, 0, 0.5 - x * n1 - k * c, 0.5 + x * c + k * n1, p + t, 0.5 + x * n1 + k * c};
            }
            case "balcony_swag" -> new double[]{0.5 - w / 2 - 0.2, 0.75 - Math.max(d.getIntOr("Sag", 14) * px + 0.45, 1.35), 0, 0.5 + w / 2 + 0.2, 1, 0.45};
            case "chandelier" -> {
                double top = 1 + d.getIntOr("Raise", 0) * px, y = 1 - d.getIntOr("Length", 24) * px, size = d.getStringOr("Design", "").equals("grand") ? Math.max(7, n) : Math.min(9, n);
                yield round(size / 2, d.getStringOr("Design", "").equals("grand") ? y - grandBody(d) : y - 0.4 - size * 0.32, top);
            }
            case "luminous_skylight" -> DecorBlock.get(s, "piece").equals("rosette") && !d.getStringOr("Pattern", "").equals("none") ? new double[]{0.5 - w / 2, 0.4, 0.5 - d.getIntOr("Length", 15) / 2.0, 0.5 + w / 2, 1, 0.5 + d.getIntOr("Length", 15) / 2.0} : null;
            case "signpost" -> round(1.2, 0, 2.5);
            default -> null;
        };
        if (b != null) return turn(b, DecorBlock.facing(s));
        AABB out = null;
        if (!def.parts.isEmpty()) {
            for (int i = 0; i < def.parts.size(); i++) {
                AABB c = new AABB(((DecorBlock) s.getBlock()).cell(BlockPos.ZERO, s, i));
                out = out == null ? c : out.minmax(c);
            }
            return out;
        }
        VoxelShape v = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return v.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : v.bounds();
    }

    private static double[] round(double r, double y0, double y1) {
        return new double[]{0.5 - r, y0, 0.5 - r, 0.5 + r, y1, 0.5 + r};
    }

    private static double[] board(String mount, double w, double h, double drop, double rim, double depth) {
        double x0 = 0.5 - w / 2 - rim, x1 = 0.5 + w / 2 + rim;
        return switch (mount) {
            case "ceiling" -> new double[]{x0, 1 - drop - h - rim, 0.5 - depth / 2, x1, 1, 0.5 + depth / 2};
            case "floor" -> new double[]{x0, 0, 0.1, x1, drop + h + rim, 0.9};
            default -> new double[]{x0, 0.5 - h / 2 - rim, 0, x1, 0.5 + h / 2 + rim, depth};
        };
    }

    /** 판 좌표(오른쪽, 위, 앞)를 월드 축으로. */
    private static AABB turn(double[] b, Direction f) {
        if (f.getAxis().isVertical()) f = Direction.NORTH;
        Direction r = f.getCounterClockWise();
        double cx = 0.5, x0 = b[0] - cx, x1 = b[3] - cx, z0 = b[2] - 0.5, z1 = b[5] - 0.5;
        return new AABB(cx + r.getStepX() * x0 + f.getStepX() * z0, b[1], 0.5 + r.getStepZ() * x0 + f.getStepZ() * z0,
                cx + r.getStepX() * x1 + f.getStepX() * z1, b[4], 0.5 + r.getStepZ() * x1 + f.getStepZ() * z1);
    }
}
