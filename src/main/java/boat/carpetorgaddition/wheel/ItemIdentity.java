package boat.carpetorgaddition.wheel;

import net.minecraft.core.Holder;
import net.minecraft.core.TypedInstance;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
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
    private final PatchedDataComponentMap componentMap;
    @Nullable
    private ItemStack itemStack;
    public static final ItemIdentity EMPTY = new ItemIdentity(ItemStack.EMPTY);

    public ItemIdentity(Item item, DataComponentPatch componentPatch) {
        this.item = BuiltInRegistries.ITEM.createIntrusiveHolder(item);
        this.componentPatch = componentPatch;
        this.componentMap = PatchedDataComponentMap.fromPatch(item.components(), componentPatch);
    }

    public ItemIdentity(ItemStack itemStack) {
        this(itemStack.getItem(), itemStack.getComponentsPatch());
        this.itemStack = itemStack;
    }

    @SuppressWarnings("unused")
    public ItemIdentity(ItemStackTemplate template) {
        this(template.item().value(), template.components());
    }

    public ItemStack asItemStack() {
        return this.asItemStack(1);
    }

    public ItemStack asItemStack(int count) {
        if (this.itemStack == null) {
            this.itemStack = new ItemStack(this.item, count, this.componentPatch);
        }
        return this.itemStack;
    }

    public Item getItem() {
        return item.value();
    }

    public boolean is(ItemStack itemStack) {
        return this.is(itemStack.getItem()) && Objects.equals(this.componentMap, itemStack.getComponents());
    }

    public Component getHoverName() {
        return this.asItemStack().getHoverName();
    }

    public int getMaxCount() {
        return this.getOrDefault(DataComponents.MAX_STACK_SIZE, 1);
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
        return Objects.equals(this.item, that.item) && Objects.equals(this.componentPatch, that.componentPatch);
    }

    @Override
    public int hashCode() {
        return Objects.hash(item, componentPatch);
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
