package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GeoBuffersTest {
    private static final Identifier TEX = Identifier.withDefaultNamespace("textures/block/snow.png");

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<RenderType> drawn(GeoBuffers buffers) {
        List<RenderType> types = new ArrayList<>();
        buffers.flush((SubmitNodeCollector) Proxy.newProxyInstance(GeoBuffersTest.class.getClassLoader(), new Class<?>[]{SubmitNodeCollector.class}, (p, m, a) -> {
            if (m.getName().equals("submitCustomGeometry")) types.add((RenderType) a[1]);
            return null;
        }));
        return types;
    }

    private static void shape(BellModel.Painter p) {
        p.use(TEX, 0xFFFFFFFF);
        p.box(0, 0, 0, 1, 1, 1);
        p.setTranslucent(true);
        p.use(TEX, 0x80FFFFFF);
        p.box(0, 1, 0, 1, 2, 1);
        p.setTranslucent(false);
    }

    /** 룰렛 테이블의 고드름처럼 움직이지 않는 반투명 부분도 미리 만든 모양에 들어간다. */
    @Test
    void bakedShapeKeepsTranslucentParts() {
        GeoBuffers buffers = new GeoBuffers();
        buffers.mesh(GeoBuffers.Mesh.bake(GeoBuffersTest::shape), new PoseStack(), 0);
        assertEquals(List.of(RenderTypes.entityCutout(TEX), RenderTypes.entityTranslucent(TEX)), drawn(buffers));
    }

    /** 고정된 부분과 움직이는 부분을 나눠 그리면 빠지거나 두 번 그려지는 것이 없다. */
    @Test
    void stillAndMovingPassesCoverEverythingOnce() {
        List<RenderType> all = new ArrayList<>();
        for (BellModel.Pass pass : new BellModel.Pass[]{BellModel.Pass.STILL, BellModel.Pass.MOVING}) {
            GeoBuffers buffers = new GeoBuffers();
            BellModel.Painter p = new BellModel.Painter(buffers, new PoseStack(), 0, 0);
            p.pass = pass;
            shape(p);
            all.addAll(drawn(buffers));
        }
        assertEquals(List.of(RenderTypes.entityCutout(TEX), RenderTypes.entityTranslucent(TEX)), all);
    }
}
