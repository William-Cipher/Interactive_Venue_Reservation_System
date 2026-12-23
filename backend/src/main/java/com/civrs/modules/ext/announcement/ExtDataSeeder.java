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
        a.setContent("MVP 版本已上线。预约提交后进入待审核状态，审核通过后可在开始前 30 分钟出示签到二维码，由场地管理员确认签到。取消预约请至少提前 60 分钟操作。");
        a.setStatus("PUBLISHED"); a.setStartAt(now.minusDays(1)); a.setEndAt(now.plusDays(90)); a.setPublishedAt(now); a.setVersion(0); a.setCreatedAt(now); a.setUpdatedAt(now);
        mapper.insert(a);
    }
}

