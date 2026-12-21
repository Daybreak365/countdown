package dev.newyear.countdown.ai.extension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NativeExtensionsTest {
    @Test
    void codeRootFindsTheJarOrDirectoryOfAManifest(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("with space").resolve("jspecify-1.0.0.jar");
        URL inJar = new URI("jar:" + jar.toUri() + "!/META-INF/MANIFEST.MF").toURL();
        assertEquals(jar, NativeExtensions.codeRoot(inJar));
        Path classes = dir.resolve("classes");
        assertEquals(classes, NativeExtensions.codeRoot(classes.resolve("META-INF/MANIFEST.MF").toUri().toURL()));
        assertNull(NativeExtensions.codeRoot(new URI("jar:https://example.com/x.jar!/META-INF/MANIFEST.MF").toURL()));
    }

    @Test
    void compileErrorsKeepTheCauseInsteadOfTheWholeEchoedSourceLine() {
        String source = "package wishai.generated; import java.util.*; public class EclipsePose {" + "x".repeat(1500)
                + " String read(net.minecraft.server.level.ServerPlayer p){return p.getTags().toString();}" + "y".repeat(800) + "}";
        int column = source.indexOf("getTags");
        String output = "D:\\ext\\EclipsePose.java:1: error: cannot find symbol\n" + source + "\n" + " ".repeat(column) + "^\n"
                + "  symbol:   method getTags()\n  location: variable p of type ServerPlayer\n1 error\n";
        String compact = NativeExtensions.compactJavac(output);
        assertTrue(compact.length() < 400, compact);
        assertTrue(compact.contains("symbol:   method getTags()"), compact);
        assertTrue(compact.contains("p.getTags().toString()"), compact);
        String[] lines = compact.split("\n");
        assertEquals(lines[1].indexOf("getTags"), lines[2].indexOf('^'), compact);
    }

    @Test
    void clientCodeAndMixinsAreRejectedBeforeCompiling() {
        com.google.gson.JsonObject none = new com.google.gson.JsonObject();
        String server = "package wishai.generated; import net.minecraft.server.level.ServerPlayer; public final class A {}";
        assertNull(NativeExtensions.unavailableApi(server, none));
        assertNotNull(NativeExtensions.unavailableApi("import net.minecraft.client.model.geom.ModelPart;" + server, none));
        assertNotNull(NativeExtensions.unavailableApi("import org.spongepowered.asm.mixin.*;" + server, none));
        com.google.gson.JsonObject mixins = new com.google.gson.JsonObject();
        mixins.addProperty("pose.mixins.json", "{}");
        assertNotNull(NativeExtensions.unavailableApi(server, mixins));
    }
}
