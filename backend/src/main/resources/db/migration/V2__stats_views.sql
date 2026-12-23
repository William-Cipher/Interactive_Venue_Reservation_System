CREATE VIEW v_reservation_stats AS
SELECT id AS reservation_id, venue_id, user_id, booking_date, status, people_count
FROM reservation;

CREATE VIEW v_venue_stats AS
SELECT id AS venue_id, name AS venue_name, type AS venue_type, status
FROM venue;
