package org.irkut.idea;

import org.irkut.idea.sdk.IrkutJavaExecutable;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

public final class IrkutCompilerTestEnvironment {
    private IrkutCompilerTestEnvironment() {}

    public static Path compilerJar() {
        String configured = System.getProperty("irkut.compiler.test.jar");
        assumeTrue("Set -PcompilerTestJar to enable real compiler integration tests", configured != null && !configured.isBlank());
        Path jar = Path.of(configured).toAbsolutePath().normalize();
        assertTrue("Compiler JAR not found: " + jar, Files.isRegularFile(jar));
        return jar;
    }

    public static Path javaFor(Path jar) {
        String configured = System.getProperty("irkut.compiler.test.java.home", "");
        int required = IrkutJavaExecutable.requiredVersion(jar);
        Path java = IrkutJavaExecutable.find(configured, required, null);
        if (java == null) {
            throw new IllegalArgumentException("Compiler integration requires JDK " + required
                    + "+. Set -PcompilerTestJavaHome=<JDK directory>. "
                    + (configured.isBlank() ? "Compatible JDK not found automatically." : "Invalid configured JDK: " + configured));
        }
        return java;
    }
}
