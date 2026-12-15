package com.housevalue.controller;

import com.housevalue.service.ActivityLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class VisitStatsController {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private final JdbcTemplate jdbcTemplate;
    private final ActivityLogService activityLogService;

    /** 오늘 방문자 수 1 증가 후 오늘/누적 방문자 수 반환 (동일 IP 1일 1회 중복 차단) */
    @PostMapping("/stats/visit")
    public Map<String, Long> recordVisit(HttpServletRequest req) {
        LocalDate today = LocalDate.now(KST);
        String clientIp = extractClientIp(req);
        int inserted = jdbcTemplate.update("""
                INSERT INTO site_daily_unique_visitor (visit_date, client_ip)
                VALUES (?, ?)
                ON CONFLICT (visit_date, client_ip) DO NOTHING
                """, today, clientIp);
        if (inserted > 0) {
            jdbcTemplate.update("""
                    INSERT INTO site_visit_stats (visit_date, visit_count)
                    VALUES (?, 1)
                    ON CONFLICT (visit_date)
                    DO UPDATE SET visit_count = site_visit_stats.visit_count + 1
                    """, today);
            activityLogService.record(req, "VISIT", "집핀 사이트 접속 (신규 방문)", null, null);
        }
        return queryCounts(today);
    }

    private String extractClientIp(HttpServletRequest req) {
        if (req == null) return "unknown";
        String xff = req.getHeader("X-Forwarded-For");
        String raw = (xff != null && !xff.isBlank()) ? xff.split(",")[0].trim() : req.getRemoteAddr();
        if (raw == null || raw.isBlank()) return "unknown";
        return raw.length() > 64 ? raw.substring(0, 64) : raw;
    }

    /** 오늘/누적 방문자 수 조회 (증가 없음) */
    @GetMapping("/stats/visit")
    public Map<String, Long> getVisitStats() {
        return queryCounts(LocalDate.now(KST));
    }

    /** 접속·검색 활동 로그 JSON 조회 (관리자용) */
    @GetMapping("/admin/logs")
    public Map<String, Object> getActivityLogs(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "ALL") String type
    ) {
        Map<String, Long> visits = queryCounts(LocalDate.now(KST));
        List<Map<String, Object>> logs = activityLogService.getRecentLogs(limit, type);
        return Map.of(
                "todayVisits", visits.get("todayCount"),
                "totalVisits", visits.get("totalCount"),
                "count", logs.size(),
                "logs", logs
        );
    }

    /** 브라우저에서 바로 보는 접속·검색 로그 대시보드 */
    @GetMapping(value = "/admin/logs/view", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public String viewActivityLogs(
            @RequestParam(defaultValue = "80") int limit,
            @RequestParam(defaultValue = "ALL") String type
    ) {
        Map<String, Long> visits = queryCounts(LocalDate.now(KST));
        List<Map<String, Object>> logs = activityLogService.getRecentLogs(limit, type);
        StringBuilder rows = new StringBuilder();
        for (Map<String, Object> row : logs) {
            String ev = String.valueOf(row.getOrDefault("event_type", ""));
            String badgeColor = switch (ev) {
                case "VISIT" -> "#2563eb";
                case "CHAT_SEARCH" -> "#7c3aed";
                default -> "#059669";
            };
            String badgeLabel = switch (ev) {
                case "VISIT" -> "접속";
                case "CHAT_SEARCH" -> "AI검색";
                default -> "조건조회";
            };
            String detail = row.get("query_text") != null && !String.valueOf(row.get("query_text")).isBlank()
                    ? "<b>\"" + esc(row.get("query_text")) + "\"</b><br><span style='color:#64748b;font-size:12px'>" + esc(row.get("summary")) + "</span>"
                    : esc(row.get("summary"));
            rows.append("<tr>")
                    .append("<td style='white-space:nowrap;color:#475569'>").append(esc(row.get("created_kst"))).append("</td>")
                    .append("<td><span style='background:").append(badgeColor).append(";color:#fff;padding:2px 8px;border-radius:999px;font-size:11px;font-weight:700'>").append(badgeLabel).append("</span></td>")
                    .append("<td style='font-family:monospace;color:#334155'>").append(esc(row.get("client_ip"))).append("</td>")
                    .append("<td>").append(esc(row.get("device_type"))).append("</td>")
                    .append("<td>").append(detail).append("</td>")
                    .append("<td style='text-align:right;font-weight:700'>").append(row.get("result_count") != null ? row.get("result_count") + "건" : "-").append("</td>")
                    .append("</tr>");
        }
        return """
                <!doctype html>
                <html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <title>집핀(ZIPPIN) 접속 · 검색 로그</title>
                <style>
                  body{font-family:-apple-system,BlinkMacSystemFont,'Pretendard',sans-serif;background:#f8fafc;color:#0f172a;margin:0;padding:20px}
                  .wrap{max-width:1100px;margin:0 auto}
                  .top{display:flex;flex-wrap:wrap;gap:12px;align-items:center;justify-content:space-between;margin-bottom:16px}
                  .cards{display:flex;gap:10px;flex-wrap:wrap}
                  .card{background:#fff;border:1px solid #e2e8f0;border-radius:12px;padding:12px 18px;box-shadow:0 1px 2px rgba(0,0,0,.04)}
                  .card small{color:#64748b;font-size:12px;display:block}
                  .card b{font-size:20px;color:#1d4ed8}
                  .tabs a{display:inline-block;padding:6px 12px;border-radius:8px;text-decoration:none;font-size:13px;font-weight:700;background:#e2e8f0;color:#334155;margin-right:6px}
                  .tabs a.active{background:#0f172a;color:#fff}
                  table{width:100%;border-collapse:collapse;background:#fff;border-radius:12px;overflow:hidden;border:1px solid #e2e8f0;font-size:13px}
                  th,td{padding:10px 12px;border-bottom:1px solid #f1f5f9;text-align:left;vertical-align:top}
                  th{background:#f1f5f9;color:#475569;font-weight:700}
                </style></head><body><div class="wrap">
                  <div class="top">
                    <h2 style="margin:0">집핀(ZIPPIN) 실시간 접속 · 검색 로그</h2>
                    <div class="cards">
                      <div class="card"><small>오늘 방문자 (KST)</small><b>""" + visits.get("todayCount") + """
                      명</b></div>
                      <div class="card"><small>누적 방문자</small><b>""" + visits.get("totalCount") + """
                      명</b></div>
                    </div>
                  </div>
                  <div class="tabs" style="margin-bottom:12px">
                    <a href="?type=ALL" class=\"""" + ("ALL".equalsIgnoreCase(type) ? "active" : "") + """
                    \">전체</a>
                    <a href="?type=VISIT" class=\"""" + ("VISIT".equalsIgnoreCase(type) ? "active" : "") + """
                    \">접속</a>
                    <a href="?type=CHAT_SEARCH" class=\"""" + ("CHAT_SEARCH".equalsIgnoreCase(type) ? "active" : "") + """
                    \">AI 자연어 검색</a>
                    <a href="?type=SIMULATE" class=\"""" + ("SIMULATE".equalsIgnoreCase(type) ? "active" : "") + """
                    \">조건 조회</a>
                    <a href="javascript:location.reload()" style="background:#2563eb;color:#fff">새로고침</a>
                  </div>
                  <table><thead><tr><th>시간 (KST)</th><th>유형</th><th>IP</th><th>기기</th><th>검색 / 활동 내용</th><th style="text-align:right">결과</th></tr></thead>
                  <tbody>""" + (rows.isEmpty() ? "<tr><td colspan='6' style='text-align:center;color:#94a3b8;padding:32px'>아직 기록된 로그가 없습니다.</td></tr>" : rows) + """
                  </tbody></table>
                </div></body></html>""";
    }

    private String esc(Object o) {
        if (o == null) return "";
        return String.valueOf(o).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private Map<String, Long> queryCounts(LocalDate today) {
        Long todayCount = jdbcTemplate.queryForObject(
                "SELECT COALESCE((SELECT visit_count FROM site_visit_stats WHERE visit_date = ?), 0)",
                Long.class,
                today
        );
        Long totalCount = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(visit_count), 0) FROM site_visit_stats",
                Long.class
        );
        return Map.of(
                "todayCount", todayCount != null ? todayCount : 0L,
                "totalCount", totalCount != null ? totalCount : 0L
        );
    }
}
