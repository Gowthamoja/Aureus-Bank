package org.bank.bms.notification.repository;

import org.bank.bms.notification.entity.Notification;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class NotificationRepositoryTest {

    @Autowired private NotificationRepository notificationRepository;
    @Autowired private UserRepository userRepository;

    private User user;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();
        user = userRepository.saveAndFlush(new User("notification-subject-" + suffix,
                "notification-" + suffix + "@example.com"));
    }

    @Test
    void save_generatesIdAndPersistsNotification() {
        Notification saved = notificationRepository.saveAndFlush(notification("Welcome", null));

        assertThat(saved.getId()).isNotNull();
        assertThat(notificationRepository.findById(saved.getId())).isPresent();
        assertThat(saved.getUser().getId()).isEqualTo(user.getId());
    }

    @Test
    void findByUserIdOrderByCreatedAtDesc_returnsOnlyUsersNotificationsNewestFirst() {
        Notification older = notificationRepository.saveAndFlush(notification("Older", null));
        Notification newer = notificationRepository.saveAndFlush(notification("Newer", null));

        List<Notification> result = notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId());

        assertThat(result).extracting(Notification::getId).contains(older.getId(), newer.getId());
        assertThat(result).allMatch(item -> item.getUser().getId().equals(user.getId()));
        assertThat(result).extracting(Notification::getCreatedAt)
                .isSortedAccordingTo((a, b) -> b.compareTo(a));
    }

    @Test
    void findByUserIdAndReadAtIsNullOrderByCreatedAtDesc_excludesReadNotifications() {
        notificationRepository.saveAndFlush(notification("Unread", null));
        notificationRepository.saveAndFlush(notification("Read", OffsetDateTime.now()));

        List<Notification> result = notificationRepository
                .findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(user.getId());

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getTitle()).isEqualTo("Unread");
        assertThat(result.getFirst().getReadAt()).isNull();
    }

    @Test
    void findByUserIdOrderByCreatedAtDesc_returnsEmptyForUserWithoutNotifications() {
        User other = userRepository.saveAndFlush(new User("empty-subject-" + UUID.randomUUID(),
                "empty-" + UUID.randomUUID() + "@example.com"));

        assertThat(notificationRepository.findByUserIdOrderByCreatedAtDesc(other.getId())).isEmpty();
    }

    private Notification notification(String title, OffsetDateTime readAt) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setTitle(title);
        notification.setMessage("Message for " + title);
        notification.setNotificationType(NotificationType.GENERAL);
        notification.setReadAt(readAt);
        return notification;
    }
}
