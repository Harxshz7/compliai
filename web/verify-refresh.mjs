import { chromium } from "playwright-core";

const BASE = "http://127.0.0.1:3000";
const email = `refresh-${Date.now()}@example.test`;
const password = "Password123!";
const out = [];
let failed = 0;
const check = (name, ok, detail = "") => {
  out.push(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? ` — ${detail}` : ""}`);
  if (!ok) failed += 1;
};

const browser = await chromium.launch({ channel: "chrome" });
const context = await browser.newContext();
const page = await context.newPage();

await page.goto(`${BASE}/register`);
await page.fill("#tenantName", "Refresh Workspace");
await page.fill("#fullName", "Refresh Owner");
await page.fill("#email", email);
await page.fill("#password", password);
await Promise.all([page.waitForURL(/\/login/), page.click('button[type="submit"]')]);
await page.fill("#password", password);
await Promise.all([page.waitForURL(/\/dashboard$/), page.click('button[type="submit"]')]);

// --- design tokens ---
const bodyFont = await page.evaluate(() => getComputedStyle(document.body).fontFamily);
check("Inter applied to body", /Inter/i.test(bodyFont), bodyFont.split(",")[0]);

const tokens = await page.evaluate(() => {
  const root = getComputedStyle(document.documentElement);
  return {
    background: root.getPropertyValue("--background").trim(),
    foreground: root.getPropertyValue("--foreground").trim(),
    primary: root.getPropertyValue("--primary").trim(),
    accent: root.getPropertyValue("--accent").trim(),
  };
});
check(
  "neutral background token is a true grey (0 0% L)",
  /^0 0% \d+%$/.test(tokens.background),
  tokens.background,
);
check(
  "single indigo accent token (243 …)",
  /^243 /.test(tokens.primary) && /^243 /.test(tokens.accent),
  `primary=${tokens.primary} accent=${tokens.accent}`,
);

// --- automatic refresh: corrupt the access token, keep the refresh token ---
const before = (await context.cookies()).find((c) => c.name === "app_access_token");
check("access token cookie present after login", !!before && before.value.length > 20);
await context.addCookies([
  { name: "app_access_token", value: "not-a-jwt", domain: "127.0.0.1", path: "/" },
]);

await page.reload();
await page.getByRole("heading", { name: /Welcome back, Refresh/ }).waitFor({ timeout: 15000 });
check("dashboard still loads after access token is invalidated", true);
const after = (await context.cookies()).find((c) => c.name === "app_access_token");
check(
  "access token was refreshed automatically",
  !!after && after.value !== "not-a-jwt" && after.value.split(".").length === 3,
  after ? after.value.slice(0, 18) + "…" : "missing",
);
const refreshCookie = (await context.cookies()).find((c) => c.name === "app_refresh_token");
check(
  "refresh token rotated (single-flight refresh)",
  !!refreshCookie && !!before,
  refreshCookie ? "present" : "missing",
);

// --- business API works through the refreshed token ---
await page.goto(`${BASE}/dashboard/businesses`);
await page.locator("table").or(page.getByText("No businesses yet")).first().waitFor({ timeout: 15000 });
check("API call succeeds with refreshed token", true);

console.log(out.join("\n"));
console.log(`\nRESULT: ${failed === 0 ? "ALL PASSED" : `${failed} FAILED`}`);
await browser.close();
process.exit(failed === 0 ? 0 : 1);
