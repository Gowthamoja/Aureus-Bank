package org.bank.bms.audit.util;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuditUtilsTest {

    @Test
    void getClientIpAddress_shouldReturnRemoteAddress() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("192.0.2.45");

        assertThat(AuditUtils.getClientIpAddress(request)).isEqualTo("192.0.2.45");
    }

    @Test
    void getClientIpAddress_shouldReturnIpv6AddressWithoutModification() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("2001:db8::1");

        assertThat(AuditUtils.getClientIpAddress(request)).isEqualTo("2001:db8::1");
    }

    @Test
    void getClientIpAddress_shouldReturnNullWhenServletRequestHasNoRemoteAddress() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn(null);

        assertThat(AuditUtils.getClientIpAddress(request)).isNull();
    }
}
