package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 칩 교환소: 룰렛 테이블의 칩 받침(돌림판의 칩 받침, 블랙잭 테이블의 딜러 칩 받침)을 우클릭하면 열린다.
 * 위쪽 재료 칸 5개(원목·철 주괴·금 주괴·다이아몬드·네더라이트 주괴)에 재료를 넣고 교환 버튼을 누르면
 * CasinoChips.EXCHANGE_COST 개마다 같은 단계의 칩 EXCHANGE_GIVES 개가 가방으로 들어온다. 모자란 나머지는 칸에 남는다.
 * 무료 칩 버튼은 처음 한 번만 누를 수 있다(받을 수 있는지는 DataSlot 으로 화면에 동기화).
 * 버튼은 바닐라 메뉴 버튼 패킷으로 서버의 clickMenuButton 에 오고, 창을 닫으면 칸에 남은 재료는 가방으로 돌아간다.
 */
public final class ChipExchangeMenu extends AbstractContainerMenu {
    public static final int BUTTON_STARTER = 0, BUTTON_EXCHANGE = 1;
    /** 창 크기와 칸 위치 (화면 왼쪽 위 기준, 아이템이 그려지는 자리). */
    public static final int WIDTH = 176, HEIGHT = 200, SLOT_Y = 22, INV_Y = 118;

    private static final int INPUTS = CasinoChips.MATERIALS, INV_END = INPUTS + 27, HOTBAR_END = INV_END + 9;
    private static final Identifier[] ICONS = {ModReg.id("container/slot/log"), Identifier.withDefaultNamespace("container/slot/ingot"),
            Identifier.withDefaultNamespace("container/slot/ingot"), Identifier.withDefaultNamespace("container/slot/diamond"),
            Identifier.withDefaultNamespace("container/slot/ingot")};
    private static final Item[] ICON_ITEMS = {Items.OAK_LOG, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.NETHERITE_INGOT};

    private final Container input = new SimpleContainer(INPUTS);
    private final ContainerLevelAccess access;
    private final DataSlot starter;

    /** 클라이언트 쪽 (서버가 연 창을 받아 만든다). */
    public ChipExchangeMenu(int id, Inventory inv) {
        this(id, inv, ContainerLevelAccess.NULL, DataSlot.standalone());
    }

    private ChipExchangeMenu(int id, Inventory inv, ContainerLevelAccess access, DataSlot starter) {
        super(Casino.EXCHANGE_MENU, id);
        this.access = access;
        this.starter = addDataSlot(starter);
        for (int t = 0; t < INPUTS; t++) addSlot(new MaterialSlot(input, t, slotX(t), SLOT_Y));
        addStandardInventorySlots(inv, 8, INV_Y);
    }

    /** 재료 칸 t 의 x (아이템 자리). 다섯 칸을 32픽셀 간격으로 가운데 맞춘다. */
    public static int slotX(int tier) {
        return 16 + tier * 32;
    }

