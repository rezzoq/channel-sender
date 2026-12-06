package notificator.worker;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeliveryAttemptRepository extends MongoRepository<DeliveryAttempt, String> {}