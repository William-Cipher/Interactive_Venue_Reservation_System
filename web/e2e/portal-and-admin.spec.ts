import { expect, test } from "@playwright/test";

test.describe("CIVRS Docker 集成 E2E（需设置 E2E_BASE_URL）", () => {
  test.beforeEach(() => test.skip(!process.env.E2E_BASE_URL, "Set E2E_BASE_URL to a running Compose deployment"));

  test("student can login, browse venues and open reservations page", async ({ page }) => {
    await page.goto("/login");
    await page.getByPlaceholder("请输入账号").fill("student01");
    await page.getByPlaceholder("请输入密码").fill("User@123456");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByText("预约校园场地")).toBeVisible();
    await page.getByRole("menuitem", { name: "我的预约" }).click();
    await expect(page).toHaveURL(/\/reservations$/);
    await expect(page.getByText("我的预约", { exact: true }).first()).toBeVisible();
  });

  test("plain student is blocked from admin user management route", async ({ page }) => {
    await page.goto("/login");
    await page.getByPlaceholder("请输入账号").fill("student01");
    await page.getByPlaceholder("请输入密码").fill("User@123456");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.goto("/admin/users");
    await expect(page).toHaveURL(/\/403$/);
  });

  test("system admin can open dashboard", async ({ page }) => {
    await page.goto("/login");
    await page.getByPlaceholder("请输入账号").fill("admin");
    await page.getByPlaceholder("请输入密码").fill("Admin@123456");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.goto("/admin/stats");
    await expect(page.getByText("运营统计看板")).toBeVisible();
  });
});
