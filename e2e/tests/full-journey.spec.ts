import { expect, test } from '@playwright/test';

const MAILPIT_API = process.env.MAILPIT_API_URL ?? 'http://localhost:8025/api/v1';

const MINIMAL_PDF = Buffer.from(
  '%PDF-1.4\n' +
    '1 0 obj<< /Type /Catalog /Pages 2 0 R >>endobj\n' +
    '2 0 obj<< /Type /Pages /Kids [3 0 R] /Count 1 >>endobj\n' +
    '3 0 obj<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 144] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>endobj\n' +
    '4 0 obj<< /Length 78 >>stream\nBT /F1 12 Tf 20 80 Td (5 years Java Spring Boot PostgreSQL Redis Docker) Tj ET\nendstream endobj\n' +
    '5 0 obj<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>endobj\n' +
    'xref\n0 6\n0000000000 65535 f \n0000000009 00000 n \n0000000056 00000 n \n0000000111 00000 n \n0000000235 00000 n \n0000000361 00000 n \n' +
    'trailer<< /Size 6 /Root 1 0 R >>\nstartxref\n429\n%%EOF\n',
  'latin1',
);

async function fetchLatestVerifyLink(email: string): Promise<string> {
  const listRes = await fetch(`${MAILPIT_API}/messages`);
  const listJson = (await listRes.json()) as { messages?: Array<{ ID: string; To?: Array<{ Address: string }> }> };
  const match = (listJson.messages ?? []).find((m) => m.To?.some((t) => t.Address === email));
  if (!match) {
    throw new Error(`No verification email found in Mailpit for ${email}`);
  }
  const msgRes = await fetch(`${MAILPIT_API}/message/${match.ID}`);
  const msgJson = (await msgRes.json()) as { Text?: string };
  const urlMatch = (msgJson.Text ?? '').match(/https?:\/\/[^\s]+\/verify-email\?token=[^\s]+/);
  if (!urlMatch) {
    throw new Error('Verification URL missing from Mailpit email body');
  }
  return urlMatch[0];
}

test('full user journey: register, verify, resume, interview consent, training, bookmark, delete', async ({ page }) => {
  const email = `e2e-${Date.now()}@example.com`;
  const password = 'StrongE2EPassphrase!1';

  // 1. Register (login allowed before verification, banner shown)
  await page.goto('/register');
  await page.getByLabel('Display name').fill('E2E User');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText(/Verify your email/i)).toBeVisible();

  // 2. Resume upload blocked before verification
  await page.getByRole('link', { name: 'Resume', exact: true }).click();
  await expect(page.getByText(/verify your email address.*unlock resume uploads/i)).toBeVisible();

  // 3. Verify email via Mailpit
  const verifyUrl = await fetchLatestVerifyLink(email);
  await page.goto(verifyUrl);
  await expect(page.getByText(/email address is verified/i)).toBeVisible();
  await page.getByRole('link', { name: 'Go to Dashboard' }).click();

  // 4. Question bank search + bookmark persistence
  await page.getByRole('link', { name: 'Questions', exact: true }).click();
  await page.getByLabel('Search questions').fill('yourself');
  const bmBtn = page.getByRole('button', { name: /save question bookmark/i }).first();
  await bmBtn.click();
  await expect(page.getByRole('button', { name: /remove question bookmark/i }).first()).toHaveAttribute('aria-pressed', 'true');
  await page.reload();
  await expect(page.getByRole('button', { name: /remove question bookmark/i }).first()).toBeVisible();

  // 5. Training mode with Demo Score badge and retry comparison
  await page.getByRole('link', { name: 'Training', exact: true }).click();
  await page.getByLabel('Your answer').fill('Um basically I solved a task with my team.');
  await page.getByRole('button', { name: /submit & score/i }).click();
  await expect(page.getByText(/Demo Score \(Mock AI\)/i)).toBeVisible();
  await expect(page.getByText('N/A', { exact: true })).toBeVisible();

  await page.getByLabel('Your answer').fill(
    'During a release crunch, I needed to optimize slow PostgreSQL queries. First I measured execution plans, then I added composite indexes and Redis caching. As a result, latency dropped and we delivered on time.',
  );
  await page.getByRole('button', { name: /submit retry & compare/i }).click();
  await expect(page.getByText(/Score Comparison/i)).toBeVisible();

  // 6. Resume upload & async parsing
  await page.getByRole('link', { name: 'Resume', exact: true }).click();
  await page.locator('input[type="file"]').setInputFiles({
    name: 'resume.pdf',
    mimeType: 'application/pdf',
    buffer: MINIMAL_PDF,
  });
  await expect(page.getByText('COMPLETED', { exact: true })).toBeVisible({ timeout: 25_000 });
  await page.getByLabel('New skill name').fill('Kubernetes');
  await page.getByRole('button', { name: 'Add', exact: true }).click();
  await expect(page.getByText('Kubernetes')).toBeVisible();

  // 7. Interview consent disclosure + idempotent answer
  await page.getByRole('link', { name: 'Interviews', exact: true }).click();
  await page.getByRole('button', { name: 'Create Interview' }).click();
  await expect(page.getByText(/browser vendor/i).first()).toBeVisible();
  await expect(page.getByText(/no video is ever recorded/i).first()).toBeVisible();
  const checkboxes = page.getByRole('dialog').getByRole('checkbox');
  await checkboxes.nth(0).check();
  await checkboxes.nth(1).check();
  await checkboxes.nth(2).check();
  await page.getByRole('button', { name: /i agree & start interview/i }).click();
  await page.getByLabel('Your answer').fill('I built Java and Spring Boot services with PostgreSQL and Redis.');
  await page.getByRole('button', { name: 'Submit Answer' }).click();
  await expect(page.getByText(/Score Breakdown/i)).toBeVisible();

  // 8. Delete all account data
  await page.getByRole('link', { name: 'E2E User' }).click();
  await page.getByRole('button', { name: /delete account & data/i }).click();
  await page.getByLabel('Password').fill(password);
  await page.getByLabel('Type DELETE MY ACCOUNT').fill('DELETE MY ACCOUNT');
  await page.getByRole('button', { name: 'Permanently Delete' }).click();
  await expect(page).toHaveURL(/\/login/);

  const meRes = await page.request.get('/api/v1/auth/me');
  expect(meRes.status()).toBe(401);
});
