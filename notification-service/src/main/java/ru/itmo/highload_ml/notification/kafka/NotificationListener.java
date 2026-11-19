package ru.itmo.highload_ml.notification.kafka;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.notification.application.Notifications;

@Component
@RequiredArgsConstructor
class NotificationListener {
    private final NotificationEventDecoder decoder;
    private final Notifications notifications;

    @KafkaListener(topics = {NotificationEventDecoder.RUN_TOPIC, NotificationEventDecoder.MODEL_TOPIC})
    void receive(ConsumerRecord<byte[], byte[]> record) {
        notifications.receive(decoder.decode(record));
    }
}
