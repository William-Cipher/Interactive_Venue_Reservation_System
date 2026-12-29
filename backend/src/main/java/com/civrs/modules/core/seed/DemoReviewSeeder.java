package com.civrs.modules.core.seed;

import com.civrs.common.cache.ReadCache;
import com.civrs.common.util.TimeUtil;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 演示数据：为每个演示场地补一批“已完成预约 + 已发布评价”，让场地首页与详情页的评价区有内容。
 * 只在开启演示种子且库中尚无本批数据时执行；每次启动不会重复插入。
 */
@Component
@Order(20)
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DemoReviewSeeder implements ApplicationRunner {
    private static final String DEMO_REVIEW_PASSWORD = "User@123456";
    private static final String REVIEW_KEY_PREFIX = "demo-review-seed-";

    private record Reviewer(String account, String name, String campusId) {}
    private record SeedReview(String venue, int rating, String content, boolean anonymous) {}
    private record VenueRow(long id, String name, String location, int capacity) {}

    private static final List<Reviewer> REVIEWERS = List.of(
            new Reviewer("student02", "王雨桐", "20240002"),
            new Reviewer("student03", "陈思远", "20240003"),
            new Reviewer("student04", "刘佳怡", "20240004"),
            new Reviewer("student05", "赵子涵", "20240005"),
            new Reviewer("student06", "周明轩", "20240006"),
            new Reviewer("student07", "孙可欣", "20240007"),
            new Reviewer("student08", "吴宇航", "20240008"),
            new Reviewer("student09", "郑欣怡", "20240009")
    );

    private static final List<SeedReview> REVIEWS = List.of(
            // 图书馆研讨室 A201（5 条）
            new SeedReview("图书馆研讨室 A201", 5, "研讨室很安静，投影和白板都很好用，小组讨论结束把桌椅归位就行。", false),
            new SeedReview("图书馆研讨室 A201", 4, "空间比照片里略小一点，但六到八个人讨论完全够用，窗户采光很好。", false),
            new SeedReview("图书馆研讨室 A201", 5, "预约流程很顺畅，按点到就可以，空调也提前开好了，学习效率很高。", false),
            new SeedReview("图书馆研讨室 A201", 4, "整体不错，就是隔音一般，隔壁讨论声大时需要注意控制音量。", false),
            new SeedReview("图书馆研讨室 A201", 3, "设备齐全，不过周末时段太难抢了，希望能增加一些开放时段。", true),

            // 风雨操场羽毛球场 1 号（4 条）
            new SeedReview("风雨操场羽毛球场 1 号", 5, "场地灯光很亮，地胶防滑，球网高度也标准，打双打很舒服。", false),
            new SeedReview("风雨操场羽毛球场 1 号", 5, "离宿舍不远，提前十分钟到就能进场，周末的时段比较抢手。", false),
            new SeedReview("风雨操场羽毛球场 1 号", 4, "场地维护得不错，就是更衣室离得稍远，建议提前换好运动服。", false),
            new SeedReview("风雨操场羽毛球场 1 号", 4, "和同学约了几次，每次都打得很尽兴。建议自己带羽毛球，现场不提供。", false),

            // 学生活动中心报告厅（3 条）
            new SeedReview("学生活动中心报告厅", 5, "做社团宣讲借了这里，音响和投影效果都很好，座位也够多。", false),
            new SeedReview("学生活动中心报告厅", 4, "舞台宽敞，后台休息区稍微小了一点，但整体很专业。", false),
            new SeedReview("学生活动中心报告厅", 5, "参加讲座的感受很棒，阶梯座位视野好，空调温度也合适。", false),

            // 大学生创新工坊（5 条）
            new SeedReview("大学生创新工坊", 5, "创客空间设备齐全，3D 打印和开发板都能用，和队友赶项目的好地方。", false),
            new SeedReview("大学生创新工坊", 4, "讨论区很舒服，工位上有插座和网线，就是高峰期插座不太够用。", false),
            new SeedReview("大学生创新工坊", 5, "在这里做科创比赛项目体验很好，工作人员也很热心帮忙找工具。", false),
            new SeedReview("大学生创新工坊", 4, "空间开放、氛围好，很适合跨专业组队讨论，就是需要提前很久预约。", false),
            new SeedReview("大学生创新工坊", 3, "设备很丰富，但部分工具需要登记借用，第一次来的同学要先问清楚流程。", true),

            // 图书馆小组研讨室 B305（3 条）
            new SeedReview("图书馆小组研讨室 B305", 5, "独立小房间很适合考研复习小组，白板写题方便，隔音也比大厅好。", false),
            new SeedReview("图书馆小组研讨室 B305", 4, "六个人坐刚好，再多就有点挤了。显示屏连接很顺利。", false),
            new SeedReview("图书馆小组研讨室 B305", 5, "图书馆里能有可以小声讨论的独立空间真的很赞，组队做课程作业首选。", true),

            // 东区篮球场 1 号（4 条）
            new SeedReview("东区篮球场 1 号", 5, "地板防滑，篮架很新，和朋友打球很爽，晚上灯光也很充足。", false),
            new SeedReview("东区篮球场 1 号", 4, "场地不错，不过只有一个半场，人多时需要排队轮换。", false),
            new SeedReview("东区篮球场 1 号", 5, "班级篮球赛在这里办的，工作人员帮忙准备了记分牌，体验很好。", false),
            new SeedReview("东区篮球场 1 号", 3, "篮筐和场地都挺好，就是场边座位比较少，带的东西没地方放。", false),

            // 乒乓球训练室（4 条）
            new SeedReview("乒乓球训练室", 5, "球台很新，空间足够，和室友练了一个小时很过瘾。", false),
            new SeedReview("乒乓球训练室", 4, "球台数量够用，灯光不刺眼，建议自带球拍和乒乓球。", false),
            new SeedReview("乒乓球训练室", 5, "乒乓球室干净整洁，拍子忘带也可以现场借到备用拍，很贴心。", true),
            new SeedReview("乒乓球训练室", 4, "房间不大但很温馨，下课后过来打两局刚刚好。", false),

            // 舞蹈排练厅（5 条）
            new SeedReview("舞蹈排练厅", 5, "排练厅镜子很大，把杆也齐全，社团排练非常顺利。", false),
            new SeedReview("舞蹈排练厅", 4, "空间宽敞明亮，木地板很舒服，就是音响需要自己连接蓝牙。", false),
            new SeedReview("舞蹈排练厅", 5, "舞蹈社在这里排练了一个月，大家都说环境好，强烈推荐！", false),
            new SeedReview("舞蹈排练厅", 4, "场地很干净，换衣服稍微不方便，建议提前穿好练功服。", true),
            new SeedReview("舞蹈排练厅", 5, "灯光和镜面效果都很好，拍出来的排练视频特别好看。", false),

            // 音乐排练室（3 条）
            new SeedReview("音乐排练室", 5, "钢琴音色不错，吉他和音箱都能用，乐队排练终于有固定场地了。", false),
            new SeedReview("音乐排练室", 4, "房间隔音还可以，架子鼓稍微有点旧，但整体设备很齐全。", false),
            new SeedReview("音乐排练室", 5, "谱架和话筒都准备好了，声乐排练很方便，管理员也很热情。", false),

            // 学术交流中心多功能厅（4 条）
            new SeedReview("学术交流中心多功能厅", 5, "厅很大，LED 大屏清晰，舞台灯光效果也很好，举办讲座非常气派。", false),
            new SeedReview("学术交流中心多功能厅", 4, "多功能厅设施很现代，就是投影接口需要提前确认，建议活动前彩排一次。", true),
            new SeedReview("学术交流中心多功能厅", 5, "参加学院迎新晚会体验很好，音响效果震撼，座位舒适。", false),
            new SeedReview("学术交流中心多功能厅", 4, "移动座椅可以根据活动调整布局，很方便；停车位有点紧张。", false)
    );

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final TransactionTemplate txTemplate;
    private final ReadCache cache;

    public DemoReviewSeeder(JdbcTemplate jdbc, PasswordEncoder encoder, TransactionTemplate txTemplate, ReadCache cache) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.txTemplate = txTemplate;
        this.cache = cache;
    }

    @Override
    public void run(ApplicationArguments args) {
        // 仅处理带演示账号和全部演示场地的数据库。
        if (count("SELECT COUNT(*) FROM user_account WHERE account = 'student01'") == 0) return;
        if (count("SELECT COUNT(*) FROM reservation WHERE idempotency_key LIKE '" + REVIEW_KEY_PREFIX + "%'") > 0) return;

        Map<String, VenueRow> venues = new HashMap<>();
        for (VenueRow v : jdbc.query("SELECT id, name, location, capacity FROM venue",
                (rs, rowNum) -> new VenueRow(rs.getLong("id"), rs.getString("name"), rs.getString("location"), rs.getInt("capacity")))) {
            venues.put(v.name(), v);
        }
        for (SeedReview r : REVIEWS) if (!venues.containsKey(r.venue())) return;

        Boolean seeded = txTemplate.execute(status -> {
            seed(venues);
            return true;
        });
        if (Boolean.TRUE.equals(seeded)) cache.invalidate(ReadCache.Group.VENUES);
    }

    private void seed(Map<String, VenueRow> venues) {
        LocalDate today = LocalDate.now(TimeUtil.ZONE);
        LocalDateTime now = TimeUtil.now();
        Map<String, Long> userIds = new HashMap<>();
        String passwordHash = encoder.encode(DEMO_REVIEW_PASSWORD);
        for (Reviewer reviewer : REVIEWERS) {
            Long id = userId(reviewer.account());
            if (id == null) {
                jdbc.update("INSERT INTO user_account (account, password_hash, name, campus_id, campus_identity, status, version, created_at, updated_at) "
                                + "VALUES (?, ?, ?, ?, 'STUDENT', 'ACTIVE', 0, ?, ?)",
                        reviewer.account(), passwordHash, reviewer.name(), reviewer.campusId(), now, now);
                id = userId(reviewer.account());
                jdbc.update("INSERT INTO user_role (user_id, role_code) VALUES (?, 'USER')", id);
            }
            userIds.put(reviewer.account(), id);
        }

        int seq = 0;
        for (SeedReview review : REVIEWS) {
            seq++;
            VenueRow venue = venues.get(review.venue());
            Reviewer reviewer = REVIEWERS.get((seq - 1) % REVIEWERS.size());
            long userId = userIds.get(reviewer.account());
            LocalDate date = today.minusDays(2L + seq);
            LocalTime start = LocalTime.of(12, 0);
            LocalTime end = LocalTime.of(13, 30);
            int people = Math.min(venue.capacity(), 2 + (seq % 3));
            boolean exclusive = !"大学生创新工坊".equals(venue.name());
            String idempotencyKey = String.format(REVIEW_KEY_PREFIX + "%03d", seq);

            Long slotId = findSlot(venue.id(), date, start, end);
            if (slotId == null) {
                LocalDateTime slotCreatedAt = date.minusDays(3).atTime(8, 0);
                jdbc.update("INSERT INTO time_slot (venue_id, booking_date, start_time, end_time, capacity, reserved_count, exclusive_booking, "
                                + "status, version, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'OPEN', 0, ?, ?)",
                        venue.id(), Date.valueOf(date), Time.valueOf(start), Time.valueOf(end), venue.capacity(), people, exclusive,
                        Timestamp.valueOf(slotCreatedAt), Timestamp.valueOf(slotCreatedAt));
                slotId = findSlot(venue.id(), date, start, end);
            }

            LocalDateTime bookedAt = date.minusDays(2).atTime(9, 0);
            LocalDateTime reviewedAt = date.minusDays(1).atTime(10, 0);
            LocalDateTime checkedInAt = date.atTime(11, 55);
            LocalDateTime completedAt = date.atTime(21, 0);
            jdbc.update("INSERT INTO reservation (user_id, venue_id, slot_id, booking_date, start_time, end_time, venue_name, venue_location, "
                            + "people_count, purpose, status, reviewed_at, checked_in_at, idempotency_key, request_hash, exclusive_booking, version, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?, 0, ?, ?)",
                    userId, venue.id(), slotId, Date.valueOf(date), Time.valueOf(start), Time.valueOf(end), venue.name(), venue.location(),
                    people, purposeFor(venue.name()), Timestamp.valueOf(reviewedAt), Timestamp.valueOf(checkedInAt), idempotencyKey,
                    String.format("%064x", (long) seq), exclusive, Timestamp.valueOf(bookedAt), Timestamp.valueOf(completedAt));

            Long reservationId = jdbc.queryForObject("SELECT id FROM reservation WHERE user_id = ? AND idempotency_key = ?",
                    Long.class, userId, idempotencyKey);
            LocalDateTime reviewCreatedAt = date.plusDays(1).atTime(20, 0);
            jdbc.update("INSERT INTO review (venue_id, reservation_id, user_id, rating, content, anonymous_flag, status, version, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, 'PUBLISHED', 0, ?, ?)",
                    venue.id(), reservationId, userId, review.rating(), review.content(), review.anonymous(),
                    Timestamp.valueOf(reviewCreatedAt), Timestamp.valueOf(reviewCreatedAt));
        }
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private Long userId(String account) {
        List<Long> ids = jdbc.query("SELECT id FROM user_account WHERE account = ?", (rs, rowNum) -> rs.getLong(1), account);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private Long findSlot(long venueId, LocalDate date, LocalTime start, LocalTime end) {
        List<Long> ids = new ArrayList<>(jdbc.query(
                "SELECT id FROM time_slot WHERE venue_id = ? AND booking_date = ? AND start_time = ? AND end_time = ?",
                (rs, rowNum) -> rs.getLong(1), venueId, Date.valueOf(date), Time.valueOf(start), Time.valueOf(end)));
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static String purposeFor(String venue) {
        return switch (venue) {
            case "图书馆研讨室 A201" -> "课程小组讨论";
            case "风雨操场羽毛球场 1 号" -> "羽毛球双打练习";
            case "学生活动中心报告厅" -> "社团宣讲活动";
            case "大学生创新工坊" -> "科创项目开发";
            case "图书馆小组研讨室 B305" -> "竞赛备赛讨论";
            case "东区篮球场 1 号" -> "班级篮球训练";
            case "乒乓球训练室" -> "乒乓球日常练习";
            case "舞蹈排练厅" -> "舞蹈社社团排练";
            case "音乐排练室" -> "乐队排练";
            case "学术交流中心多功能厅" -> "学院学术讲座";
            default -> "校园场地使用";
        };
    }
}
