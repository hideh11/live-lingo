package io.github.hideh11.livelingo.core;

import java.util.ArrayDeque;

/** Bounded audio queue. Old chunks are discarded explicitly, never processed minutes late. */
public final class LatestQueue<T> {
    private final ArrayDeque<T> values = new ArrayDeque<>();
    private final int capacity;
    private boolean closed;
    public LatestQueue(int capacity) {
        if(capacity < 1) throw new IllegalArgumentException("capacity");
        this.capacity=capacity;
    }
    public synchronized boolean offer(T value) {
        if(closed) return false;
        boolean dropped=values.size() == capacity;
        if(dropped) values.removeFirst();
        values.addLast(value); notifyAll(); return dropped;
    }
    public synchronized T take() throws InterruptedException {
        while(values.isEmpty() && !closed) wait();
        return values.pollFirst();
    }
    public synchronized void clear() { values.clear(); }
    public synchronized void close() { closed=true; values.clear(); notifyAll(); }
}
