package boat.carpetorgaddition.command;

import boat.carpetorgaddition.CarpetOrgAdditionConstants;
import boat.carpetorgaddition.CarpetOrgAdditionSettings;
import boat.carpetorgaddition.periodic.ServerComponentCoordinator;
import boat.carpetorgaddition.periodic.task.ServerTask;
import boat.carpetorgaddition.periodic.task.ServerTaskManager;
import boat.carpetorgaddition.periodic.task.search.*;
import boat.carpetorgaddition.util.CommandUtils;
import boat.carpetorgaddition.util.ServerUtils;
import boat.carpetorgaddition.wheel.common.CommonTexts;
import boat.carpetorgaddition.wheel.permission.PermissionLevel;
import boat.carpetorgaddition.wheel.permission.PermissionManager;
import boat.carpetorgaddition.wheel.predicate.BlockStatePredicate;
import boat.carpetorgaddition.wheel.predicate.EnchantedBookPredicate;
import boat.carpetorgaddition.wheel.predicate.ItemStackPredicate;
import boat.carpetorgaddition.wheel.text.LocalizationKey;
import boat.carpetorgaddition.wheel.text.LocalizationKeys;
import boat.carpetorgaddition.wheel.text.TextBuilder;
import boat.carpetorgaddition.wheel.traverser.BlockEntityTraverser;
import boat.carpetorgaddition.wheel.traverser.BlockPosTraverser;
import boat.carpetorgaddition.wheel.traverser.QuickBlockPosTraverser;
import boat.carpetorgaddition.wheel.traverser.WorldTraverser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.blocks.BlockPredicateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.item.ItemPredicateArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NullMarked;

public class FinderCommand extends AbstractServerCommand {
    /**
     * 最大统计数量
     */
    public static final int MAXIMUM_STATISTICAL_COUNT = 30000;
    /**
     * 每个游戏刻最大查找时间
     */
    public static final long TIME_SLICE = 30L;
    /**
     * 最大查找时间
     */
    public static final long MAX_SEARCH_TIME = 20L * 1000L;
    /// 默认查找半径
    public static final int DEFAULT_HORIZONTAL_RADIUS = 128;
    /**
     * 最大查找半径
     */
    public static final int MAX_HORIZONTAL_RADIUS = 512;
    /**
     * 默认命令补全中的半径
     */
    public static final String[] SUGGESTED_RADIUS = {"64", "128", "256", "512"};
    /**
     * 村民的游戏内名称
     */
    public static final Component VILLAGER = LocalizationKey.literal("entity.minecraft.villager").translate();
    public static final String FINDER_BLOCK = "finder.block";
    public static final String FINDER_ITEM = "finder.item";
    public static final String FINDER_ITEM_FROM_OFFLINE_PLAYER = "finder.item.from.offline_player";
    public static final String FINDER_TRADE = "finder.trade";
    public static final LocalizationKey KEY = LocalizationKeys.COMMAND.then("finder");

    public FinderCommand(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext access) {
        super(dispatcher, access);
    }

