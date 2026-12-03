package org.bank.bms.notification.repository;

import org.bank.bms.notification.entity.Notification;
import org.bank.bms.notification.entity.NotificationChannel;
import org.bank.bms.notification.entity.NotificationDelivery;
import org.bank.bms.notification.entity.NotificationDeliveryStatus;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class NotificationDeliveryRepositoryTest {

    @Autowired private NotificationDeliveryRepository deliveryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private UserRepository userRepository;

    private Notification notification;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();
        User user = userRepository.saveAndFlush(new User("delivery-subject-" + suffix,
                "delivery-" + suffix + "@example.com"));
        notification = new Notification();
        notification.setUser(user);
        notification.setTitle("Transaction update");
        notification.setMessage("Your transaction was processed");
        notification.setNotificationType(NotificationType.TRANSACTION);
        notification = notificationRepository.saveAndFlush(notification);
    }

    @Test
    void save_generatesIdAndUsesPendingStatusByDefault() {
        NotificationDelivery delivery = createDelivery(NotificationChannel.EMAIL, "customer@example.com");

        NotificationDelivery saved = deliveryRepository.saveAndFlush(delivery);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getStatus()).isEqualTo(NotificationDeliveryStatus.PENDING);
        assertThat(saved.getNotification().getId()).isEqualTo(notification.getId());
    }

    @Test
    void findByNotificationId_returnsAllDeliveryChannelsForNotification() {
        deliveryRepository.saveAndFlush(createDelivery(NotificationChannel.EMAIL, "customer@example.com"));
        deliveryRepository.saveAndFlush(createDelivery(NotificationChannel.SMS, "+919876543210"));

        List<NotificationDelivery> result = deliveryRepository.findByNotificationId(notification.getId());

        assertThat(result).hasSize(2);
        assertThat(result).extracting(NotificationDelivery::getChannel)
                .containsExactlyInAnyOrder(NotificationChannel.EMAIL, NotificationChannel.SMS);
    }

    private NotificationDelivery createDelivery(NotificationChannel channel, String recipient) {
        NotificationDelivery delivery = new NotificationDelivery();
        delivery.setNotification(notification);
        delivery.setChannel(channel);
        delivery.setRecipient(recipient);
        return delivery;
    }
}
