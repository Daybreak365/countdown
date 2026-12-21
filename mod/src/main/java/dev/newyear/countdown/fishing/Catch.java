package dev.newyear.countdown.fishing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** 낚은 것 하나: 종류 이름과 길이(mm). 물고기 아이템과 살림망이 이 값을 담는다. */
public record Catch(String id, int mm) {
    public static final Codec<Catch> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("kind").forGetter(Catch::id),
            Codec.INT.fieldOf("mm").forGetter(Catch::mm)).apply(i, Catch::new));
    public static final StreamCodec<ByteBuf, Catch> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(40), Catch::id, ByteBufCodecs.VAR_INT, Catch::mm, Catch::new);
    public static final Codec<List<Catch>> LIST_CODEC = CODEC.listOf();
    public static final StreamCodec<ByteBuf, List<Catch>> LIST_STREAM_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(256));

    public static Catch of(FishRules.Kind kind, int mm) {
        return new Catch(kind.id, mm);
    }

    /** 모르는 종류(지운 물고기)면 null. */
    public FishRules.Kind kind() {
        return FishRules.Kind.byId(id);
    }

    public long value() {
        FishRules.Kind k = kind();
        return k == null ? 1 : FishRules.value(k, mm);
    }

    public boolean trophy() {
        FishRules.Kind k = kind();
        return k != null && FishRules.trophy(k, mm);
    }

    /** 등급 색을 입힌 이름. 대물이면 앞에 ★. */
    public MutableComponent name() {
        FishRules.Kind k = kind();
        if (k == null) return Component.translatable("fish.newyearcountdown.unknown").withStyle(ChatFormatting.GRAY);
        return kindName(k);
    }

    public static MutableComponent kindName(FishRules.Kind k) {
        return Component.translatable("fish.newyearcountdown." + k.id).withColor(k.tier.color & 0xFFFFFF);
    }

    public Component length() {
        return Component.translatable("fishing.newyearcountdown.cm", FishRules.cm(mm));
    }
}
