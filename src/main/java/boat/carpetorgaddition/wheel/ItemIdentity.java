package boat.carpetorgaddition.wheel;

import net.minecraft.core.Holder;
import net.minecraft.core.TypedInstance;
import net.minecraft.core.component.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.NullUnmarked;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

@NullMarked
public final class ItemIdentity implements TypedInstance<Item>, DataComponentGetter {
    private final Holder.Reference<Item> item;
    private final DataComponentPatch componentPatch;
    private final DataComponentMap componentMap;
    private final int hash;
    @Nullable
    private ItemStack itemStack;
    public static final ItemIdentity EMPTY = new ItemIdentity(ItemStack.EMPTY);

    @SuppressWarnings("deprecation")
    private ItemIdentity(Item item, DataComponentPatch componentPatch) {
        this.item = item.builtInRegistryHolder();
        this.componentPatch = componentPatch;
        this.componentMap = PatchedDataComponentMap.fromPatch(item.components(), componentPatch);
        this.hash = Objects.hash(this.item, this.componentMap);
    }

    private ItemIdentity(ItemStack itemStack) {
        this(itemStack.getItem(), itemStack.getComponentsPatch());
        this.itemStack = itemStack;
    }

    private ItemIdentity(ItemStackTemplate template) {
        this(template.item().value(), template.components());
    }

    public static ItemIdentity of(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return EMPTY;
        }
        return new ItemIdentity(itemStack);
    }

    public static ItemIdentity of(ItemStackTemplate template) {
        // 物品模板不支持为空
        return new ItemIdentity(template);
    }

    public ItemStack asItemStack() {
        if (this.itemStack == null) {
            this.itemStack = this.createItemStack(1);
        }
        return this.itemStack;
    }

    public ItemStack createItemStack(int count) {
        if (this == EMPTY) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(this.item, count, this.componentPatch);
    }

    public Item getItem() {
        return this.item.value();
    }

    public boolean matches(ItemStack itemStack) {
        if (this == EMPTY) {
            return itemStack.isEmpty();
        }
        return this.is(itemStack.getItem()) && Objects.equals(this.componentMap, itemStack.getComponents());
    }

    public Component getHoverName() {
        return this.asItemStack().getHoverName();
    }

    public int getMaxStackSize() {
        return this.getOrDefault(DataComponents.MAX_STACK_SIZE, 1);
    }

    public boolean isEmpty() {
        return this == EMPTY;
    }

    @Override
    @NullUnmarked
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || obj.getClass() != this.getClass()) {
            return false;
        }
        ItemIdentity that = (ItemIdentity) obj;
        // 快速失败
        if (this.isEmpty() || that.isEmpty() || this.hash != that.hash) {
            // 已经检查两个对象地址值不相等，如果其中一个为空，因为EMPTY只有一个实例，所以两个对象不相等
            return false;
        }
        return Objects.equals(this.item, that.item) && Objects.equals(this.componentMap, that.componentMap);
    }

    @Override
    public int hashCode() {
        return this.hash;
    }

    @Override
    public String toString() {
        return "%s: %s".formatted(this.getItem(), this.componentMap);
    }

    @Override
    public Holder<Item> typeHolder() {
        return this.item;
    }

    @Override
    public @Nullable <T> T get(DataComponentType<? extends T> type) {
        return this.componentMap.get(type);
    }
}
