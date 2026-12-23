export type TagType = "primary" | "success" | "warning" | "info" | "danger";
export interface StatusMeta { label: string; type: TagType; }

const RESERVATION: Record<string, StatusMeta> = {
  PENDING: { label: "待审核", type: "warning" },
  APPROVED: { label: "已通过", type: "primary" },
  CHECKED_IN: { label: "已签到", type: "success" },
  COMPLETED: { label: "已完成", type: "success" },
  REJECTED: { label: "已拒绝", type: "danger" },
  CANCELLED: { label: "已取消", type: "info" },
  EXPIRED: { label: "已过期", type: "info" }
};
const SLOT: Record<string, StatusMeta> = {
  AVAILABLE: { label: "可预约", type: "success" },
  FULL: { label: "已满", type: "info" },
  CLOSED: { label: "未开放", type: "danger" },
  BOOKING_CLOSED: { label: "停止预订", type: "warning" },
  OPEN: { label: "开放", type: "success" }
};
const VENUE: Record<string, StatusMeta> = {
  OPEN: { label: "开放中", type: "success" },
  MAINTENANCE: { label: "维护中", type: "warning" },
  CLOSED: { label: "已关闭", type: "info" }
};
const REVIEW: Record<string, StatusMeta> = {
  PUBLISHED: { label: "公开中", type: "success" },
  HIDDEN: { label: "已隐藏", type: "info" },
  ACTIVE: { label: "正常", type: "success" },
  DISABLED: { label: "已禁用", type: "danger" }
};

export function statusMeta(kind: "reservation" | "slot" | "venue" | "review", value: string): StatusMeta {
  const map = kind === "reservation" ? RESERVATION : kind === "slot" ? SLOT : kind === "venue" ? VENUE : REVIEW;
  return map[value] || { label: value, type: "info" };
}
