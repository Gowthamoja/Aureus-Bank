"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  ArrowLeft,
  ArrowRight,
  Check,
  Eye,
  EyeOff,
  LockKeyhole,
  Mail,
  ShieldCheck,
  UserRound,
  LoaderCircle,
  X,
} from "lucide-react";
import { AuthShell } from "@/components/auth/auth-shell";

type RegistrationStage = "details" | "otp" | "success";

const API_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";

const PASSWORD_MIN_LENGTH = 8;
const PASSWORD_MAX_LENGTH = 64;
const NAME_MAX_LENGTH = 50;
const OTP_LENGTH = 6;
const INITIAL_RESEND_COOLDOWN_SECONDS = 60;

type PasswordRule = {
  label: string;
  valid: boolean;
};

function normalizeName(value: string): string {
  return value.trim().replace(/\s+/g, " ");
}

function validateName(value: string, fieldLabel: string): string | null {
  const normalized = normalizeName(value);

  if (!normalized) {
    return `${fieldLabel} is required.`;
  }

  if (normalized.length > NAME_MAX_LENGTH) {
    return `${fieldLabel} must be ${NAME_MAX_LENGTH} characters or fewer.`;
  }

  // Permit international letters, combining marks, spaces, periods,
  // apostrophes and hyphens. Reject digits, control characters and symbols.
  if (!/^[\p{L}\p{M} .'-]+$/u.test(normalized)) {
    return `${fieldLabel} can contain letters, spaces, apostrophes, periods and hyphens only.`;
  }

  if (!/\p{L}/u.test(normalized)) {
    return `${fieldLabel} must contain at least one letter.`;
  }

  return null;
}

function validateEmail(value: string): string | null {
  const normalized = value.trim().toLowerCase();

  if (!normalized) {
    return "Email address is required.";
  }

  if (normalized.length > 254) {
    return "Email address is too long.";
  }

  // The browser's type=email check is useful, but keep a deterministic
  // client-side check before sending the request.
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalized)) {
    return "Please enter a valid email address.";
  }

  return null;
}

function getPasswordRules(password: string): PasswordRule[] {
  return [
    {
      label: `At least ${PASSWORD_MIN_LENGTH} characters`,
      valid: password.length >= PASSWORD_MIN_LENGTH,
    },
    {
      label: `No more than ${PASSWORD_MAX_LENGTH} characters`,
      valid: password.length <= PASSWORD_MAX_LENGTH,
    },
    {
      label: "At least one uppercase letter",
      valid: /[A-Z]/.test(password),
    },
    {
      label: "At least one lowercase letter",
      valid: /[a-z]/.test(password),
    },
    {
      label: "At least one number",
      valid: /[0-9]/.test(password),
    },
    {
      label: "At least one special character",
      valid: /[^A-Za-z0-9]/.test(password),
    },
    {
      label: "No spaces or whitespace",
      valid: password.length > 0 && !/\s/.test(password),
    },
  ];
}

function validatePassword(password: string): string | null {
  if (!password) {
    return "Password is required.";
  }

  if (password.length < PASSWORD_MIN_LENGTH) {
    return `Password must contain at least ${PASSWORD_MIN_LENGTH} characters.`;
  }

  if (password.length > PASSWORD_MAX_LENGTH) {
    return `Password must contain no more than ${PASSWORD_MAX_LENGTH} characters.`;
  }

  if (/\s/.test(password)) {
    return "Spaces and whitespace characters are not allowed in passwords.";
  }

  if (!/[A-Z]/.test(password)) {
    return "Password must contain at least one uppercase letter.";
  }

  if (!/[a-z]/.test(password)) {
    return "Password must contain at least one lowercase letter.";
  }

  if (!/[0-9]/.test(password)) {
    return "Password must contain at least one number.";
  }

  if (!/[^A-Za-z0-9]/.test(password)) {
    return "Password must contain at least one special character.";
  }

  const commonPasswords = new Set([
    "password",
    "password123",
    "password@123",
    "qwerty123",
    "12345678",
    "123456789",
    "admin123",
    "welcome123",
    "letmein123",
    "iloveyou123",
  ]);

  if (commonPasswords.has(password.toLowerCase())) {
    return "This password is too common. Please choose a stronger password.";
  }

  return null;
}

