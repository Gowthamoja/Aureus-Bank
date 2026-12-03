"use client";

import { useEffect, useState } from "react";
import type { ChangeEvent, FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  AlertCircle,
  CheckCircle2,
  LoaderCircle,
  ShieldCheck,
} from "lucide-react";

interface CompleteProfileFormProps {
  firstName: string;
  lastName: string;
  email: string;
  profileCompleted: boolean;
}

interface ProfileFormData {
  phone: string;
  dateOfBirth: string;
  addressLine: string;
  city: string;
  postalCode: string;
}

type ProfileField = keyof ProfileFormData;
type FieldErrors = Partial<Record<ProfileField, string>>;

const emptyProfile: ProfileFormData = {
  phone: "",
  dateOfBirth: "",
  addressLine: "",
  city: "",
  postalCode: "",
};

const fieldLabels: Record<ProfileField, string> = {
  phone: "Mobile number",
  dateOfBirth: "Date of birth",
  addressLine: "Address line",
  city: "City",
  postalCode: "PIN code",
};

function localDateString(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function normalizePhone(value: string): string {
  let digits = value.replace(/\D/g, "");

  if (digits.startsWith("91") && digits.length === 12) {
    digits = digits.slice(2);
  } else if (digits.startsWith("0") && digits.length === 11) {
    digits = digits.slice(1);
  }

  return digits;
}

function validatePhone(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return "Enter your mobile number.";

  const normalized = normalizePhone(trimmed);
  if (!/^[6-9]\d{9}$/.test(normalized)) {
    return "Enter a valid 10-digit Indian mobile number starting with 6, 7, 8 or 9.";
  }

  // Reject unsupported country codes and malformed combinations such as
  // multiple + signs, while allowing common +91 / 0 / spaced formats.
  if (!/^(?:\+?91[\s-]?)?(?:0[\s-]?)?[6-9](?:[\s-]?\d){9}$/.test(trimmed.replace(/[()]/g, "")) &&
      !/^(?:0[\s-]?)?[6-9](?:[\s-]?\d){9}$/.test(trimmed.replace(/[()]/g, ""))) {
    return "Use an Indian mobile number with an optional +91 country code.";
  }

  return undefined;
}

function dateYearsAgo(reference: Date, years: number): Date {
  const year = reference.getFullYear() - years;
  const month = reference.getMonth();
  const day = Math.min(
    reference.getDate(),
    new Date(year, month + 1, 0).getDate(),
  );
  return new Date(year, month, day);
}

function validateDateOfBirth(value: string): string | undefined {
  if (!value) return "Select your date of birth.";
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return "Enter a valid date of birth.";
  }

  const [year, month, day] = value.split("-").map(Number);
  const parsed = new Date(year, month - 1, day);

  if (
    parsed.getFullYear() !== year ||
    parsed.getMonth() !== month - 1 ||
    parsed.getDate() !== day
  ) {
    return "Enter a real calendar date.";
  }

  const today = new Date();
  today.setHours(0, 0, 0, 0);
  if (parsed > today) return "Date of birth cannot be in the future.";

  const minimumEligibleDate = dateYearsAgo(today, 18);
  if (parsed > minimumEligibleDate) {
    // Keep the eligibility rule internal to validation. Do not disclose an
    // age threshold or eligibility explanation in the customer-facing UI.
    return "Enter a valid date of birth.";
  }

  const oldestAllowed = dateYearsAgo(today, 120);
  if (parsed < oldestAllowed) {
    return "Enter a valid date of birth.";
  }

  return undefined;
}

