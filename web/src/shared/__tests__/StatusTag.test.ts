import { describe, expect, it } from "vitest";
import { mount } from "@vue/test-utils";
import ElementPlus from "element-plus";
import StatusTag from "../components/StatusTag.vue";
import { statusMeta } from "../constants/enums";

describe("StatusTag and enum mapping", () => {
  it("maps every reservation status", () => {
    for (const s of ["PENDING", "APPROVED", "REJECTED", "CANCELLED", "CHECKED_IN", "COMPLETED", "EXPIRED"]) {
      expect(statusMeta("reservation", s).label).toBeTruthy();
    }
  });
  it("renders Chinese label for approved status", () => {
    const wrapper = mount(StatusTag, { props: { kind: "reservation", value: "APPROVED" }, global: { plugins: [ElementPlus] } });
    expect(wrapper.text()).toContain("已通过");
  });
});
