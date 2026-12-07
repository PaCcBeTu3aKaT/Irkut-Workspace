package org.irkut.idea.diagnostics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

final class IrkutTemporaryFiles {
    private static final Logger LOG = Logger.getLogger(IrkutTemporaryFiles.class.getName());
    private static final long[] RETRY_DELAYS_MILLIS = {40, 80, 160, 320, 400};

    private IrkutTemporaryFiles() {}

    @FunctionalInterface
    interface Deleter {
        void delete(Path path) throws IOException;
    }

    static void deleteWithRetry(Path path, Deleter deleter) throws IOException {
        for (int attempt = 0; ; attempt++) {
            try {
                deleter.delete(path);
                return;
            } catch (IOException failure) {
                if (attempt == RETRY_DELAYS_MILLIS.length || Thread.currentThread().isInterrupted()) {
                    throw failure;
                }
                try {
                    Thread.sleep(RETRY_DELAYS_MILLIS[attempt]);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    failure.addSuppressed(interrupted);
                    throw failure;
                }
            }
        }
    }

    static void cleanup(Path directory, List<Path> files) {
        cleanup(directory, files, Files::deleteIfExists);
    }

    static void cleanup(Path directory, List<Path> files, Deleter deleter) {
        List<Path> targets = new ArrayList<>(files);
        targets.add(directory);
        List<Path> failed = new ArrayList<>();
        IOException failures = new IOException("Could not clean compiler diagnostics directory: " + directory);
        for (Path path : targets) {
            try {
                deleteWithRetry(path, deleter);
            } catch (IOException failure) {
                failed.add(path);
                failures.addSuppressed(failure);
            }
        }
        if (failed.isEmpty()) return;
        try {
            directory.toFile().deleteOnExit();
            for (Path path : failed) {
                if (!path.equals(directory)) path.toFile().deleteOnExit();
            }
        } catch (RuntimeException failure) {
            failures.addSuppressed(failure);
        }
        LOG.log(Level.WARNING, failures.getMessage(), failures);
    }
}
