package com.civrs.modules.core.venue;

import com.civrs.common.api.PageResult;
import com.civrs.modules.core.venue.VenueDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.modules.core.slot.TimeSlotService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;


@RestController
@RequestMapping("/api/v1")
public class VenueController {
    private final VenueService venueService;
    private final TimeSlotService slotService;
    public VenueController(VenueService venueService, TimeSlotService slotService) { this.venueService = venueService; this.slotService = slotService; }

    @GetMapping("/venues")
    public ApiResponse<PageResult<VenueDtos.VenueSummary>> list(@RequestParam(defaultValue = "1") long page,
        @RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String keyword, @RequestParam(required = false) String type) {
        return ApiResponse.ok(venueService.listUser(page, pageSize, keyword, type));
    }
    @GetMapping("/venues/{id}")
    public ApiResponse<VenueDtos.VenueDetail> detail(@PathVariable long id) {
        return ApiResponse.ok(venueService.getUserDetail(id));
    }
    @GetMapping("/venues/{id}/slots")
    public ApiResponse<VenueDtos.SlotDayView> slots(@PathVariable long id,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(slotService.userDay(id, date));
    }
}