function validateAddress(value: string): string | undefined {
  const trimmed = value.trim().replace(/\s+/g, " ");
  if (!trimmed) return "Enter your house number, street and locality.";
  if (trimmed.length < 5) return "Address must contain at least 5 characters.";
  if (trimmed.length > 150) return "Address cannot exceed 150 characters.";
  if (/[\u0000-\u001F\u007F]/.test(trimmed)) {
    return "Address contains unsupported characters.";
  }
  if (!/[\p{L}\p{N}]/u.test(trimmed)) {
    return "Address must include a house number, street or locality.";
  }
  if (!/^[\p{L}\p{M}\p{N}\s.,#/'’()\-]+$/u.test(trimmed)) {
    return "Use letters, numbers and common address characters only.";
  }
  return undefined;
}

function validateCity(value: string): string | undefined {
  const trimmed = value.trim().replace(/\s+/g, " ");
  if (!trimmed) return "Enter your city or town.";
  if (trimmed.length < 2) return "City must contain at least 2 characters.";
  if (trimmed.length > 80) return "City cannot exceed 80 characters.";
  if (!/[\p{L}\p{M}]{2}/u.test(trimmed)) {
    return "Enter a valid city or town name.";
  }
  if (!/^[\p{L}\p{M}\p{N}\s.'’()\-]+$/u.test(trimmed)) {
    return "City contains unsupported characters.";
  }
  return undefined;
}

function validatePostalCode(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return "Enter your 6-digit Indian PIN code.";
  if (!/^[1-9]\d{5}$/.test(trimmed)) {
    return "Enter a valid 6-digit Indian PIN code.";
  }
  return undefined;
}

function validateField(field: ProfileField, value: string): string | undefined {
  switch (field) {
    case "phone":
      return validatePhone(value);
    case "dateOfBirth":
      return validateDateOfBirth(value);
    case "addressLine":
      return validateAddress(value);
    case "city":
      return validateCity(value);
    case "postalCode":
      return validatePostalCode(value);
  }
}

function validateProfile(profile: ProfileFormData): FieldErrors {
  const errors: FieldErrors = {};
  (Object.keys(fieldLabels) as ProfileField[]).forEach((field) => {
    const error = validateField(field, profile[field]);
    if (error) errors[field] = error;
  });
  return errors;
}

export function CompleteProfileForm({
  firstName,
  lastName,
  email,
  profileCompleted,
}: CompleteProfileFormProps) {
  const router = useRouter();
  const [profile, setProfile] = useState<ProfileFormData>(emptyProfile);
  const [loadingProfile, setLoadingProfile] = useState(true);
  const [profileLoadError, setProfileLoadError] = useState("");
  const [loading, setLoading] = useState(false);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [touched, setTouched] = useState<Partial<Record<ProfileField, boolean>>>({});
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  useEffect(() => {
    let active = true;

    async function loadProfile() {
      try {
        const sessionResponse = await fetch("/api/auth/session", {
          method: "GET",
          cache: "no-store",
        });
        if (!sessionResponse.ok) {
          throw new Error("Your session could not be verified. Please sign in again.");
        }

        const response = await fetch("/api/profile", {
          method: "GET",
          cache: "no-store",
        });
        const result = await response.json().catch(() => null);
        if (!response.ok) {
          throw new Error(result?.message || "Unable to load your profile.");
        }
        if (!active) return;

        setProfile({
          phone: result?.phone ?? "",
          dateOfBirth: result?.dateOfBirth ?? "",
          addressLine: result?.addressLine ?? "",
          city: result?.city ?? "",
          postalCode: result?.postalCode ?? "",
        });
      } catch (err) {
        if (!active) return;
        setProfileLoadError(
          err instanceof Error
            ? err.message
            : "Unable to load your profile. Please try again.",
        );
      } finally {
        if (active) setLoadingProfile(false);
      }
    }

    void loadProfile();
    return () => {
      active = false;
    };
  }, []);

  function handleChange(event: ChangeEvent<HTMLInputElement>) {
    const { name, value } = event.target;
    const field = name as ProfileField;
    let nextValue = value;

    if (field === "phone") {
      // Keep only characters used by common Indian phone formats.
      nextValue = value.replace(/[^0-9+()\s-]/g, "").slice(0, 18);
    } else if (field === "postalCode") {
      nextValue = value.replace(/\D/g, "").slice(0, 6);
    } else if (field === "city") {
      nextValue = value.slice(0, 80);
    } else if (field === "addressLine") {
      nextValue = value.slice(0, 150);
    }

    setProfile((current) => ({ ...current, [field]: nextValue }));
    setError("");
    setSuccess("");

    if (touched[field] || submitted) {
      setErrors((current) => ({
        ...current,
        [field]: validateField(field, nextValue),
      }));
    }
  }

  function handleBlur(field: ProfileField) {
    setTouched((current) => ({ ...current, [field]: true }));
    setErrors((current) => ({
      ...current,
      [field]: validateField(field, profile[field]),
    }));
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (loading) return;

    setError("");
    setSuccess("");
    setSubmitted(true);
    setTouched({
      phone: true,
      dateOfBirth: true,
      addressLine: true,
      city: true,
      postalCode: true,
    });

    if (loadingProfile || profileLoadError) {
      setError("Your profile has not loaded. Please refresh and try again.");
      return;
    }

    const validationErrors = validateProfile(profile);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) {
      const firstInvalid = (Object.keys(fieldLabels) as ProfileField[]).find(
        (field) => validationErrors[field],
      );
      if (firstInvalid) {
        document.getElementById(firstInvalid)?.focus();
      }
      setError("Please correct the highlighted fields before continuing.");
      return;
    }

    setLoading(true);
    try {
      const sessionResponse = await fetch("/api/auth/session", {
        method: "GET",
        cache: "no-store",
      });
      if (!sessionResponse.ok) {
        throw new Error("Your session could not be verified. Please sign in again.");
      }

      const payload: ProfileFormData = {
        phone: normalizePhone(profile.phone),
        dateOfBirth: profile.dateOfBirth,
        addressLine: profile.addressLine.trim().replace(/\s+/g, " "),
        city: profile.city.trim().replace(/\s+/g, " "),
        postalCode: profile.postalCode.trim(),
      };

      const response = await fetch("/api/profile/complete", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      const result = await response.json().catch(() => null);

      if (!response.ok) {
        throw new Error(
          result?.message || result?.error ||
          "Unable to save your profile. Please check your details.",
        );
      }

      if (profileCompleted) {
        setSuccess("Your profile has been updated successfully.");
        setProfile(payload);
        router.refresh();
      } else {
        router.replace("/");
        router.refresh();
      }
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Something went wrong. Please try again.",
      );
    } finally {
      setLoading(false);
    }
  }

  const inputClass =
    "w-full rounded-xl border border-default bg-background px-4 py-3.5 text-sm outline-none transition placeholder:text-muted/70 focus:border-accent focus:ring-2 focus:ring-accent/20 aria-[invalid=true]:border-red-500 aria-[invalid=true]:focus:ring-red-500/15 disabled:cursor-not-allowed disabled:opacity-60";
  const labelClass = "mb-2 block text-sm font-medium";
  const helpClass = "mt-1.5 text-xs leading-5 text-muted";

  function fieldError(field: ProfileField) {
    return (touched[field] || submitted) ? errors[field] : undefined;
  }

  function renderFieldError(field: ProfileField) {
    const message = fieldError(field);
    if (!message) return null;
    return (
      <p id={`${field}-error`} className="mt-1.5 flex items-start gap-1.5 text-xs leading-5 text-red-500" role="alert">
        <AlertCircle size={14} className="mt-0.5 shrink-0" />
        <span>{message}</span>
      </p>
    );
  }

  const maximumDateOfBirth = localDateString(dateYearsAgo(new Date(), 18));

  const validCount = (Object.keys(fieldLabels) as ProfileField[]).filter(
    (field) => !validateField(field, profile[field]),
  ).length;

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <section className="rounded-2xl border border-default bg-surface-secondary p-4" aria-label="Registration details">
        <div className="flex items-center justify-between gap-3">
          <p className="text-xs font-semibold uppercase tracking-wider text-muted">Registration details</p>
          <span className="inline-flex items-center gap-1.5 text-xs text-muted">
            <ShieldCheck size={14} className="text-accent" /> Registration information
          </span>
        </div>
        <div className="mt-3 grid grid-cols-2 gap-3">
          <div>
            <p className="text-xs text-muted">First name</p>
            <p className="mt-1 break-words text-sm font-medium">{firstName || "—"}</p>
          </div>
          <div>
            <p className="text-xs text-muted">Last name</p>
            <p className="mt-1 break-words text-sm font-medium">{lastName || "—"}</p>
          </div>
        </div>
        <div className="mt-3">
          <p className="text-xs text-muted">Email address</p>
          <p className="mt-1 break-all text-sm font-medium">{email || "—"}</p>
        </div>
      </section>

      {!loadingProfile && !profileLoadError && (
        <div className="rounded-xl border border-default bg-background p-3">
          <div className="flex items-center justify-between gap-3 text-xs">
            <span className="font-medium text-foreground">Profile details</span>
            <span className="tabular-nums text-muted">{validCount} of 5 validated</span>
          </div>
          <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-surface-secondary">
            <div
              className="h-full rounded-full bg-accent transition-all"
              style={{ width: `${(validCount / 5) * 100}%` }}
            />
          </div>
        </div>
      )}

      {loadingProfile ? (
        <div className="flex items-center justify-center gap-2 py-8 text-sm text-muted">
          <LoaderCircle size={18} className="animate-spin" />
          Loading your saved details...
        </div>
      ) : profileLoadError ? (
        <div className="rounded-xl border border-red-500/30 bg-red-500/10 p-3 text-sm text-red-500" role="alert">
          {profileLoadError}
        </div>
      ) : (
        <div className="space-y-4">
          <div>
            <label htmlFor="phone" className={labelClass}>Mobile number <span className="text-red-500">*</span></label>
            <input
              id="phone" name="phone" type="tel" inputMode="tel" autoComplete="tel-national"
              placeholder="e.g. 9876543210" required maxLength={18}
              value={profile.phone} onChange={handleChange} onBlur={() => handleBlur("phone")}
              aria-invalid={!!fieldError("phone")}
              aria-describedby={fieldError("phone") ? "phone-error" : "phone-help"}
              className={inputClass}
            />
            {renderFieldError("phone")}
            <p id="phone-help" className={helpClass}>Enter an Indian mobile number. You may include +91 or a leading 0.</p>
          </div>

          <div>
            <label htmlFor="dateOfBirth" className={labelClass}>Date of birth <span className="text-red-500">*</span></label>
            <input
              id="dateOfBirth" name="dateOfBirth" type="date" autoComplete="bday"
              max={maximumDateOfBirth} required
              value={profile.dateOfBirth} onChange={handleChange} onBlur={() => handleBlur("dateOfBirth")}
              aria-invalid={!!fieldError("dateOfBirth")}
              aria-describedby={fieldError("dateOfBirth") ? "dateOfBirth-error" : "dateOfBirth-help"}
              className={inputClass}
            />
            {renderFieldError("dateOfBirth")}
            <p id="dateOfBirth-help" className={helpClass}>Use your date of birth as recorded on your identity document.</p>
          </div>

          <div>
            <label htmlFor="addressLine" className={labelClass}>Residential address <span className="text-red-500">*</span></label>
            <input
              id="addressLine" name="addressLine" type="text" autoComplete="street-address"
              placeholder="House / flat number, street and locality" required minLength={5} maxLength={150}
              value={profile.addressLine} onChange={handleChange} onBlur={() => handleBlur("addressLine")}
              aria-invalid={!!fieldError("addressLine")}
              aria-describedby={fieldError("addressLine") ? "addressLine-error" : "addressLine-help"}
              className={inputClass}
            />
            {renderFieldError("addressLine")}
            <p id="addressLine-help" className={helpClass}>Include your house or flat number, street and locality. Maximum 150 characters.</p>
          </div>

          <div>
            <label htmlFor="city" className={labelClass}>City / town <span className="text-red-500">*</span></label>
            <input
              id="city" name="city" type="text" autoComplete="address-level2"
              placeholder="Enter your city or town" required minLength={2} maxLength={80}
              value={profile.city} onChange={handleChange} onBlur={() => handleBlur("city")}
              aria-invalid={!!fieldError("city")}
              aria-describedby={fieldError("city") ? "city-error" : "city-help"}
              className={inputClass}
            />
            {renderFieldError("city")}
            <p id="city-help" className={helpClass}>Enter the city or town for your residential address.</p>
          </div>

          <div>
            <label htmlFor="postalCode" className={labelClass}>PIN code <span className="text-red-500">*</span></label>
            <input
              id="postalCode" name="postalCode" type="text" inputMode="numeric" autoComplete="postal-code"
              placeholder="6-digit PIN code" required minLength={6} maxLength={6} pattern="[1-9][0-9]{5}"
              value={profile.postalCode} onChange={handleChange} onBlur={() => handleBlur("postalCode")}
              aria-invalid={!!fieldError("postalCode")}
              aria-describedby={fieldError("postalCode") ? "postalCode-error" : "postalCode-help"}
              className={inputClass}
            />
            {renderFieldError("postalCode")}
            <p id="postalCode-help" className={helpClass}>Enter the six-digit Indian postal PIN code for this address.</p>
          </div>
        </div>
      )}

      {error && (
        <p role="alert" className="flex items-start gap-2 rounded-xl border border-red-500/30 bg-red-500/10 p-3 text-sm text-red-500">
          <AlertCircle size={17} className="mt-0.5 shrink-0" />
          <span>{error}</span>
        </p>
      )}

      {success && (
        <p role="status" className="flex items-start gap-2 rounded-xl border border-green-500/30 bg-green-500/10 p-3 text-sm text-green-600">
          <CheckCircle2 size={17} className="mt-0.5 shrink-0" />
          <span>{success}</span>
        </p>
      )}

      <div className="flex items-start gap-2 text-xs leading-5 text-muted">
        <ShieldCheck size={16} className="mt-0.5 shrink-0 text-accent" />
        <p>Your information is transmitted securely to Aureus Bank to maintain your customer profile. Ensure it matches your supporting identity and address documents.</p>
      </div>

      <button
        type="submit"
        disabled={loading || loadingProfile || !!profileLoadError}
        className="primary-button w-full disabled:cursor-not-allowed disabled:opacity-60"
      >
        {loading ? (
          <><LoaderCircle size={17} className="animate-spin" /> Saving your profile...</>
        ) : profileCompleted ? (
          "Save changes"
        ) : (
          "Save and continue"
        )}
      </button>

      <p className="text-center text-[11px] leading-5 text-muted">
        Fields marked with <span className="text-red-500">*</span> are required. Additional identity verification may be requested separately.
      </p>
    </form>
  );
}
