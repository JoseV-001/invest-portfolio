package com.invest.security;

import jakarta.servlet.http.HttpServletRequest;

public final class ClientIpResolver {

    private ClientIpResolver() {}

    public static String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String cfIp = firstValidIp(request.getHeader("CF-Connecting-IP"));
        if (cfIp != null) {
            return cfIp;
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            for (String part : xff.split(",")) {
                String candidate = firstValidIp(part);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        String realIp = firstValidIp(request.getHeader("X-Real-IP"));
        if (realIp != null) {
            return realIp;
        }
        String remote = request.getRemoteAddr();
        return (remote != null && !remote.isBlank()) ? remote.trim() : "unknown";
    }

    private static String firstValidIp(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "unknown".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
    }
}
