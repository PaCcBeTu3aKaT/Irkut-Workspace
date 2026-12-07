package org.irkut.idea.diagnostics;

import org.junit.Test;

import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public final class IrkutTemporaryFilesTest {
    @Test
    public void retriesTransientSharingViolation() throws Exception {
        Path file = Files.createTempFile("irkut-retry-", ".json");
        AtomicInteger attempts = new AtomicInteger();
        try {
            IrkutTemporaryFiles.deleteWithRetry(file, path -> {
                if (attempts.incrementAndGet() <= 2) throw new FileSystemException(path.toString(), null, "sharing violation");
                Files.deleteIfExists(path);
            });
            assertEquals(3, attempts.get());
            assertFalse(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void cleanupContinuesAfterPersistentFailure() throws Exception {
        Path root = Files.createTempDirectory("irkut-cleanup-");
        Path locked = Files.createFile(root.resolve("diagnostics.json"));
        Path source = Files.createFile(root.resolve("source.irk"));
        Path errors = Files.createFile(root.resolve("compiler.err"));
        AtomicInteger attempts = new AtomicInteger();
        try {
            IrkutTemporaryFiles.cleanup(root, List.of(source, locked, errors), path -> {
                if (path.equals(locked)) {
                    attempts.incrementAndGet();
                    throw new FileSystemException(path.toString(), null, "sharing violation");
                }
                Files.deleteIfExists(path);
            });
            assertEquals(6, attempts.get());
            assertTrue(Files.exists(locked));
            assertFalse(Files.exists(source));
            assertFalse(Files.exists(errors));
        } finally {
            Files.deleteIfExists(locked);
            Files.deleteIfExists(source);
            Files.deleteIfExists(errors);
            Files.deleteIfExists(root);
        }
    }

    @Test
    public void doesNotRetryWhenInterrupted() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        Thread.currentThread().interrupt();
        try {
            try {
                IrkutTemporaryFiles.deleteWithRetry(Path.of("unused.json"), path -> {
                    attempts.incrementAndGet();
                    throw new FileSystemException(path.toString());
                });
                fail("Expected IOException");
            } catch (FileSystemException expected) {
                assertEquals(1, attempts.get());
                assertTrue(Thread.currentThread().isInterrupted());
            }
        } finally {
            Thread.interrupted();
        }
    }
}
