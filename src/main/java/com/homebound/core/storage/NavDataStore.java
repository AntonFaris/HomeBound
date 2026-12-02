package com.homebound.core.storage;

import com.homebound.core.model.NavData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Loads and saves one nav_data.json (FR-11, NFR-03).
 * <ul>
 *   <li>Writes go to a temp file that is atomically moved into place, and the previous
 *       version is kept as {@code .bak}, so a crash mid-write never loses data.</li>
 *   <li>JSON is built on the calling thread; disk IO runs on one background thread,
 *       so saves happen in order and never stall the game.</li>
 *   <li>A corrupt file is renamed to {@code .corrupt-<time>} and the backup is used instead.</li>
 * </ul>
 */
public final class NavDataStore implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("HomeBound/Storage");

    private final Path file;
    private final Path tmpFile;
    private final Path backupFile;
    private final ExecutorService io;
    private volatile boolean warnedWriteFailure;

    public NavDataStore(Path file) {
        this.file = file.toAbsolutePath().normalize();
        this.tmpFile = sibling(".tmp");
        this.backupFile = sibling(".bak");
        this.io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "HomeBound-IO");
            t.setDaemon(true);
            return t;
        });
    }

    public Path file() {
        return file;
    }

    /** Loads the data, falling back to the backup and then to empty data. Never throws. */
    public NavData load() {
        if (Files.exists(file)) {
            try {
                return read(file);
            } catch (Exception e) {
                Path quarantined = sibling(".corrupt-" + System.currentTimeMillis());
                LOGGER.warn("{} is unreadable ({}); moving it to {} and trying the backup",
                        file, e, quarantined.getFileName());
                try {
                    Files.move(file, quarantined, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException moveError) {
                    LOGGER.warn("Could not quarantine corrupt file", moveError);
                }
            }
        }
        if (Files.exists(backupFile)) {
            try {
                NavData data = read(backupFile);
                LOGGER.info("Restored HomeBound data from {}", backupFile.getFileName());
                return data;
            } catch (Exception e) {
                LOGGER.warn("Backup {} is also unreadable ({}); starting fresh", backupFile, e.toString());
            }
        }
        return new NavData();
    }

    /** Snapshots the data now and writes it in the background. Call from the thread that owns {@code data}. */
    public void saveAsync(NavData data) {
        String json = NavDataCodec.toJson(data);
        try {
            io.execute(() -> write(json));
        } catch (RuntimeException rejected) {
            // Executor already shut down (a late save during logout): write inline instead.
            write(json);
        }
    }

    /** Writes the data and waits for it (and any earlier queued saves) to reach the disk. */
    public void saveSync(NavData data) {
        String json = NavDataCodec.toJson(data);
        try {
            io.submit(() -> write(json)).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            write(json);
        } catch (Exception e) {
            write(json);
        }
    }

    /** Waits for queued saves and stops the IO thread. */
    @Override
    public void close() {
        io.shutdown();
        try {
            if (!io.awaitTermination(10, TimeUnit.SECONDS)) {
                LOGGER.warn("Timed out waiting for HomeBound saves to finish");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Reads one file. If some entries had to be skipped, a copy of the original is kept as
     * {@code .corrupt-<time>} so the skipped data can still be recovered by hand.
     */
    private NavData read(Path path) throws IOException {
        List<String> skipped = new ArrayList<>();
        NavData data = NavDataCodec.fromJson(Files.readString(path, StandardCharsets.UTF_8), skipped::add);
        if (!skipped.isEmpty()) {
            Path copy = sibling(".corrupt-" + System.currentTimeMillis());
            LOGGER.warn("Skipped {} broken entr{} in {}: {}. Original kept as {}",
                    skipped.size(), skipped.size() == 1 ? "y" : "ies", path.getFileName(), skipped, copy.getFileName());
            try {
                Files.copy(path, copy, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOGGER.warn("Could not keep a copy of {}", path.getFileName(), e);
            }
        }
        return data;
    }

    private synchronized void write(String json) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(tmpFile, json, StandardCharsets.UTF_8);
            if (Files.exists(file)) {
                Files.copy(file, backupFile, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(tmpFile, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmpFile, file, StandardCopyOption.REPLACE_EXISTING);
            }
            warnedWriteFailure = false;
        } catch (IOException e) {
            if (!warnedWriteFailure) {
                warnedWriteFailure = true;
                LOGGER.error("Could not save HomeBound data to {}; keeping it in memory and retrying on the next change",
                        file, e);
            }
        }
    }

    private Path sibling(String suffix) {
        return file.resolveSibling(file.getFileName() + suffix);
    }
}
