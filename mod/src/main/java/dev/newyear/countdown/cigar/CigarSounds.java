package dev.newyear.countdown.cigar;

import dev.newyear.countdown.ModReg;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/** 시가 소리 (tools/sounds/cigar.py). */
public final class CigarSounds {
    private CigarSounds() {}

    private static final Map<String, SoundEvent> ALL = new HashMap<>();

    static void init() {
        for (String n : ("case_open case_close box_open box_close cigar_take cigar_roll cutter_open cut cap_drop lighter_open lighter_close lighter_strike lighter_ignite flame_loop torch_ignite "
                + "torch_loop torch_off burn_loop burn_idle inhale exhale exhale_short lip_part ash_tap ash_break ash_land ash_floor band_tear put_down ashtray_place stub_out extinguish_wet cloth_move").split(" ")) {
            var id = ModReg.id("cigar." + n);
            ALL.put(n, Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id)));
        }
    }

    public static SoundEvent get(String name) {
        return ALL.get(name);
    }
}
