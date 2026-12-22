package boat.carpetorgaddition.wheel;

import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.jspecify.annotations.NonNull;

import java.util.Iterator;
import java.util.Set;
import java.util.stream.Stream;

@SuppressWarnings("unused")
public class LongCounter<E> implements Iterable<E> {
    private final Object2LongMap<E> counter;

    public LongCounter() {
        this.counter = new Object2LongLinkedOpenHashMap<>();
    }

    /**
     * 递增元素数量
     */
    public void increment(E element) {
        this.add(element, 1L);
    }

    /**
     * 递减元素数量
     */
    public void decrement(E element) {
        this.subtract(element, 1L);
    }

    /**
     * 将元素数量减少指定值
     */
    public void subtract(E element, long count) {
        this.add(element, -count);
    }

    public void add(E element, long count) {
        long currentCount = this.counter.getLong(element);
        this.set(element, currentCount + count);
    }

    /**
     * 将集合内一个元素的数量设置为指定值
     *
     * @param element 要修改数量的元素
     * @param count   修改后的数量
     */
    public void set(E element, long count) {
        if (count == 0L) {
            this.counter.removeLong(element);
        } else {
            this.counter.put(element, count);
        }
    }

    /**
     * 获取一个元素在集合内的数量
     *
     * @param element 要获取数量的元素
     * @return 此元素在计数器内的数量
     */
    public long getCount(E element) {
        return this.counter.getLong(element);
    }

    public Stream<Object2LongMap.Entry<E>> stream() {
        return this.counter.object2LongEntrySet().stream();
    }

    public Set<E> keySet() {
        return this.counter.keySet();
    }

    public Set<Object2LongMap.Entry<E>> entrySet() {
        return this.counter.object2LongEntrySet();
    }

    @NonNull
    @Override
    public Iterator<E> iterator() {
        return new Iterator<>() {
            private final ObjectIterator<Object2LongMap.Entry<E>> it = counter.object2LongEntrySet().iterator();

            @Override
            public boolean hasNext() {
                return this.it.hasNext();
            }

            @Override
            public E next() {
                return this.it.next().getKey();
            }
        };
    }

    @Override
    public String toString() {
        return this.counter.toString();
    }
}
