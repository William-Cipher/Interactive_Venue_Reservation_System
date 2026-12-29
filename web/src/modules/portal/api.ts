import { http } from "@/shared";
import type {
  AnnouncementVO, MyReviewVO, NotificationVO, Page, PairingCardVO, PairingCreateRequest,
  PublicReviewVO, ReservationCreate, ReservationDetail, ReservationStatus, ReservationSummary,
  SlotDayView, VenueDetail, VenueSummary, WaitlistEntryVO, WaitlistJoinRequest
} from "@/shared";

export const portalApi = {
  venues: (params: Record<string, unknown>) => http<Page<VenueSummary>>({ url: "/venues", params }),
  venue: (id: string) => http<VenueDetail>({ url: `/venues/${id}` }),
  slots: (venueId: string, date: string) => http<SlotDayView>({ url: `/venues/${venueId}/slots`, params: { date } }),
  createReservation: (body: ReservationCreate, idemKey: string) =>
    http<ReservationDetail>({ method: "POST", url: "/reservations", data: body, idempotencyKey: idemKey, skipErrorToast: true }),
  myReservations: (status: string | undefined, page: number, pageSize: number) => http<Page<ReservationSummary>>({ url: "/reservations/my", params: { status, page, pageSize } }),
  reservation: (id: string) => http<ReservationDetail>({ url: `/reservations/${id}` }),
  cancel: (id: string, version: number) => http<ReservationDetail>({ method: "POST", url: `/reservations/${id}/cancel`, data: { version }, skipErrorToast: true }),
  ticket: (id: string) => http<import("@/shared").CheckinTicketVO>({ url: `/reservations/${id}/checkin-ticket` }),
  reviews: (venueId: string, page = 1, pageSize = 10) => http<Page<PublicReviewVO>>({ url: `/venues/${venueId}/reviews`, params: { page, pageSize } }),
  createReview: (body: { reservationId: string; rating: number; content: string; anonymous: boolean }) => http<MyReviewVO>({ method: "POST", url: "/reviews", data: body }),
  notifications: (isRead: boolean | undefined, page = 1, pageSize = 10) => http<Page<NotificationVO>>({ url: `/notifications/my`, params: { isRead, page, pageSize } }),
  unread: () => http<{ count: number }>({ url: "/notifications/unread-count", skipErrorToast: true }),
  readNotification: (id: string) => http<NotificationVO>({ method: "POST", url: `/notifications/${id}/read` }),
  readAllNotifications: () => http<{ updatedCount: number }>({ method: "POST", url: "/notifications/read-all" }),
  announcements: (page = 1, pageSize = 10) => http<Page<AnnouncementVO>>({ url: "/announcements", params: { page, pageSize } }),

  // 场馆共享与临时拼场
  venuePairings: (venueId: string, bookingDate: string, slotId?: string) =>
    http<PairingCardVO[]>({ url: `/venues/${venueId}/pairings`, params: { bookingDate, slotId }, skipErrorToast: true }),
  createPairing: (body: PairingCreateRequest) =>
    http<PairingCardVO>({ method: "POST", url: "/pairings", data: body, skipErrorToast: true }),
  joinPairing: (id: string, peopleCount: number) =>
    http<PairingCardVO>({ method: "POST", url: `/pairings/${id}/join`, data: { peopleCount }, skipErrorToast: true }),
  quitPairing: (id: string) =>
    http<PairingCardVO>({ method: "POST", url: `/pairings/${id}/quit`, data: {}, skipErrorToast: true }),
  closePairing: (id: string) =>
    http<PairingCardVO>({ method: "POST", url: `/pairings/${id}/close`, data: {}, skipErrorToast: true }),
  myPairings: () => http<PairingCardVO[]>({ url: "/pairings/my", skipErrorToast: true }),

  // 满员候补（先到先得，名额释放后自动递补）
  joinWaitlist: (body: WaitlistJoinRequest) =>
    http<WaitlistEntryVO>({ method: "POST", url: "/waitlists", data: body, skipErrorToast: true }),
  myWaitlists: () => http<WaitlistEntryVO[]>({ url: "/waitlists/my", skipErrorToast: true }),
  cancelWaitlist: (id: string) =>
    http<WaitlistEntryVO>({ method: "POST", url: `/waitlists/${id}/cancel`, data: {}, skipErrorToast: true }),

  statuses: (): ReservationStatus[] => ["PENDING", "APPROVED", "CHECKED_IN", "COMPLETED", "REJECTED", "CANCELLED", "EXPIRED"]
};
