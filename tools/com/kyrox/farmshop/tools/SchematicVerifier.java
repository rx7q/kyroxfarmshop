package com.kyrox.farmshop.tools;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** Offline structural verifier for Sponge v2 schematics used by the build. */
public final class SchematicVerifier {
    private static final int MAX_BYTE_ARRAY = 16_000_000;
    private static final int MAX_NUMBER_ARRAY = 2_000_000;

    private SchematicVerifier() { }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: SchematicVerifier <farm-directory>");
        File folder = new File(args[0]).getCanonicalFile();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".schem"));
        if (files == null || files.length == 0) throw new IOException("No schematic files found");
        java.util.Arrays.sort(files, java.util.Comparator.comparing(File::getName));
        int verified = 0;
        for (File file : files) {
            verify(file);
            verified++;
        }
        System.out.println("Verified " + verified + " Sponge v2 schematic files.");
    }

    private static void verify(File file) throws IOException {
        Map<String, Object> root;
        try (DataInputStream input = new DataInputStream(new GZIPInputStream(new FileInputStream(file)))) {
            if (input.readUnsignedByte() != 10 || !input.readUTF().isEmpty()) {
                throw new IOException("Root is not a named compound: " + file.getName());
            }
            root = compound(input);
        }
        require(root.get("Version") instanceof Integer version && version == 2, file, "Version");
        int width = integer(root, "Width", file);
        int height = integer(root, "Height", file);
        int length = integer(root, "Length", file);
        Object paletteObject = root.get("Palette");
        if (!(paletteObject instanceof Map<?, ?> palette) || !palette.containsKey("minecraft:air")) {
            throw new IOException("Missing Palette/minecraft:air: " + file.getName());
        }
        if (root.get("PaletteMax") instanceof Integer max && max != palette.size()) {
            throw new IOException("PaletteMax mismatch: " + file.getName());
        }
        Set<Integer> ids = new HashSet<>();
        java.util.HashMap<Integer, String> states = new java.util.HashMap<>();
        for (Map.Entry<?, ?> entry : palette.entrySet()) {
            Object value = entry.getValue();
            if (!(value instanceof Integer id) || !ids.add(id) || id < 0) {
                throw new IOException("Invalid palette ids: " + file.getName());
            }
            states.put(id, String.valueOf(entry.getKey()));
        }
        if (!(root.get("BlockData") instanceof byte[] blockData)) {
            throw new IOException("Missing BlockData: " + file.getName());
        }
        Counts counts = countVarInts(blockData, palette.size(), states);
        if (counts.values != width * height * length) {
            throw new IOException("BlockData count mismatch in " + file.getName() + ": " + counts.values);
        }
        int blockEntities = root.get("BlockEntities") instanceof List<?> list ? list.size() : 0;
        System.out.println(file.getName() + ": " + width + "x" + length + "x" + height
                + ", palette=" + palette.size() + ", cells=" + counts.values
                + ", nonAir=" + counts.nonAir + ", water=" + counts.water + ", lava=" + counts.lava
                + ", waterlogged=" + counts.waterlogged + ", aquatic=" + counts.aquatic
                + ", blockEntities=" + blockEntities);
    }

    private static Counts countVarInts(byte[] bytes, int paletteSize,
                                       Map<Integer, String> states) throws IOException {
        int count = 0;
        int nonAir = 0;
        int water = 0;
        int lava = 0;
        int waterlogged = 0;
        int aquatic = 0;
        int value = 0;
        int shift = 0;
        for (byte raw : bytes) {
            int current = raw & 0xFF;
            value |= (current & 0x7F) << shift;
            if ((current & 0x80) == 0) {
                if (value < 0 || value >= paletteSize) throw new IOException("Palette index out of range");
                String state = states.get(value);
                if (state == null) throw new IOException("Palette state is missing");
                if (!state.startsWith("minecraft:air")) nonAir++;
                if (state.startsWith("minecraft:water")) water++;
                if (state.startsWith("minecraft:lava")) lava++;
                if (state.contains("waterlogged=true")) waterlogged++;
                if (state.startsWith("minecraft:kelp") || state.startsWith("minecraft:seagrass")
                        || state.startsWith("minecraft:tall_seagrass")
                        || state.startsWith("minecraft:bubble_column")) aquatic++;
                count++;
                value = 0;
                shift = 0;
            } else {
                shift += 7;
                if (shift > 28) throw new IOException("Malformed VarInt");
            }
        }
        if (shift != 0) throw new IOException("Truncated VarInt");
        return new Counts(count, nonAir, water, lava, waterlogged, aquatic);
    }

    private static Map<String, Object> compound(DataInputStream input) throws IOException {
        java.util.LinkedHashMap<String, Object> result = new java.util.LinkedHashMap<>();
        while (true) {
            int type = input.readUnsignedByte();
            if (type == 0) return result;
            String name = input.readUTF();
            result.put(name, payload(input, type));
        }
    }

    private static Object payload(DataInputStream input, int type) throws IOException {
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
            default -> throw new IOException("Unsupported NBT tag type: " + type);
        };
    }

    private static List<Object> list(DataInputStream input) throws IOException {
        int type = input.readUnsignedByte();
        int length = input.readInt();
        if (length < 0 || length > 1_000_000) throw new IOException("Invalid NBT list length");
        java.util.ArrayList<Object> result = new java.util.ArrayList<>(length);
        for (int i = 0; i < length; i++) result.add(payload(input, type));
        return result;
    }

    private static byte[] byteArray(DataInputStream input) throws IOException {
        int length = boundedLength(input.readInt(), MAX_BYTE_ARRAY, "byte array");
        byte[] result = new byte[length];
        input.readFully(result);
        return result;
    }

    private static int[] intArray(DataInputStream input) throws IOException {
        int length = boundedLength(input.readInt(), MAX_NUMBER_ARRAY, "int array");
        int[] result = new int[length];
        for (int index = 0; index < length; index++) result[index] = input.readInt();
        return result;
    }

    private static long[] longArray(DataInputStream input) throws IOException {
        int length = boundedLength(input.readInt(), MAX_NUMBER_ARRAY, "long array");
        long[] result = new long[length];
        for (int index = 0; index < length; index++) result[index] = input.readLong();
        return result;
    }

    private static int boundedLength(int length, int maximum, String label) throws IOException {
        if (length < 0 || length > maximum) throw new IOException("Invalid NBT " + label + " length");
        return length;
    }

    private static int integer(Map<String, Object> root, String key, File file) throws IOException {
        Object value = root.get(key);
        if (!(value instanceof Integer integer) || integer < 1 || integer > 32767) {
            throw new IOException("Invalid " + key + ": " + file.getName());
        }
        return integer;
    }

    private static void require(boolean value, File file, String key) throws IOException {
        if (!value) throw new IOException("Missing or invalid " + key + ": " + file.getName());
    }

    private record Counts(int values, int nonAir, int water, int lava,
                          int waterlogged, int aquatic) { }
}