    /** 서버: 테이블(주인 블록 위치)의 칩 교환소를 연다. */
    public static void open(ServerPlayer p, BlockPos table) {
        ContainerLevelAccess access = ContainerLevelAccess.create(p.level(), table);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ChipExchangeMenu(id, inv, access, new DataSlot() {
            @Override
            public int get() {
                return CasinoBank.starterAvailable(p) ? 1 : 0;
            }

            @Override
            public void set(int value) {}
        }), Component.translatable("container.newyearcountdown.chip_exchange")));
        p.level().playSound(null, table, Casino.CHIP, SoundSource.BLOCKS, 0.6f, 1.2f);
    }

    /** 교환 재료면 그 단계, 아니면 -1. 원목은 아무 나무나 (#minecraft:logs). */
    public static int materialTier(ItemStack s) {
        if (s.isEmpty()) return -1;
        if (s.is(ItemTags.LOGS)) return 0;
        if (s.is(Items.IRON_INGOT)) return 1;
        if (s.is(Items.GOLD_INGOT)) return 2;
        if (s.is(Items.DIAMOND)) return 3;
        if (s.is(Items.NETHERITE_INGOT)) return 4;
        return -1;
    }

    /** 단계 t 를 대표하는 재료 (안내용). */
    public static ItemStack materialIcon(int tier) {
        return new ItemStack(ICON_ITEMS[tier]);
    }

    public static Component materialName(int tier) {
        return tier == 0 ? Component.translatable("casino.newyearcountdown.exchange.logs") : materialIcon(tier).getHoverName();
    }

    public boolean starterAvailable() {
        return starter.get() != 0;
    }

    /** 칸 t 에 든 재료로 받을 칩 개수. */
    public int chipsIn(int tier) {
        ItemStack s = input.getItem(tier);
        return materialTier(s) == tier ? CasinoChips.exchangeChips(tier, s.getCount()) : 0;
    }

    /** 지금 교환하면 받는 칩 값의 합. */
    public long exchangeValue() {
        long v = 0;
        for (int t = 0; t < INPUTS; t++) v += (long) chipsIn(t) * CasinoChips.VALUES[t];
        return v;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer p)) return false;
        return switch (id) {
            case BUTTON_STARTER -> CasinoBank.claimStarter(p);
            case BUTTON_EXCHANGE -> exchange(p);
            default -> false;
        };
    }

    private boolean exchange(ServerPlayer p) {
        long value = 0;
        int[] got = new int[INPUTS];
        for (int t = 0; t < INPUTS; t++) {
            int n = chipsIn(t);
            if (n <= 0) continue;
            input.removeItem(t, n / CasinoChips.EXCHANGE_GIVES[t] * CasinoChips.EXCHANGE_COST[t]);
            got[t] = n;
            value += (long) n * CasinoChips.VALUES[t];
        }
        if (value <= 0) return false;
        for (int t = INPUTS - 1; t >= 0; t--) if (got[t] > 0) CasinoBank.give(p, Casino.chip(t), got[t]);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.9f, 1.05f);
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.exchange.done", CasinoChips.format(value)).withStyle(ChatFormatting.AQUA));
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index < INPUTS) {
            if (!moveItemStackTo(stack, INPUTS, HOTBAR_END, true)) return ItemStack.EMPTY;
        } else {
            int t = materialTier(stack);
            boolean moved = t >= 0 && moveItemStackTo(stack, t, t + 1, false);
            if (!moved) {
                if (index < INV_END) {
                    if (!moveItemStackTo(stack, INV_END, HOTBAR_END, false)) return ItemStack.EMPTY;
                } else if (!moveItemStackTo(stack, INPUTS, INV_END, false)) {
                    return ItemStack.EMPTY;
                }
            }
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        if (stillValid(access, player, Casino.ROULETTE) || stillValid(access, player, Casino.BLACKJACK) || stillValid(access, player, Casino.POKER) || stillValid(access, player, Casino.FARKLE)
                || stillValid(access, player, Casino.BACCARAT.block) || stillValid(access, player, Casino.CHINCHIRO.block)
                || stillValid(access, player, Casino.SICBO.block) || stillValid(access, player, Casino.CRAPS.block) || stillValid(access, player, Casino.CRASH.block) || stillValid(access, player, Casino.PINBALL.block) || stillValid(access, player, Casino.SEOTDA.block)
                || stillValid(access, player, Casino.POOL.block) || stillValid(access, player, Casino.DARTS.block) || stillValid(access, player, Casino.BOWL.block)
                || stillValid(access, player, Casino.SLOT) || stillValid(access, player, Casino.LOTTERY)
                || stillValid(access, player, dev.newyear.countdown.decor.Decor.block("cashier_window"))) return true;
        for (var wheel : Casino.WHEELS) if (stillValid(access, player, wheel)) return true;
        return false;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, input));
    }

    /** 단계 t 의 재료만 들어가는 칸. 비어 있으면 바닐라 칸처럼 흐린 재료 그림을 보여 준다. */
    private static final class MaterialSlot extends Slot {
        private final int tier;

        MaterialSlot(Container c, int tier, int x, int y) {
            super(c, tier, x, y);
            this.tier = tier;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return materialTier(stack) == tier;
        }

        @Override
        public Identifier getNoItemIcon() {
            return ICONS[tier];
        }
    }
}
