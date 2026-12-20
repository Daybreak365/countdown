package dev.newyear.countdown.client.fireworks;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FireworksVolumeTest {
    @Test
    void songFollowsMusicSliderAndOtherFireworksSoundsFollowSoundSlider() {
        assertEquals("music", FireworksVolume.kind("newyearcountdown", "fw_music"));
        assertEquals("sound", FireworksVolume.kind("newyearcountdown", "fw_burst_near"));
        assertEquals("sound", FireworksVolume.kind("newyearcountdown", "fw_sparkler_loop"));
    }

    @Test
    void otherSoundsKeepTheirVanillaCategory() {
        assertEquals("", FireworksVolume.kind("newyearcountdown", "clock_tick"));
        assertEquals("", FireworksVolume.kind("minecraft", "fw_burst_near"));
        assertEquals("", FireworksVolume.kind("minecraft", "entity.firework_rocket.blast"));
    }
}
