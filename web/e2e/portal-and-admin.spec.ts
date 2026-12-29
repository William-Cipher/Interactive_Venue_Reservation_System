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
    // 先等登录完成（URL 跳到首页、token 已写入 localStorage）再整页跳转；
    // 否则 goto 会在登录请求还没回来时就把它取消（trace 里 /auth/login 的 status = -1）。
    await expect(page).toHaveURL(/\/$/);
    await page.goto("/admin/users");
    await expect(page).toHaveURL(/\/403$/);
  });

  test("system admin can open dashboard", async ({ page }) => {
    await page.goto("/login");
    await page.getByPlaceholder("请输入账号").fill("admin");
    await page.getByPlaceholder("请输入密码").fill("Admin@123456");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await expect(page).toHaveURL(/\/$/); // 同样：等登录成功再 goto，别打断 /auth/login
    await page.goto("/admin/stats");
    await expect(page.getByText("运营统计看板")).toBeVisible();
  });

  test("student can see pairing section on venue detail and open pairing form", async ({ page }) => {
    await page.goto("/login");
    await page.getByPlaceholder("请输入账号").fill("student01");
    await page.getByPlaceholder("请输入密码").fill("User@123456");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await expect(page).toHaveURL(/\/$/);
    await page.locator(".venue-card").first().click();
    await expect(page).toHaveURL(/\/venues\/\d+$/);
    await expect(page.getByText("临时拼场 · 寻找球友", { exact: false })).toBeVisible();
    await page.getByRole("menuitem", { name: "我的拼场" }).click();
    await expect(page).toHaveURL(/\/my-pairings$/);
    await expect(page.getByText("我的拼场", { exact: true }).first()).toBeVisible();
    await page.getByRole("button", { name: "为已有预约发布拼场" }).click();
    await expect(page.getByText("选择我尚未开始的有效预约")).toBeVisible();
  });
});
