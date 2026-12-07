package org.irkut.idea.workspace;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.vfs.VirtualFile;

import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class IrkutResourcePreviewCache implements Disposable {
    record Preview(IrkutResourcePreview.Result result, ImageIcon icon, ImageIcon thumbnail, String error) {}
    private record Key(String path, long modified, long length) {}
    private final Path project;
    private final Consumer<String> changed;
    private final LinkedHashMap<Key, Preview> cached = new LinkedHashMap<>(64, 0.75f, true);
    private final Set<Key> pending = new HashSet<>();
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 2, 15, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(48), task -> {
                var thread = new Thread(task, "Irkut resource preview");
                thread.setDaemon(true);
                return thread;
            });
    private volatile boolean disposed;

    IrkutResourcePreviewCache(Path project, Consumer<String> changed) {
        this.project = project;
        this.changed = changed;
        executor.allowCoreThreadTimeOut(true);
    }

    private static Key key(VirtualFile file) { return new Key(file.getPath(), file.getModificationStamp(), file.getLength()); }

    Preview get(VirtualFile file, boolean request) {
        if (disposed || project == null || file == null || !file.isValid() || file.isDirectory() || !file.isInLocalFileSystem()) return null;
        Key key = key(file);
        Preview found = cached.get(key);
        if (found != null || !request || !pending.add(key)) return found;
        try {
            executor.execute(() -> {
                Preview preview;
                try {
                    var result = IrkutResourcePreview.read(project, Path.of(key.path()));
                    preview = new Preview(result, result.image() == null ? null : new ImageIcon(result.image()),
                            result.thumbnail() == null ? null : new ImageIcon(result.thumbnail()), null);
                } catch (Exception error) {
                    preview = new Preview(null, null, null, error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
                }
                Preview completed = preview;
                SwingUtilities.invokeLater(() -> {
                    if (disposed) return;
                    pending.remove(key);
                    cached.put(key, completed);
                    while (cached.size() > 96) cached.remove(cached.keySet().iterator().next());
                    changed.accept(key.path());
                });
            });
        } catch (RejectedExecutionException error) { pending.remove(key); }
        return null;
    }

    @Override public void dispose() {
        disposed = true;
        executor.shutdownNow();
        cached.clear();
        pending.clear();
    }
}
