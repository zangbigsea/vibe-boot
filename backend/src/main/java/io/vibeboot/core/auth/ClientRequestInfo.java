package io.vibeboot.core.auth;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 客户端请求环境元数据快照（IP、浏览器、操作系统与原始 User-Agent）。
 *
 * @param ipAddress 客户端 IP 地址
 * @param browser   浏览器类型
 * @param os        操作系统类型
 * @param userAgent 原始 User-Agent 请求头
 */
public record ClientRequestInfo(
        String ipAddress,
        String browser,
        String os,
        String userAgent
) {

    /**
     * 从 HTTP 请求中提取客户端 IP 地址与终端环境信息。
     *
     * @param request HTTP 请求对象
     * @return 解析后的客户端环境快照
     */
    public static ClientRequestInfo from(HttpServletRequest request) {
        if (request == null) {
            return new ClientRequestInfo("unknown", "未知", "未知", null);
        }
        String ip = resolveClientIp(request);
        String rawUa = request.getHeader("User-Agent");
        String ua = (rawUa == null || rawUa.isBlank()) ? null : truncate(rawUa.trim(), 500);
        return new ClientRequestInfo(ip, parseBrowser(ua), parseOs(ua), ua);
    }

    /**
     * 解析客户端真实 IP（优先取 X-Forwarded-For 首段，其次 X-Real-IP，最后 RemoteAddr）。
     */
    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            String first = (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
            if (!first.isEmpty()) {
                return truncate(first, 64);
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return truncate(realIp.trim(), 64);
        }
        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr != null && !remoteAddr.isBlank()) {
            return truncate(remoteAddr.trim(), 64);
        }
        return "unknown";
    }

    /**
     * 零依赖解析浏览器名称。
     */
    public static String parseBrowser(String ua) {
        if (ua == null || ua.isBlank()) {
            return "未知";
        }
        if (ua.contains("Edg/")) {
            return "Edge";
        }
        if (ua.contains("OPR/") || ua.contains("Opera")) {
            return "Opera";
        }
        if (ua.contains("Chrome/")) {
            return "Chrome";
        }
        if (ua.contains("Firefox/")) {
            return "Firefox";
        }
        if (ua.contains("Safari/")) {
            return "Safari";
        }
        if (ua.contains("curl/")) {
            return "curl";
        }
        if (ua.contains("PostmanRuntime")) {
            return "Postman";
        }
        return "其他";
    }

    /**
     * 零依赖解析操作系统名称。
     */
    public static String parseOs(String ua) {
        if (ua == null || ua.isBlank()) {
            return "未知";
        }
        if (ua.contains("Windows NT")) {
            return "Windows";
        }
        if (ua.contains("Android")) {
            return "Android";
        }
        if (ua.contains("iPhone") || ua.contains("iPad") || ua.contains("iPod")) {
            return "iOS";
        }
        if (ua.contains("Mac OS X") || ua.contains("Macintosh")) {
            return "macOS";
        }
        if (ua.contains("Linux")) {
            return "Linux";
        }
        return "其他";
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }
}
