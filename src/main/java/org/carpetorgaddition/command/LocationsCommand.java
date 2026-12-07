package org.carpetorgaddition.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.carpetorgaddition.CarpetOrgAddition;
import org.carpetorgaddition.CarpetOrgAdditionSettings;
import org.carpetorgaddition.util.*;
import org.carpetorgaddition.wheel.TextBuilder;
import org.carpetorgaddition.wheel.Waypoint;
import org.carpetorgaddition.wheel.WorldFormat;
import org.carpetorgaddition.wheel.page.PageManager;
import org.carpetorgaddition.wheel.page.PagedCollection;
import org.carpetorgaddition.wheel.provider.TextProvider;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

//路径点管理器
public class LocationsCommand extends AbstractServerCommand {
    public LocationsCommand(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess access) {
        super(dispatcher, access);
    }

    @Override
    public void register(String name) {
        this.dispatcher.register(CommandManager.literal(name)
                .requires(CommandUtils.canUseCommand(CarpetOrgAdditionSettings.commandLocations))
                .then(CommandManager.literal("add")
                        .then(CommandManager.argument("name", StringArgumentType.string())
                                .executes(context -> addWayPoint(context, null))
                                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                        .executes(context -> addWayPoint(context, BlockPosArgumentType.getBlockPos(context, "pos"))))))
                .then(CommandManager.literal("list")
                        .executes(context -> listWayPoint(context, null))
                        .then(CommandManager.argument("filter", StringArgumentType.string())
                                .executes(context -> listWayPoint(context, StringArgumentType.getString(context, "filter")))))
                .then(CommandManager.literal("supplement")
                        .then(CommandManager.argument("name", StringArgumentType.string())
                                .suggests(suggestion())
                                .then(CommandManager.literal("comment")
                                        .executes(context -> addIllustrateText(context, null))
                                        .then(CommandManager.argument("comment", StringArgumentType.string())
                                                .executes(context -> addIllustrateText(context, StringArgumentType.getString(context, "comment")))))
                                .then(CommandManager.literal("another_pos")
                                        .executes(context -> addAnotherPos(context, null))
                                        .then(CommandManager.argument("anotherPos", BlockPosArgumentType.blockPos())
                                                .executes(context -> addAnotherPos(context, BlockPosArgumentType.getBlockPos(context, "anotherPos")))))))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("name", StringArgumentType.string())
                                .suggests(suggestion())
                                .executes(this::deleteWayPoint)))
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("name", StringArgumentType.string())
                                .suggests(suggestion())
                                .executes(context -> setWayPoint(context, null))
                                .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                                        .executes(context -> setWayPoint(context, BlockPosArgumentType.getBlockPos(context, "pos"))))))
                .then(CommandManager.literal("here")
                        .executes(this::sendSelfLocation)));
    }

    // 用来自动补全路径点名称
    public static SuggestionProvider<ServerCommandSource> suggestion() {
        return (context, builder) -> {
            WorldFormat worldFormat = new WorldFormat(context.getSource().getServer(), Waypoint.WAYPOINT);
            return CommandSource.suggestMatching(worldFormat.toImmutableFileList()
                    .stream()
                    .map(File::getName)
                    .filter(name -> name.endsWith(IOUtils.JSON_EXTENSION))
                    .map(s -> IOUtils.removeExtension(s, IOUtils.JSON_EXTENSION))
                    .map(StringArgumentType::escapeIfRequired), builder);
        };
    }

    // 添加路径点
    private int addWayPoint(CommandContext<ServerCommandSource> context, @Nullable BlockPos blockPos) throws CommandSyntaxException {
        ServerPlayerEntity player = CommandUtils.getSourcePlayer(context);
        // 获取路径点名称和位置对象
        String name = StringArgumentType.getString(context, "name");
        if (IOUtils.isIllegalFileName(name)) {
            throw CommandUtils.createException("carpet.command.file.name.valid");
        }
        if (blockPos == null) {
            blockPos = player.getBlockPos();
        }
        // 获取服务器对象
        MinecraftServer server = context.getSource().getServer();
        WorldFormat worldFormat = new WorldFormat(server, Waypoint.WAYPOINT);
        // 检查文件是否已存在
        if (worldFormat.file(name + IOUtils.JSON_EXTENSION).exists()) {
            throw CommandUtils.createException("carpet.commands.locations.add.fail.already_exists", name);
        }
        // 创建一个路径点对象
        Waypoint waypoint = new Waypoint(blockPos, name, player);
        try {
            // 将路径点写入本地文件
            waypoint.save();
            // 成功添加路径点
            MessageUtils.sendMessage(context.getSource(), "carpet.commands.locations.add.success", name, WorldUtils.toPosString(blockPos));
        } catch (IOException e) {
            CarpetOrgAddition.LOGGER.error("{}在尝试将路径点写入本地文件时出现意外问题:", FetcherUtils.getPlayerName(player), e);
        }
        return 1;
    }

    // 列出所有路径点
    private int listWayPoint(CommandContext<ServerCommandSource> context, @Nullable String filter) throws CommandSyntaxException {
        MinecraftServer server = context.getSource().getServer();
        WorldFormat worldFormat = new WorldFormat(server, Waypoint.WAYPOINT);
        List<File> list = worldFormat.toImmutableFileList();
        if (list.isEmpty()) {
            MessageUtils.sendMessage(context, "carpet.commands.locations.list.no_waypoint");
            return 0;
        }
        PageManager pageManager = FetcherUtils.getPageManager(server);
        PagedCollection collection = pageManager.newPagedCollection(context.getSource());
        ArrayList<Supplier<Text>> messages = new ArrayList<>();
        int count = 0;
        // 遍历文件夹下的所有文件
        for (File file : list) {
            String name = file.getName();
            // 只显示包含指定字符串的路径点，如果为null，显示所有路径点
            if (filter != null && !name.contains(filter)) {
                continue;
            }
            try {
                Waypoint waypoint = Waypoint.load(server, name);
                // 显示路径点
                messages.add(waypoint::line);
                count++;
            } catch (IOException | NullPointerException e) {
                //无法解析坐标
                CarpetOrgAddition.LOGGER.warn("Failed to parse waypoint [{}]", IOUtils.removeExtension(name), e);
            }
        }
        if (messages.isEmpty()) {
            MessageUtils.sendMessage(context, "carpet.commands.locations.list.no_waypoint");
            return 0;
        }
        collection.addContent(messages);
        MessageUtils.sendEmptyMessage(context);
        collection.print();
        return count;
    }

    // 添加说明文本
    private int addIllustrateText(CommandContext<ServerCommandSource> context, @Nullable String comment) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        MinecraftServer server = context.getSource().getServer();
        // 获取路径点的名称
        String name = StringArgumentType.getString(context, "name");
        try {
            // 从本地文件中读取路径点对象
            Waypoint waypoint = Waypoint.load(server, name);
            boolean remove = false;
            if (comment == null || comment.isEmpty()) {
                comment = null;
                remove = true;
            }
            waypoint.setComment(comment);
            // 将路径点对象重新写入本地文件
            waypoint.save();
            if (remove) {
                // 移除路径点的说明文本
                MessageUtils.sendMessage(source, "carpet.commands.locations.comment.remove", name);
            } else {
                // 为路径点添加说明文本
                MessageUtils.sendMessage(source, "carpet.commands.locations.comment.add", comment, name);
            }
        } catch (IOException | NullPointerException e) {
            //无法添加说明文本
            CarpetOrgAddition.LOGGER.error("无法为路径点[{}]添加说明文本", name, e);
            throw CommandUtils.createException("carpet.commands.locations.comment.io", name);
        }
        return 1;
    }

    // 添加另一个坐标
    private int addAnotherPos(CommandContext<ServerCommandSource> context, @Nullable BlockPos blockPos) throws CommandSyntaxException {
        ServerPlayerEntity player = CommandUtils.getSourcePlayer(context);
        ServerCommandSource source = context.getSource();
        // 路径点的另一个坐标
        if (blockPos == null) {
            blockPos = player.getBlockPos();
        }
        MinecraftServer server = context.getSource().getServer();
        // 路径点的名称
        String name = StringArgumentType.getString(context, "name");
        try {
            // 从文件中读取路径点对象
            Waypoint waypoint = Waypoint.load(server, name);
            if (waypoint.canAddAnother()) {
                waypoint.setAnotherBlockPos(blockPos);
            } else {
                // 不能为末地添加对向坐标
                throw CommandUtils.createException("carpet.commands.locations.another.add.fail");
            }
            // 将修改后的路径点重新写入本地文件
            waypoint.save();
            //添加对向坐标
            MessageUtils.sendMessage(source, "carpet.commands.locations.another.add");
        } catch (IOException | NullPointerException e) {
            CarpetOrgAddition.LOGGER.error("无法解析路径点[{}]:", name, e);
            throw CommandUtils.createException("carpet.commands.locations.another.io", name);
        }
        return 1;
    }

    // 删除路径点
    private int deleteWayPoint(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerCommandSource source = context.getSource();
        //获取路径点文件名
        String name = StringArgumentType.getString(context, "name");
        //获取路径点文件对象
        WorldFormat worldFormat = new WorldFormat(context.getSource().getServer(), Waypoint.WAYPOINT);
        // 获取路径点文件的对象
        File file = worldFormat.file(name + IOUtils.JSON_EXTENSION);
        //从本地文件删除路径点
        if (file.delete()) {
            // 成功删除
            MessageUtils.sendMessage(source, "carpet.commands.locations.remove.success", name);
        } else {
            // 删除失败
            throw CommandUtils.createException("carpet.commands.locations.remove.fail", name);
        }
        return 1;
    }

    // 修改路径点
    private int setWayPoint(CommandContext<ServerCommandSource> context, @Nullable BlockPos blockPos) throws CommandSyntaxException {
        ServerPlayerEntity player = CommandUtils.getSourcePlayer(context);
        ServerCommandSource source = context.getSource();
        if (blockPos == null) {
            blockPos = player.getBlockPos();
        }
        String fileName = StringArgumentType.getString(context, "name");
        try {
            Waypoint waypoint = Waypoint.load(context.getSource().getServer(), fileName);
            waypoint.setBlockPos(blockPos);
            // 将修改完坐标的路径点对象重新写入本地文件
            waypoint.save();
            //发送命令执行后的反馈
            MessageUtils.sendMessage(source, "carpet.commands.locations.set", fileName);
        } catch (IOException | NullPointerException e) {
            throw CommandUtils.createException("carpet.commands.locations.set.io", fileName);
        }
        return 1;
    }

    //发送自己的位置
    private int sendSelfLocation(CommandContext<ServerCommandSource> context) throws CommandSyntaxException {
        ServerPlayerEntity player = CommandUtils.getSourcePlayer(context);
        BlockPos blockPos = player.getBlockPos();
        World world = FetcherUtils.getWorld(player);
        Text text = switch (WorldUtils.getDimensionId(world)) {
            case WorldUtils.OVERWORLD -> TextBuilder.translate("carpet.commands.locations.here.overworld",
                    player.getDisplayName(),
                    TextProvider.blockPos(blockPos, Formatting.GREEN),
                    TextProvider.blockPos(MathUtils.getTheNetherPos(player), Formatting.RED)
            );
            case WorldUtils.THE_NETHER -> TextBuilder.translate("carpet.commands.locations.here.the_nether",
                    player.getDisplayName(), TextProvider.blockPos(blockPos, Formatting.RED),
                    TextProvider.blockPos(MathUtils.getOverworldPos(player), Formatting.GREEN)
            );
            case WorldUtils.THE_END -> TextBuilder.translate("carpet.commands.locations.here.the_end",
                    player.getDisplayName(),
                    TextProvider.blockPos(blockPos, Formatting.DARK_PURPLE)
            );
            default -> TextBuilder.translate("carpet.commands.locations.here.default",
                    player.getDisplayName(),
                    WorldUtils.getDimensionId(world),
                    TextProvider.blockPos(blockPos, null));
        };
        MessageUtils.broadcastMessage(context.getSource().getServer(), text);
        return 1;
    }

    @Override
    public String getDefaultName() {
        return "locations";
    }
}
