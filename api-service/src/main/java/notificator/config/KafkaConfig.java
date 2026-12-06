package notificator.config;

import notificator.common.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {
    @Bean
    NewTopic notificationsTopic() {
        return TopicBuilder.name(Topics.NOTIFICATIONS).partitions(3).replicas(1).build();
    }
    @Bean
    NewTopic notificationResultsTopic() {
        return TopicBuilder.name(Topics.NOTIFICATION_RESULTS).partitions(3).replicas(1).build();
    }
}