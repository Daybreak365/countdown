package dev.newyear.countdown.casino;

import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** 뒤로 길게 뻗는 구조물(볼링 레인)의 부속 블록: 앞뒤 칸을 더 많이 담는다. */
public class LongTablePartBlock extends CasinoTablePartBlock {
    /** 가장 멀리 뻗는 칸. */
    public static final int FAR = -12;
    private static final IntegerProperty LONG = IntegerProperty.create("oz", 0, TableShape.MAX_Z - FAR);

    LongTablePartBlock(TableKind<?> kind, Properties settings) {
        super(kind, settings);
    }

    @Override
    protected IntegerProperty oz() {
        return LONG;
    }
}
