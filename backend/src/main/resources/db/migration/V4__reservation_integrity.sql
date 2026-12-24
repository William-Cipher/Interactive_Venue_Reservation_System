-- Existing slots and bookings used shared capacity. Only *new* slots default to exclusive.
ALTER TABLE user_account
  ADD CONSTRAINT ck_user_status CHECK (status IN ('ACTIVE', 'DISABLED')),
  ADD CONSTRAINT ck_campus_identity CHECK (campus_identity IN ('STUDENT', 'TEACHER'));

ALTER TABLE user_role
  ADD INDEX idx_role_users (role_code, user_id),
  ADD CONSTRAINT ck_role_code CHECK (role_code IN ('USER', 'VENUE_ADMIN', 'SYSTEM_ADMIN')),
  ADD CONSTRAINT fk_role_user FOREIGN KEY (user_id) REFERENCES user_account(id);

ALTER TABLE venue
  ALTER COLUMN cancel_before_minutes SET DEFAULT 120,
  ADD CONSTRAINT ck_venue_capacity CHECK (capacity > 0 AND max_people_per_booking BETWEEN 1 AND capacity),
  ADD CONSTRAINT ck_venue_hours CHECK (open_time < close_time),
  ADD CONSTRAINT ck_venue_rules CHECK (max_advance_days > 0 AND cancel_before_minutes >= 0),
  ADD CONSTRAINT ck_venue_status CHECK (status IN ('OPEN','MAINTENANCE','CLOSED'));

ALTER TABLE venue_manager
  ADD CONSTRAINT fk_manager_venue FOREIGN KEY (venue_id) REFERENCES venue(id),
  ADD CONSTRAINT fk_manager_user FOREIGN KEY (user_id) REFERENCES user_account(id);

ALTER TABLE time_slot
  ADD COLUMN exclusive_booking BOOLEAN NOT NULL DEFAULT FALSE,
  ADD UNIQUE KEY uk_slot_identity (id, venue_id, booking_date, exclusive_booking),
  ADD CONSTRAINT ck_slot_mode CHECK (exclusive_booking IN (0, 1)),
  ADD CONSTRAINT ck_slot_quantity CHECK (capacity > 0 AND reserved_count BETWEEN 0 AND capacity),
  ADD CONSTRAINT ck_slot_hours CHECK (start_time < end_time),
  ADD CONSTRAINT ck_slot_status CHECK (status IN ('OPEN', 'CLOSED')),
  ADD CONSTRAINT fk_slot_venue FOREIGN KEY (venue_id) REFERENCES venue(id);

ALTER TABLE reservation
  ADD COLUMN exclusive_booking BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN occupied_slot_id BIGINT GENERATED ALWAYS AS (
    CASE WHEN exclusive_booking = 1 AND status IN ('PENDING','APPROVED','CHECKED_IN')
         THEN slot_id ELSE NULL END
  ) STORED,
  ADD UNIQUE KEY uk_exclusive_occupied_slot (occupied_slot_id),
  ADD UNIQUE KEY uk_reservation_owner (id, user_id, venue_id),
  ADD INDEX idx_res_schedule (booking_date, status, start_time, end_time),
  ADD CONSTRAINT ck_res_people CHECK (people_count > 0),
  ADD CONSTRAINT ck_res_status CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED','CHECKED_IN','COMPLETED','EXPIRED')),
  ADD CONSTRAINT fk_res_user FOREIGN KEY (user_id) REFERENCES user_account(id),
  ADD CONSTRAINT fk_res_operator FOREIGN KEY (operator_id) REFERENCES user_account(id),
  ADD CONSTRAINT fk_res_slot FOREIGN KEY (slot_id, venue_id, booking_date, exclusive_booking)
    REFERENCES time_slot(id, venue_id, booking_date, exclusive_booking);

ALTER TABLE time_slot ALTER COLUMN exclusive_booking SET DEFAULT TRUE;
ALTER TABLE reservation ALTER COLUMN exclusive_booking SET DEFAULT TRUE;

ALTER TABLE approval_log
  ADD CONSTRAINT fk_log_booking FOREIGN KEY (reservation_id) REFERENCES reservation(id),
  ADD CONSTRAINT fk_log_operator FOREIGN KEY (operator_id) REFERENCES user_account(id);

ALTER TABLE review
  ADD CONSTRAINT ck_review_rating CHECK (rating BETWEEN 1 AND 5),
  ADD CONSTRAINT ck_review_status CHECK (status IN ('PUBLISHED','HIDDEN')),
  ADD CONSTRAINT fk_review_owner FOREIGN KEY (reservation_id, user_id, venue_id)
    REFERENCES reservation(id, user_id, venue_id);

ALTER TABLE notification
  ADD CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_id) REFERENCES user_account(id);

ALTER TABLE announcement
  ADD COLUMN publisher_id BIGINT NULL,
  ADD CONSTRAINT fk_announcement_publisher FOREIGN KEY (publisher_id) REFERENCES user_account(id),
  ADD CONSTRAINT ck_announcement_hours CHECK (start_at < end_at),
  ADD CONSTRAINT ck_announcement_status CHECK (status IN ('DRAFT','PUBLISHED','OFFLINE'));

ALTER TABLE checkin_record
  ADD CONSTRAINT fk_checkin_booking FOREIGN KEY (reservation_id) REFERENCES reservation(id),
  ADD CONSTRAINT fk_checkin_operator FOREIGN KEY (operator_id) REFERENCES user_account(id);

ALTER TABLE file_object
  ADD CONSTRAINT fk_file_creator FOREIGN KEY (created_by) REFERENCES user_account(id);

CREATE OR REPLACE VIEW v_reservation_stats AS
SELECT id AS reservation_id, venue_id, user_id, booking_date, status, people_count, start_time, end_time
FROM reservation;
