
package org.bank.bms.auth.service;

import org.bank.bms.auth.config.KeycloakConfig;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class KeycloakUserService {

    private static final String CONFIGURE_TOTP = "CONFIGURE_TOTP";

    private final KeycloakConfig keycloakConfig;
    private final KeycloakAdminService keycloakAdminService;
    private final RestClient restClient;

    public KeycloakUserService(
            KeycloakConfig keycloakConfig,
            KeycloakAdminService keycloakAdminService
    ) {
        this.keycloakConfig = keycloakConfig;
        this.keycloakAdminService = keycloakAdminService;
        this.restClient = RestClient.create();
    }

    /**
     * Creates a customer in Keycloak.
     *
     * Customers receive:
     * 1. CUSTOMER realm role.
     * 2. CONFIGURE_TOTP required action.
     */
    public String createUser(
            String email,
            String password,
            String firstName,
            String lastName
    ) {

        String keycloakUserId = createKeycloakUser(
                email,
                password,
                firstName,
                lastName,
                true
        );

        keycloakAdminService.assignCustomerRole(keycloakUserId);

        return keycloakUserId;
    }

    /**
     * Creates a user without automatically assigning
     * the CUSTOMER role or TOTP enrollment action.
     *
     * Used by employee creation.
     */
    public String createUserWithoutRole(
            String email,
            String password,
            String firstName,
            String lastName
    ) {

        return createKeycloakUser(
                email,
                password,
                firstName,
                lastName,
                false
        );
    }

    /**
     * Shared Keycloak user creation implementation.
     */
    private String createKeycloakUser(
            String email,
            String password,
            String firstName,
            String lastName,
            boolean requireTotpEnrollment
    ) {

        String adminAccessToken =
                keycloakAdminService.getAdminAccessToken();

        Map<String, Object> user = new HashMap<>();

        user.put("username", email);
        user.put("email", email);
        user.put("firstName", firstName);
        user.put("lastName", lastName);
        user.put("enabled", true);
        user.put("emailVerified", true);

        user.put(
                "credentials",
                List.of(
                        Map.of(
                                "type", "password",
                                "value", password,
                                "temporary", false
                        )
                )
        );

        // Require TOTP enrollment only for customers.
        if (requireTotpEnrollment) {
            user.put(
                    "requiredActions",
                    List.of(CONFIGURE_TOTP)
            );
        }

        ResponseEntity<Void> response = restClient.post()
                .uri(getUsersUrl())
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + adminAccessToken
                )
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity();

        String location = response.getHeaders()
                .getFirst("Location");

        if (location == null) {
            throw new IllegalStateException(
                    "Keycloak did not return the created user location"
            );
        }

        return location.substring(location.lastIndexOf("/") + 1);
    }

    public boolean userExists(String email) {

        String adminAccessToken =
                keycloakAdminService.getAdminAccessToken();

        URI searchUri = UriComponentsBuilder
                .fromUriString(getUsersUrl())
                .queryParam("email", email)
                .build()
                .encode()
                .toUri();

        List<?> users = restClient.get()
                .uri(searchUri)
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + adminAccessToken
                )
                .retrieve()
                .body(List.class);

        return users != null && !users.isEmpty();
    }

    public void deleteUser(String keycloakUserId) {

        String adminAccessToken =
                keycloakAdminService.getAdminAccessToken();

        String userUrl = getUsersUrl() + "/" + keycloakUserId;

        restClient.delete()
                .uri(userUrl)
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + adminAccessToken
                )
                .retrieve()
                .toBodilessEntity();
    }

    // Disable the employee's Keycloak account.
    public void disableUser(String keycloakUserId) {

        updateUserEnabledStatus(keycloakUserId, false);
    }

    // Enable the employee's Keycloak account.
    public void enableUser(String keycloakUserId) {

        updateUserEnabledStatus(keycloakUserId, true);
    }

    // Fetch the existing user and update only the enabled property.
    private void updateUserEnabledStatus(
            String keycloakUserId,
            boolean enabled
    ) {

        String adminAccessToken =
                keycloakAdminService.getAdminAccessToken();

        String userUrl = getUsersUrl() + "/" + keycloakUserId;

        Map<String, Object> user = restClient.get()
                .uri(userUrl)
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + adminAccessToken
                )
                .retrieve()
                .body(Map.class);

        if (user == null) {
            throw new IllegalStateException(
                    "Could not retrieve the Keycloak user"
            );
        }

        user.put("enabled", enabled);

        restClient.put()
                .uri(userUrl)
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + adminAccessToken
                )
                .contentType(MediaType.APPLICATION_JSON)
                .body(user)
                .retrieve()
                .toBodilessEntity();
    }

    private String getUsersUrl() {

        return keycloakConfig.getServerUrl()
                + "/admin/realms/"
                + keycloakConfig.getRealm()
                + "/users";
    }
}
