package com.civrs.modules.ext.announcement;

import com.civrs.common.util.TimeUtil;
import java.time.LocalDateTime;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;


@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ExtDataSeeder implements ApplicationRunner {
    private final AnnouncementMapper mapper;
    public ExtDataSeeder(AnnouncementMapper mapper) { this.mapper = mapper; }
    @Override
    public void run(ApplicationArguments args) {
        if (mapper.selectCount(null) > 0) return;
        LocalDateTime now = TimeUtil.now();
        Announcement a = new Announcement();
        a.setTitle("校园互动场地预约系统试运行公告");
        a.setContent("待审核的预约可随时取消。已通过的预约请按场地规定提前取消，默认提前 2 小时。开始前 15 分钟至开始后 30 分钟可自助签到或出示签到码，最晚不超过时段结束时间。");
        a.setStatus("PUBLISHED"); a.setStartAt(now.minusDays(1)); a.setEndAt(now.plusDays(90)); a.setPublishedAt(now); a.setVersion(0); a.setCreatedAt(now); a.setUpdatedAt(now);
        mapper.insert(a);
    }
}
