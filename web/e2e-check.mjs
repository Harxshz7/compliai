import { chromium } from "playwright-core";

const BASE = "http://127.0.0.1:3000";
const email = `pw-${Date.now()}@example.test`;
const password = "Password123!";
const results = [];
let failures = 0;

function check(name, ok, detail = "") {
  results.push(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? ` — ${detail}` : ""}`);
  if (!ok) failures += 1;
}

const browser = await chromium.launch({ channel: "chrome" });
const context = await browser.newContext();
const page = await context.newPage();

const consoleErrors = [];
page.on("console", (msg) => {
  if (msg.type() === "error") consoleErrors.push(msg.text());
});
page.on("pageerror", (err) => consoleErrors.push(`pageerror: ${err.message}`));

try {
  // 1. Protected route while signed out
  await page.goto(`${BASE}/dashboard`);
  await page.waitForURL(/\/login/);
  check("unauthenticated /dashboard redirects to /login", page.url().includes("/login"), page.url());

  // 2. Register
  await page.goto(`${BASE}/register`);
  await page.fill("#tenantName", "Playwright Workspace");
  await page.fill("#fullName", "Playwright Owner");
  await page.fill("#email", email);
  await page.fill("#password", password);
  await Promise.all([
    page.waitForURL(/\/login/),
    page.click('button[type="submit"]'),
  ]);
  check(
    "register redirects to login with success flag",
    page.url().includes("registered=1") && page.url().includes("login"),
    page.url(),
  );
  check("register success banner shown", await page.getByText("Account created").isVisible());
  check(
    "email prefilled after register",
    (await page.inputValue("#email")) === email,
  );

  // 3. Client-side validation (empty password)
  await page.fill("#password", "");
  await page.click('button[type="submit"]');
  check(
    "zod validation blocks empty password",
    await page.getByText("Password is required").isVisible(),
  );

  // 4. Wrong password -> error state
  await page.fill("#password", "wrong-password");
  await page.click('button[type="submit"]');
  const errorAlert = page.locator('.text-destructive span').first();
  await errorAlert.waitFor({ timeout: 10000 });
  const alertText = (await errorAlert.innerText()).trim();
  check("bad credentials show error state", alertText.length > 0, alertText);

  // 5. Login
  await page.fill("#password", password);
  await Promise.all([
    page.waitForURL(/\/dashboard$/, { timeout: 15000 }),
    page.click('button[type="submit"]'),
  ]);
  check("login lands on /dashboard", /\/dashboard$/.test(page.url()), page.url());

  // 6. Dashboard shell
  await page.waitForSelector("aside");
  check("sidebar rendered", await page.locator("aside").isVisible());
  check(
    "welcome heading rendered",
    await page.getByRole("heading", { name: /Welcome back, Playwright/ }).isVisible(),
  );
  check("sign out button rendered", await page.getByRole("button", { name: /Sign out/i }).isVisible());
  check(
    "role badge from API rendered",
    (await page.locator("aside").innerText()).includes("Business Owner"),
  );
  check(
    "role-aware nav: Businesses visible for BUSINESS_OWNER",
    await page.getByRole("link", { name: "Businesses" }).isVisible(),
  );
  check(
    "role-aware nav: Settings hidden for BUSINESS_OWNER",
    (await page.getByRole("link", { name: "Settings" }).count()) === 0,
  );

  // 7. Session survives a hard reload (cookies + auto refresh path)
  await page.reload();
  await page.waitForSelector("aside");
  check("session persists after reload", /\/dashboard$/.test(page.url()), page.url());

  // 8. Direct role-guarded route
  await page.goto(`${BASE}/dashboard/settings`);
  await page.waitForSelector("text=Restricted area");
  check("settings shows restricted area for BUSINESS_OWNER", true);

  // 9. Businesses panel loads from the API
  await page.goto(`${BASE}/dashboard/businesses`);
  await page.locator("table").or(page.getByText("No businesses yet")).first().waitFor({ timeout: 15000 });
  check("businesses section loads API data without error", true);

  // 10. Logout
  await page.goto(`${BASE}/dashboard`);
  await Promise.all([
    page.waitForURL(/\/login/, { timeout: 15000 }),
    page.getByRole("button", { name: /Sign out/i }).click(),
  ]);
  check("sign out returns to /login", page.url().includes("/login"), page.url());
  const cookies = await context.cookies();
  check(
    "tokens cleared from cookies",
    !cookies.some((c) => c.name === "app_access_token" || c.name === "app_refresh_token"),
    cookies.map((c) => c.name).join(","),
  );

  // 11. Protected route after logout
  await page.goto(`${BASE}/dashboard`);
  await page.waitForURL(/\/login/);
  check("dashboard is protected again after logout", page.url().includes("/login"), page.url());

  // 12. Signed-in users are bounced away from /login
  await page.fill("#email", email);
  await page.fill("#password", password);
  await Promise.all([
    page.waitForURL(/\/dashboard$/, { timeout: 15000 }),
    page.click('button[type="submit"]'),
  ]);
  await page.goto(`${BASE}/login`);
  await page.waitForURL(/\/dashboard$/);
  check("signed-in user redirected away from /login", page.url().endsWith("/dashboard"), page.url());
} catch (error) {
  check("flow completed without exception", false, error.message);
  console.log(await page.content().then((html) => html.slice(0, 2000)));
} finally {
  console.log("\n" + results.join("\n"));
  console.log(`\nconsole errors: ${consoleErrors.length}`);
  for (const line of consoleErrors) console.log(`  ${line}`);
  console.log(`\nRESULT: ${failures === 0 ? "ALL PASSED" : `${failures} FAILED`} (email ${email})`);
  await browser.close();
  process.exit(failures === 0 ? 0 : 1);
}
