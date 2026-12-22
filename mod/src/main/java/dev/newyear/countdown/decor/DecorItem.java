package dev.newyear.countdown.decor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 꾸미기 블록 아이템: 색·무늬 같은 상태를 minecraft:block_state 로 지니고, 이름에 덧붙여 보여 준다. */
public class DecorItem extends BlockItem {
    /** 놓을 때 정해지는 속성. 아이템에는 남기지 않는다. */
    private static final Set<String> PLACED = Set.of("facing", "mount", "part", "x", "z", "down", "up", "north", "south", "east", "west");
    private final DecorBlock block;

    public DecorItem(DecorBlock block, Item.Properties settings) {
        super(block, settings);
        this.block = block;
    }

    /** 기본값과 다른 설정을 지닌 아이템. */
    public static ItemStack stack(DecorBlock block, BlockState state) {
        Map<String, String> p = new LinkedHashMap<>();
        for (String k : block.def.props.keySet()) {
            boolean named = !block.def.items.isEmpty() && block.def.items.getFirst().containsKey(k);
            String v = DecorBlock.get(state, k);
            if (!PLACED.contains(k) && (named || !v.equals(DecorBlock.get(block.defaultBlockState(), k)))) p.put(k, v);
        }
        ItemStack s = new ItemStack(block);
        if (!p.isEmpty()) s.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(p));
        return s;
    }

    /** 저장 설정까지 지닌 아이템 (놓으면 그 설정 그대로). */
    public static ItemStack with(DecorBlock block, net.minecraft.nbt.CompoundTag data) {
        ItemStack s = new ItemStack(block);
        s.set(DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.TypedEntityData.of(Decor.DECOR_BE, data));
        return s;
    }

    /** 이 아이템으로 놓으면 갖게 될 설정. */
    public static net.minecraft.nbt.CompoundTag data(ItemStack stack) {
        var d = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        return d == null ? new net.minecraft.nbt.CompoundTag() : d.copyTagWithoutId();
    }

    @Override
    public Component getName(ItemStack stack) {
        MutableComponent name = Component.translatable(getDescriptionId());
        if (data(stack).getStringOr("Design", "").equals("grand")) return name.append(" · ").append(value("Design", "grand")).append(" " + data(stack).getIntOr("Size", 11));
        if (block.def.items.isEmpty()) return name;
        Map<String, String> p = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).properties();
        for (String k : block.def.items.getFirst().keySet()) {
            String v = p.getOrDefault(k, block.def.defaults.get(k));
            if (v != null) name = name.append(" · ").append(value(k, v));
        }
        return name;
    }

    /** 속성 값의 이름. 번역이 없으면 값 그대로 (숫자 등). */
    public static Component value(String prop, String v) {
        String own = "decor.newyearcountdown.value." + prop + "." + v, common = "decor.newyearcountdown.value." + v;
        return Component.translatableWithFallback(Language.getInstance().has(own) ? own : common, v);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        String tip = "decor.newyearcountdown.tip." + block.def.id;
        for (int i = 0; i < 3; i++) {
            String key = i == 0 ? tip : tip + "." + i;
            if (Language.getInstance().has(key)) out.accept(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
        super.appendHoverText(stack, ctx, display, out, flag);
    }

    @Override
    protected BlockState getPlacementState(BlockPlaceContext ctx) {
        BlockState s = super.getPlacementState(ctx);
        return s != null && block.fits(ctx.getLevel(), ctx.getClickedPos(), s) ? s : null;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext ctx, BlockState state) {
        Level world = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        // 색·무늬까지 정해진 상태로 바로 놓는다 (구조물의 모든 칸이 같은 색이 되게)
        state = ctx.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).apply(state);
        if (block instanceof CarpetMedallionBlock m) return m.placeAll(ctx, state);
        if (!world.setBlock(pos, state, Block.UPDATE_ALL_IMMEDIATE)) return false;
        block.placeParts(world, pos, state);
        if (ctx.getPlayer() instanceof ServerPlayer sp && block instanceof DecorEntityBlock e) e.placed(sp, pos, state);
        return true;
    }
}
