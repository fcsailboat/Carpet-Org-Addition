package boat.carpetorgaddition.periodic.task.search;

import boat.carpetorgaddition.CarpetOrgAdditionSettings;
import boat.carpetorgaddition.command.FinderCommand;
import boat.carpetorgaddition.exception.TaskExecutionException;
import boat.carpetorgaddition.mixin.accessor.AbstractHorseEntityAccessor;
import boat.carpetorgaddition.periodic.ServerComponentCoordinator;
import boat.carpetorgaddition.util.CommandUtils;
import boat.carpetorgaddition.util.MessageUtils;
import boat.carpetorgaddition.util.WorldUtils;
import boat.carpetorgaddition.wheel.ItemStackStatistics;
import boat.carpetorgaddition.wheel.ProgressBar;
import boat.carpetorgaddition.wheel.common.CommonTexts;
import boat.carpetorgaddition.wheel.inventory.ImmutableInventory;
import boat.carpetorgaddition.wheel.page.PageManager;
import boat.carpetorgaddition.wheel.page.PagedCollection;
import boat.carpetorgaddition.wheel.predicate.ItemStackPredicate;
import boat.carpetorgaddition.wheel.text.LocalizationKey;
import boat.carpetorgaddition.wheel.text.LocalizationKeys;
import boat.carpetorgaddition.wheel.text.TextBuilder;
import boat.carpetorgaddition.wheel.traverser.BlockEntityTraverser;
import boat.carpetorgaddition.wheel.traverser.TraverseCursor;
import carpet.patches.EntityPlayerMPFake;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.Supplier;

public class ItemSearchTask extends ServerSearchTask {
    private final Level world;
    private final BlockEntityTraverser blockEntities;
    private Iterator<Entity> entitySearchIterator;
    private TraverseCursor<BlockEntity> cursor;
    private FindState findState;
    private long totalCount;
    private boolean shulkerBox;
    private final ItemStackPredicate predicate;
    private final ArrayList<Result> results = new ArrayList<>();
    private final PagedCollection pagedCollection;
    private boolean cancelled = false;
    private final ProgressBar progressBar;
    public static final LocalizationKey KEY = FinderCommand.KEY.then("item");

    public ItemSearchTask(Level world, ItemStackPredicate predicate, BlockEntityTraverser blockEntities, CommandSourceStack source, ServerPlayer player) {
        super(source, player);
        this.world = world;
        this.blockEntities = blockEntities;
        this.findState = FindState.BLOCK;
        this.predicate = predicate;
        MinecraftServer server = source.getServer();
        PageManager pageManager = ServerComponentCoordinator.of(server).getPageManager();
        this.progressBar = new ProgressBar((long) blockEntities.length() * blockEntities.width() * blockEntities.height());
        this.pagedCollection = pageManager.newPagedCollection(this.source);
    }

    @Override
    public void tick() {
        if (this.isTimeout()) {
            this.noticeCancelled();
        }
        this.checkCancelled();
        while (this.isTimeRemaining()) {
            switch (this.findState) {
                case BLOCK -> {
                    searchFromContainer();
                    Component progress = KEY.then("progress").translate(this.predicate.getDisplayName(), this.progressBar.getDisplay());
                    MessageUtils.sendMessageToHud(this.player, progress);
                }
                case ENTITY -> searchFromEntity();
                case SORT -> sort();
                case FEEDBACK -> feedback();
                default -> {
                    return;
                }
            }
        }
    }

    // 从容器查找
    private void searchFromContainer() {
        if (this.cursor == null) {
            this.cursor = blockEntities.getCursor();
        }
        while (true) {
            this.checkCancelled();
            if (this.isTimeExpired()) {
                return;
            }
            long timeSlice = this.getMaxTimeSlice() == -1L ? FinderCommand.TIME_SLICE : this.getMaxTimeSlice();
            switch (this.cursor.advance(timeSlice - this.getTickExecutionTime())) {
                case ELEMENT -> {
                    BlockEntity blockEntity = this.cursor.take();
                    BlockPos blockPos = blockEntity.getBlockPos();
                    Component blockName = this.world.getBlockState(blockPos).getBlock().getName();
                    switch (blockEntity) {
                        // 容器
                        case Container inventory -> {
                            // 获取容器名称
                            Component containerName = inventory instanceof BaseContainerBlockEntity baseContainer
                                    ? baseContainer.getName()
                                    : blockName;
                            this.count(inventory, blockPos, containerName);
                        }
                        // 可疑的沙子，可疑的沙砾
                        case BrushableBlockEntity brushable -> {
                            if (brushable.lootTable == null) {
                                this.count(ImmutableInventory.of(brushable.getItem()), blockPos, blockName);
                            }
                        }
                        // 讲台
                        case LecternBlockEntity lectern -> {
                            ImmutableInventory inventory = ImmutableInventory.of(lectern.getBook());
                            this.count(inventory, blockPos, blockName);
                        }
                        // 营火、灵魂营火
                        case CampfireBlockEntity campfire -> {
                            ImmutableInventory inventory = ImmutableInventory.of(campfire.getItems());
                            this.count(inventory, blockPos, blockName);
                        }
                        default -> {
                        }
                    }
                    this.progressBar.setProgress(this.cursor.getProcessedCount());
                }
                case PAUSED -> {
                    this.progressBar.setProgress(this.cursor.getProcessedCount());
                    return;
                }
                case DONE -> {
                    this.findState = FindState.ENTITY;
                    this.progressBar.setCompleted();
                    return;
                }
            }
        }
    }

