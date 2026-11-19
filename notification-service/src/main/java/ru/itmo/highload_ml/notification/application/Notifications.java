package ru.itmo.highload_ml.notification.application;

import java.util.List;
import java.util.UUID;

public record Notifications(Store store) {
    public interface Store {
        void insertIfAbsent(Notification notification);

        List<Notification> findByRecipient(UUID recipientId, long offset, int limit);
    }

    public void receive(Notification notification) {
        store.insertIfAbsent(notification);
    }

    public List<Notification> list(UUID recipientId, int page, int size) {
        return store.findByRecipient(recipientId, (long) page * size, size);
    }
}
