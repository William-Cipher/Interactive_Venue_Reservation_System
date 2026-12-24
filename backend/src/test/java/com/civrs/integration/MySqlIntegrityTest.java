package com.civrs.integration;

import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.reservation.ReservationService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

/** Opt-in: the named test schema is migrated and bootstrapped once. Fixture rows roll back. */
@SpringBootTest(properties = {
        "spring.datasource.url=${CIVRS_IT_DB_URL}",
        "app.seed.enabled=false", "app.seed.admin-account=integrationAdmin",
        "app.seed.admin-password=${random.uuid}", "app.redis-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "CIVRS_IT_DB_URL", matches = "jdbc:mysql://[^/]+/civrs_no_demo([?].*)?")
@Transactional
class MySqlIntegrityTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ReservationService service;

    @Test
    void emptyDatabaseBootstrapsOnlyAnAdministrator() {
        assertEquals(List.of("integrationAdmin"), jdbc.queryForList("SELECT account FROM user_account", String.class));
        assertEquals(List.of("SYSTEM_ADMIN"), jdbc.queryForList("SELECT role_code FROM user_role", String.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM venue", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM announcement", Integer.class));
    }

    @Test
    void databaseRejectsBypassingExclusiveModeAndInvalidReferences() {
        long venue = venue();
        LocalDate day = TimeUtil.now().toLocalDate().plusDays(1);
        long slot = slot(venue, day);
        long user1 = user("test1"), user2 = user("test2");
        long booking = reserve(user1, venue, slot, day, "PENDING", true);
        assertThrows(DuplicateKeyException.class, () -> reserve(user2, venue, slot, day, "APPROVED", true));
        assertThrows(DataIntegrityViolationException.class, () -> reserve(user2, venue, slot, day, "PENDING", false));
        assertThrows(DataIntegrityViolationException.class, () -> reserve(user2, venue, slot, day.plusDays(1), "PENDING", true));
        var capacity = assertThrows(UncategorizedSQLException.class, () -> jdbc.update(
                "UPDATE time_slot SET reserved_count=21 WHERE id=?", slot));
        assertEquals(3819, capacity.getSQLException().getErrorCode());
        var rating = assertThrows(UncategorizedSQLException.class, () -> jdbc.update(
                "INSERT INTO review(venue_id,reservation_id,user_id,rating) VALUES (?,?,?,6)", venue, booking, user1));
        assertEquals(3819, rating.getSQLException().getErrorCode());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO review(venue_id,reservation_id,user_id,rating) VALUES (?,?,?,5)", venue, booking, user2));
        jdbc.update("UPDATE reservation SET status='CANCELLED' WHERE id=?", booking);
        assertTrue(reserve(user2, venue, slot, day, "PENDING", true) > booking);
    }

    @Test
    void expiryReleasesOnceAndIgnoresFutureSlots() {
        long venue = venue(), user = user("absent");
        LocalDate yesterday = TimeUtil.now().toLocalDate().minusDays(1);
        long past = slot(venue, yesterday);
        long id = reserve(user, venue, past, yesterday, "APPROVED", true);
        jdbc.update("UPDATE time_slot SET reserved_count=2 WHERE id=?", past);
        LocalDate tomorrow = yesterday.plusDays(2);
        long future = reserve(user, venue, slot(venue, tomorrow), tomorrow, "PENDING", true);
        assertEquals(List.of(id), service.expiryCandidates());
        service.expireOne(id);
        service.expireOne(id);
        assertEquals("EXPIRED", service.findSnapshot(id).orElseThrow().status());
        assertEquals("PENDING", service.findSnapshot(future).orElseThrow().status());
        assertEquals(0, jdbc.queryForObject("SELECT reserved_count FROM time_slot WHERE id=?", Integer.class, past));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM approval_log WHERE reservation_id=?", Integer.class, id));
    }

    private long venue() {
        jdbc.update("""
                INSERT INTO venue(name,type,location,capacity,image_urls,open_time,close_time,max_people_per_booking)
                VALUES('Room','Classroom','A',20,'[]','08:00','20:00',20)
                """);
        return lastId();
    }

    private long user(String name) {
        jdbc.update("""
                INSERT INTO user_account(account,password_hash,name,campus_id,campus_identity)
                VALUES(?,'unused',?,?,'STUDENT')
                """, name, name, name);
        return lastId();
    }

    private long slot(long venue, LocalDate day) {
        jdbc.update("INSERT INTO time_slot(venue_id,booking_date,start_time,end_time,capacity) VALUES(?,?,'09:00','10:00',20)", venue, day);
        return lastId();
    }

    private long reserve(long user, long venue, long slot, LocalDate day, String status, boolean exclusive) {
        jdbc.update("""
                INSERT INTO reservation(user_id,venue_id,slot_id,booking_date,start_time,end_time,venue_name,
                   venue_location,people_count,purpose,status,idempotency_key,request_hash,exclusive_booking)
                VALUES(?,?,?,?,'09:00','10:00','Room','A',2,'test',?,?,'test',?)
                """, user, venue, slot, day, status, UUID.randomUUID().toString(), exclusive);
        return lastId();
    }

    private long lastId() {
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
