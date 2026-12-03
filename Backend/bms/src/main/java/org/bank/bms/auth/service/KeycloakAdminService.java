
package org.bank.bms.auth.service;

import org.bank.bms.auth.config.KeycloakConfig;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class KeycloakAdminService {

    private final KeycloakConfig keycloakConfig;
    private final RestClient restClient;

    public KeycloakAdminService(KeycloakConfig keycloakConfig) {
        this.keycloakConfig = keycloakConfig;
        this.restClient = RestClient.create();
    }

    public String getAdminAccessToken() {

        String tokenUrl = keycloakConfig.getServerUrl()
                + "/realms/"
                + keycloakConfig.getRealm()
                + "/protocol/openid-connect/token";

        LinkedMultiValueMap<String, String> formData =
                new LinkedMultiValueMap<>();

        formData.add("grant_type", "client_credentials");
        formData.add("client_id", keycloakConfig.getAdminClientId());
        formData.add("client_secret", keycloakConfig.getAdminClientSecret());

        Map<String, Object> response = restClient.post()
                .uri(tokenUrl)
                .header(
                        "Content-Type",
                        "application/x-www-form-urlencoded"
                )
                .body(formData)
                .retrieve()
                .body(Map.class);

        if (response == null || response.get("access_token") == null) {
            throw new IllegalStateException(
                    "Failed to obtain access token from Keycloak"
            );
        }

        return response.get("access_token").toString();
    }

    public void assignCustomerRole(String keycloakUserId) {

        assignRealmRole(keycloakUserId, "CUSTOMER");
    }

    public void assignRealmRole(
            String keycloakUserId,
            String roleName
    ) {

        String adminAccessToken = getAdminAccessToken();

        // Step 1: Fetch the requested realm role from Keycloak.
        String rolesUrl = keycloakConfig.getServerUrl()
                + "/admin/realms/"
                + keycloakConfig.getRealm()
                + "/roles/"
                + roleName;

        Map<String, Object> role = restClient.get()
                .uri(rolesUrl)
                .header(
                        "Authorization",
                        "Bearer " + adminAccessToken
                )
                .retrieve()
                .body(Map.class);

        if (role == null || role.get("id") == null) {
            throw new IllegalStateException(
                    roleName + " role was not found in Keycloak"
            );
        }

        // Step 2: Assign the requested role to the user.
        String roleMappingUrl = keycloakConfig.getServerUrl()
                + "/admin/realms/"
                + keycloakConfig.getRealm()
                + "/users/"
                + keycloakUserId
                + "/role-mappings/realm";

        restClient.post()
                .uri(roleMappingUrl)
                .header(
                        "Authorization",
                        "Bearer " + adminAccessToken
                )
                .body(List.of(role))
                .retrieve()
                .toBodilessEntity();
    }
}
