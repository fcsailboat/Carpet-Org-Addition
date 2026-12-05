package boat.carpetorgaddition.wheel;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.jspecify.annotations.NonNull;

import java.util.Iterator;
import java.util.Set;
import java.util.stream.Stream;

public class Counter<E> implements Iterable<E> {
    private final Object2IntMap<E> counter;

    public Counter() {
        this(new Object2IntLinkedOpenHashMap<>());
    }

    public Counter(Object2IntMap<E> counter) {
        this.counter = counter;
    }

    /**
     * 递增元素数量
     */
    public void increment(E element) {
        this.add(element, 1);
    }

    /**
     * 递减元素数量
     */
    public void decrement(E element) {
        this.subtract(element, 1);
    }

    /**
     * 将元素数量减少指定值
     */
    public void subtract(E element, int count) {
        this.add(element, -count);
    }

    public void add(E element, int count) {
        int i = this.counter.getInt(element);
        this.set(element, i + count);
    }

    /**
     * 将集合内一个元素的数量设置为指定值
     *
     * @param element 要修改数量的元素
     * @param count   修改后的数量
     */
    public void set(E element, int count) {
        if (count == 0) {
            this.counter.removeInt(element);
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
    public int getCount(E element) {
        return this.counter.getInt(element);
    }

    public Stream<Object2IntMap.Entry<E>> stream() {
        return this.counter.object2IntEntrySet().stream();
    }

    public Set<E> keySet() {
        return this.counter.keySet();
    }

    public Set<Object2IntMap.Entry<E>> entrySet() {
        return this.counter.object2IntEntrySet();
    }

    @NonNull
    @Override
    public Iterator<E> iterator() {
        return new Iterator<>() {
            private final ObjectIterator<Object2IntMap.Entry<E>> it = counter.object2IntEntrySet().iterator();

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
