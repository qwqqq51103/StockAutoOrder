package StockMainAction.devtools.workflow.integration;

import java.util.concurrent.atomic.AtomicReference;

/** 同一 process 內的單一唯讀工具視窗 registry。 */
public final class SingleInstanceWindowRegistry<T> {
    private final AtomicReference<T> current = new AtomicReference<>();

    public T current() { return current.get(); }

    public boolean tryRegister(T window) {
        return current.compareAndSet(null, window);
    }

    public void clear(T expected) {
        if (expected != null) current.compareAndSet(expected, null);
    }
}