async function getErrorMessage(response: Response): Promise<string> {
  const rawBody = await response.text();

  if (!rawBody) {
    return "Something went wrong. Please try again.";
  }

  try {
    const data: unknown = JSON.parse(rawBody);

    if (typeof data === "string") {
      return data;
    }

    if (data && typeof data === "object") {
      const record = data as Record<string, unknown>;

      if (typeof record.message === "string" && record.message.trim()) {
        return record.message;
      }

      const validationMessages = Object.entries(record)
        .filter(([key, value]) => key !== "error" && typeof value === "string")
        .map(([, value]) => value as string);

      if (validationMessages.length > 0) {
        return validationMessages.join(" ");
      }
    }
  } catch {
    // A non-JSON response is handled as plain text below.
  }

  return rawBody.slice(0, 500);
}

function formatCountdown(seconds: number): string {
  const minutes = Math.floor(seconds / 60);
  const remainingSeconds = seconds % 60;

  return `${String(minutes).padStart(2, "0")}:${String(
    remainingSeconds
  ).padStart(2, "0")}`;
}

export default function RegisterPage() {
  const [stage, setStage] = useState<RegistrationStage>("details");

  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [emailInput, setEmailInput] = useState("");
  const [email, setEmail] = useState("");

  // The password is kept in component memory only because the existing
  // backend verify endpoint requires it again alongside the OTP.
  // It is never written to localStorage, sessionStorage, cookies or logs.
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [otp, setOtp] = useState("");

  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  const [error, setError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");
  const [loading, setLoading] = useState(false);
  const [resendCountdown, setResendCountdown] = useState(0);

  const passwordRules = useMemo(
    () => getPasswordRules(password),
    [password]
  );

  const passedPasswordRules = passwordRules.filter(
    (rule) => rule.valid
  ).length;

  const passwordStrengthLabel =
    password.length === 0
      ? "Not entered"
      : passedPasswordRules <= 3
        ? "Weak"
        : passedPasswordRules <= 5
          ? "Moderate"
          : passedPasswordRules === passwordRules.length
            ? "Strong"
            : "Almost there";

  const passwordsMatch =
    confirmPassword.length > 0 && password === confirmPassword;

  useEffect(() => {
    if (stage !== "otp" || resendCountdown <= 0) {
      return;
    }

    const timer = window.setInterval(() => {
      setResendCountdown((current) => Math.max(0, current - 1));
    }, 1000);

    return () => window.clearInterval(timer);
  }, [stage, resendCountdown]);

  function clearMessages() {
    setError("");
    setSuccessMessage("");
  }

  async function handleDetailsSubmit(
    event: React.FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    if (loading) return;

    clearMessages();

    const normalizedFirstName = normalizeName(firstName);
    const normalizedLastName = normalizeName(lastName);
    const normalizedEmail = emailInput.trim().toLowerCase();

    const firstNameError = validateName(normalizedFirstName, "First name");
    if (firstNameError) {
      setError(firstNameError);
      return;
    }

    const lastNameError = validateName(normalizedLastName, "Last name");
    if (lastNameError) {
      setError(lastNameError);
      return;
    }

    const emailError = validateEmail(normalizedEmail);
    if (emailError) {
      setError(emailError);
      return;
    }

    const passwordError = validatePassword(password);
    if (passwordError) {
      setError(passwordError);
      return;
    }

    if (!confirmPassword) {
      setError("Please confirm your password.");
      return;
    }

    if (password !== confirmPassword) {
      setError("The passwords do not match.");
      return;
    }

    setLoading(true);

    try {
      const response = await fetch(
        `${API_URL}/api/v1/auth/register/initiate`,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            email: normalizedEmail,
            password,
            firstName: normalizedFirstName,
            lastName: normalizedLastName,
          }),
        }
      );

      if (!response.ok) {
        throw new Error(await getErrorMessage(response));
      }

      setFirstName(normalizedFirstName);
      setLastName(normalizedLastName);
      setEmailInput(normalizedEmail);
      setEmail(normalizedEmail);
      setConfirmPassword("");
      setOtp("");
      setResendCountdown(INITIAL_RESEND_COOLDOWN_SECONDS);
      setStage("otp");
      setSuccessMessage(
        "A verification code has been sent to your email address."
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to initiate registration. Please try again."
      );
    } finally {
      setLoading(false);
    }
  }

  async function handleOtpSubmit(
    event: React.FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    if (loading) return;

    clearMessages();

    if (!/^[0-9]{6}$/.test(otp)) {
      setError("Please enter a valid six-digit OTP.");
      return;
    }

    setLoading(true);

    try {
      const response = await fetch(
        `${API_URL}/api/v1/auth/register/verify`,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            email,
            otpCode: otp,
            password,
          }),
        }
      );

      if (!response.ok) {
        throw new Error(await getErrorMessage(response));
      }

      setPassword("");
      setConfirmPassword("");
      setOtp("");
      setStage("success");
      setSuccessMessage(
        "Your Aureus customer account has been created successfully."
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "OTP verification failed. Please try again."
      );
    } finally {
      setLoading(false);
    }
  }

  async function handleResendOtp() {
    if (loading || resendCountdown > 0) return;

    clearMessages();
    setLoading(true);

    try {
      const response = await fetch(
        `${API_URL}/api/v1/auth/register/resend-otp`,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ email }),
        }
      );

      if (!response.ok) {
        throw new Error(await getErrorMessage(response));
      }

      setOtp("");
      setResendCountdown(INITIAL_RESEND_COOLDOWN_SECONDS);
      setSuccessMessage(
        "A new verification code has been sent to your email address."
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to resend OTP. Please try again."
      );
    } finally {
      setLoading(false);
    }
  }

  function returnToDetails() {
    if (loading) return;

    clearMessages();
    setOtp("");
    setStage("details");
  }

  return (
    <AuthShell
      heading={
        stage === "details"
          ? "Create your account."
          : stage === "otp"
            ? "Verify your email."
            : "Welcome to Aureus."
      }
      description={
        stage === "details"
          ? "Start your banking experience with Aureus."
          : stage === "otp"
            ? "Enter the six-digit verification code sent to your email."
            : "Your customer registration has been completed."
      }
    >
      {stage === "details" && (
        <form
          onSubmit={handleDetailsSubmit}
          className="space-y-4"
          noValidate
        >
          <div className="grid grid-cols-2 gap-3">
            <div className="min-w-0">
              <label
                htmlFor="firstName"
                className="mb-2 block text-sm font-medium"
              >
                First name
              </label>
              <div className="relative">
                <UserRound
                  size={17}
                  aria-hidden="true"
                  className="absolute left-3.5 top-1/2 -translate-y-1/2 text-muted"
                />
                <input
                  id="firstName"
                  name="firstName"
                  type="text"
                  autoComplete="given-name"
                  autoCapitalize="words"
                  spellCheck={false}
                  maxLength={NAME_MAX_LENGTH}
                  value={firstName}
                  onChange={(event) => setFirstName(event.target.value)}
                  placeholder="First name"
                  required
                  disabled={loading}
                  aria-invalid={Boolean(
                    firstName && validateName(firstName, "First name")
                  )}
                  className="w-full min-w-0 rounded-xl border border-default bg-background py-3.5 pl-10 pr-3 text-sm outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20 disabled:opacity-60"
                />
              </div>
            </div>

            <div className="min-w-0">
              <label
                htmlFor="lastName"
                className="mb-2 block text-sm font-medium"
              >
                Last name
              </label>
              <input
                id="lastName"
                name="lastName"
                type="text"
                autoComplete="family-name"
                autoCapitalize="words"
                spellCheck={false}
                maxLength={NAME_MAX_LENGTH}
                value={lastName}
                onChange={(event) => setLastName(event.target.value)}
                placeholder="Last name"
                required
                disabled={loading}
                aria-invalid={Boolean(
                  lastName && validateName(lastName, "Last name")
                )}
                className="w-full min-w-0 rounded-xl border border-default bg-background px-3 py-3.5 text-sm outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20 disabled:opacity-60"
              />
            </div>
          </div>

          <div>
            <label
              htmlFor="email"
              className="mb-2 block text-sm font-medium"
            >
              Email address
            </label>
            <div className="relative">
              <Mail
                size={18}
                aria-hidden="true"
                className="absolute left-4 top-1/2 -translate-y-1/2 text-muted"
              />
              <input
                id="email"
                name="email"
                type="email"
                inputMode="email"
                autoComplete="email"
                autoCapitalize="none"
                spellCheck={false}
                maxLength={254}
                value={emailInput}
                onChange={(event) => setEmailInput(event.target.value)}
                placeholder="you@example.com"
                required
                disabled={loading}
                aria-invalid={Boolean(
                  emailInput && validateEmail(emailInput)
                )}
                className="w-full rounded-xl border border-default bg-background py-3.5 pl-11 pr-4 text-sm outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20 disabled:opacity-60"
              />
            </div>
            <p className="mt-1.5 text-xs text-muted">
              Your email address will be used for account verification.
            </p>
          </div>

          <div>
            <div className="mb-2 flex items-center justify-between gap-3">
              <label
                htmlFor="password"
                className="block text-sm font-medium"
              >
                Password
              </label>
              <span
                className={`text-xs font-medium ${
                  passwordStrengthLabel === "Strong"
                    ? "text-emerald-600"
                    : "text-muted"
                }`}
              >
                {passwordStrengthLabel}
              </span>
            </div>

            <div className="relative">
              <LockKeyhole
                size={18}
                aria-hidden="true"
                className="absolute left-4 top-1/2 -translate-y-1/2 text-muted"
              />
              <input
                id="password"
                name="password"
                type={showPassword ? "text" : "password"}
                autoComplete="new-password"
                autoCapitalize="none"
                spellCheck={false}
                minLength={PASSWORD_MIN_LENGTH}
                maxLength={PASSWORD_MAX_LENGTH}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                placeholder="Create a strong password"
                required
                disabled={loading}
                aria-describedby="password-guidance"
                className="w-full rounded-xl border border-default bg-background py-3.5 pl-11 pr-12 text-sm outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20 disabled:opacity-60"
              />
              <button
                type="button"
                onClick={() => setShowPassword((current) => !current)}
                aria-label={showPassword ? "Hide password" : "Show password"}
                aria-pressed={showPassword}
                disabled={loading}
                className="absolute right-4 top-1/2 -translate-y-1/2 text-muted hover:text-accent disabled:opacity-50"
              >
                {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
              </button>
            </div>

            <div
              className="mt-3 h-1.5 overflow-hidden rounded-full bg-[var(--border)]"
              role="progressbar"
              aria-label="Password requirements"
              aria-valuemin={0}
              aria-valuemax={passwordRules.length}
              aria-valuenow={passedPasswordRules}
            >
              <div
                className={`h-full rounded-full transition-all ${
                  passedPasswordRules === passwordRules.length
                    ? "bg-emerald-500"
                    : passedPasswordRules >= 4
                      ? "bg-amber-500"
                      : "bg-red-500"
                }`}
                style={{
                  width: `${(passedPasswordRules / passwordRules.length) * 100}%`,
                }}
              />
            </div>

            <div
              id="password-guidance"
              className="mt-3 grid grid-cols-1 gap-1.5 sm:grid-cols-2"
            >
              {passwordRules.map((rule) => (
                <div
                  key={rule.label}
                  className={`flex items-center gap-2 text-xs ${
                    rule.valid ? "text-emerald-600" : "text-muted"
                  }`}
                >
                  {rule.valid ? (
                    <Check size={13} aria-hidden="true" />
                  ) : (
                    <X size={13} aria-hidden="true" />
                  )}
                  <span>{rule.label}</span>
                </div>
              ))}
            </div>
          </div>

          <div>
            <label
              htmlFor="confirmPassword"
              className="mb-2 block text-sm font-medium"
            >
              Confirm password
            </label>
            <div className="relative">
              <LockKeyhole
                size={18}
                aria-hidden="true"
                className="absolute left-4 top-1/2 -translate-y-1/2 text-muted"
              />
              <input
                id="confirmPassword"
                name="confirmPassword"
                type={showConfirmPassword ? "text" : "password"}
                autoComplete="new-password"
                autoCapitalize="none"
                spellCheck={false}
                minLength={PASSWORD_MIN_LENGTH}
                maxLength={PASSWORD_MAX_LENGTH}
                value={confirmPassword}
                onChange={(event) =>
                  setConfirmPassword(event.target.value)
                }
                placeholder="Re-enter your password"
                required
                disabled={loading}
                aria-invalid={Boolean(
                  confirmPassword && !passwordsMatch
                )}
                className="w-full rounded-xl border border-default bg-background py-3.5 pl-11 pr-12 text-sm outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20 disabled:opacity-60"
              />
              <button
                type="button"
                onClick={() =>
                  setShowConfirmPassword((current) => !current)
                }
                aria-label={
                  showConfirmPassword
                    ? "Hide confirmation password"
                    : "Show confirmation password"
                }
                aria-pressed={showConfirmPassword}
                disabled={loading}
                className="absolute right-4 top-1/2 -translate-y-1/2 text-muted hover:text-accent disabled:opacity-50"
              >
                {showConfirmPassword ? (
                  <EyeOff size={18} />
                ) : (
                  <Eye size={18} />
                )}
              </button>
            </div>

            {confirmPassword && (
              <p
                className={`mt-1.5 text-xs ${
                  passwordsMatch ? "text-emerald-600" : "text-red-500"
                }`}
              >
                {passwordsMatch
                  ? "Passwords match."
                  : "Passwords do not match."}
              </p>
            )}
          </div>

          {error && (
            <p
              role="alert"
              aria-live="assertive"
              className="rounded-xl bg-red-500/10 p-3 text-xs leading-5 text-red-500"
            >
              {error}
            </p>
          )}

          <button
            type="submit"
            disabled={loading}
            className="primary-button mt-2 w-full disabled:cursor-not-allowed disabled:opacity-60"
          >
            {loading ? (
              <>
                <LoaderCircle size={17} className="animate-spin" />
                Sending verification code...
              </>
            ) : (
              <>
                Continue
                <ArrowRight size={17} />
              </>
            )}
          </button>
        </form>
      )}

      {stage === "otp" && (
        <form
          onSubmit={handleOtpSubmit}
          className="space-y-5"
          noValidate
        >
          <div className="flex flex-col items-center rounded-2xl bg-accent-soft px-5 py-6 text-center">
            <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-background text-accent">
              <ShieldCheck size={25} />
            </div>
            <p className="text-sm font-semibold">Email verification</p>
            <p className="mt-2 break-all text-xs text-muted">{email}</p>
          </div>

          <div>
            <label
              htmlFor="otp"
              className="mb-2 block text-sm font-medium"
            >
              Six-digit verification code
            </label>
            <input
              id="otp"
              name="otp"
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              autoCapitalize="none"
              maxLength={OTP_LENGTH}
              pattern="[0-9]{6}"
              value={otp}
              onChange={(event) =>
                setOtp(
                  event.target.value.replace(/[^0-9]/g, "").slice(0, OTP_LENGTH)
                )
              }
              placeholder="000000"
              required
              disabled={loading}
              aria-describedby="otp-guidance"
              className="w-full rounded-xl border border-default bg-background px-4 py-4 text-center text-2xl font-semibold tracking-[0.5em] outline-none transition focus:border-accent focus:ring-2 focus:ring-accent/20 disabled:opacity-60"
            />
            <p id="otp-guidance" className="mt-2 text-xs text-muted">
              The code is valid for five minutes. Never share it with anyone.
            </p>
          </div>

          {error && (
            <p
              role="alert"
              aria-live="assertive"
              className="rounded-xl bg-red-500/10 p-3 text-xs leading-5 text-red-500"
            >
              {error}
            </p>
          )}

          {successMessage && (
            <p
              role="status"
              aria-live="polite"
              className="rounded-xl bg-accent-soft p-3 text-xs leading-5 text-foreground"
            >
              {successMessage}
            </p>
          )}

          <button
            type="submit"
            disabled={loading || otp.length !== OTP_LENGTH}
            className="primary-button w-full disabled:cursor-not-allowed disabled:opacity-60"
          >
            {loading ? (
              <>
                <LoaderCircle size={17} className="animate-spin" />
                Verifying...
              </>
            ) : (
              <>
                Verify email
                <ArrowRight size={17} />
              </>
            )}
          </button>

          <div className="space-y-2 text-center">
            <button
              type="button"
              onClick={handleResendOtp}
              disabled={loading || resendCountdown > 0}
              className="w-full text-sm font-medium text-accent transition-colors hover:text-foreground disabled:cursor-not-allowed disabled:opacity-50"
            >
              {resendCountdown > 0
                ? `Resend code in ${formatCountdown(resendCountdown)}`
                : "Resend verification code"}
            </button>
            <p className="text-xs text-muted">
              For your security, wait until the countdown finishes before
              requesting another code.
            </p>
          </div>

          <button
            type="button"
            onClick={returnToDetails}
            disabled={loading}
            className="secondary-button w-full disabled:cursor-not-allowed disabled:opacity-50"
          >
            <ArrowLeft size={16} />
            Back to registration
          </button>
        </form>
      )}

      {stage === "success" && (
        <div className="space-y-5 text-center">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-accent-soft text-accent">
            <ShieldCheck size={34} />
          </div>

          <div>
            <h2 className="text-lg font-semibold">
              Registration successful!
            </h2>
            <p className="mt-2 text-sm leading-6 text-muted">
              Your Aureus customer account has been created for {email}.
              You can now proceed to sign in.
            </p>
          </div>

          <Link href="/login" className="primary-button w-full">
            Continue to login
            <ArrowRight size={17} />
          </Link>
        </div>
      )}

      {stage !== "success" && (
        <>
          <div className="my-7 flex items-center gap-4">
            <div className="h-px flex-1 bg-[var(--border)]" />
            <span className="text-xs text-muted">ALREADY REGISTERED?</span>
            <div className="h-px flex-1 bg-[var(--border)]" />
          </div>

          <Link href="/login" className="secondary-button w-full">
            Sign in instead
          </Link>

          <p className="mt-6 text-center text-xs leading-5 text-muted">
            By creating an account, you agree to the applicable terms and
            conditions of Aureus Bank.
          </p>
        </>
      )}
    </AuthShell>
  );
}
