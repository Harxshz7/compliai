import { chromium } from "playwright-core";

const BASE = "http://127.0.0.1:3000";
const browser = await chromium.launch({ channel: "chrome" });
const page = await browser.newPage();
page.on("console", (m) => console.log(`[console.${m.type()}] ${m.text()}`));
page.on("response", (r) => {
  if (r.url().includes("/auth/") || r.url().includes("/me")) {
    console.log(`[net] ${r.status()} ${r.request().method()} ${r.url()}`);
  }
});

await page.goto(`${BASE}/login`);
await page.fill("#email", "nobody@example.test");
await page.fill("#password", "wrong-password");
await page.click('button[type="submit"]');
await page.waitForTimeout(3000);
const alerts = await page.locator('[role="alert"]').all();
console.log(`alerts: ${alerts.length}`);
for (const a of alerts) {
  console.log("outerHTML:", await a.evaluate((el) => el.outerHTML));
  console.log("innerText:", JSON.stringify(await a.innerText()));
  console.log("textContent:", JSON.stringify(await a.textContent()));
}
console.log("bodyText snippet:", (await page.locator("body").innerText()).slice(0, 500));
await browser.close();
