package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 설정(문구·크기·길이)이나 연결, 보관함이 있는 꾸미기 블록. 블록 엔티티는 틱을 돌지 않는다. */
public class DecorEntityBlock extends DecorBlock implements EntityBlock {
    public DecorEntityBlock(Properties settings) {
        super(settings);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (!def.hasEntity(state)) return null;
        return switch (def.kind) {
            case "link" -> new DecorLinkEntity(pos, state);
            case "storage" -> new DecorStorageEntity(pos, state);
            default -> new DecorEntity(pos, state);
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (world.getBlockEntity(pos) instanceof DecorStorageEntity box) {
            if (!world.isClientSide()) player.openMenu(box);
            return InteractionResult.SUCCESS;
        }
        return super.useWithoutItem(state, world, pos, player, hit);
    }

    /** 손으로 놓은 직후: 간판류는 설정 창을 열고, 로프 기둥은 가까운 기둥과 잇는다. */
    void placed(ServerPlayer p, BlockPos pos, BlockState state) {
        if (def.kind.equals("sign") && !p.isSecondaryUseActive()) DecorTool.open(p, pos);
        if (def.id.equals("rope_stanchion") && !p.isSecondaryUseActive()) DecorLinks.joinNearest(p.level(), pos);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, world, pos, moved);
        DecorFill.broken(world, pos, state);
        if (def.kind.equals("link") && !(world.getBlockState(pos).getBlock() instanceof DecorEntityBlock)) DecorLinks.endRemoved(world, pos);
        if (def.kind.equals("storage")) world.updateNeighbourForOutputSignal(pos, this);
    }
}
