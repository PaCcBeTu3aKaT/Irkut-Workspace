package org.irkut.idea.run;

import org.irkut.idea.IrkutCompilerTestEnvironment;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

public final class IrkutLaunchIntegrationTest {
    @Test
    public void runsAndBuildsWithRealCompiler() throws Exception {
        Path jar = IrkutCompilerTestEnvironment.compilerJar();
        Path java = IrkutCompilerTestEnvironment.javaFor(jar);
        Path temp = Files.createTempDirectory("irkut-real-launch-");
        try {
            Path source = temp.resolve("пример.irk");
            Files.writeString(source, "вывести(\"Привет, Иркут!\")\nвывести(40 + 2)\n", StandardCharsets.UTF_8);
            assertNotNull(java);
            String output = execute(IrkutLaunchPlan.create(IrkutLaunchPlan.Mode.RUN, source, jar, java, null));
            assertTrue(output, output.contains("Привет, Иркут!"));
            assertTrue(output, output.contains("42"));
            String build = execute(IrkutLaunchPlan.create(IrkutLaunchPlan.Mode.BUILD, source, jar, java, null));
            assertTrue(build, build.contains("Собран класс:"));
        } finally {
            try (var stream = Files.walk(temp)) {
                for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private String execute(IrkutLaunchPlan.Command command) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(command.arguments()).directory(command.directory().toFile());
        builder.redirectErrorStream(true);
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            builder.environment().put("LANG", "C.UTF-8");
            builder.environment().put("LC_ALL", "C.UTF-8");
        }
        Process process = builder.start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("Irkut compiler exceeded test timeout");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(output, 0, process.exitValue());
        return output;
    }
}
