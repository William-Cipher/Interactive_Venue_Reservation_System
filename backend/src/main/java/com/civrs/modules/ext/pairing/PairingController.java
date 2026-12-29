package com.civrs.modules.ext.pairing;

import com.civrs.common.api.ApiResponse;
import com.civrs.common.util.Ids;
import com.civrs.modules.ext.pairing.PairingDtos.PairingCardVO;
import com.civrs.modules.ext.pairing.PairingDtos.PairingCreateRequest;
import com.civrs.modules.ext.pairing.PairingDtos.PairingJoinRequest;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PairingController {
    private final PairingPostService service;
    public PairingController(PairingPostService service) { this.service = service; }

    @GetMapping("/venues/{id}/pairings")
    public ApiResponse<List<PairingCardVO>> venuePairings(
            @PathVariable long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bookingDate,
            @RequestParam(required = false) String slotId) {
        Long parsedSlot = slotId == null || slotId.isBlank() ? null : Ids.parse(slotId, "slotId");
        return ApiResponse.ok(service.listForVenue(SecurityUtils.userId(), id, bookingDate, parsedSlot));
    }

    @PostMapping("/pairings")
    public ApiResponse<PairingCardVO> create(@Valid @RequestBody PairingCreateRequest req) {
        return ApiResponse.ok(service.createStandalone(SecurityUtils.userId(), req));
    }

    @PostMapping("/pairings/{id}/join")
    public ApiResponse<PairingCardVO> join(@PathVariable long id, @Valid @RequestBody PairingJoinRequest req) {
        return ApiResponse.ok(service.join(SecurityUtils.userId(), id, req.peopleCount()));
    }

    @PostMapping("/pairings/{id}/quit")
    public ApiResponse<PairingCardVO> quit(@PathVariable long id) {
        return ApiResponse.ok(service.quit(SecurityUtils.userId(), id));
    }

    @PostMapping("/pairings/{id}/close")
    public ApiResponse<PairingCardVO> close(@PathVariable long id) {
        return ApiResponse.ok(service.close(SecurityUtils.userId(), id));
    }

    @GetMapping("/pairings/my")
    public ApiResponse<List<PairingCardVO>> my() {
        return ApiResponse.ok(service.myList(SecurityUtils.userId()));
    }
}
