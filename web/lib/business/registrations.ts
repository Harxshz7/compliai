/**
 * Format checks for Indian registrations, mirroring
 * `RegistrationValidators` in the API so the wizard can show errors before the
 * request leaves the browser.
 */
const BASE36 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

const PAN_PATTERN = /^[A-Z]{5}[0-9]{4}[A-Z]$/;
const GSTIN_PATTERN = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;
const UDYAM_PATTERN = /^UDYAM-[A-Z]{2}-[0-9]{2}-[0-9]{7}$/;

export function isValidPan(value: string): boolean {
  return PAN_PATTERN.test(value);
}

export function isValidUdyam(value: string): boolean {
  return UDYAM_PATTERN.test(value);
}

/** Structure plus the base-36 check character in position 15. */
export function isValidGstin(value: string): boolean {
  if (!GSTIN_PATTERN.test(value)) {
    return false;
  }
  let sum = 0;
  for (let i = 0; i < 14; i++) {
    const code = BASE36.indexOf(value[i]);
    if (code < 0) {
      return false;
    }
    const product = code * (i % 2 === 0 ? 1 : 2);
    sum += Math.floor(product / 36) + (product % 36);
  }
  return value[14] === BASE36[(36 - (sum % 36)) % 36];
}

/** The PAN embedded in positions 3-12 of a GSTIN. */
export function panOf(gstin: string): string {
  return gstin.slice(2, 12);
}
