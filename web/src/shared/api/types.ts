import type { components } from "./schema";

export type Role = "USER" | "VENUE_ADMIN" | "SYSTEM_ADMIN";
export type ReservationStatus = "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED" | "CHECKED_IN" | "COMPLETED" | "EXPIRED";

export interface Page<T> { items: T[]; page: number; pageSize: number; total: number; totalPages: number; }

export type CurrentUser = components["schemas"]["CurrentUser"];
export type AuthToken = components["schemas"]["AuthToken"];
export type VenueSummary = components["schemas"]["VenueSummary"];
export type VenueDetail = components["schemas"]["VenueDetail"];
export type VenueAdminVO = components["schemas"]["VenueAdminVO"];
export type VenueUpsert = components["schemas"]["VenueUpsert"];
export type VenueRules = components["schemas"]["VenueRules"];
export type SlotAvailability = components["schemas"]["SlotAvailability"];
export type SlotDayView = components["schemas"]["SlotDayView"];
export type SlotAdminVO = components["schemas"]["SlotAdminVO"];
export type SlotBatchResult = components["schemas"]["SlotBatchResult"];
export type SlotBatchRequest = components["schemas"]["SlotBatchRequest"];
export type ReservationSummary = components["schemas"]["ReservationSummary"];
export type ReservationDetail = components["schemas"]["ReservationDetail"];
export type ReservationAdminSummary = components["schemas"]["ReservationAdminSummary"];
export type ReservationAdminDetail = components["schemas"]["ReservationAdminDetail"];
export type PublicReviewVO = components["schemas"]["PublicReviewVO"];
export type MyReviewVO = components["schemas"]["MyReviewVO"];
export type ReviewAdminVO = components["schemas"]["ReviewAdminVO"];
export type NotificationVO = components["schemas"]["NotificationVO"];
export type AnnouncementVO = components["schemas"]["AnnouncementVO"];
export type AnnouncementAdminVO = components["schemas"]["AnnouncementAdminVO"];
export type CheckinTicketVO = components["schemas"]["CheckinTicketVO"];
export type CheckinPreviewVO = components["schemas"]["CheckinPreviewVO"];
export type CheckinResult = components["schemas"]["CheckinResult"];
export type StatsOverview = components["schemas"]["StatsOverview"];
export type UserAdminVO = components["schemas"]["UserAdminVO"];
export type ManagersView = components["schemas"]["ManagersView"];

export interface ApiEnvelope<T> { code: string; message: string; data: T | null; traceId: string; fieldErrors?: Array<{ field: string; reason: string }>; }

export type ReservationCreate = components["schemas"]["ReservationCreate"];
export type PairingInput = components["schemas"]["PairingInput"];
export type PairingCreateRequest = components["schemas"]["PairingCreateRequest"];
export type PairingJoinRequest = components["schemas"]["PairingJoinRequest"];
export type PairingCardVO = components["schemas"]["PairingCardVO"];
export type PairingSkillLevel = PairingInput["skillLevel"];
export type PairingStatus = PairingCardVO["status"];
export type WaitlistEntryVO = components["schemas"]["WaitlistEntryVO"];
export type WaitlistJoinRequest = components["schemas"]["WaitlistJoinRequest"];
export type WaitlistStatus = WaitlistEntryVO["status"];
