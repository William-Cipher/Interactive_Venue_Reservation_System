package com.civrs.modules.core.seed;

import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.iam.*;
import com.civrs.modules.core.slot.TimeSlot;
import com.civrs.modules.core.slot.TimeSlotMapper;
import com.civrs.modules.core.venue.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;


@Component
public class DataSeeder implements ApplicationRunner {
    private final UserAccountMapper userMapper;
    private final UserRoleMapper roleMapper;
    private final VenueMapper venueMapper;
    private final VenueManagerMapper managerMapper;
    private final TimeSlotMapper slotMapper;
    private final PasswordEncoder encoder;
    private final TransactionTemplate txTemplate;
    private final boolean demo;
    private final String adminAccount;
    private final String adminPassword;

    public DataSeeder(UserAccountMapper userMapper, UserRoleMapper roleMapper, VenueMapper venueMapper,
                      VenueManagerMapper managerMapper, TimeSlotMapper slotMapper,
                      PasswordEncoder encoder, TransactionTemplate txTemplate,
                      @Value("${app.seed.enabled}") boolean demo,
                      @Value("${app.seed.admin-account}") String adminAccount,
                      @Value("${app.seed.admin-password}") String adminPassword) {
        this.demo = demo;
        this.adminAccount = adminAccount;
        this.adminPassword = adminPassword;
        this.userMapper = userMapper; this.roleMapper = roleMapper; this.venueMapper = venueMapper; this.managerMapper = managerMapper;
        this.slotMapper = slotMapper; this.encoder = encoder; this.txTemplate = txTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        txTemplate.executeWithoutResult(st -> seed());
    }

    private void seed() {
        if (userMapper.selectCount(null) > 0) return;
        String password = demo && adminPassword.isBlank() ? "Admin@123456" : adminPassword;
        if (!adminAccount.matches("[a-zA-Z0-9_]{4,32}") || password.isBlank() || password.length() < 12
                || password.length() > 64 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("空库请配置 ADMIN_ACCOUNT（4-32 位字母数字下划线）和 ADMIN_PASSWORD（12-64 位，最多 72 字节）");
        }
        user(adminAccount, "系统管理员", "10000001", "TEACHER", password, List.of("SYSTEM_ADMIN"));
        if (!demo) return;
        Long manager = user("venueadmin", "场地管理员", "10000002", "TEACHER", "Admin@123456", List.of("VENUE_ADMIN"));
        user("student01", "张同学", "20240001", "STUDENT", "User@123456", List.of("USER"));
        user("teacher01", "李老师", "T10001", "TEACHER", "User@123456", List.of("USER"));
        LocalDateTime now = TimeUtil.now();
        long[] vids = new long[4];
        vids[0] = venue("图书馆研讨室 A201", "研讨室", "图书馆 2 层东侧", 12, "08:00", "22:00");
        vids[1] = venue("风雨操场羽毛球场 1 号", "体育场馆", "东区体育馆 1 层", 4, "08:00", "21:00");
        vids[2] = venue("学生活动中心报告厅", "报告厅", "学生活动中心 3 层", 120, "08:30", "21:30");
        vids[3] = venue("大学生创新工坊", "创新空间", "理工楼 B 座 101", 30, "08:00", "22:00");
        managerMapper.insert(vids[0], manager); managerMapper.insert(vids[1], manager);
        String[] ranges = {"08:00:00-10:00:00", "10:00:00-12:00:00", "14:00:00-16:00:00", "16:00:00-18:00:00", "19:00:00-21:00:00"};
        LocalDate today = LocalDate.now(TimeUtil.ZONE);
        for (long vid : vids) {
            Venue v = venueMapper.selectById(vid);
            for (int offset = 0; offset < 7; offset++) {
                LocalDate d = today.plusDays(offset);
                for (String r : ranges) {
                    String[] parts = r.split("-");
                    LocalTime st = LocalTime.parse(parts[0]), et = LocalTime.parse(parts[1]);
                    if (st.isBefore(v.getOpenTime()) || et.isAfter(v.getCloseTime()) || !LocalDateTime.of(d, st).isAfter(now)) continue;
                    TimeSlot s = new TimeSlot();
                    s.setVenueId(vid); s.setBookingDate(d); s.setStartTime(st); s.setEndTime(et);
                    s.setExclusiveBooking(vid != vids[3]);
                    s.setCapacity(v.getCapacity()); s.setReservedCount(0); s.setStatus("OPEN"); s.setVersion(0); s.setCreatedAt(now); s.setUpdatedAt(now);
                    slotMapper.insert(s);
                }
            }
        }
    }

    private Long user(String account, String name, String campusId, String identity, String password, List<String> roles) {
        LocalDateTime now = TimeUtil.now();
        UserAccount u = new UserAccount();
        u.setAccount(account); u.setPasswordHash(encoder.encode(password)); u.setName(name); u.setCampusId(campusId);
        u.setCampusIdentity(identity); u.setStatus("ACTIVE"); u.setVersion(0); u.setCreatedAt(now); u.setUpdatedAt(now);
        userMapper.insert(u);
        for (String r : roles) roleMapper.insertRole(u.getId(), r);
        return u.getId();
    }
    private long venue(String name, String type, String loc, int cap, String open, String close) {
        LocalDateTime now = TimeUtil.now();
        Venue v = new Venue();
        v.setName(name); v.setType(type); v.setLocation(loc); v.setCapacity(cap); v.setDescription("校园共享互动空间，请爱护设施并按预约时段使用。");
        v.setCoverUrl(null); v.setImageUrls("[]"); v.setOpenTime(LocalTime.parse(open)); v.setCloseTime(LocalTime.parse(close)); v.setStatus("OPEN");
        v.setMaxAdvanceDays(14); v.setCancelBeforeMinutes(120); v.setMaxPeoplePerBooking(Math.min(50, cap)); v.setVersion(0); v.setCreatedAt(now); v.setUpdatedAt(now);
        venueMapper.insert(v);
        return v.getId();
    }
}
