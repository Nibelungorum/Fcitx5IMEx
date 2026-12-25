package cn.howxu.fcitx5imex.bootstrap.forge;

import net.minecraftforge.fml.loading.moddiscovery.AbstractJarFileModLocator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

public final class CommonModLocator extends AbstractJarFileModLocator {
    @Override public String name() { return "fcitx5imex"; }
    @Override public void initArguments(Map<String, ?> arguments) {}

    @Override public Stream<Path> scanCandidates() {
        // The service layer cannot supply classes referenced by transformed game code.
        try (var input = getClass().getResourceAsStream("/META-INF/jar-jar/Fcitx5IMEx-Common.jar")) {
            if (input == null) throw new IOException("Missing Fcitx5IMEx-Common.jar");
            Path dir = Files.createTempDirectory("fcitx5imex-");
            Path jar = dir.resolve("Fcitx5IMEx-Common.jar");
            dir.toFile().deleteOnExit();
            jar.toFile().deleteOnExit();
            Files.copy(input, jar);
            return Stream.of(jar);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
