package com.civrs.contract;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.*;

import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiCoverageTest {
    private static final List<Class<?>> CONTROLLERS = List.of(
            com.civrs.modules.core.iam.AuthController.class,
            com.civrs.modules.core.iam.UserAdminController.class,
            com.civrs.modules.core.venue.VenueController.class,
            com.civrs.modules.core.venue.AdminVenueController.class,
            com.civrs.modules.core.slot.AdminSlotController.class,
            com.civrs.modules.core.reservation.UserReservationController.class,
            com.civrs.modules.core.reservation.AdminReservationController.class,
            com.civrs.modules.ext.review.ReviewController.class,
            com.civrs.modules.ext.review.AdminReviewController.class,
            com.civrs.modules.ext.notification.NotificationController.class,
            com.civrs.modules.ext.announcement.UserAnnouncementController.class,
            com.civrs.modules.ext.announcement.AdminAnnouncementController.class,
            com.civrs.modules.ext.checkin.CheckinUserController.class,
            com.civrs.modules.ext.checkin.AdminCheckinController.class,
            com.civrs.modules.ext.stats.StatsController.class,
            com.civrs.modules.ext.file.FileController.class,
            com.civrs.modules.ext.infra.HealthController.class,
            com.civrs.modules.ext.pairing.PairingController.class,
            com.civrs.modules.core.waitlist.WaitlistController.class
    );

    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete");

    @Test
    @SuppressWarnings("unchecked")
    void controllerMappingsMatchBundledOpenApiExactly() throws Exception {
        String configured = System.getProperty("contracts.file");
        Path specPath = configured != null ? Path.of(configured) : Path.of("..", "contracts", "dist", "openapi.yaml");
        assertTrue(Files.exists(specPath), "OpenAPI bundle not found: " + specPath.toAbsolutePath());

        Map<String, Object> doc;
        try (InputStream in = Files.newInputStream(specPath)) {
            doc = new org.yaml.snakeyaml.Yaml().load(in);
        }
        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) doc.get("paths");
        Set<String> expected = new TreeSet<>();
        for (Map.Entry<String, Map<String, Object>> entry : paths.entrySet()) {
            for (Map.Entry<String, Object> opEntry : entry.getValue().entrySet()) {
                if (HTTP_METHODS.contains(opEntry.getKey())) {
                    Map<String, Object> op = (Map<String, Object>) opEntry.getValue();
                    assertNotNull(op.get("operationId"), "Missing operationId on " + opEntry.getKey() + " " + entry.getKey());
                    assertNotNull(op.get("responses"), "Missing responses on " + entry.getKey());
                    expected.add(opEntry.getKey().toUpperCase() + " " + entry.getKey());
                }
            }
        }

        List<Map<String, Object>> servers = (List<Map<String, Object>>) doc.get("servers");
        String serverBase = servers != null && !servers.isEmpty() ? String.valueOf(servers.get(0).get("url")) : "/api/v1";
        if (serverBase.endsWith("/")) serverBase = serverBase.substring(0, serverBase.length() - 1);

        Set<String> actual = new TreeSet<>();
        for (Class<?> cls : CONTROLLERS) {
            String base = "";
            RequestMapping rm = cls.getAnnotation(RequestMapping.class);
            if (rm != null && rm.value().length > 0) base = rm.value()[0];
            for (Method method : cls.getDeclaredMethods()) {
                for (Annotation a : method.getAnnotations()) {
                    String http = null;
                    String[] values = null;
                    if (a instanceof GetMapping m) { http = "GET"; values = m.value(); }
                    else if (a instanceof PostMapping m) { http = "POST"; values = m.value(); }
                    else if (a instanceof PutMapping m) { http = "PUT"; values = m.value(); }
                    else if (a instanceof PatchMapping m) { http = "PATCH"; values = m.value(); }
                    else if (a instanceof DeleteMapping m) { http = "DELETE"; values = m.value(); }
                    if (http != null) {
                        for (String sub : values) {
                            String full = join(base, sub);
                            if (full.startsWith(serverBase)) full = full.substring(serverBase.length());
                            actual.add(http + " " + (full.isEmpty() ? "/" : full));
                        }
                    }
                }
            }
        }

        assertEquals(60, expected.size(), "Baseline must contain 60 operations (57 existing + 3 waitlist)");
        assertEquals(expected, actual, "Controller mappings and OpenAPI contract differ");
    }

    private static String join(String base, String sub) {
        String full = (base + "/" + sub).replaceAll("/{2,}", "/");
        return full.length() > 1 && full.endsWith("/") ? full.substring(0, full.length() - 1) : full;
    }
}
