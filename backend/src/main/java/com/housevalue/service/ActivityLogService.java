package com.housevalue.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityLogService {

    private final JdbcTemplate jdbcTemplate;

    public void record(HttpServletRequest req, String eventType, String summary, String queryText, Integer resultCount) {
        try {
            String ip = extractMaskedIp(req);
            String device = detectDevice(req);
            String referer = req != null ? truncate(req.getHeader("Referer"), 200) : null;
            jdbcTemplate.update("""
                    INSERT INTO site_activity_log (event_type, client_ip, device_type, summary, query_text, result_count, referer)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, eventType, ip, device, truncate(summary, 300), truncate(queryText, 300), resultCount, referer);
        } catch (Exception e) {
            log.debug("Activity log insert skipped: {}", e.getMessage());
        }
    }

    public List<Map<String, Object>> getRecentLogs(int limit, String eventType) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        if (eventType != null && !eventType.isBlank() && !"ALL".equalsIgnoreCase(eventType)) {
            return jdbcTemplate.queryForList("""
                    SELECT
                        id,
                        event_type,
                        client_ip,
                        device_type,
                        summary,
                        query_text,
                        result_count,
                        TO_CHAR(created_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI:SS') AS created_kst
                    FROM site_activity_log
                    WHERE event_type = ?
                    ORDER BY created_at DESC
                    LIMIT ?
                    """, eventType.toUpperCase(), safeLimit);
        }
        return jdbcTemplate.queryForList("""
                SELECT
                    id,
                    event_type,
                    client_ip,
                    device_type,
                    summary,
                    query_text,
                    result_count,
                    TO_CHAR(created_at AT TIME ZONE 'Asia/Seoul', 'YYYY-MM-DD HH24:MI:SS') AS created_kst
                FROM site_activity_log
                ORDER BY created_at DESC
                LIMIT ?
                """, safeLimit);
    }

    private String extractMaskedIp(HttpServletRequest req) {
        if (req == null) return "unknown";
        String xff = req.getHeader("X-Forwarded-For");
        String raw = (xff != null && !xff.isBlank()) ? xff.split(",")[0].trim() : req.getRemoteAddr();
        if (raw == null || raw.isBlank()) return "unknown";
        String[] parts = raw.split("\\.");
        if (parts.length == 4) {
            return parts[0] + "." + parts[1] + "." + parts[2] + ".*";
        }
        return raw.length() > 20 ? raw.substring(0, 20) + "..." : raw;
    }

    private String detectDevice(HttpServletRequest req) {
        if (req == null) return "Unknown";
        String ua = req.getHeader("User-Agent");
        if (ua == null) return "Unknown";
        String lower = ua.toLowerCase();
        if (lower.contains("mobile") || lower.contains("android") || lower.contains("iphone")) return "Mobile";
        if (lower.contains("ipad") || lower.contains("tablet")) return "Tablet";
        return "Desktop";
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
}
