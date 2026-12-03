package org.bank.bms.auth.service;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.bank.bms.auth.config.KeycloakConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeycloakAdminServiceTest {

    private MockWebServer mockWebServer;
    private KeycloakAdminService keycloakAdminService;

    @BeforeEach
    void setUp() throws Exception {
        mockWebServer = new MockWebServer();
        mockWebServer.start();

        KeycloakConfig config = new KeycloakConfig();
        ReflectionTestUtils.setField(
                config, "serverUrl",
                mockWebServer.url("/").toString().replaceAll("/$", "")
        );
        ReflectionTestUtils.setField(config, "realm", "bms");
        ReflectionTestUtils.setField(config, "adminClientId", "admin-client");
        ReflectionTestUtils.setField(config, "adminClientSecret", "test-secret");

        keycloakAdminService = new KeycloakAdminService(config);
    }

    @AfterEach
    void tearDown() throws Exception {
        mockWebServer.shutdown();
    }

    @Test
    void getAdminAccessToken_returnsTokenAndUsesClientCredentials() throws Exception {
        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""
                        {
                          "access_token": "test-access-token",
                          "expires_in": 300
                        }
                        """));

        assertEquals("test-access-token", keycloakAdminService.getAdminAccessToken());

        RecordedRequest request = mockWebServer.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals(
                "/realms/bms/protocol/openid-connect/token",
                request.getPath()
        );
        String body = request.getBody().readUtf8();
        assertTrue(body.contains("grant_type=client_credentials"));
        assertTrue(body.contains("client_id=admin-client"));
        assertTrue(body.contains("client_secret=test-secret"));
    }

    @Test
    void getAdminAccessToken_throwsWhenResponseHasNoAccessToken() {
        mockWebServer.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""
                        {
                          "expires_in": 300
                        }
                        """));

        assertThrows(
                IllegalStateException.class,
                () -> keycloakAdminService.getAdminAccessToken()
        );
    }

    @Test
    void getAdminAccessToken_propagatesKeycloakHttpErrors() {
        mockWebServer.enqueue(new MockResponse().setResponseCode(401));

        assertThrows(
                RuntimeException.class,
                () -> keycloakAdminService.getAdminAccessToken()
        );
    }
}
