package dev.newyear.countdown.decor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 줄(줄조명·벨벳 로프·솔가지 줄)의 한쪽 끝 (newyearcountdown:decor_link).
 * 줄은 먼저 누른 끝에만 저장한다: Links:[{To:[I;dx,dy,dz], 설정…}]. 상대 위치라 구조물을 통째로 옮겨도 이어지고,
 * 양쪽에 겹쳐 저장되지 않으므로 청크 경계에서 두 번 그려지거나 반만 남는 일이 없다.
 */
public class DecorLinkEntity extends DecorEntity {
    /** 줄 하나. to = 이 블록에서 상대 블록까지. */
    public record Link(BlockPos to, CompoundTag data) {}

    private final List<Link> links = new ArrayList<>();

    public DecorLinkEntity(BlockPos pos, BlockState state) {
        super(Decor.LINK_BE, pos, state);
    }

    public List<Link> links() {
        return links;
    }

    /** 줄조명의 그룹은 줄마다 함께 저장된다 (한 끝에서 나가는 줄은 모두 같은 그룹). */
    @Override
    public String group() {
        return data().getStringOr("Group", "");
    }

    @Override
    public int order() {
        return data().getIntOr("Order", 0);
    }

    boolean linkedTo(BlockPos end) {
        BlockPos d = end.subtract(worldPosition);
        for (Link l : links) if (l.to.equals(d)) return true;
        return false;
    }

    void add(BlockPos end, CompoundTag settings) {
        BlockPos d = end.subtract(worldPosition);
        links.removeIf(l -> l.to.equals(d));
        if (links.size() < DecorLinks.MAX_LINKS) links.add(new Link(d, clean(def(), settings)));
        changed();
    }

    boolean remove(BlockPos end) {
        BlockPos d = end.subtract(worldPosition);
        if (!links.removeIf(l -> l.to.equals(d))) return false;
        changed();
        return true;
    }

    /** 설정 창·붙여넣기: 이 끝에서 나가는 줄 모두에 적용한다. */
    @Override
    public void apply(CompoundTag in) {
        data = clean(def(), in);
        links.replaceAll(l -> new Link(l.to, data.copy()));
        changed();
    }

    @Override
    public CompoundTag data() {
        return links.isEmpty() ? data : links.getFirst().data();
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        links.clear();
        for (ValueInput l : in.childrenListOrEmpty("Links")) {
            int[] to = l.getIntArray("To").orElse(new int[0]);
            if (to.length != 3 || links.size() >= DecorLinks.MAX_LINKS || !DecorLinks.inRange(to[0], to[1], to[2])) continue;
            CompoundTag raw = new CompoundTag();
            for (DecorField f : def().data) {
                switch (f.type()) {
                    case INT -> l.getInt(f.key()).ifPresent(v -> raw.putInt(f.key(), v));
                    case BOOL -> raw.putBoolean(f.key(), l.getBooleanOr(f.key(), (Boolean) f.def()));
                    default -> l.getString(f.key()).ifPresent(v -> raw.putString(f.key(), v));
                }
            }
            links.add(new Link(new BlockPos(to[0], to[1], to[2]), clean(def(), raw)));
        }
        super.loadAdditional(in);
        if (level == null || !level.isClientSide()) DecorLinks.check(this);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        ValueOutput.ValueOutputList list = out.childrenList("Links");
        for (Link l : links) {
            ValueOutput o = list.addChild();
            o.putIntArray("To", new int[]{l.to.getX(), l.to.getY(), l.to.getZ()});
            for (DecorField f : def().data) {
                switch (f.type()) {
                    case INT -> o.putInt(f.key(), l.data.getIntOr(f.key(), 0));
                    case BOOL -> o.putBoolean(f.key(), l.data.getBooleanOr(f.key(), false));
                    default -> o.putString(f.key(), l.data.getStringOr(f.key(), ""));
                }
            }
        }
    }
}
