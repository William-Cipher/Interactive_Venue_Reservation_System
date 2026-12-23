import { http } from "@/shared";
import type { AnnouncementVO, MyReviewVO, NotificationVO, Page, PublicReviewVO, ReservationDetail, ReservationStatus, ReservationSummary, SlotDayView, VenueDetail, VenueSummary } from "@/shared";

export const portalApi = {
  venues: (params: Record<string, unknown>) => http<Page<VenueSummary>>({ url: "/venues", params }),
  venue: (id: string) => http<VenueDetail>({ url: `/venues/${id}` }),
  slots: (venueId: string, date: string) => http<SlotDayView>({ url: `/venues/${venueId}/slots`, params: { date } }),
  createReservation: (body: { venueId: string; slotId: string; bookingDate: string; purpose: string; peopleCount: number }, idemKey: string) =>
    http<ReservationDetail>({ method: "POST", url: "/reservations", data: body, idempotencyKey: idemKey, skipErrorToast: true }),
  myReservations: (status: string | undefined, page: number, pageSize: number) => http<Page<ReservationSummary>>({ url: "/reservations/my", params: { status, page, pageSize } }),
  reservation: (id: string) => http<ReservationDetail>({ url: `/reservations/${id}` }),
  cancel: (id: string, version: number) => http<ReservationDetail>({ method: "POST", url: `/reservations/${id}/cancel`, data: { version }, skipErrorToast: true }),
  ticket: (id: string) => http<import("@/shared").CheckinTicketVO>({ url: `/reservations/${id}/checkin-ticket` }),
  reviews: (venueId: string, page = 1, pageSize = 10) => http<Page<PublicReviewVO>>({ url: `/venues/${venueId}/reviews`, params: { page, pageSize } }),
  createReview: (body: { reservationId: string; rating: number; content: string; anonymous: boolean }) => http<MyReviewVO>({ method: "POST", url: "/reviews", data: body }),
  notifications: (isRead: boolean | undefined, page = 1, pageSize = 10) => http<Page<NotificationVO>>({ url: "/notifications/my", params: { isRead, page, pageSize } }),
  unread: () => http<{ count: number }>({ url: "/notifications/unread-count", skipErrorToast: true }),
  readNotification: (id: string) => http<NotificationVO>({ method: "POST", url: `/notifications/${id}/read` }),
  readAllNotifications: () => http<{ updatedCount: number }>({ method: "POST", url: "/notifications/read-all" }),
  announcements: (page = 1, pageSize = 10) => http<Page<AnnouncementVO>>({ url: "/announcements", params: { page, pageSize } }),
  statuses: (): ReservationStatus[] => ["PENDING", "APPROVED", "CHECKED_IN", "COMPLETED", "REJECTED", "CANCELLED", "EXPIRED"]
};