    // 从实体查找
    private void searchFromEntity() {
        AABB box = blockEntities.toBox();
        if (this.entitySearchIterator == null) {
            this.entitySearchIterator = WorldUtils.getEntities(this.world, box, Entity.class).iterator();
        }
        while (this.entitySearchIterator.hasNext()) {
            this.checkCancelled();
            if (this.isTimeExpired()) {
                return;
            }
            Entity entity = this.entitySearchIterator.next();
            if (entity.isRemoved()) {
                continue;
            }
            switch (entity) {
                // 掉落物
                case ItemEntity itemEntity -> {
                    Component drops = LocalizationKeys.Item.DROPS.translate();
                    this.count(new SimpleContainer(itemEntity.getItem()), itemEntity.blockPosition(), drops);
                }
                // 假玩家
                case EntityPlayerMPFake fakePlayer -> {
                    Inventory inventory = fakePlayer.getInventory();
                    this.count(inventory, fakePlayer.blockPosition(), fakePlayer.getName());
                }
                // 容器实体
                case ContainerEntity inventory -> this.count(inventory, entity.blockPosition(), entity.getName());
                // 物品展示框
                case ItemFrame itemFrame -> {
                    ItemStack itemStack = itemFrame.getItem();
                    if (!itemStack.isEmpty()) {
                        ImmutableInventory inventory = ImmutableInventory.of(itemStack);
                        this.count(inventory, itemFrame.blockPosition(), itemFrame.getName());
                    }
                }
                // 村民
                case Villager villager when CarpetOrgAdditionSettings.OPEN_VILLAGER_INVENTORY.value() -> {
                    SimpleContainer inventory = villager.getInventory();
                    this.count(inventory, villager.blockPosition(), villager.getName());
                }
                // 驴，骡和羊驼
                case AbstractChestedHorse donkey when donkey.hasChest() -> {
                    AbstractHorseEntityAccessor accessor = (AbstractHorseEntityAccessor) donkey;
                    SimpleContainer inventory = accessor.getDonkeyInventory();
                    this.count(inventory, donkey.blockPosition(), donkey.getName());
                }
                // 悦灵
                case Allay allay -> {
                    ImmutableInventory inventory = ImmutableInventory.of(allay.getMainHandItem());
                    this.count(inventory, allay.blockPosition(), allay.getName());
                }
                default -> {
                }
            }
        }
        this.findState = FindState.SORT;
    }

    // 统计符合条件的物品
    private void count(Container inventory, BlockPos blockPos, Component containerName) {
        // 是否有物品是在潜影盒中找到的
        ItemStackStatistics statistics = new ItemStackStatistics(this.predicate);
        statistics.collect(inventory);
        if (statistics.getTotalCount() == 0) {
            return;
        }
        this.totalCount += statistics.getTotalCount();
        if (statistics.hasNestedItems()) {
            this.shulkerBox = true;
        }
        this.results.add(new Result(blockPos, containerName, statistics));
        if (this.results.size() > FinderCommand.MAXIMUM_STATISTICAL_COUNT) {
            // 容器太多，无法统计
            Runnable function = () -> MessageUtils.sendErrorMessage(
                    source,
                    KEY.then("too_much").translate(this.predicate.getDisplayName())
            );
            throw new TaskExecutionException(function);
        }
    }

    // 对结果进行排序
    private void sort() {
        this.checkCancelled();
        if (this.results.isEmpty()) {
            // 在周围的容器中找不到指定物品，直接将状态设置为结束，然后结束方法
            MessageUtils.sendMessage(this.source, KEY.then("cannot_find").translate(predicate.getDisplayName()));
            this.findState = FindState.END;
            return;
        }
        this.results.sort(Comparator.<Result>comparingLong(result -> result.statistics().getTotalCount()).reversed());
        this.findState = FindState.FEEDBACK;
    }

    // 发送命令反馈
    private void feedback() {
        this.checkCancelled();
        Component itemCount;
        Optional<Item> optional = predicate.getConvert();
        if (optional.isPresent()) {
            // 为数量添加鼠标悬停效果
            itemCount = FinderCommand.showCount(optional.get().getDefaultInstance(), this.totalCount, this.shulkerBox);
        } else {
            TextBuilder builder = TextBuilder.of(this.totalCount);
            if (this.shulkerBox) {
                builder.setItalic();
            }
            itemCount = builder.build();
        }
        int size = this.results.size();
        MessageUtils.sendEmptyMessage(this.source);
        MessageUtils.sendMessage(this.source, KEY.then("head").translate(size, itemCount, predicate.getDisplayName()));
        this.pagedCollection.addContent(this.results);
        CommandUtils.handlingException(this.pagedCollection::print, this.source);
        this.findState = FindState.END;
    }

    @Override
    public boolean stopped() {
        return this.findState == FindState.END;
    }

    @Override
    public void cancel() {
        this.cancelled = true;
    }

    @Override
    protected boolean isCancelled() {
        return this.cancelled;
    }

    @Override
    public long getMaxExecutionTime() {
        return FinderCommand.MAX_SEARCH_TIME;
    }

    @Override
    protected long getMaxTimeSlice() {
        return FinderCommand.TIME_SLICE;
    }

    public record Result(
            BlockPos blockPos,
            Component containerName,
            ItemStackStatistics statistics
    ) implements Supplier<Component> {
        @Override
        public Component get() {
            Component pos = CommonTexts.blockPos(blockPos, ChatFormatting.GREEN);
            return KEY.then("each").translate(pos, containerName, statistics.formatCount());
        }
    }

    public enum FindState {
        BLOCK,
        ENTITY,
        SORT,
        FEEDBACK,
        END
    }
}