    @Override
    public void register(String name) {
        this.dispatcher.register(Commands.literal(name)
                .requires(CommandUtils.requirePermissionLevel(CarpetOrgAdditionSettings.COMMAND_FINDER::value))
                .then(Commands.literal("block")
                        .requires(PermissionManager.register(FINDER_BLOCK, PermissionLevel.PASS))
                        .then(Commands.argument("blockState", BlockPredicateArgument.blockPredicate())
                                .executes(context -> blockFinder(context, DEFAULT_HORIZONTAL_RADIUS))
                                .then(Commands.argument("radius", IntegerArgument.integer(0, MAX_HORIZONTAL_RADIUS))
                                        .suggests(suggestionDefaultDistance())
                                        .executes(context -> blockFinder(context, IntegerArgument.getInteger(context, "radius"))))
                                .then(Commands.literal("from")
                                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                                .then(Commands.literal("to")
                                                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                                                                .executes(this::areaBlockSearch)))))))
                .then(Commands.literal("item")
                        .requires(PermissionManager.register(FINDER_ITEM, PermissionLevel.PASS))
                        .then(Commands.argument("itemStack", ItemPredicateArgument.itemPredicate())
                                .executes(context -> searchItem(context, DEFAULT_HORIZONTAL_RADIUS))
                                .then(Commands.argument("radius", IntegerArgument.integer(0, MAX_HORIZONTAL_RADIUS))
                                        .suggests(suggestionDefaultDistance())
                                        .executes(context -> searchItem(context, IntegerArgument.getInteger(context, "radius"))))
                                .then(Commands.literal("from")
                                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                                .then(Commands.literal("to")
                                                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                                                                .executes(this::areaItemFinder))))
                                        .then(Commands.literal("offline_player")
                                                .requires(PermissionManager.register(FINDER_ITEM_FROM_OFFLINE_PLAYER, PermissionLevel.PASS))
                                                .executes(this::searchItemFromOfflinePlayer)))))
                .then(Commands.literal("trade")
                        .requires(PermissionManager.register(FINDER_TRADE, PermissionLevel.PASS))
                        .then(Commands.literal("item")
                                .then(Commands.argument("itemStack", ItemPredicateArgument.itemPredicate())
                                        .executes(context -> searchTradeItem(context, DEFAULT_HORIZONTAL_RADIUS))
                                        .then(Commands.argument("radius", IntegerArgument.integer(0, MAX_HORIZONTAL_RADIUS))
                                                .suggests(suggestionDefaultDistance())
                                                .executes(context -> searchTradeItem(context, IntegerArgument.getInteger(context, "radius"))))))
                        .then(Commands.literal("enchanted_book")
                                .then(Commands.argument("enchantment", ResourceArgument.resource(Registries.ENCHANTMENT))
                                        .executes(context -> searchEnchantedBookTrade(context, DEFAULT_HORIZONTAL_RADIUS))
                                        .then(Commands.argument("radius", IntegerArgument.integer(0, MAX_HORIZONTAL_RADIUS))
                                                .suggests(suggestionDefaultDistance())
                                                .executes(context -> searchEnchantedBookTrade(context, IntegerArgument.getInteger(context, "radius")))))))
                .then(Commands.literal("worldEater")
                        .requires(CommandUtils.requireCombination(
                                CommandUtils.requireCondition(CarpetOrgAdditionConstants::isHiddenFunctionEnabled),
                                PermissionManager.registerHiddenCommand("finder.worldEater", PermissionLevel.PASS))
                        )
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .executes(this::mayAffectWorldEater))))
                .then(Commands.literal("xp")
                        // 需要解决如何从未知名称的玩家中提取经验的问题
                        .requires(CommandUtils.requireCondition(CarpetOrgAdditionConstants::isHiddenFunctionEnabled))
                        .then(Commands.literal("from")
                                .then(Commands.literal("offline_player")
                                        .executes(this::searchExperienceFromOfflinePlayer))))
                .then(Commands.literal("stop")
                        .executes(this::stop)));
    }

    @NullMarked
    private SuggestionProvider<CommandSourceStack> suggestionDefaultDistance() {
        return ((ServerOnlyCustomSuggestion) (_, _, builder) -> SuggestionContext.suggest(SUGGESTED_RADIUS, builder)).toBrigadier();
    }

    /**
     * 物品查找
     */
    private int searchItem(CommandContext<CommandSourceStack> context, int radius) throws CommandSyntaxException {
        // 获取执行命令的玩家并非空判断
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        ItemStackPredicate predicate = ItemStackPredicate.of(context, "itemStack");
        // 获取玩家所在的位置，这是命令开始执行的坐标
        BlockPos sourceBlockPos = player.blockPosition();
        // 查找周围容器中的物品
        Level world = ServerUtils.getWorld(player);
        BlockEntityTraverser traverser = new BlockEntityTraverser(world, sourceBlockPos, radius);
        FinderCommand.checkBoxSize(traverser);
        CommandSourceStack source = context.getSource();
        ItemSearchTask task = new ItemSearchTask(world, predicate, traverser, source, player);
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 区域查找物品
     */
    private int areaItemFinder(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        BlockPos from = BlockPosArgument.getBlockPos(context, "from");
        BlockPos to = BlockPosArgument.getBlockPos(context, "to");
        // 获取要查找的物品
        ItemStackPredicate predicate = ItemStackPredicate.of(context, "itemStack");
        // 计算要查找的区域
        Level world = ServerUtils.getWorld(player);
        BlockEntityTraverser traverser = new BlockEntityTraverser(world, from, to);
        FinderCommand.checkBoxSize(traverser);
        CommandSourceStack source = context.getSource();
        ItemSearchTask task = new ItemSearchTask(world, predicate, traverser, source, player);
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 从离线玩家身上查找物品
     */
    private int searchItemFromOfflinePlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        ItemStackPredicate predicate = ItemStackPredicate.of(context, "itemStack");
        CommandSourceStack source = context.getSource();
        ServerTask task = new OfflinePlayerInventorySearchTask(source, predicate, player);
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 方块查找
     */
    private int blockFinder(CommandContext<CommandSourceStack> context, int radius) throws CommandSyntaxException {
        // 获取执行命令的玩家并非空判断
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        // 获取命令执行时的方块坐标
        final BlockPos sourceBlockPos = player.blockPosition();
        ServerLevel world = ServerUtils.getWorld(player);
        BlockStatePredicate predicate = BlockStatePredicate.ofPredicate(context, world.holderLookup(Registries.BLOCK), "blockState");
        QuickBlockPosTraverser traverser = new QuickBlockPosTraverser(world, sourceBlockPos, radius, predicate.getPaletteMatcher());
        FinderCommand.checkBoxSize(traverser);
        CommandSourceStack source = context.getSource();
        BlockSearchTask task = new BlockSearchTask(world, sourceBlockPos, traverser, source, predicate, player);
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 查找可能影响世吞运行的方块
     */
    private int mayAffectWorldEater(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        // 获取执行命令的玩家并非空判断
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        BlockPos from = BlockPosArgument.getBlockPos(context, "from");
        BlockPos to = BlockPosArgument.getBlockPos(context, "to");
        // 获取命令执行时的方块坐标
        final BlockPos sourceBlockPos = player.blockPosition();
        ServerLevel world = ServerUtils.getWorld(player);
        BlockStatePredicate predicate = BlockStatePredicate.ofWorldEater();
        QuickBlockPosTraverser traverser = new QuickBlockPosTraverser(world, from, to, predicate.getPaletteMatcher());
        FinderCommand.checkBoxSize(traverser);
        CommandSourceStack source = context.getSource();
        BlockSearchTask task = new BlockSearchTask(world, sourceBlockPos, traverser, source, predicate, player);
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 区域方块查找
     */
    private int areaBlockSearch(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        BlockPos from = BlockPosArgument.getBlockPos(context, "from");
        BlockPos to = BlockPosArgument.getBlockPos(context, "to");
        ServerLevel world = ServerUtils.getWorld(player);
        BlockStatePredicate predicate = BlockStatePredicate.ofPredicate(context, world.holderLookup(Registries.BLOCK), "blockState");
        // 计算要查找的区域
        QuickBlockPosTraverser traverser = new QuickBlockPosTraverser(world, from, to, predicate.getPaletteMatcher());
        FinderCommand.checkBoxSize(traverser);
        // 添加查找任务
        CommandSourceStack source = context.getSource();
        BlockSearchTask task = new BlockSearchTask(world, player.blockPosition(), traverser, source, predicate, player);
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 准备根据物品查找交易项
     */
    private int searchTradeItem(CommandContext<CommandSourceStack> context, int radius) throws CommandSyntaxException {
        // 获取执行命令的玩家对象
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        // 获取要匹配的物品
        ItemStackPredicate predicate = ItemStackPredicate.of(context, "itemStack");
        // 获取玩家所在的坐标
        BlockPos sourcePos = player.blockPosition();
        Level world = ServerUtils.getWorld(player);
        // 查找范围
        BlockPosTraverser traverser = new BlockPosTraverser(world, sourcePos, radius);
        FinderCommand.checkBoxSize(traverser);
        CommandSourceStack source = context.getSource();
        TradeItemSearchTask task = new TradeItemSearchTask(world, traverser.toBox(), sourcePos, predicate, source, player);
        // 向任务管理器添加任务
        MinecraftServer server = ServerUtils.getServer(source);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    /**
     * 准备查找出售指定附魔书的村民
     */
    private int searchEnchantedBookTrade(CommandContext<CommandSourceStack> context, int radius) throws CommandSyntaxException {
        // 获取执行命令的玩家
        ServerPlayer player = CommandUtils.getSourcePlayer(context);
        // 获取需要查找的附魔
        Holder<Enchantment> enchantment = ResourceArgument.getEnchantment(context, "enchantment");
        CommandSourceStack source = context.getSource();
        MinecraftServer server = source.getServer();
        EnchantedBookPredicate predicate = EnchantedBookPredicate.of(server, enchantment);
        // 获取玩家所在的位置
        BlockPos sourcePos = player.blockPosition();
        Level world = ServerUtils.getWorld(player);
        // 查找范围
        BlockPosTraverser traverser = new BlockPosTraverser(world, sourcePos, radius);
        FinderCommand.checkBoxSize(traverser);
        TradeEnchantedBookSearchTask task = new TradeEnchantedBookSearchTask(world, traverser.toBox(), sourcePos, source, predicate, player);
        // 向任务管理器添加任务
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    private int searchExperienceFromOfflinePlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = CommandUtils.getSourcePlayer(source);
        MinecraftServer server = ServerUtils.getServer(player);
        OfflinePlayerExperienceSearchTask task = new OfflinePlayerExperienceSearchTask(source, player);
        ServerComponentCoordinator.of(server).getServerTaskManager().addTask(task, player);
        return 1;
    }

    private int stop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = CommandUtils.getSourcePlayer(source);
        MinecraftServer server = ServerUtils.getServer(player);
        ServerComponentCoordinator coordinator = ServerComponentCoordinator.of(server);
        ServerTaskManager taskManager = coordinator.getServerTaskManager();
        ServerSearchTask task = taskManager.getServerTask(ServerSearchTask.ofIdentityKey(player), ServerSearchTask.class)
                .orElseThrow(() -> CommandUtils.createException(KEY.then("not_canceled").translate()));
        task.cancel();
        return 1;
    }

    public static void checkBoxSize(WorldTraverser<?> traverser) throws CommandSyntaxException {
        int max = (MAX_HORIZONTAL_RADIUS << 1) + 1;
        if (traverser.length() > max || traverser.width() > max) {
            throw CommandUtils.createException(KEY.then("toobig").translate(max));
        }
    }

    /**
     * 将物品数量转换为“多少组多少个”的形式
     */
    public static Component showCount(ItemStack itemStack, long count, boolean inTheShulkerBox) {
        TextBuilder builder = TextBuilder.of(CommonTexts.itemCount(count, itemStack.getMaxStackSize()));
        // 如果包含在潜影盒内找到的物品，在数量上添加斜体效果
        return inTheShulkerBox ? builder.setItalic().build() : builder.build();
    }

    @Override
    public String getDefaultName() {
        return "finder";
    }
}
