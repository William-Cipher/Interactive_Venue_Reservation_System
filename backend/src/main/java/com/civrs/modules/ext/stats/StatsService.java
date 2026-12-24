package com.civrs.modules.ext.stats;

import com.civrs.common.cache.ReadCache;
import com.civrs.common.exception.BizException;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.api.VenueScope;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Supplier;
import com.fasterxml.jackson.core.type.TypeReference;
import com.civrs.common.util.TimeUtil;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;


@Service
public class StatsService {
    private static final List<String> STATUSES = List.of("PENDING", "APPROVED", "REJECTED", "CANCELLED", "CHECKED_IN", "COMPLETED", "EXPIRED");
    private final ReadCache cache;
    private final NamedParameterJdbcTemplate jdbc;
    private final VenueAccessFacade venueAccess;

    public StatsService(ReadCache cache, NamedParameterJdbcTemplate jdbc, VenueAccessFacade venueAccess) {
        this.cache = cache;
        this.jdbc = jdbc;
        this.venueAccess = venueAccess;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> overview(long operatorId, LocalDate from, LocalDate to, Long venueId) {
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) + 1 > 92) {
            throw BizException.badRequest("VALIDATION_FAILED", "from/to 必填且跨度须在 1-92 天之间");
        }
        VenueScope scope = venueAccess.scopeOf(operatorId);
        if (venueId != null && !scope.all() && !scope.venueIds().contains(venueId)) {
            throw BizException.forbidden("VENUE_SCOPE_FORBIDDEN", "无权查看该场地统计");
        }
        var params = new MapSqlParameterSource("from", from).addValue("to", to).addValue("now", TimeUtil.now());
        String filter = " WHERE s.booking_date BETWEEN :from AND :to ";
        if (venueId != null) {
            filter += " AND s.venue_id = :venue ";
            params.addValue("venue", venueId);
        } else if (!scope.all()) {
            filter += scope.venueIds().isEmpty() ? " AND 1 = 0 " : " AND s.venue_id IN (:venues) ";
            params.addValue("venues", scope.venueIds());
        }

        String source = " FROM v_reservation_stats s " + filter;
        Map<String, Long> counts = new LinkedHashMap<>();
        STATUSES.forEach(status -> counts.put(status, 0L));
        jdbc.query("SELECT s.status, COUNT(*) AS cnt" + source + "GROUP BY s.status", params,
                rs -> { counts.put(rs.getString("status"), rs.getLong("cnt")); });

        Map<LocalDate, long[]> daily = new HashMap<>();
        jdbc.query("SELECT s.booking_date, COUNT(*), SUM(s.status = 'COMPLETED')" + source + "GROUP BY s.booking_date",
                params, rs -> { daily.put(rs.getDate(1).toLocalDate(), new long[]{rs.getLong(2), rs.getLong(3)}); });
        List<Map<String, Object>> trend = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            long[] pair = daily.getOrDefault(day, new long[2]);
            trend.add(Map.of("date", day.toString(), "bookingCount", pair[0], "completedCount", pair[1]));
        }

        List<Map<String, Object>> ranking = new ArrayList<>(), active = new ArrayList<>();
        String venues = """
                SELECT s.venue_id, v.venue_name, COUNT(*) AS total, SUM(s.status = 'COMPLETED') AS completed,
                       SUM(s.status IN ('PENDING','APPROVED')) AS active
                  FROM v_reservation_stats s JOIN v_venue_stats v ON v.venue_id = s.venue_id
                """ + filter + "GROUP BY s.venue_id, v.venue_name ORDER BY total DESC, s.venue_id";
        jdbc.query(venues, params, rs -> {
            String id = rs.getString("venue_id"), name = rs.getString("venue_name");
            active.add(Map.of("venueId", id, "venueName", name, "activeCount", rs.getLong("active")));
            if (ranking.size() < 10) {
                ranking.add(Map.of("venueId", id, "venueName", name,
                        "bookingCount", rs.getLong("total"), "completedCount", rs.getLong("completed")));
            }
        });

        String popularSql = "SELECT s.booking_date, s.start_time, s.end_time, COUNT(*) AS cnt" + source + """
                AND s.status IN ('PENDING','APPROVED','CHECKED_IN','COMPLETED')
                GROUP BY s.booking_date, s.start_time, s.end_time
                ORDER BY cnt DESC, s.booking_date, s.start_time, s.end_time LIMIT 10
                """;
        Supplier<List<Map<String, Object>>> loadPopular = () ->
                jdbc.query(popularSql, params, (rs, i) -> Map.of("date", rs.getString(1),
                        "startTime", rs.getString(2), "endTime", rs.getString(3), "bookingCount", rs.getLong(4)));
        // Only full-campus aggregates can share a cache entry. Scoped queries always hit MySQL.
        var popular = scope.all() && venueId == null
                ? cache.get(ReadCache.Group.POPULAR, from + ":" + to,
                        new TypeReference<>() {}, loadPopular)
                : loadPopular.get();

        Double rate = jdbc.queryForObject("SELECT COALESCE(AVG(s.status = 'COMPLETED'), 0)" + source + """
                AND s.status IN ('COMPLETED','REJECTED','CANCELLED')
                AND TIMESTAMP(s.booking_date, s.end_time) <= :now
                """, params, Double.class);
        return Map.of("from", from.toString(), "to", to.toString(),
                "bookingTotal", counts.values().stream().mapToLong(Long::longValue).sum(),
                "statusCounts", counts, "dailyTrend", trend, "venueRanking", ranking,
                "activeByVenue", active, "popularSlots", popular, "completionRate", rate);
    }
}
