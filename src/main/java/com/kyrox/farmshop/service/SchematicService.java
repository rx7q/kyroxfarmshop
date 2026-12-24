package com.kyrox.farmshop.service;

import com.kyrox.farmshop.model.BlockPlacement;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;

/** Optional WorldEdit/FAWE schematic reader. It has no hard runtime link to either plugin. */
public final class SchematicService {
    private static final int MAX_NBT_BYTE_ARRAY = 16_000_000;
    private static final int MAX_NBT_NUMBER_ARRAY = 2_000_000;
    private final JavaPlugin plugin;

    public SchematicService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public List<BlockPlacement> read(File file) throws IOException {
        try {
            return readReflectively(file);
        } catch (ClassNotFoundException exception) {
            try {
                return readSpongeV2(file);
            } catch (IOException fallbackException) {
                fallbackException.addSuppressed(exception);
                throw fallbackException;
            }
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof IOException ioException) throw ioException;
            if (cause instanceof RuntimeException runtimeException) throw runtimeException;
            throw new IOException("WorldEdit could not read " + file.getName(), cause);
        } catch (ReflectiveOperationException exception) {
            throw new IOException("Could not call the WorldEdit schematic API", exception);
        } catch (Exception exception) {
            throw new IOException("Could not read schematic " + file.getName(), exception);
        }
    }

    /**
     * The bundled files are Sponge v2. Reading that small, stable format
     * directly keeps the farms available on a plain Paper server; WorldEdit
     * remains an optional richer reader for other supported formats.
     */
    private List<BlockPlacement> readSpongeV2(File file) throws IOException {
        try (DataInputStream input = new DataInputStream(new GZIPInputStream(new FileInputStream(file)))) {
            if (input.readUnsignedByte() != 10 || !input.readUTF().isEmpty()) {
                throw new IOException("Schematic root is not a named compound");
            }
            Map<String, Object> root = compound(input);
            if (!Integer.valueOf(2).equals(root.get("Version"))) {
                throw new IOException("Only Sponge v2 fallback schematics are supported");
            }
            int width = positiveDimension(root.get("Width"));
            int height = positiveDimension(root.get("Height"));
            int length = positiveDimension(root.get("Length"));
            Object rawPalette = root.get("Palette");
            if (!(rawPalette instanceof Map<?, ?> paletteMap)) throw new IOException("Missing schematic palette");
            Map<Integer, String> palette = new HashMap<>();
            for (Map.Entry<?, ?> entry : paletteMap.entrySet()) {
                if (!(entry.getKey() instanceof String state) || !(entry.getValue() instanceof Number id)) {
                    throw new IOException("Malformed schematic palette");
                }
                palette.put(id.intValue(), normalizeState(state));
            }
            if (palette.values().stream().noneMatch(state -> state.startsWith("minecraft:air"))) {
                throw new IOException("Schematic palette has no air state");
            }
            Object rawData = root.get("BlockData");
            if (!(rawData instanceof byte[] blockData)) throw new IOException("Missing schematic block data");
            int volume = Math.multiplyExact(Math.multiplyExact(width, height), length);
            int maximumVolume = Math.max(1,
                    plugin.getConfig().getInt("limits.max-template-blocks", 100_000));
            if (volume > maximumVolume) {
                throw new IOException("Schematic volume exceeds the configured limit: " + maximumVolume);
            }
            List<BlockPlacement> placements = new ArrayList<>();
            int offset = 0;
            for (int index = 0; index < volume; index++) {
                int value = 0;
                int shift = 0;
                while (true) {
                    if (offset >= blockData.length || shift > 28) throw new IOException("Malformed schematic VarInt data");
                    int current = blockData[offset++] & 0xFF;
                    value |= (current & 0x7F) << shift;
                    if ((current & 0x80) == 0) break;
                    shift += 7;
                }
                String state = palette.get(value);
                if (state == null) throw new IOException("Palette index out of range: " + value);
                BlockData data;
                try {
                    data = Bukkit.createBlockData(state);
                } catch (IllegalArgumentException exception) {
                    // Cross-version fallback for renamed materials between 1.20 and 1.21 (e.g. grass vs short_grass)
                    String fallback = state.contains("short_grass")
                            ? state.replace("short_grass", "grass")
                            : state.replace("grass", "short_grass");
                    try {
                        data = Bukkit.createBlockData(fallback);
                    } catch (IllegalArgumentException ex2) {
                        throw new IOException("Invalid Bukkit block state: " + state, exception);
                    }
                }
                if (data.getMaterial().isAir()) continue;
                int x = index % width;
                int z = (index / width) % length;
                int y = index / (width * length);
                placements.add(new BlockPlacement(x, y, z, data));
            }
            if (offset != blockData.length) throw new IOException("Extra bytes in schematic block data");
            placements.sort(Comparator.comparingInt(BlockPlacement::y)
                    .thenComparingInt(BlockPlacement::z)
                    .thenComparingInt(BlockPlacement::x));
            plugin.getLogger().info("Loaded " + placements.size() + " blocks from " + file.getName()
                    + " using the built-in Sponge v2 reader");
            return List.copyOf(placements);
        } catch (ArithmeticException exception) {
            throw new IOException("Schematic dimensions are too large", exception);
        }
    }

    private String normalizeState(String state) {
        boolean hasShortGrass = Material.matchMaterial("SHORT_GRASS") != null;
        if (hasShortGrass) {
            if (state.startsWith("minecraft:grass[") || state.equals("minecraft:grass")) {
                return state.replaceFirst("minecraft:grass(?=\\[|$)", "minecraft:short_grass");
            }
        } else {
            if (state.startsWith("minecraft:short_grass[") || state.equals("minecraft:short_grass")) {
                return state.replaceFirst("minecraft:short_grass(?=\\[|$)", "minecraft:grass");
            }
        }
        return state;
    }

    private int positiveDimension(Object value) throws IOException {
        if (!(value instanceof Number number) || number.intValue() < 1 || number.intValue() > 32767) {
            throw new IOException("Invalid schematic dimension");
        }
        return number.intValue();
    }

    private Map<String, Object> compound(DataInputStream input) throws IOException {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        while (true) {
            int type = input.readUnsignedByte();
            if (type == 0) return result;
            result.put(input.readUTF(), payload(input, type));
        }
    }

    private Object payload(DataInputStream input, int type) throws IOException {
        return switch (type) {
            case 1 -> input.readByte();
            case 2 -> (int) input.readShort();
            case 3 -> input.readInt();
            case 4 -> input.readLong();
            case 5 -> input.readFloat();
            case 6 -> input.readDouble();
            case 7 -> byteArray(input);
            case 8 -> input.readUTF();
            case 9 -> list(input);
            case 10 -> compound(input);
            case 11 -> intArray(input);
            case 12 -> longArray(input);
            default -> throw new IOException("Unsupported Sponge v2 NBT tag: " + type);
        };
    }

    private List<Object> list(DataInputStream input) throws IOException {
        int type = input.readUnsignedByte();
        int length = input.readInt();
        if (length < 0 || length > 1_000_000) throw new IOException("Invalid NBT list length");
        List<Object> result = new ArrayList<>(length);
        for (int index = 0; index < length; index++) result.add(payload(input, type));
        return result;
    }

    private byte[] byteArray(DataInputStream input) throws IOException {
        int length = boundedLength(input.readInt(), MAX_NBT_BYTE_ARRAY, "byte array");
        byte[] result = new byte[length];
        input.readFully(result);
        return result;
    }

    private int[] intArray(DataInputStream input) throws IOException {
        int length = boundedLength(input.readInt(), MAX_NBT_NUMBER_ARRAY, "int array");
        int[] result = new int[length];
        for (int index = 0; index < length; index++) result[index] = input.readInt();
        return result;
    }

    private long[] longArray(DataInputStream input) throws IOException {
        int length = boundedLength(input.readInt(), MAX_NBT_NUMBER_ARRAY, "long array");
        long[] result = new long[length];
        for (int index = 0; index < length; index++) result[index] = input.readLong();
        return result;
    }

    private int boundedLength(int length, int maximum, String label) throws IOException {
        if (length < 0 || length > maximum) throw new IOException("Invalid NBT " + label + " length");
        return length;
    }

    private List<BlockPlacement> readReflectively(File file) throws Exception {
        Class<?> formatsClass = Class.forName("com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats");
        Object format = formatsClass.getMethod("findByFile", File.class).invoke(null, file);
        if (format == null) {
            // WorldEdit's content probe does not identify every gzip-wrapped
            // v2 .schem on every build, so use the explicit bundled format.
            format = formatsClass.getMethod("findByAlias", String.class).invoke(null, "sponge.2");
        }
        if (format == null) {
            throw new IOException("No WorldEdit format was found for " + file.getName());
        }

        try (InputStream input = new FileInputStream(file)) {
            Method getReader = format.getClass().getMethod("getReader", InputStream.class);
            Object readerObject = getReader.invoke(format, input);
            if (!(readerObject instanceof AutoCloseable reader)) {
                throw new IOException("WorldEdit returned a non-closeable schematic reader");
            }
            try (reader) {
                Object clipboard = reader.getClass().getMethod("read").invoke(reader);
                Class<?> vectorClass = Class.forName("com.sk89q.worldedit.math.BlockVector3");
                Object min = clipboard.getClass().getMethod("getMinimumPoint").invoke(clipboard);
                Object max = clipboard.getClass().getMethod("getMaximumPoint").invoke(clipboard);
                int minX = coordinate(min, "x");
                int minY = coordinate(min, "y");
                int minZ = coordinate(min, "z");
                int maxX = coordinate(max, "x");
                int maxY = coordinate(max, "y");
                int maxZ = coordinate(max, "z");
                Method vectorAt = vectorClass.getMethod("at", int.class, int.class, int.class);
                Method getBlock = clipboard.getClass().getMethod("getBlock", vectorClass);

                List<BlockPlacement> placements = new ArrayList<>();
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        for (int x = minX; x <= maxX; x++) {
                            Object vector = vectorAt.invoke(null, x, y, z);
                            Object worldEditBlock = getBlock.invoke(clipboard, vector);
                            BlockData data = adaptBlock(worldEditBlock);
                            if (data.getMaterial().isAir()) continue;
                            placements.add(new BlockPlacement(x - minX, y - minY, z - minZ, data));
                        }
                    }
                }
                placements.sort(Comparator.comparingInt(BlockPlacement::y)
                        .thenComparingInt(BlockPlacement::z)
                        .thenComparingInt(BlockPlacement::x));
                plugin.getLogger().info("Loaded " + placements.size() + " blocks from " + file.getName());
                return List.copyOf(placements);
            }
        }
    }

    private int coordinate(Object vector, String methodName) throws ReflectiveOperationException {
        return ((Number) vector.getClass().getMethod(methodName).invoke(vector)).intValue();
    }

    private BlockData adaptBlock(Object worldEditBlock) throws ReflectiveOperationException {
        Class<?> adapterClass = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
        for (Method method : adapterClass.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) || !method.getName().equals("adapt")
                    || method.getParameterCount() != 1
                    || !method.getParameterTypes()[0].isAssignableFrom(worldEditBlock.getClass())) {
                continue;
            }
            Object adapted = method.invoke(null, worldEditBlock);
            if (adapted instanceof BlockData data) return data;
        }
        throw new NoSuchMethodException("No BukkitAdapter.adapt method accepts the WorldEdit block state");
    }
}
