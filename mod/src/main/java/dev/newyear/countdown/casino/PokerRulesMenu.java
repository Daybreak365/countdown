package dev.newyear.countdown.casino;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

/**
 * 포커 테이블 규칙 화면 (관리자 전용): 눈사람 옆 규칙판을 OP(게임 관리 권한)가 누르면 열린다.
 * 규칙 선택지 번호는 DataSlot 으로 화면에 동기화하고, 화면의 ◀ ▶ 버튼은 바닐라 메뉴 버튼 패킷으로 서버 clickMenuButton 에 온다
 * (버튼 번호 = 선택지 × 2 + 0 이전 / 1 다음, RESET = 기본값). 서버는 누를 때마다 권한을 다시 확인한다.
 * 판 밖이면 바로, 판 도중이면 다음 판부터 들어간다 (pending 슬롯이 1). 블랙잭 규칙 화면과 같은 방식.
 */
public final class PokerRulesMenu extends AbstractContainerMenu {
    public static final int RESET = 100;
    private static final int OPTIONS = PokerRules.OPTIONS;

    private final ContainerLevelAccess access;
    private final PokerBlockEntity table;
    private final DataSlot[] values = new DataSlot[OPTIONS];
    private final DataSlot pending;

    /** 클라이언트 쪽. */
    public PokerRulesMenu(int id, Inventory inv) {
        super(Casino.POKER_MENU, id);
        this.access = ContainerLevelAccess.NULL;
        this.table = null;
        for (int o = 0; o < OPTIONS; o++) values[o] = addDataSlot(DataSlot.standalone());
        pending = addDataSlot(DataSlot.standalone());
    }

    private PokerRulesMenu(int id, PokerBlockEntity table) {
        super(Casino.POKER_MENU, id);
        this.access = ContainerLevelAccess.create(table.getLevel(), table.getBlockPos());
        this.table = table;
        for (int o = 0; o < OPTIONS; o++) {
            int opt = o;
            values[o] = addDataSlot(new DataSlot() {
                @Override
                public int get() {
                    return shown().get(opt);
                }

                @Override
                public void set(int value) {}
            });
        }
        pending = addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return table.pending != null ? 1 : 0;
            }

            @Override
            public void set(int value) {}
        });
    }

    /** 화면에 보이는 규칙: 다음 판 규칙이 있으면 그것. */
    private PokerRules.Config shown() {
        return table.pending != null ? table.pending : table.config;
    }

    public static void open(ServerPlayer p, PokerBlockEntity table) {
        BlockPos pos = table.getBlockPos();
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new PokerRulesMenu(id, table),
                Component.translatable("container.newyearcountdown.poker_rules")));
        p.level().playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.7f, 1.1f);
    }

    /** 클라이언트: 지금 보이는 규칙. */
    public PokerRules.Config config() {
        int[] v = new int[OPTIONS];
        for (int o = 0; o < OPTIONS; o++) v[o] = values[o].get();
        return new PokerRules.Config(v);
    }

    public boolean pending() {
        return pending.get() != 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer p) || table == null || table.isRemoved()) return false;
        if (!PokerBlockEntity.isAdmin(p)) {
            p.sendSystemMessage(Component.translatable("casino.newyearcountdown.poker.rules.admin_only").withStyle(ChatFormatting.RED));
            return false;
        }
        PokerRules.Config next;
        if (id == RESET) next = PokerRules.Config.defaults();
        else {
            int opt = id / 2;
            if (opt < 0 || opt >= OPTIONS) return false;
            next = shown().with(opt, shown().get(opt) + (id % 2 == 0 ? -1 : 1));
        }
        table.setConfig(next);
        p.level().playSound(null, table.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.3f, 1.3f);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Casino.POKER);
    }
}
