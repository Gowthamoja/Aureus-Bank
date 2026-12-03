
"use client";

import { useRef, useState, type ClipboardEvent, type FormEvent, type KeyboardEvent } from "react";
import { useRouter } from "next/navigation";
import {
  CheckCircle2,
  Eye,
  EyeOff,
  LoaderCircle,
  LockKeyhole,
  ShieldCheck,
} from "lucide-react";

const PIN_LENGTH = 6;

type PinCellsProps = {
  label: string;
  value: string;
  onChange: (value: string) => void;
  visible: boolean;
  disabled: boolean;
  onToggleVisibility: () => void;
  inputId: string;
};

function PinCells({
  label,
  value,
  onChange,
  visible,
  disabled,
  onToggleVisibility,
  inputId,
}: PinCellsProps) {
  const inputRefs = useRef<HTMLInputElement[]>([]);

  function updateDigits(startIndex: number, rawValue: string) {
    const digits = rawValue.replace(/\D/g, "");
    if (!digits && rawValue.length > 0) return;

    const next = value.split("");
    const available = PIN_LENGTH - startIndex;
    const inserted = digits.slice(0, available);

    for (let index = 0; index < inserted.length; index += 1) {
      next[startIndex + index] = inserted[index];
    }

    onChange(next.join("").slice(0, PIN_LENGTH));

    const nextFocus = Math.min(
      startIndex + inserted.length,
      PIN_LENGTH - 1,
    );

    inputRefs.current[nextFocus]?.focus();
  }

  function handleChange(index: number, rawValue: string) {
    if (rawValue.length > 1) {
      updateDigits(index, rawValue);
      return;
    }

    const digit = rawValue.replace(/\D/g, "");
    const next = value.split("");

    next[index] = digit;
    onChange(next.join("").slice(0, PIN_LENGTH));

    if (digit && index < PIN_LENGTH - 1) {
      inputRefs.current[index + 1]?.focus();
    }
  }

  function handlePaste(
    event: ClipboardEvent<HTMLInputElement>,
    index: number,
  ) {
    event.preventDefault();
    updateDigits(index, event.clipboardData.getData("text"));
  }

  function handleKeyDown(
    event: KeyboardEvent<HTMLInputElement>,
    index: number,
  ) {
    if (event.key === "Backspace") {
      if (!value[index] && index > 0) {
        inputRefs.current[index - 1]?.focus();
      }
      return;
    }

    if (event.key === "ArrowLeft" && index > 0) {
      event.preventDefault();
      inputRefs.current[index - 1]?.focus();
    }

    if (event.key === "ArrowRight" && index < PIN_LENGTH - 1) {
      event.preventDefault();
      inputRefs.current[index + 1]?.focus();
    }
  }

  return (
    <div>
      <div className="mb-3 flex items-center justify-between gap-3">
        <label
          htmlFor={`${inputId}-0`}
          className="text-sm font-semibold"
        >
          {label}
        </label>

        <button
          type="button"
          onClick={onToggleVisibility}
          disabled={disabled}
          className="inline-flex items-center gap-1.5 text-xs font-medium text-muted transition hover:text-foreground disabled:opacity-50"
          aria-label={visible ? `Hide ${label}` : `Show ${label}`}
        >
          {visible ? <EyeOff size={15} /> : <Eye size={15} />}
          {visible ? "Hide" : "Show"}
        </button>
      </div>

      <div
        role="group"
        aria-label={label}
        className="flex items-center justify-between gap-1.5 sm:gap-2"
      >
        {Array.from({ length: PIN_LENGTH }, (_, index) => (
          <input
            key={index}
            ref={(element) => {
              if (element) inputRefs.current[index] = element;
            }}
            id={`${inputId}-${index}`}
            type={visible ? "text" : "password"}
            inputMode="numeric"
            autoComplete="off"
            pattern="[0-9]*"
            maxLength={1}
            value={value[index] ?? ""}
            onChange={(event) => handleChange(index, event.target.value)}
            onKeyDown={(event) => handleKeyDown(event, index)}
            onPaste={(event) => handlePaste(event, index)}
            disabled={disabled}
            aria-label={`Digit ${index + 1} of ${PIN_LENGTH}`}
            className={[
              "h-12 min-w-0 flex-1 rounded-xl border bg-background",
              "text-center text-xl font-semibold outline-none",
              "transition-all duration-150",
              "focus:border-accent focus:ring-2 focus:ring-accent/20",
              value[index]
                ? "border-accent/50"
                : "border-default",
              "disabled:cursor-not-allowed disabled:opacity-60",
            ].join(" ")}
          />
        ))}
      </div>
    </div>
  );
}

