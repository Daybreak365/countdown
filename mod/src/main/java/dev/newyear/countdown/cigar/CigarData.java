package dev.newyear.countdown.cigar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 시가 한 개비의 상태. seed 는 생김새이자 번호다 (0 = 아직 아무도 들지 않음).
 * burnt = 발에서 탄 길이(mm), ash = 그 가운데 아직 붙어 있는 재. 불이 붙었는지는 적지 않는다: 손을 떠난 시가는 꺼진 시가다.
 */
public record CigarData(int vitola, long seed, float burnt, float ash, boolean cut, boolean bare) {
    public static final CigarData FRESH = new CigarData(0, 0, 0, 0, false, false);
    public static final Codec<CigarData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("vitola", 0).forGetter(CigarData::vitola), Codec.LONG.optionalFieldOf("seed", 0L).forGetter(CigarData::seed),
            Codec.FLOAT.optionalFieldOf("burnt", 0f).forGetter(CigarData::burnt), Codec.FLOAT.optionalFieldOf("ash", 0f).forGetter(CigarData::ash),
            Codec.BOOL.optionalFieldOf("cut", false).forGetter(CigarData::cut), Codec.BOOL.optionalFieldOf("bare", false).forGetter(CigarData::bare)).apply(i, CigarData::new));
    public static final StreamCodec<ByteBuf, CigarData> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, CigarData::vitola, ByteBufCodecs.LONG, CigarData::seed,
            ByteBufCodecs.FLOAT, CigarData::burnt, ByteBufCodecs.FLOAT, CigarData::ash, ByteBufCodecs.BOOL, CigarData::cut, ByteBufCodecs.BOOL, CigarData::bare, CigarData::new);
    public static final Codec<List<CigarData>> LIST = CODEC.listOf();
    public static final StreamCodec<ByteBuf, List<CigarData>> LIST_STREAM = STREAM.apply(ByteBufCodecs.list(64));

    public Vitola v() {
        return Vitola.of(vitola);
    }

    /** 탈 수 있는 만큼 다 탔는지. */
    public boolean spent() {
        return burnt >= v().length - v().stub();
    }

    /** 타고 있는 자리 (머리에서 mm). */
    public float front() {
        return v().length - burnt;
    }

    public CigarData seed(long s) {
        return new CigarData(vitola, s, burnt, ash, cut, bare);
    }

    public CigarData burn(float b, float a) {
        return new CigarData(vitola, seed, b, a, cut, bare);
    }

    public CigarData withCut() {
        return new CigarData(vitola, seed, burnt, ash, true, bare);
    }

    public CigarData withoutBand() {
        return new CigarData(vitola, seed, burnt, ash, cut, true);
    }
}
