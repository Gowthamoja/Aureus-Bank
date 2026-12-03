
package org.bank.bms.auth.service;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.bank.bms.auth.config.KeycloakConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KeycloakUserServiceTest {

    private MockWebServer mockWebServer;
    private KeycloakAdminService keycloakAdminService;
    private KeycloakUserService keycloakUserService;

    @BeforeEach
    void setUp() throws Exception {

        mockWebServer = new MockWebServer();
        mockWebServer.start();

        KeycloakConfig config = new KeycloakConfig();

        ReflectionTestUtils.setField(
                config,
                "serverUrl",
                mockWebServer.url("/")
                        .toString()
                        .replaceAll("/$", "")
        );

        ReflectionTestUtils.setField(
                config,
                "realm",
                "bms"
        );

        keycloakAdminService = mock(KeycloakAdminService.class);

        when(keycloakAdminService.getAdminAccessToken())
                .thenReturn("test-access-token");

        keycloakUserService = new KeycloakUserService(
                config,
                keycloakAdminService
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        mockWebServer.shutdown();
    }

    @Test
    void createUser_createsCustomerWithTotpRequiredActionAndAssignsRole()
            throws Exception {

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(201)
                .addHeader(
                        "Location",
                        mockWebServer.url(
                                "/admin/realms/bms/users/user-123"
                        ).toString()
                ));

        String userId = keycloakUserService.createUser(
                "test@example.com",
                "Password123!",
                "Test",
                "User"
        );

        assertEquals("user-123", userId);

        RecordedRequest request = mockWebServer.takeRequest();

        assertEquals("POST", request.getMethod());
        assertEquals(
                "/admin/realms/bms/users",
                request.getPath()
        );

        assertEquals(
                "Bearer test-access-token",
                request.getHeader("Authorization")
        );

        String body = request.getBody().readUtf8();

        assertTrue(body.contains("test@example.com"));
        assertTrue(body.contains("Password123!"));
        assertTrue(body.contains("\"firstName\":\"Test\""));
        assertTrue(body.contains("\"lastName\":\"User\""));

        assertTrue(
                body.contains("\"requiredActions\":[\"CONFIGURE_TOTP\"]"),
                "Customer must receive CONFIGURE_TOTP required action"
        );

        verify(keycloakAdminService)
                .assignCustomerRole("user-123");
    }

    @Test
    void createUserWithoutRole_createsEmployeeWithoutTotpRequiredAction()
            throws Exception {

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(201)
                .addHeader(
                        "Location",
                        mockWebServer.url(
                                "/admin/realms/bms/users/employee-123"
                        ).toString()
                ));

        String userId = keycloakUserService.createUserWithoutRole(
                "employee@example.com",
                "Password123!",
                "Employee",
                "User"
        );

        assertEquals("employee-123", userId);

        RecordedRequest request = mockWebServer.takeRequest();

        assertEquals("POST", request.getMethod());

        String body = request.getBody().readUtf8();

        assertTrue(body.contains("employee@example.com"));

        assertFalse(
                body.contains("requiredActions"),
                "Employee must not receive CONFIGURE_TOTP automatically"
        );

        verify(keycloakAdminService, never())
                .assignCustomerRole(anyString());
    }

    @Test
    void createUserWithoutRole_throwsWhenLocationHeaderIsMissing() {

        mockWebServer.enqueue(
                new MockResponse().setResponseCode(201)
        );

        assertThrows(
                IllegalStateException.class,
                () -> keycloakUserService.createUserWithoutRole(
                        "test@example.com",
                        "Password123!",
                        "Test",
                        "User"
                )
        );
    }

    @Test
    void userExists_returnsTrueWhenKeycloakReturnsAUser() {

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""
                        [
                          {
                            "id": "user-123",
                            "username": "test@example.com",
                            "email": "test@example.com"
                          }
                        ]
                        """));

        assertTrue(
                keycloakUserService.userExists("test@example.com")
        );
    }

    @Test
    void userExists_returnsFalseWhenKeycloakReturnsAnEmptyList() {

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("[]"));

        assertFalse(
                keycloakUserService.userExists("test@example.com")
        );
    }

    @Test
    void deleteUser_sendsAuthenticatedDeleteRequest()
            throws Exception {

        mockWebServer.enqueue(
                new MockResponse().setResponseCode(204)
        );

        keycloakUserService.deleteUser("user-123");

        RecordedRequest request = mockWebServer.takeRequest();

        assertEquals("DELETE", request.getMethod());

        assertEquals(
                "/admin/realms/bms/users/user-123",
                request.getPath()
        );

        assertEquals(
                "Bearer test-access-token",
                request.getHeader("Authorization")
        );
    }

    @Test
    void disableUser_fetchesUserAndUpdatesEnabledToFalse()
            throws Exception {

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""
                        {
                          "id": "user-123",
                          "username": "employee@example.com",
                          "enabled": true
                        }
                        """));

        mockWebServer.enqueue(
                new MockResponse().setResponseCode(204)
        );

        keycloakUserService.disableUser("user-123");

        RecordedRequest get = mockWebServer.takeRequest();
        RecordedRequest put = mockWebServer.takeRequest();

        assertEquals("GET", get.getMethod());
        assertEquals("PUT", put.getMethod());

        assertTrue(
                put.getBody().readUtf8()
                        .contains("\"enabled\":false")
        );
    }

    @Test
    void enableUser_fetchesUserAndUpdatesEnabledToTrue()
            throws Exception {

        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""
                        {
                          "id": "user-123",
                          "username": "employee@example.com",
                          "enabled": false
                        }
                        """));

        mockWebServer.enqueue(
                new MockResponse().setResponseCode(204)
        );

        keycloakUserService.enableUser("user-123");

        mockWebServer.takeRequest();

        RecordedRequest put = mockWebServer.takeRequest();

        assertEquals("PUT", put.getMethod());

        assertTrue(
                put.getBody().readUtf8()
                        .contains("\"enabled\":true")
        );
    }
}
