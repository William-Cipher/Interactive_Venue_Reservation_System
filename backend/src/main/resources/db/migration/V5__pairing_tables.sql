-- B 扩展模块：场馆共享与临时拼场（拼场招募与成员加入记录，不改动 A 核心预约/时段表）
CREATE TABLE pairing_post (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  reservation_id BIGINT NOT NULL,
  venue_id BIGINT NOT NULL,
  slot_id BIGINT NOT NULL,
  booking_date DATE NOT NULL,
  organizer_id BIGINT NOT NULL,
  current_people INT NOT NULL,
  needed_people INT NOT NULL,
  joined_people INT NOT NULL DEFAULT 0,
  skill_level VARCHAR(16) NOT NULL DEFAULT 'ANY',
  description VARCHAR(200),
  status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
  version INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT ck_pairing_people CHECK (current_people >= 1 AND needed_people BETWEEN 1 AND 20 AND joined_people >= 0 AND joined_people <= needed_people),
  CONSTRAINT ck_pairing_skill CHECK (skill_level IN ('ANY','BEGINNER','INTERMEDIATE','ADVANCED')),
  CONSTRAINT ck_pairing_status CHECK (status IN ('OPEN','FULL','CLOSED','CANCELLED')),
  CONSTRAINT fk_pairing_reservation FOREIGN KEY (reservation_id) REFERENCES reservation(id),
  CONSTRAINT fk_pairing_venue FOREIGN KEY (venue_id) REFERENCES venue(id),
  CONSTRAINT fk_pairing_organizer FOREIGN KEY (organizer_id) REFERENCES user_account(id),
  UNIQUE KEY uk_pairing_reservation (reservation_id),
  INDEX idx_pairing_venue_date_status (venue_id, booking_date, status),
  INDEX idx_pairing_organizer (organizer_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE pairing_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  post_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  people_count INT NOT NULL DEFAULT 1,
  status VARCHAR(16) NOT NULL DEFAULT 'JOINED',
  active_post_user BIGINT GENERATED ALWAYS AS (
    CASE WHEN status = 'JOINED' THEN user_id ELSE NULL END
  ) STORED,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT ck_pairing_member_people CHECK (people_count >= 1 AND people_count <= 20),
  CONSTRAINT ck_pairing_member_status CHECK (status IN ('JOINED','QUIT')),
  CONSTRAINT fk_pairing_member_post FOREIGN KEY (post_id) REFERENCES pairing_post(id),
  CONSTRAINT fk_pairing_member_user FOREIGN KEY (user_id) REFERENCES user_account(id),
  UNIQUE KEY uk_pairing_member_active (post_id, active_post_user),
  INDEX idx_pairing_member_user (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
