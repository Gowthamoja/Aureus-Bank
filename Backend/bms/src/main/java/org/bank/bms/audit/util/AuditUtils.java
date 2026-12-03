package org.bank.bms.audit.util;

import jakarta.servlet.http.HttpServletRequest;

public final class AuditUtils {

    private AuditUtils() {
    }

    public static String getClientIpAddress(HttpServletRequest request) {

        return request.getRemoteAddr();
    }
}
