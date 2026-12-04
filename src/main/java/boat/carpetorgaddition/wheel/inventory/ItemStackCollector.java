package boat.carpetorgaddition.wheel.inventory;

import boat.carpetorgaddition.wheel.ItemIdentity;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.function.Consumer;

@NullMarked
public class ItemStackCollector {
    private final Object2IntOpenHashMap<ItemIdentity> collector = new Object2IntOpenHashMap<>();

    public void collect(ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return;
        }
        this.collector.addTo(new ItemIdentity(itemStack), itemStack.getCount());
    }

    public void collect(ItemStackTemplate template) {
        if (template.count() == 0) {
            return;
        }
        this.collector.addTo(new ItemIdentity(template), template.count());
    }

    public ItemStack poll() {
        if (this.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Object2IntMap.Entry<ItemIdentity> entry = this.collector.object2IntEntrySet().iterator().next();
        ItemIdentity identity = entry.getKey();
        int count = Math.min(entry.getIntValue(), identity.getMaxStackSize());
        ItemStack result = identity.createItemStack(count);
        int remaining = entry.getIntValue() - count;
        if (remaining > 0) {
            this.collector.put(identity, remaining);
        } else if (remaining == 0) {
            this.collector.removeInt(identity);
        } else {
            throw new IllegalStateException("Negative remaining count for %s (remaining=%d)".formatted(identity, remaining));
        }
        return result;
    }

    public void drain(Consumer<ItemStack> consumer) {
        ItemStack itemStack;
        while (!(itemStack = this.poll()).isEmpty()) {
            consumer.accept(itemStack);
        }
        if (!this.isEmpty()) {
            throw new IllegalStateException("Collector not empty after take");
        }
    }

    public boolean isEmpty() {
        return this.collector.isEmpty();
    }

    public Container asInventory() {
        ArrayList<ItemStack> list = new ArrayList<>(27);
        for (Object2IntMap.Entry<ItemIdentity> entry : this.entrySet()) {
            int remaining = entry.getIntValue();
            while (remaining > 0) {
                ItemIdentity identity = entry.getKey();
                int count = Math.min(remaining, identity.getMaxStackSize());
                ItemStack result = identity.createItemStack(count);
                list.add(result);
                remaining -= count;
            }
        }
        return ImmutableInventory.of(list);
    }

    public ObjectSet<Object2IntMap.Entry<ItemIdentity>> entrySet() {
        return this.collector.object2IntEntrySet();
    }
}
