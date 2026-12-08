package notificator.worker;

import notificator.common.NotificationEvent;
import notificator.common.NotificationResult;
import notificator.common.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

@Configuration
public class KafkaErrorConfig {

    @Bean
    NewTopic notificationsDltTopic() {
        return TopicBuilder.name(Topics.NOTIFICATIONS_DLT).partitions(3).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, Object> kafka) {
        // партицию не фиксируем (-1), кафка выберет сама
        var toDlt = new DeadLetterPublishingRecoverer(kafka,
                (record, ex) -> new TopicPartition(Topics.NOTIFICATIONS_DLT, -1));

        // когда попытки закончились, кладём в DLT и сообщаем, что доставка не удалась
        ConsumerRecordRecoverer recoverer = (record, ex) -> {
            toDlt.accept(record, ex);
            if (record.value() instanceof NotificationEvent event) {
                kafka.send(Topics.NOTIFICATION_RESULTS, event.notificationId().toString(),
                        new NotificationResult(event.notificationId(), false));
            }
        };

        // 4 повтора: паузы 1с, 2с, 4с, 8с
        var backOff = new ExponentialBackOffWithMaxRetries(4);
        backOff.setInitialInterval(1000);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(10000);

        return new DefaultErrorHandler(recoverer, backOff);
    }
}