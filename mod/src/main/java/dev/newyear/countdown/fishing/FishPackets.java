package dev.newyear.countdown.fishing;

import dev.newyear.countdown.ModReg;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 낚시 패킷. */
public final class FishPackets {
    private FishPackets() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ModReg.id(name));
    }

    /** 낚싯대를 챘다. reaction = 입질을 보고 걸린 틱, 입질이 아니면 -1 (줄을 거두거나 너무 일찍 챈 것). */
    public record StrikeC2S(int reaction) implements CustomPacketPayload {
        public static final Type<StrikeC2S> ID = named("fishing_strike");
        public static final StreamCodec<ByteBuf, StrikeC2S> CODEC = ByteBufCodecs.VAR_INT.map(StrikeC2S::new, StrikeC2S::reaction);

        @Override
        public Type<StrikeC2S> type() {
            return ID;
        }
    }

    /** 줄다리기 입력: 한 틱이 세 바이트 (당김 0·1, 오른쪽으로 돌아간 각도, 아래로 숙인 각도). */
    public record InputC2S(int floatId, byte[] input) implements CustomPacketPayload {
        public static final int BYTES = 3;
        public static final Type<InputC2S> ID = named("fishing_input");
        public static final StreamCodec<ByteBuf, InputC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, InputC2S::floatId, ByteBufCodecs.byteArray(96), InputC2S::input, InputC2S::new);

        @Override
        public Type<InputC2S> type() {
            return ID;
        }
    }

    /**
     * 어판장에서 하는 일.
     *
     * @param action SELL_ALL, SELL_ONE(slot 가방 칸, index 살림망 안 순서 또는 -1), BUY(slot 물건 번호, FishMarket.Ware)
     * @param keep   SELL_ALL 에서 팔지 않고 남길 것: 가방 칸 << 16 | (살림망 안 순서 + 1)
     */
    public record MarketC2S(BlockPos pos, int action, int slot, int index, List<Integer> keep) implements CustomPacketPayload {
        public static final int SELL_ALL = 0, SELL_ONE = 1, BUY = 2;
        public static final Type<MarketC2S> ID = named("fish_market");
        public static final StreamCodec<ByteBuf, MarketC2S> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, MarketC2S::pos, ByteBufCodecs.VAR_INT, MarketC2S::action, ByteBufCodecs.VAR_INT, MarketC2S::slot,
                ByteBufCodecs.VAR_INT, MarketC2S::index, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(512)), MarketC2S::keep, MarketC2S::new);

        @Override
        public Type<MarketC2S> type() {
            return ID;
        }

        public static int key(int slot, int index) {
            return slot << 16 | (index + 1);
        }
    }

    // ------------------------------------------------------------------ 서버 → 클라이언트

    /** 물었다. 채면 바로 줄다리기를 시작할 수 있게 씨앗과 힘을 미리 보낸다. */
    public record BiteS2C(int floatId, long seed, float power, int window) implements CustomPacketPayload {
        public static final Type<BiteS2C> ID = named("fishing_bite");
        public static final StreamCodec<ByteBuf, BiteS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BiteS2C::floatId, ByteBufCodecs.LONG, BiteS2C::seed, ByteBufCodecs.FLOAT, BiteS2C::power,
                ByteBufCodecs.VAR_INT, BiteS2C::window, BiteS2C::new);

        @Override
        public Type<BiteS2C> type() {
            return ID;
        }
    }

    /** 놓쳤다. reason: early, late, snapped, unhooked, spooled, dry. */
    public record LostS2C(String reason) implements CustomPacketPayload {
        public static final Type<LostS2C> ID = named("fishing_lost");
        public static final StreamCodec<ByteBuf, LostS2C> CODEC = ByteBufCodecs.stringUtf8(20).map(LostS2C::new, LostS2C::reason);

        @Override
        public Type<LostS2C> type() {
            return ID;
        }
    }

    /** 낚았다: 화면 카드. best 는 앞 비트부터 첫 발견(1) · 내 최고(2) · 서버 최고(4) · 살림망에 넣음(8). */
    public record CaughtS2C(Catch fish, int flags, int total) implements CustomPacketPayload {
        public static final int FIRST = 1, MINE = 2, SERVER = 4, NETTED = 8;
        public static final Type<CaughtS2C> ID = named("fishing_caught");
        public static final StreamCodec<ByteBuf, CaughtS2C> CODEC = StreamCodec.composite(
                Catch.STREAM_CODEC, CaughtS2C::fish, ByteBufCodecs.VAR_INT, CaughtS2C::flags, ByteBufCodecs.VAR_INT, CaughtS2C::total, CaughtS2C::new);

        @Override
        public Type<CaughtS2C> type() {
            return ID;
        }
    }

    /** 도감 한 줄: 내가 낚은 수와 최고 길이, 서버 최고 길이와 그 이름. */
    public record Page(String kind, int count, int best, int record, String holder) {
        public static final StreamCodec<ByteBuf, Page> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(40), Page::kind, ByteBufCodecs.VAR_INT, Page::count, ByteBufCodecs.VAR_INT, Page::best,
                ByteBufCodecs.VAR_INT, Page::record, ByteBufCodecs.stringUtf8(64), Page::holder, Page::new);
    }

    /** 어판장 화면을 연다 (도감 포함). */
    public record BookS2C(BlockPos pos, List<Page> pages) implements CustomPacketPayload {
        public static final Type<BookS2C> ID = named("fishing_book_open");
        public static final StreamCodec<RegistryFriendlyByteBuf, BookS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, BookS2C::pos, Page.CODEC.apply(ByteBufCodecs.list(256)), BookS2C::pages, BookS2C::new);

        @Override
        public Type<BookS2C> type() {
            return ID;
        }
    }

    /** 팔았다: 마릿수와 받은 칩. */
    public record SoldS2C(int count, long value) implements CustomPacketPayload {
        public static final Type<SoldS2C> ID = named("fishing_sold");
        public static final StreamCodec<ByteBuf, SoldS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SoldS2C::count, ByteBufCodecs.VAR_LONG, SoldS2C::value, SoldS2C::new);

        @Override
        public Type<SoldS2C> type() {
            return ID;
        }
    }
}
