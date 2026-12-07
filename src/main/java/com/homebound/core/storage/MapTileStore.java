package com.homebound.core.storage;

import com.homebound.core.map.MapTiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Saves the painted map next to nav_data.json as {@code map.dat} (gzipped binary, it gets big).
 * Same safety as {@link NavDataStore}: temp file + atomic move, previous version kept as {@code .bak}.
 * Losing this file only costs the map pictures; pins and the trail live in nav_data.json.
 */
public final class MapTileStore implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("HomeBound/Storage");
    private static final int MAGIC = 0x48424D50; // "HBMP"
    private static final int VERSION = 1;

    private final Path file;
    private final Path tmpFile;
    private final Path backupFile;
    private final ExecutorService io;

    public MapTileStore(Path file) {
        this.file = file.toAbsolutePath().normalize();
        this.tmpFile = this.file.resolveSibling(this.file.getFileName() + ".tmp");
        this.backupFile = this.file.resolveSibling(this.file.getFileName() + ".bak");
        this.io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "HomeBound-MapIO");
            t.setDaemon(true);
            return t;
        });
    }

    public Path file() {
        return file;
    }

    /** Never throws: a broken file falls back to the backup, then to an empty map. */
    public MapTiles load() {
        for (Path path : new Path[]{file, backupFile}) {
            if (!Files.exists(path)) {
                continue;
            }
            try (InputStream in = Files.newInputStream(path)) {
                return read(in);
            } catch (Exception e) {
                LOGGER.warn("Map file {} is unreadable ({}), skipping it", path.getFileName(), e.toString());
            }
        }
        return new MapTiles();
    }

    /** Copies the tiles now (call on the game thread) and compresses + writes them in the background. */
    public void saveAsync(MapTiles tiles) {
        byte[] raw = encode(tiles);
        tiles.markSaved();
        try {
            io.execute(() -> write(raw));
        } catch (RuntimeException rejected) {
            write(raw);
        }
    }

    public void saveSync(MapTiles tiles) {
        byte[] raw = encode(tiles);
        tiles.markSaved();
        try {
            io.submit(() -> write(raw)).get(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            write(raw);
        }
    }

    @Override
    public void close() {
        io.shutdown();
        try {
            io.awaitTermination(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static byte[] encode(MapTiles tiles) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(tiles.dimensions().size());
            for (String dim : tiles.dimensions()) {
                Map<Long, MapTiles.Tile> chunks = tiles.in(dim);
                out.writeUTF(dim);
                out.writeInt(chunks.size());
                for (Map.Entry<Long, MapTiles.Tile> e : chunks.entrySet()) {
                    out.writeLong(e.getKey());
                    out.write(e.getValue().colors());
                    for (short h : e.getValue().heights()) {
                        out.writeShort(h);
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e); // can't happen with a byte array
        }
        return bytes.toByteArray();
    }

    static MapTiles read(InputStream raw) throws IOException {
        MapTiles tiles = new MapTiles();
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
            if (in.readInt() != MAGIC) {
                throw new IOException("not a HomeBound map file");
            }
            int version = in.readInt();
            if (version != VERSION) {
                throw new IOException("map file version " + version + " is not supported");
            }
            int dims = in.readInt();
            for (int d = 0; d < dims; d++) {
                String dim = in.readUTF();
                int count = in.readInt();
                if (count < 0) {
                    throw new IOException("bad chunk count");
                }
                for (int i = 0; i < count; i++) {
                    long key = in.readLong();
                    MapTiles.Tile tile = MapTiles.Tile.blank();
                    in.readFully(tile.colors());
                    for (int c = 0; c < 256; c++) {
                        tile.heights()[c] = in.readShort();
                    }
                    tiles.put(dim, key, tile);
                }
            }
        } catch (EOFException e) {
            throw new IOException("map file is cut short", e);
        }
        tiles.markSaved();
        return tiles;
    }

    private synchronized void write(byte[] raw) {
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(tmpFile))) {
                out.write(raw);
            }
            if (Files.exists(file)) {
                Files.copy(file, backupFile, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(tmpFile, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicNotSupported) {
                Files.move(tmpFile, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("Couldn't save the map to {}: {}", file, e.toString());
        }
    }
}
