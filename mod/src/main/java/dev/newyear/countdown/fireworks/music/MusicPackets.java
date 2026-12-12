package dev.newyear.countdown.fireworks.music;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 불꽃 음악 패킷. 서버가 곡(OGG Vorbis)을 32 KB 조각으로 나눠 마인크래프트 연결로 보낸다.
 * 클라이언트는 sha1 로 캐시해 두므로 같은 곡은 다시 받지 않는다.
 */
public final class MusicPackets {
    private MusicPackets() {}

    public static final int CHUNK = 32 * 1024;
    /** 곡 파일 최대 크기 (12분 · 약 160 kbps 넉넉히). */
    public static final int MAX_SIZE = 32 * 1024 * 1024;

    /** 쇼 showId 에 붙은 음악. showId = 0 이면 쇼 전에 미리 받아 두라는 뜻. start = 곡 0초가 오는 쇼 시각(초). */
    public record MusicS2C(int showId, String hash, int size, String title, double start, double duration) implements CustomPacketPayload {
        public static final Type<MusicS2C> ID = new Type<>(ModReg.id("fireworks_music"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MusicS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, MusicS2C::showId,
                ByteBufCodecs.stringUtf8(64), MusicS2C::hash,
                ByteBufCodecs.VAR_INT, MusicS2C::size,
                ByteBufCodecs.stringUtf8(512), MusicS2C::title,
                ByteBufCodecs.DOUBLE, MusicS2C::start,
                ByteBufCodecs.DOUBLE, MusicS2C::duration,
                MusicS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 곡 파일 조각. */
    public record ChunkS2C(String hash, int offset, byte[] data) implements CustomPacketPayload {
        public static final Type<ChunkS2C> ID = new Type<>(ModReg.id("fireworks_music_chunk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChunkS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), ChunkS2C::hash,
                ByteBufCodecs.VAR_INT, ChunkS2C::offset,
                ByteBufCodecs.byteArray(CHUNK), ChunkS2C::data,
                ChunkS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 이 곡을 from 바이트부터 보내 달라. */
    public record WantC2S(String hash, int from) implements CustomPacketPayload {
        public static final Type<WantC2S> ID = new Type<>(ModReg.id("fireworks_music_want"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WantC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), WantC2S::hash,
                ByteBufCodecs.VAR_INT, WantC2S::from,
                WantC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 이 곡을 틀 준비가 됐다 (받아서 풀어 두었다). */
    public record ReadyC2S(String hash) implements CustomPacketPayload {
        public static final Type<ReadyC2S> ID = new Type<>(ModReg.id("fireworks_music_ready"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ReadyC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), ReadyC2S::hash,
                ReadyC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(MusicS2C.ID, MusicS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ChunkS2C.ID, ChunkS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(WantC2S.ID, WantC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ReadyC2S.ID, ReadyC2S.CODEC);
    }
}
