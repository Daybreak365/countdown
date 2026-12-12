package dev.newyear.countdown;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** 모드 사운드. 실제 오디오는 assets/newyearcountdown/sounds/*.ogg, 정의는 sounds.json. */
public final class ModSounds {
    public static final SoundEvent CLOCK_TICK = register("clock_tick");
    public static final SoundEvent CLOCK_TOCK = register("clock_tock");
    public static final SoundEvent BELL_STRIKE = register("bell_strike");
    public static final SoundEvent OMIKUJI_SHAKE = register("omikuji_shake");
    public static final SoundEvent OMIKUJI_SUZU = register("omikuji_suzu");
    public static final SoundEvent WISH_LAUNCH = register("wish_launch");
    public static final SoundEvent OMIKUJI_WHOOSH = register("omikuji_whoosh");
    public static final SoundEvent OMIKUJI_REVEAL = register("omikuji_reveal");
    public static final SoundEvent PHOTO_SHUTTER = register("photo_shutter");
    public static final SoundEvent PHOTO_BEEP = register("photo_beep");
    // 불꽃놀이 (tools/sounds/fireworks.py). 여러 녹음 중 하나를 무작위로 튼다.
    public static final SoundEvent FW_LIFT = register("fw_lift");
    public static final SoundEvent FW_WHISTLE = register("fw_whistle");
    public static final SoundEvent FW_BURST_NEAR = register("fw_burst_near");
    public static final SoundEvent FW_BURST_FAR = register("fw_burst_far");
    public static final SoundEvent FW_SALUTE = register("fw_salute");
    public static final SoundEvent FW_CRACKLE = register("fw_crackle");
    public static final SoundEvent FW_HISS = register("fw_hiss");
    public static final SoundEvent FW_COMET = register("fw_comet");
    // 스파클러: 불붙이기, 타는 소리(되풀이), 꺼짐
    public static final SoundEvent FW_SPARKLER_LIGHT = register("fw_sparkler_light");
    public static final SoundEvent FW_SPARKLER_LOOP = register("fw_sparkler_loop");
    public static final SoundEvent FW_SPARKLER_OUT = register("fw_sparkler_out");

    private ModSounds() {}

    private static SoundEvent register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    /** 클래스 로딩을 강제해 등록을 수행한다. */
    public static void init() {}
}
