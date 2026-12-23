package com.civrs.modules.ext.checkin;

import com.baomidou.mybatisplus.annotation.IdType;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
@TableName("checkin_record")
public class CheckinRecord {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reservationId;

    private Long operatorId;

    private LocalDateTime checkedInAt;

    private LocalDateTime createdAt;

    public CheckinRecord() {}
    public CheckinRecord(Long id, Long reservationId, Long operatorId, LocalDateTime checkedInAt, LocalDateTime createdAt) {
        this.id = id;
        this.reservationId = reservationId;
        this.operatorId = operatorId;
        this.checkedInAt = checkedInAt;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }

    public Long getOperatorId() { return operatorId; }
    public void setOperatorId(Long operatorId) { this.operatorId = operatorId; }

    public LocalDateTime getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(LocalDateTime checkedInAt) { this.checkedInAt = checkedInAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

}
