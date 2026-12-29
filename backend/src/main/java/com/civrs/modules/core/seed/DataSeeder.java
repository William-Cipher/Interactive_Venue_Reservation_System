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
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;


@Component
@Order(10)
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

    private record DemoVenue(String name, String type, String location, int capacity, String open, String close,
                             String cover, String description, boolean exclusive) {}

    private static final List<DemoVenue> DEMO_VENUES = List.of(
            new DemoVenue("图书馆研讨室 A201", "研讨室", "图书馆 2 层东侧", 12, "08:00", "22:00",
                    "/venue-images/library-study-room.jpg",
                    "配备投影、白板与 12 个座位，适合小组研讨、课程展示与自习交流。", true),
            new DemoVenue("风雨操场羽毛球场 1 号", "体育场馆", "东区体育馆 1 层", 4, "08:00", "21:00",
                    "/venue-images/badminton-court.jpg",
                    "标准室内羽毛球场，铺设防滑地胶并配备专业照明，适合单打、双打及日常训练。", true),
            new DemoVenue("学生活动中心报告厅", "报告厅", "学生活动中心 3 层", 120, "08:30", "21:30",
                    "/venue-images/lecture-hall.jpg",
                    "阶梯式报告厅，配备舞台、投影与扩声设备，可承办讲座、报告与文艺演出。", true),
            new DemoVenue("大学生创新工坊", "创新空间", "理工楼 B 座 101", 30, "08:00", "22:00",
                    "/venue-images/innovation-workshop.jpg",
                    "面向全校开放的共享创客空间，配备电脑工位、讨论区与基础制作工具，适合项目开发与跨学科协作。", false),
            new DemoVenue("图书馆小组研讨室 B305", "研讨室", "图书馆 3 层西侧", 6, "08:00", "22:00",
                    "/venue-images/library-group-room.jpg",
                    "独立小组研讨室，配备桌椅、显示屏与白板，适合 4-6 人课程讨论与竞赛备赛。", true),
            new DemoVenue("东区篮球场 1 号", "体育场馆", "东区体育馆 2 层", 10, "08:00", "21:30",
                    "/venue-images/basketball-court.jpg",
                    "室内标准篮球场，配备专业篮架与防滑地胶，适合班级活动、三人篮球与日常训练。", true),
            new DemoVenue("乒乓球训练室", "体育场馆", "东区体育馆 1 层西侧", 8, "08:00", "22:00",
                    "/venue-images/table-tennis-room.jpg",
                    "室内乒乓球训练室，配备多张标准球台与训练用球，可预约整室进行练习或小型比赛。", true),
            new DemoVenue("舞蹈排练厅", "活动室", "学生活动中心 2 层 205", 20, "08:00", "22:00",
                    "/venue-images/dance-studio.jpg",
                    "宽敞明亮的舞蹈排练厅，配备把杆与练功镜，适合舞蹈排练、形体训练与社团活动。", true),
            new DemoVenue("音乐排练室", "活动室", "艺术楼 A 座 108", 12, "08:00", "22:00",
                    "/venue-images/music-room.jpg",
                    "音乐排练室配备钢琴、吉他、谱架与基础扩声设备，适合乐队排练、声乐练习与小型演出。", true),
            new DemoVenue("学术交流中心多功能厅", "报告厅", "学术交流中心 1 层", 60, "08:30", "21:30",
                    "/venue-images/multifunction-hall.jpg",
                    "学术交流中心多功能厅，配备 LED 大屏、舞台灯光与移动座椅，适合学术交流、讲座与中型活动。", true)
    );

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
        long[] vids = new long[DEMO_VENUES.size()];
        for (int i = 0; i < DEMO_VENUES.size(); i++) vids[i] = venue(DEMO_VENUES.get(i));
        managerMapper.insert(vids[0], manager); managerMapper.insert(vids[1], manager);
        String[] ranges = {"08:00:00-10:00:00", "10:00:00-12:00:00", "14:00:00-16:00:00", "16:00:00-18:00:00", "19:00:00-21:00:00"};
        LocalDate today = LocalDate.now(TimeUtil.ZONE);
        for (int i = 0; i < vids.length; i++) {
            long vid = vids[i];
            Venue v = venueMapper.selectById(vid);
            for (int offset = 0; offset < 7; offset++) {
                LocalDate d = today.plusDays(offset);
                for (String r : ranges) {
                    String[] parts = r.split("-");
                    LocalTime st = LocalTime.parse(parts[0]), et = LocalTime.parse(parts[1]);
                    if (st.isBefore(v.getOpenTime()) || et.isAfter(v.getCloseTime()) || !LocalDateTime.of(d, st).isAfter(now)) continue;
                    TimeSlot s = new TimeSlot();
                    s.setVenueId(vid); s.setBookingDate(d); s.setStartTime(st); s.setEndTime(et);
                    s.setExclusiveBooking(DEMO_VENUES.get(i).exclusive());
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
    private long venue(DemoVenue d) {
        LocalDateTime now = TimeUtil.now();
        Venue v = new Venue();
        v.setName(d.name()); v.setType(d.type()); v.setLocation(d.location()); v.setCapacity(d.capacity()); v.setDescription(d.description());
        v.setCoverUrl(d.cover()); v.setImageUrls("[]"); v.setOpenTime(LocalTime.parse(d.open())); v.setCloseTime(LocalTime.parse(d.close())); v.setStatus("OPEN");
        v.setMaxAdvanceDays(14); v.setCancelBeforeMinutes(120); v.setMaxPeoplePerBooking(Math.min(50, d.capacity())); v.setVersion(0); v.setCreatedAt(now); v.setUpdatedAt(now);
        venueMapper.insert(v);
        return v.getId();
    }
}
