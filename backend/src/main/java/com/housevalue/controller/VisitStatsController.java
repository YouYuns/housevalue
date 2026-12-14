package com.housevalue.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class VisitStatsController {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private final JdbcTemplate jdbcTemplate;

    /** 오늘 방문자 수 1 증가 후 오늘/누적 방문자 수 반환 (세션당 1회 호출) */
    @PostMapping("/visit")
    public Map<String, Long> recordVisit() {
        LocalDate today = LocalDate.now(KST);
        jdbcTemplate.update("""
                INSERT INTO site_visit_stats (visit_date, visit_count)
                VALUES (?, 1)
                ON CONFLICT (visit_date)
                DO UPDATE SET visit_count = site_visit_stats.visit_count + 1
                """, today);
        return queryCounts(today);
    }

    /** 오늘/누적 방문자 수 조회 (증가 없음) */
    @GetMapping("/visit")
    public Map<String, Long> getVisitStats() {
        return queryCounts(LocalDate.now(KST));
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
