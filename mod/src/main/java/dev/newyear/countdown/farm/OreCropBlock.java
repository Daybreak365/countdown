package dev.newyear.countdown.farm;

import dev.newyear.countdown.farm.OreFarmRules.Ore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 광물 작물 (철·금·다이아몬드·네더라이트). 밭(네더라이트는 영혼 흙·모래도)에 심으면 네 단계로 자라고,
 * 다 자란 것을 누르거나 부수면 광물 조각이 떨어진다 ({@link OreFarmRules}).
 *
 * <p>바닐라 작물(CropBlock)을 잇지 않는다: 뼛가루·벌·주민 농부가 키우거나 거두지 못하게.
 * 피스톤·물·폭발로 부서지면 씨앗만 돌려준다 (루트 테이블): 거두는 것은 사람만.
 */
public class OreCropBlock extends VegetationBlock {
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    private static final VoxelShape[] SHAPES = {
            Block.column(16, 0, 4), Block.column(16, 0, 7), Block.column(16, 0, 10), Block.column(16, 0, 13)};

    public final Ore ore;

    public OreCropBlock(Ore ore, Properties props) {
        super(props);
        this.ore = ore;
        registerDefaultState(stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(AGE)];
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(Blocks.FARMLAND) || ore == Ore.NETHERITE && (state.is(Blocks.SOUL_SOIL) || state.is(Blocks.SOUL_SAND));
    }

    public boolean isRipe(BlockState state) {
        return state.getValue(AGE) >= OreFarmRules.MAX_AGE;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !isRipe(state);
    }

    /** 지금 자랄 수 없는 이유 (번역 키), 자랄 수 있으면 null. */
    private String blocked(Level level, BlockPos pos) {
        if (level.getRawBrightness(pos, 0) < OreFarmRules.MIN_LIGHT) return "farm.newyearcountdown.too_dark";
        return null;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (isRipe(state) || blocked(level, pos) != null) return;
        BlockState soil = level.getBlockState(pos.below());
        boolean wet = !soil.hasProperty(FarmlandBlock.MOISTURE) || soil.getValue(FarmlandBlock.MOISTURE) > 0;
        if (random.nextDouble() < OreFarmRules.chance(ore, wet)) {
            level.setBlock(pos, state.setValue(AGE, state.getValue(AGE) + 1), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!isRipe(state)) {
            // 덜 자란 작물: 자랄 수 없는 곳이면 왜 그런지 알려 준다
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                String why = blocked(level, pos);
                if (why != null) sp.sendSystemMessage(Component.translatable(why).withStyle(ChatFormatting.GRAY));
            }
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer) {
            harvest(server, pos);
            level.setBlock(pos, state.setValue(AGE, 0), Block.UPDATE_CLIENTS);
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0f, 0.8f + level.getRandom().nextFloat() * 0.4f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // 다 자란 것을 부숴도 거둔다 (씨앗은 루트 테이블이 돌려준다). 크리에이티브로 부술 때는 떨어뜨리지 않는다.
        if (isRipe(state) && level instanceof ServerLevel server && player instanceof ServerPlayer sp && !sp.isCreative()) {
            harvest(server, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    private void harvest(ServerLevel level, BlockPos pos) {
        int n = OreFarmRules.roll(ore, level.getRandom().nextInt(ore.yieldMax - ore.yieldMin + 1));
        Block.popResource(level, pos, new ItemStack(OreFarm.product(ore), n));
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(OreFarm.seed(ore));
    }
}
