package com.civrs.modules.ext.stats;

import com.civrs.common.exception.BizException;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.api.VenueScope;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;


@Service
public class StatsService {
    private static final List<String> STATUSES = List.of("PENDING", "APPROVED", "REJECTED", "CANCELLED", "CHECKED_IN", "COMPLETED", "EXPIRED");
    private final JdbcTemplate jdbc;
    private final VenueAccessFacade venueAccess;

    public StatsService(JdbcTemplate jdbc, VenueAccessFacade venueAccess) { this.jdbc = jdbc; this.venueAccess = venueAccess; }

    public Map<String, Object> overview(long operatorId, LocalDate from, LocalDate to, Long venueId) {
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) + 1 > 92) {
            throw BizException.badRequest("VALIDATION_FAILED", "from/to 必填且跨度须在 1-92 天之间");
        }
        VenueScope scope = venueAccess.scopeOf(operatorId);
        if (venueId != null) venueAccess.assertCanManage(operatorId, venueId);
        if (!scope.all() && scope.venueIds().isEmpty()) return emptyResult(from, to);

        List<Long> effectiveIds = null;
        if (venueId != null) effectiveIds = List.of(venueId);
        else if (!scope.all()) effectiveIds = new ArrayList<>(scope.venueIds());

        List<Object> args = new ArrayList<>();
        String where = buildWhere(from, to, effectiveIds, args);
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        STATUSES.forEach(s -> statusCounts.put(s, 0L));
        long total = 0;
        for (Map<String, Object> row : jdbc.queryForList("SELECT status, COUNT(*) AS cnt FROM v_reservation_stats " + where + " GROUP BY status", args.toArray())) {
            String st = String.valueOf(row.get("status"));
            long cnt = num(row.get("cnt"));
            statusCounts.put(st, cnt); total += cnt;
        }

        Map<String, long[]> daily = new HashMap<>();
        List<Object> dailyArgs = new ArrayList<>();
        String dailyWhere = buildWhere(from, to, effectiveIds, dailyArgs);
        for (Map<String, Object> row : jdbc.queryForList("SELECT booking_date AS d, COUNT(*) AS c, SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END) AS cc FROM v_reservation_stats " + dailyWhere + " GROUP BY booking_date", dailyArgs.toArray())) {
            String dateStr = String.valueOf(row.get("d"));
            if (row.get("d") instanceof java.sql.Date dt) dateStr = dt.toLocalDate().toString();
            daily.put(dateStr, new long[]{num(row.get("c")), num(row.get("cc"))});
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            long[] pair = daily.getOrDefault(d.toString(), new long[]{0, 0});
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", d.toString()); m.put("bookingCount", pair[0]); m.put("completedCount", pair[1]);
            trend.add(m);
        }

        List<Object> rankArgs = new ArrayList<>();
        String rankWhere = buildWhere(from, to, effectiveIds, rankArgs);
        List<Map<String, Object>> ranking = new ArrayList<>();
        String rankSql = "SELECT s.venue_id AS venueId, v.venue_name AS venueName, COUNT(*) AS bookingCount, SUM(CASE WHEN s.status='COMPLETED' THEN 1 ELSE 0 END) AS completedCount FROM v_reservation_stats s JOIN v_venue_stats v ON v.venue_id = s.venue_id "
                + (effectiveIds != null ? "WHERE s.booking_date BETWEEN ? AND ? AND s.venue_id IN (" + placeholders(effectiveIds.size()) + ") " : "WHERE s.booking_date BETWEEN ? AND ? ")
                + "GROUP BY s.venue_id, v.venue_name ORDER BY bookingCount DESC, s.venue_id ASC LIMIT 10";
        for (Map<String, Object> row : jdbc.queryForList(rankSql, rankArgs.toArray())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("venueId", String.valueOf(num(row.get("venueId"))));
            m.put("venueName", String.valueOf(row.get("venueName")));
            m.put("bookingCount", num(row.get("bookingCount"))); m.put("completedCount", num(row.get("completedCount")));
            ranking.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", from.toString()); out.put("to", to.toString()); out.put("bookingTotal", total);
        out.put("statusCounts", statusCounts); out.put("dailyTrend", trend); out.put("venueRanking", ranking);
        return out;
    }

    private String buildWhere(LocalDate from, LocalDate to, List<Long> ids, List<Object> args) {
        StringBuilder sb = new StringBuilder("WHERE booking_date BETWEEN ? AND ? ");
        args.add(java.sql.Date.valueOf(from)); args.add(java.sql.Date.valueOf(to));
        if (ids != null) { sb.append("AND venue_id IN (").append(placeholders(ids.size())).append(") "); args.addAll(ids); }
        return sb.toString();
    }
    private Map<String, Object> emptyResult(LocalDate from, LocalDate to) {
        Map<String, Long> counts = new LinkedHashMap<>(); STATUSES.forEach(s -> counts.put(s, 0L));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", from.toString()); out.put("to", to.toString()); out.put("bookingTotal", 0L); out.put("statusCounts", counts);
        List<Map<String, Object>> trend = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) trend.add(new LinkedHashMap<>(Map.of("date", d.toString(), "bookingCount", 0L, "completedCount", 0L)));
        out.put("dailyTrend", trend); out.put("venueRanking", List.of()); return out;
    }
    private String placeholders(int n) { return String.join(",", Collections.nCopies(n, "?")); }
    private long num(Object o) { return o == null ? 0L : ((Number) o).longValue(); }
}

