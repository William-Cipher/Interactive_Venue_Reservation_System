package com.civrs.modules.ext.checkin;

import com.civrs.modules.ext.checkin.CheckinDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.Ids;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.ReservationCommandFacade;
import com.civrs.modules.core.api.ReservationQueryFacade;
import com.civrs.modules.core.api.ReservationSnapshot;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.reservation.ReservationDtos;
import com.civrs.modules.core.reservation.ReservationDtos.ReservationDetail;
import com.civrs.modules.core.slot.BookingRules;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;


@Service
public class CheckinService {
    private final CheckinMapper checkinMapper;
    private final ReservationQueryFacade reservationQuery;
    private final ReservationCommandFacade reservationCommand;
    private final VenueAccessFacade venueAccess;
    private final TransactionTemplate txTemplate;
    private final ObjectMapper objectMapper;

    public CheckinService(CheckinMapper checkinMapper, ReservationQueryFacade reservationQuery, ReservationCommandFacade reservationCommand,
                          VenueAccessFacade venueAccess, TransactionTemplate txTemplate, ObjectMapper objectMapper) {
        this.checkinMapper = checkinMapper; this.reservationQuery = reservationQuery; this.reservationCommand = reservationCommand;
        this.venueAccess = venueAccess; this.txTemplate = txTemplate; this.objectMapper = objectMapper;
    }

    public CheckinDtos.CheckinTicketVO ticket(long userId, long reservationId) {
        ReservationSnapshot s = reservationQuery.findSnapshot(reservationId).orElseThrow(() -> BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在"));
        if (!s.userId().equals(userId)) throw BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在");
        LocalDateTime now = TimeUtil.now();
        LocalDateTime from = BookingRules.checkinOpens(s.bookingDate(), s.startTime());
        LocalDateTime to = BookingRules.checkinCloses(s.bookingDate(), s.startTime(), s.endTime());
        String qr = null, state, reason = null;
        if ("CHECKED_IN".equals(s.status()) || "COMPLETED".equals(s.status())) { state = "CHECKED_IN"; }
        else if (BookingRules.inCheckinWindow(s.status(), s.bookingDate(), s.startTime(), s.endTime(), now)) { state = "READY"; qr = qrJson(s.id()); }
        else if ("APPROVED".equals(s.status()) && now.isBefore(from)) { state = "NOT_OPEN"; reason = "签到将于开始前 15 分钟开放"; }
        else { state = "UNAVAILABLE"; reason = "APPROVED".equals(s.status()) ? "已超过该预约的签到时间" : "当前预约状态不可签到"; }
        return new CheckinDtos.CheckinTicketVO(String.valueOf(s.id()), qr, TimeUtil.iso(from), TimeUtil.iso(to), state, reason, TimeUtil.nowIso());
    }

    public CheckinDtos.CheckinPreviewVO preview(long operatorId, long reservationId) {
        ReservationSnapshot s = reservationQuery.findSnapshot(reservationId).orElseThrow(() -> BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在"));
        venueAccess.assertCanManage(operatorId, s.venueId());
        LocalDateTime now = TimeUtil.now();
        LocalDateTime from = BookingRules.checkinOpens(s.bookingDate(), s.startTime());
        LocalDateTime to = BookingRules.checkinCloses(s.bookingDate(), s.startTime(), s.endTime());
        boolean ok = BookingRules.inCheckinWindow(s.status(), s.bookingDate(), s.startTime(), s.endTime(), now);
        String reason = ok ? null : ("APPROVED".equals(s.status()) ? "不在签到时间窗内" : "预约状态不是已通过（当前：" + s.status() + "）");
        long checkedCount = checkinMapper.selectCount(new LambdaQueryWrapper<CheckinRecord>().eq(CheckinRecord::getReservationId, s.id()));
        if (checkedCount > 0) { ok = false; reason = "该预约已完成签到"; }
        ReservationDtos.Applicant app = new ReservationDtos.Applicant(String.valueOf(s.userId()), s.applicantName(), s.applicantCampusId(), s.applicantAccount());
        return new CheckinDtos.CheckinPreviewVO(ReservationDtos.ReservationSummary.fromSnapshot(s), app, s.version(), TimeUtil.iso(from), TimeUtil.iso(to), ok, reason);
    }

    public CheckinDtos.CheckinResult confirm(long operatorId, CheckinDtos.CheckinConfirmRequest req) {
        return record(operatorId, Ids.parse(req.reservationId(), "reservationId"), req.version(), false);
    }

    public CheckinDtos.CheckinResult selfCheckin(long userId, long reservationId, int version) {
        return record(userId, reservationId, version, true);
    }

    private CheckinDtos.CheckinResult record(long operatorId, long rid, int version, boolean self) {
        try {
            return txTemplate.execute(st -> {
                ReservationSnapshot s = reservationQuery.findSnapshot(rid).orElseThrow(() -> BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在"));
                if (self) {
                    if (s.userId() != operatorId) throw BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在");
                } else {
                    venueAccess.assertCanManage(operatorId, s.venueId());
                }
                if ("CHECKED_IN".equals(s.status()) || "COMPLETED".equals(s.status())) {
                    throw BizException.conflict("CHECKIN_DUPLICATE", "该预约已完成签到");
                }
                ReservationSnapshot updated = reservationCommand.markCheckedIn(rid, operatorId, version);
                LocalDateTime now = updated.checkedInAt();
                CheckinRecord rec = new CheckinRecord();
                rec.setReservationId(rid); rec.setOperatorId(operatorId); rec.setCheckedInAt(now); rec.setCreatedAt(now);
                checkinMapper.insert(rec);
                ReservationDetail detail = ReservationDetail.fromSnapshot(updated, TimeUtil.iso(now), List.of());
                return new CheckinDtos.CheckinResult(String.valueOf(rec.getId()), TimeUtil.iso(now), detail);
            });
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("CHECKIN_DUPLICATE", "该预约已存在签到记录");
        }
    }

    private String qrJson(Long id) {
        try { return objectMapper.writeValueAsString(Map.of("v", 1, "reservationId", String.valueOf(id))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
}
