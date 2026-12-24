package com.civrs.modules.ext.infra;

import com.civrs.common.api.ApiResponse;
import java.util.Map;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import com.civrs.common.exception.BizException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@io.swagger.v3.oas.annotations.security.SecurityRequirements
@RestController
@RequestMapping("/api/v1")
public class HealthController {
    private final JdbcTemplate jdbc;
    private final ApplicationAvailability availability;

    public HealthController(JdbcTemplate jdbc, ApplicationAvailability availability) {
        this.jdbc = jdbc;
        this.availability = availability;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, String>> health() {
        if (availability.getReadinessState() != ReadinessState.ACCEPTING_TRAFFIC) {
            throw new BizException(503, "NOT_READY", "服务正在启动");
        }
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ApiResponse.ok(Map.of("status", "UP"));
        } catch (DataAccessException e) {
            throw new BizException(503, "DATABASE_UNAVAILABLE", "数据库暂不可用");
        }
    }
}