export function SetupPinForm({ returnTo = "/" }: { returnTo?: string }) {
  const router = useRouter();

  const [pin, setPin] = useState("");
  const [confirmPin, setConfirmPin] = useState("");

  const [showPin, setShowPin] = useState(false);
  const [showConfirmPin, setShowConfirmPin] = useState(false);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  function updatePin(value: string, setter: (value: string) => void) {
    setter(value.replace(/\D/g, "").slice(0, PIN_LENGTH));
    setError("");
    setSuccess("");
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setSuccess("");

    if (!/^\d{6}$/.test(pin)) {
      setError("Please enter all six digits of your transaction PIN.");
      return;
    }

    if (!/^\d{6}$/.test(confirmPin)) {
      setError("Please complete the PIN confirmation.");
      return;
    }

    if (pin !== confirmPin) {
      setConfirmPin("");
      setShowConfirmPin(false);
      setError("The PIN entries do not match. Please confirm your PIN again.");
      return;
    }

    setLoading(true);

    try {
      // Allow Auth.js to refresh a token that is close to expiry.
      const sessionResponse = await fetch("/api/auth/session", {
        method: "GET",
        cache: "no-store",
      });

      if (!sessionResponse.ok) {
        throw new Error(
          "Your secure session could not be verified. Please sign in again.",
        );
      }

      const response = await fetch("/api/pin/setup", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ pin }),
        cache: "no-store",
      });

      const result = await response.json().catch(() => null);

      if (!response.ok) {
        throw new Error(
          result?.message ||
            "We couldn't configure your transaction PIN. Please try again.",
        );
      }

      setPin("");
      setConfirmPin("");
      setSuccess(
        result?.message ||
          "Your transaction PIN has been configured successfully.",
      );

      window.setTimeout(() => {
        router.replace(returnTo);
        router.refresh();
      }, 1400);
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

  const formDisabled = loading || !!success;

  return (
    <form onSubmit={handleSubmit} className="space-y-6" noValidate>
      <div className="rounded-2xl border border-default bg-surface-secondary p-4 sm:p-5">
        <div className="flex items-start gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-accent-soft text-accent">
            <ShieldCheck size={22} />
          </div>

          <div className="min-w-0">
            <p className="text-sm font-semibold">
              Your transaction security
            </p>
            <p className="mt-1 text-xs leading-5 text-muted">
              Your T-PIN is a separate security check used when authorizing
              supported banking transactions. It is not your sign-in password.
            </p>
          </div>
        </div>
      </div>

      <div className="space-y-6">
        <PinCells
          label="Create your 6-digit T-PIN"
          inputId="transaction-pin"
          value={pin}
          onChange={(value) => updatePin(value, setPin)}
          visible={showPin}
          disabled={formDisabled}
          onToggleVisibility={() => setShowPin((current) => !current)}
        />

        <PinCells
          label="Confirm your T-PIN"
          inputId="confirm-transaction-pin"
          value={confirmPin}
          onChange={(value) => updatePin(value, setConfirmPin)}
          visible={showConfirmPin}
          disabled={formDisabled}
          onToggleVisibility={() =>
            setShowConfirmPin((current) => !current)
          }
        />
      </div>

      <div className="flex items-start gap-3 rounded-xl border border-default p-3.5">
        <LockKeyhole size={17} className="mt-0.5 shrink-0 text-accent" />
        <p className="text-xs leading-5 text-muted">
          Your T-PIN is securely transmitted to Aureus Bank and stored as a
          one-way password hash. Bank staff will never need you to disclose it.
        </p>
      </div>

      {error && (
        <div
          role="alert"
          className="rounded-xl border border-red-500/30 bg-red-500/10 p-3.5 text-sm text-red-500"
        >
          {error}
        </div>
      )}

      {success && (
        <div
          role="status"
          className="flex items-start gap-3 rounded-xl border border-green-500/30 bg-green-500/10 p-3.5"
        >
          <CheckCircle2 size={19} className="mt-0.5 shrink-0 text-green-600" />
          <div>
            <p className="text-sm font-semibold text-green-600">
              T-PIN successfully configured
            </p>
            <p className="mt-1 text-xs leading-5 text-green-600/90">
              Your transaction PIN is ready. Taking you to your dashboard...
            </p>
          </div>
        </div>
      )}

      <button
        type="submit"
        disabled={
          formDisabled ||
          pin.length !== PIN_LENGTH ||
          confirmPin.length !== PIN_LENGTH
        }
        className="primary-button flex w-full items-center justify-center gap-2 disabled:cursor-not-allowed disabled:opacity-50"
      >
        {loading ? (
          <>
            <LoaderCircle size={17} className="animate-spin" />
            Securing your T-PIN...
          </>
        ) : success ? (
          <>
            <CheckCircle2 size={17} />
            T-PIN configured
          </>
        ) : (
          <>
            <ShieldCheck size={17} />
            Secure my transaction PIN
          </>
        )}
      </button>

      <p className="text-center text-xs text-muted">
        Six digits · One secure PIN · Protected banking transactions
      </p>
    </form>
  );
}
