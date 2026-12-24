package com.kyrox.farmshop.tools;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

/** Generates valid gzip-compressed Sponge schematic v2 files when absent. */
public final class SchematicGenerator {
    private static final int TAG_END = 0;
    private static final int TAG_SHORT = 2;
    private static final int TAG_INT = 3;
    private static final int TAG_BYTE_ARRAY = 7;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;
    private static final Pattern BLOCK = Pattern.compile(
            ".*\\{x:\\s*(\\d+),\\s*y:\\s*(\\d+),\\s*z:\\s*(\\d+),\\s*material:\\s*([A-Za-z0-9_]+)\\}.*");

    private SchematicGenerator() { }

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2) throw new IllegalArgumentException("Usage: SchematicGenerator <farm-directory> [--force]");
        boolean force = args.length == 2 && "--force".equals(args[1]);
        File folder = new File(args[0]).getCanonicalFile();
        File[] yamlFiles = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (yamlFiles == null) return;
        for (File yaml : yamlFiles) generate(folder, yaml, force);
    }

    private static void generate(File folder, File yaml, boolean force) throws IOException {
        List<String> lines = readLines(yaml);
        String schematicName = value(lines, "schematic", yaml.getName().replace(".yml", ".schem"));
        File output = new File(folder, schematicName).getCanonicalFile();
        if (!output.toPath().getParent().equals(folder.getCanonicalFile().toPath())) {
            throw new IOException("Schematic path escapes farm directory: " + schematicName);
        }
        if (output.isFile() && !force) return;
        int width = integer(lines, "width", 1);
        int length = integer(lines, "length", 1);
        int height = integer(lines, "height", 1);
        Map<String, Integer> palette = new LinkedHashMap<>();
        palette.put("minecraft:air", 0);
        List<Block> blocks = new ArrayList<>();
        for (String line : lines) {
            Matcher matcher = BLOCK.matcher(line.trim());
            if (!matcher.matches()) continue;
            int x = Integer.parseInt(matcher.group(1));
            int y = Integer.parseInt(matcher.group(2));
            int z = Integer.parseInt(matcher.group(3));
            if (x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= length) {
                throw new IOException("Block outside footprint in " + yaml.getName());
            }
            String id = "minecraft:" + matcher.group(4).toLowerCase(Locale.ROOT);
            palette.computeIfAbsent(id, ignored -> palette.size());
            blocks.add(new Block(x, y, z, palette.get(id)));
        }
        if (blocks.isEmpty()) throw new IOException("No inline layout blocks in " + yaml.getName());
        byte[] blockData = new byte[width * length * height];
        for (Block block : blocks) {
            int index = block.x + block.z * width + block.y * width * length;
            writePaletteIndex(blockData, index, block.paletteIndex);
        }
        byte[] nbt = writeSchematic(width, height, length, palette, blockData);
        Files.createDirectories(output.toPath().getParent());
        try (FileOutputStream file = new FileOutputStream(output);
             GZIPOutputStream gzip = new GZIPOutputStream(file)) {
            gzip.write(nbt);
        }
        System.out.println("Generated " + output.getName() + " with " + blocks.size() + " blocks.");
    }

    private static byte[] writeSchematic(int width, int height, int length,
                                         Map<String, Integer> palette, byte[] blockData) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(TAG_COMPOUND);
            out.writeUTF("");
            intTag(out, "Version", 2);
            intTag(out, "DataVersion", 4189);
            shortTag(out, "Width", width);
            shortTag(out, "Height", height);
            shortTag(out, "Length", length);
            out.writeByte(TAG_COMPOUND);
            out.writeUTF("Palette");
            for (Map.Entry<String, Integer> entry : palette.entrySet()) {
                intTag(out, entry.getKey(), entry.getValue());
            }
            out.writeByte(TAG_END);
            intTag(out, "PaletteMax", palette.size());
            byteArrayTag(out, "BlockData", blockData);
            emptyCompoundList(out, "BlockEntities");
            emptyCompoundList(out, "Entities");
            out.writeByte(TAG_END);
        }
        return bytes.toByteArray();
    }

    private static void intTag(DataOutputStream out, String name, int value) throws IOException {
        out.writeByte(TAG_INT);
        out.writeUTF(name);
        out.writeInt(value);
    }

    private static void shortTag(DataOutputStream out, String name, int value) throws IOException {
        out.writeByte(TAG_SHORT);
        out.writeUTF(name);
        out.writeShort(value);
    }

    private static void byteArrayTag(DataOutputStream out, String name, byte[] value) throws IOException {
        out.writeByte(TAG_BYTE_ARRAY);
        out.writeUTF(name);
        out.writeInt(value.length);
        out.write(value);
    }

    private static void emptyCompoundList(DataOutputStream out, String name) throws IOException {
        out.writeByte(TAG_LIST);
        out.writeUTF(name);
        out.writeByte(TAG_COMPOUND);
        out.writeInt(0);
    }

    private static void writePaletteIndex(byte[] target, int index, int value) {
        // All bundled examples have fewer than 128 palette entries; Sponge's
        // one-byte VarInt representation is therefore exact here.
        if (value < 0 || value >= 128) throw new IllegalArgumentException("Palette exceeds generator limit");
        target[index] = (byte) value;
    }

    private static List<String> readLines(File file) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);
        }
        return lines;
    }

    private static int integer(List<String> lines, String key, int fallback) {
        return Integer.parseInt(value(lines, key, String.valueOf(fallback)));
    }

    private static String value(List<String> lines, String key, String fallback) {
        Pattern pattern = Pattern.compile("^" + Pattern.quote(key)
                + ":\\s*(?:\\\"([^\\\"]*)\\\"|([^#\\s]+)).*$");
        for (String line : lines) {
            Matcher matcher = pattern.matcher(line.trim());
            if (matcher.matches()) return matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
        }
        return fallback;
    }

    private record Block(int x, int y, int z, int paletteIndex) { }
}
