package ru.itmo.highload_ml.notification.kafka;

import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
class NotificationKafkaConfig {
    @Bean
    DefaultErrorHandler notificationErrors(KafkaTemplate<byte[], byte[]> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, error) -> new TopicPartition(NotificationEventDecoder.DLT, record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        var errors = new DefaultErrorHandler(recoverer, new FixedBackOff(1_000, 2));
        errors.addNotRetryableExceptions(NotificationEventDecoder.InvalidEvent.class);
        return errors;
    }
}
