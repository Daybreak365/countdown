package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.api.device.DeviceType;
import org.junit.jupiter.api.Test;

class GraphicsLevelTest {
    @Test
    void defaultsAreTheHighLevelSoNothingChangesForExistingPlayers() {
        assertEquals(GraphicsLevel.HIGH, GraphicsLevel.of(new ClientConfig()));
    }

    @Test
    void everyLevelIsRecognisedAndChangingOneThingMakesItCustom() {
        ClientConfig c = new ClientConfig();
        for (GraphicsLevel l : GraphicsLevel.values()) {
            l.put(c);
            assertEquals(l, GraphicsLevel.of(c));
            c.renderScale -= 5;
            assertNull(GraphicsLevel.of(c));
        }
    }

    @Test
    void levelsGetHeavierInOrder() {
        ClientConfig a = new ClientConfig(), b = new ClientConfig();
        for (int i = 1; i < GraphicsLevel.values().length; i++) {
            GraphicsLevel.values()[i - 1].put(a);
            GraphicsLevel.values()[i].put(b);
            assertTrue(a.renderScale <= b.renderScale && a.machineDetail <= b.machineDetail && a.machineDistance <= b.machineDistance
                    && a.decorDistance <= b.decorDistance && a.decorEffects <= b.decorEffects && a.fireworksQuality <= b.fireworksQuality);
        }
    }

    @Test
    void integratedGraphicsAreFoundByTypeOrName() {
        assertTrue(GraphicsLevel.weak(DeviceType.INTEGRATED, "Intel Intel(R) Arc(TM) 140V GPU (16GB)"));
        assertTrue(GraphicsLevel.weak(DeviceType.OTHER, "Intel Intel(R) Iris(R) Xe Graphics"));
        assertTrue(GraphicsLevel.weak(DeviceType.OTHER, "Intel Intel(R) Arc(TM) Graphics"));
        assertTrue(GraphicsLevel.weak(DeviceType.OTHER, "ATI Technologies Inc. AMD Radeon(TM) Graphics"));
        assertTrue(GraphicsLevel.weak(DeviceType.OTHER, "ATI Technologies Inc. AMD Radeon 780M Graphics"));
        assertFalse(GraphicsLevel.weak(DeviceType.OTHER, "Intel Intel(R) Arc(TM) A770 Graphics"));
        assertFalse(GraphicsLevel.weak(DeviceType.OTHER, "Intel Intel(R) Arc(TM) B580 Graphics"));
        assertFalse(GraphicsLevel.weak(DeviceType.OTHER, "NVIDIA Corporation NVIDIA GeForce RTX 3090 Ti/PCIe/SSE2"));
        assertFalse(GraphicsLevel.weak(DeviceType.OTHER, "ATI Technologies Inc. AMD Radeon RX 7800 XT"));
        assertFalse(GraphicsLevel.weak(DeviceType.INTEGRATED, "Apple Apple M2"));
    }

    @Test
    void bigFacesAreCountedFromTheFront() {
        float[] sizes = {4, 2, 2, 1, 0.5f};
        assertEquals(5, GeoBuffers.atLeast(sizes, 0));
        assertEquals(3, GeoBuffers.atLeast(sizes, 2));
        assertEquals(1, GeoBuffers.atLeast(sizes, 3));
        assertEquals(0, GeoBuffers.atLeast(sizes, 5));
        assertEquals(0, GeoBuffers.atLeast(new float[0], 1));
    }

    /** 시가가 생기기 전에 단계를 골라 둔 사람은 연기도 그 단계로 시작한다. */
    @Test
    void oldConfigsGetTheMatchingCigarQuality() {
        for (GraphicsLevel l : GraphicsLevel.values()) {
            ClientConfig c = new ClientConfig();
            l.put(c);
            int want = c.cigarQuality;
            c.cigarQuality = -1;
            assertEquals(want, GraphicsLevel.cigarFor(c));
            assertEquals(l, GraphicsLevel.of(c));
        }
    }
}
