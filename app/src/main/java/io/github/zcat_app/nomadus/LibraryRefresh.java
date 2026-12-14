package io.github.zcat_app.nomadus;

import java.net.URI;

/**
 * Single-use handoff for a discovery result that may be too large for a Binder transaction.
 * The player may consult the new endpoint first. The reader consumes the catalog on return.
 * After process death the existing startup path discovers the persisted server again.
 */
final class LibraryRefresh<T> {
    private int task;
    private URI server;
    private T result;

    void publish(int task, URI server, T result) {
        this.task = task;
        this.server = server;
        this.result = result;
    }

    T peek(int task, URI server) {
        return this.task == task && server.equals(this.server) ? result : null;
    }

    T take(int task, URI server) {
        T current = peek(task, server);
        if (current != null) {
            result = null;
            this.server = null;
        }
        return current;
    }
}
