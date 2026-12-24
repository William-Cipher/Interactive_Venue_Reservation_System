-- Read-only checks. Select the intended database in the client before running this file.
SELECT DATABASE() AS db_name, VERSION() AS mysql_version, @@port AS port;
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT COUNT(*) AS foreign_keys FROM information_schema.referential_constraints WHERE constraint_schema = DATABASE();
SELECT (SELECT COUNT(*) FROM user_account) AS users,
       (SELECT COUNT(*) FROM venue) AS venues,
       (SELECT COUNT(*) FROM time_slot) AS slots,
       (SELECT COUNT(*) FROM reservation) AS bookings;

-- All queries below should return zero rows.
SELECT s.id, s.capacity, s.reserved_count,
       COALESCE(SUM(r.people_count), 0) AS calculated,
       COUNT(r.id) AS occupying_orders
FROM time_slot s
LEFT JOIN reservation r ON r.slot_id = s.id
 AND r.status IN ('PENDING','APPROVED','CHECKED_IN','COMPLETED')
GROUP BY s.id, s.capacity, s.reserved_count, s.exclusive_booking
HAVING s.reserved_count <> calculated OR s.reserved_count > s.capacity
    OR (s.exclusive_booking = 1 AND occupying_orders > 1);

SELECT a.id AS first_slot, b.id AS second_slot
FROM time_slot a JOIN time_slot b
 ON a.id < b.id AND a.venue_id = b.venue_id AND a.booking_date = b.booking_date
 AND a.start_time < b.end_time AND a.end_time > b.start_time;

SELECT r.id AS inconsistent_checkin
FROM reservation r LEFT JOIN checkin_record c ON r.id=c.reservation_id
WHERE (r.status IN ('CHECKED_IN','COMPLETED')) <> (c.id IS NOT NULL);

SELECT v.id AS invalid_review
FROM review v JOIN reservation r ON v.reservation_id = r.id
WHERE r.status <> 'COMPLETED' OR v.user_id <> r.user_id OR v.venue_id <> r.venue_id;
