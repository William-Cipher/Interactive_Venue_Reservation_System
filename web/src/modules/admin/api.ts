import { http } from "@/shared";
import type { AnnouncementAdminVO, ManagersView, Page, ReservationAdminDetail, ReservationAdminSummary, ReviewAdminVO, SlotAdminVO, SlotBatchRequest, SlotBatchResult, StatsOverview, UserAdminVO, VenueAdminVO, VenueDetail, VenueUpsert } from "@/shared";

export const adminApi = {
  stats: (params: { from: string; to: string; venueId?: string }) => http<StatsOverview>({ url: "/admin/stats/overview", params }),
  venues: (params: Record<string, unknown>) => http<Page<VenueAdminVO>>({ url: "/admin/venues", params }),
  venue: (id: string) => http<VenueAdminVO>({ url: `/admin/venues/${id}` }),
  createVenue: (body: VenueUpsert) => http<VenueDetail>({ method: "POST", url: "/admin/venues", data: body }),
  updateVenue: (id: string, body: VenueUpsert) => http<VenueAdminVO>({ method: "PUT", url: `/admin/venues/${id}`, data: body }),
  setManagers: (id: string, managerIds: string[], version: number) => http<ManagersView>({ method: "PUT", url: `/admin/venues/${id}/managers`, data: { managerIds, version } }),
  venueStatus: (id: string, status: string, version: number) => http<VenueAdminVO>({ method: "PATCH", url: `/admin/venues/${id}/status`, data: { status, version } }),
  slots: (venueId: string, startDate: string, endDate: string) => http<SlotAdminVO[]>({ url: `/admin/venues/${venueId}/slots`, params: { startDate, endDate } }),
  batchSlots: (body: SlotBatchRequest) => http<SlotBatchResult>({ method: "POST", url: "/admin/slots/batch", data: body }),
  updateSlot: (id: string, body: { startTime: string; endTime: string; capacity: number; version: number }) => http<SlotAdminVO>({ method: "PUT", url: `/admin/slots/${id}`, data: body }),
  slotStatus: (id: string, status: "OPEN" | "CLOSED", version: number) => http<SlotAdminVO>({ method: "PATCH", url: `/admin/slots/${id}/status`, data: { status, version } }),
  users: (params: Record<string, unknown>) => http<Page<UserAdminVO>>({ url: "/admin/users", params }),
  userStatus: (id: string, status: "ACTIVE" | "DISABLED", version: number) => http<UserAdminVO>({ method: "PATCH", url: `/admin/users/${id}/status`, data: { status, version } }),
  userRoles: (id: string, roles: string[], version: number) => http<UserAdminVO>({ method: "PUT", url: `/admin/users/${id}/roles`, data: { roles, version } }),
  reservations: (params: Record<string, unknown>) => http<Page<ReservationAdminSummary>>({ url: "/admin/reservations", params }),
  reservation: (id: string) => http<ReservationAdminDetail>({ url: `/admin/reservations/${id}` }),
  approve: (id: string, version: number, comment?: string) => http<ReservationAdminDetail>({ method: "POST", url: `/admin/reservations/${id}/approve`, data: { version, comment } }),
  reject: (id: string, version: number, reason: string) => http<ReservationAdminDetail>({ method: "POST", url: `/admin/reservations/${id}/reject`, data: { version, reason } }),
  forceCancel: (id: string, version: number, reason: string) => http<ReservationAdminDetail>({ method: "POST", url: `/admin/reservations/${id}/cancel`, data: { version, reason } }),
  checkinPreview: (reservationId: string) => http<import("@/shared").CheckinPreviewVO>({ url: "/admin/checkins/preview", params: { reservationId }, skipErrorToast: true }),
  checkinConfirm: (reservationId: string, version: number) => http<import("@/shared").CheckinResult>({ method: "POST", url: "/admin/checkins", data: { reservationId, version }, skipErrorToast: true }),
  reviews: (params: Record<string, unknown>) => http<Page<ReviewAdminVO>>({ url: "/admin/reviews", params }),
  moderateReview: (id: string, status: "PUBLISHED" | "HIDDEN", version: number, reason?: string) => http<ReviewAdminVO>({ method: "PATCH", url: `/admin/reviews/${id}/status`, data: { status, version, reason } }),
  announcements: (page = 1, pageSize = 10) => http<Page<AnnouncementAdminVO>>({ url: "/admin/announcements", params: { page, pageSize } }),
  createAnnouncement: (body: { title: string; content: string; startAt: string; endAt: string; status: string }) => http<AnnouncementAdminVO>({ method: "POST", url: "/admin/announcements", data: body }),
  updateAnnouncement: (id: string, body: { title: string; content: string; startAt: string; endAt: string; status: string; version: number }) => http<AnnouncementAdminVO>({ method: "PUT", url: `/admin/announcements/${id}`, data: body }),
  uploadImage: (file: File) => { const fd = new FormData(); fd.append("file", file); return http<{ fileId: string; url: string; mimeType: string; size: number }>({ method: "POST", url: "/files/images", data: fd }); }
};
