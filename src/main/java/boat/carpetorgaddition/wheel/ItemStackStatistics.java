package boat.carpetorgaddition.wheel;

import boat.carpetorgaddition.util.IdentityUtils;
import boat.carpetorgaddition.wheel.text.LocalizationKeys;
import boat.carpetorgaddition.wheel.text.TextBuilder;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 用来统计一个物品栏内的物品数量
 */
public class ItemStackStatistics {
    /**
     * 统计到的物品总数
     */
    private long totalCount;
    /**
     * 物品谓词
     */
    private final Predicate<ItemStack> filter;
    /**
     * 每一种物品的数量
     */
    private final LongCounter<Item> itemCounts = new LongCounter<>();
    /**
     * 用来记录哪些物品是（或有些是）从嵌套的物品栏中找到的
     */
    private final Set<Item> itemsInNestedContainers = new HashSet<>();

    public ItemStackStatistics(Predicate<ItemStack> filter) {
        this.filter = filter;
    }

    /**
     * 统计物品栏内指定物品的数量<br>
     * 如果物品栏内包含容器物品或者收纳袋，则同时统计嵌套的物品数量
     */
    public void collect(Container inventory) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            this.tally(inventory.getItem(i));
        }
    }

    private void collect(Iterable<ItemStack> itemStacks, int multiplier) {
        itemStacks.forEach(itemStack -> this.tally(itemStack, true, multiplier));
    }

    private void collect(ItemStack itemStack) {
        // 容器物品
        int count = itemStack.getCount();
        ItemContainerContents container = itemStack.get(DataComponents.CONTAINER);
        if (container != null) {
            this.collect(container.nonEmptyItemCopyStream().toList(), count);
            // 不考虑一个物品同时有容器物品组件和收纳袋物品组件的情况
            return;
        }
        // 收纳袋物品
        BundleContents bundleContents = itemStack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundleContents != null) {
            this.collect(bundleContents.itemCopyStream().toList(), count);
        }
    }

    /**
     * 累加该物品的数量
     *
     * @param itemStack 物品和物品的数量
     */
    private void tally(ItemStack itemStack) {
        this.tally(itemStack, false, 1);
    }

    /**
     * 累加该物品的数量
     *
     * @param itemStack 物品和物品的数量
     * @param nested   该物品是否是从嵌套的容器中获取的
     * @param multiplier   数量的倍数，用于堆叠的容器物品
     */
    private void tally(ItemStack itemStack, boolean nested, int multiplier) {
        if (this.filter.test(itemStack)) {
            Item item = itemStack.getItem();
            long count = itemStack.getCount();
            this.itemCounts.add(item, count * multiplier);
            this.totalCount += (count * multiplier);
            if (nested) {
                this.itemsInNestedContainers.add(item);
            }
        }
        this.collect(itemStack);
    }

    public long getTotalCount() {
        return this.totalCount;
    }

    public boolean hasNestedItems() {
        return !this.itemsInNestedContainers.isEmpty();
    }

    public Component formatCount() {
        ArrayList<Component> list = new ArrayList<>();
        for (Object2LongMap.Entry<Item> entry : this.itemCounts.entrySet()) {
            Item item = entry.getKey();
            Component itemCount = formatItemCount(entry.getLongValue(), item.getDefaultMaxStackSize());
            if (this.itemsInNestedContainers.contains(item)) {
                TextBuilder builder = TextBuilder.fromCombined(IdentityUtils.getName(item), " ", itemCount);
                builder.setItalic();
                list.add(builder.build());
            } else {
                list.add(TextBuilder.combineAll(IdentityUtils.getName(item), " ", itemCount));
            }
        }
        Component text = TextBuilder.create(this.getTotalCount());
        TextBuilder builder = TextBuilder.of(text);
        builder.setHover(TextBuilder.joinList(list));
        return this.itemsInNestedContainers.isEmpty() ? builder.build() : builder.setItalic().build();
    }

    private Component formatItemCount(long count, int maxCount) {
        // 计算物品有多少组
        long group = count / maxCount;
        // 计算物品余几个
        int remainder = (int) (count % maxCount);
        // 为文本添加悬停提示
        if (group == 0L) {
            return LocalizationKeys.Item.REMAINDER.translate(remainder);
        } else if (remainder == 0) {
            return LocalizationKeys.Item.GROUP.translate(group);
        } else {
            return LocalizationKeys.Item.COUNT.translate(group, remainder);
        }
    }
}
