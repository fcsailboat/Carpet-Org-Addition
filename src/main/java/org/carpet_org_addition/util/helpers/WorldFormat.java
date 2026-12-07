package org.carpet_org_addition.util.helpers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import org.carpet_org_addition.CarpetOrgAddition;
import org.carpet_org_addition.util.IOUtils;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/**
 * @see <a href="https://zh.minecraft.wiki/w/Java%E7%89%88%E4%B8%96%E7%95%8C%E6%A0%BC%E5%BC%8F">世界格式</a>
 */
public class WorldFormat {
    public static final String JSON_EXTENSION = ".json";
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final File modFileDirectory;

    /**
     * 尝试创建一个存档目录下的文件夹
     *
     * @param server      游戏当前运行的服务器，用来获取操作系统下服务器存档的路径
     * @param directory   一个字符串，表示第二级子目录，有这个参数的原因是至少要传入一个字符串参数
     * @param directories 一个字符串数组，数组中第一个元素表示第三级子目录，第二个元素表示第四级子目录，以此类推
     * @apiNote 第一级目录是carpetorgaddition文件夹
     */
    public WorldFormat(MinecraftServer server, String directory, String... directories) {
        // 获取服务器存档保存文件的路径
        Path path = server.getSavePath(WorldSavePath.ROOT).resolve(CarpetOrgAddition.MOD_NAME_LOWER_CASE);
        path = path.resolve(directory);
        // 拼接路径
        for (String name : directories) {
            path = path.resolve(name);
        }
        // 将路径转为文件对象
        this.modFileDirectory = path.toFile();
        // 文件夹必须存在或者成功创建
        if (this.modFileDirectory.isDirectory() || this.modFileDirectory.mkdirs()) {
            return;
        }
        // 如果这个文件夹不存在并且没有创建成功，将信息写入日志
        CarpetOrgAddition.LOGGER.error("{}文件夹创建失败", this.modFileDirectory);
    }

    /**
     * 创建一个当前目录下的文件对象，只创建文件对象，不创建文件
     *
     * @param fileName 文件对象的文件名，必须是带扩展名的
     */
    public File file(String fileName) {
        return this.resolveFile(fileName);
    }

    /**
     * 创建一个当前目录下的文件对象，只创建文件对象，不创建文件
     *
     * @param fileName  文件对象的文件名
     * @param extension 如果文件名没有扩展名，则自动添加当前参数为扩展名
     */
    public File file(String fileName, String extension) {
        String end = extension.startsWith(".") ? extension : "." + extension;
        String name = fileName.endsWith(end) ? fileName : fileName + end;
        return resolveFile(name);
    }

    private File resolveFile(String fileName) {
        if (!fileName.contains(".")) {
            throw new IllegalArgumentException("File name must contain an extension: " + fileName);
        }
        if (IOUtils.isIllegalFileName(fileName)) {
            throw new IllegalArgumentException("Illegal file name: " + fileName);
        }
        Path base = this.modFileDirectory.toPath().toAbsolutePath().normalize();
        Path path = base.resolve(fileName).normalize();
        if (!path.startsWith(base) || path.equals(base)) {
            throw new IllegalArgumentException("File name escapes directory: " + fileName);
        }
        return path.toFile();
    }

    /**
     * 创建一个UTF-8编码的字符输入流对象
     */
    public static BufferedReader toReader(File file) throws IOException {
        return new BufferedReader(new FileReader(file, StandardCharsets.UTF_8));
    }

    /**
     * 创建一个UTF-8编码的字符输出流对象
     */
    public static BufferedWriter toWriter(File file) throws IOException {
        return new BufferedWriter(new FileWriter(file, StandardCharsets.UTF_8));
    }

    // 保存json文件
    public static void saveJson(File file, Gson gson, JsonObject json) throws IOException {
        String jsonString = gson.toJson(json, JsonObject.class);
        try (BufferedWriter writer = WorldFormat.toWriter(file)) {
            writer.write(jsonString);
        }
    }

    // 加载json文件
    public static JsonObject loadJson(File file) throws IOException {
        BufferedReader reader = toReader(file);
        try (reader) {
            return GSON.fromJson(reader, JsonObject.class);
        }
    }

    /**
     * json对象中是否包含指定元素
     *
     * @param elements 一个字符串数组，数组中只要有一个元素不存在于json中方法就返回false
     */
    public static boolean jsonHasElement(JsonObject json, String... elements) {
        for (String element : elements) {
            if (json.has(element)) {
                continue;
            }
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return this.modFileDirectory.toString();
    }

    /**
     * 删除文件扩展名
     *
     * @apiNote 不要在本类中使用此方法
     */
    //删除扩展名
    public static String removeExtension(String fileName) {
        if (fileName.endsWith(JSON_EXTENSION)) {
            return fileName.substring(0, fileName.lastIndexOf("."));
        }
        return fileName;
    }


    /**
     * @return 包含目录下所有文件的Set集合
     * @deprecated 因为是Set集合，所以集合内的元素是无序的，并且，该集合可变，可以任意添加或修改元素
     */
    @Deprecated
    public HashSet<File> listFiles() {
        File[] files = this.modFileDirectory.listFiles();
        if (files == null) {
            // 返回空集合
            return new HashSet<>();
        }
        return new HashSet<>(Arrays.asList(files));
    }

    /**
     * @return 包含该目录所有文件的不可变的List集合
     * @apiNote Java貌似没有对中文的拼音排序做很好的支持，因此，中文的排序依然是无序的
     */
    public List<File> toImmutableFileList() {
        File[] files = this.modFileDirectory.listFiles();
        if (files == null) {
            return List.of();
        }
        return List.of(files);
    }


    /**
     * 复制一个文件夹
     *
     * @param from 复制哪个文件夹
     * @param to   把文件夹复制到哪里
     */
    @SuppressWarnings({"ResultOfMethodCallIgnored", "unused"})
    public static void copyFolder(File from, File to) throws IOException {
        to.mkdirs();
        // 列出文件夹下的所有文件
        File[] files = from.listFiles();
        if (files != null) {
            for (File file : files) {
                // 如果是文件，复制文件
                if (file.isFile()) {
                    FileInputStream input = new FileInputStream(file);
                    FileOutputStream output = new FileOutputStream(new File(to, file.getName()));
                    try (input; output) {
                        byte[] bytes = new byte[1024];
                        int len;
                        while ((len = input.read(bytes)) != -1) {
                            output.write(bytes, 0, len);
                        }
                    }
                } else {
                    // 如果是文件夹，递归复制文件
                    copyFolder(file, new File(to, file.getName()));
                }
            }
        }
    }
}
