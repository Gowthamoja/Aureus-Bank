"use client";

import { useEffect, useState } from "react";
import { LoaderCircle, Mail, Save, ShieldCheck, UserRound } from "lucide-react";
import { CustomerError, CustomerPageHeading, CustomerPanel, CustomerSuccessNotice } from "@/components/customer/customer-ui";

type Profile = {
  customerId: string;
  firstName: string;
  lastName: string;
  phone: string;
  dateOfBirth: string;
  addressLine: string;
  city: string;
  postalCode: string;
};

const emptyProfile: Profile = {
  customerId: "",
  firstName: "",
  lastName: "",
  phone: "",
  dateOfBirth: "",
  addressLine: "",
  city: "",
  postalCode: "",
};

export function CustomerProfileWorkspace({
  email,
  firstName,
  lastName,
}: {
  email: string;
  firstName: string;
  lastName: string;
}) {
  const [profile, setProfile] = useState<Profile>(emptyProfile);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState("");
  const [success, setSuccess] = useState("");
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    let current = true;
    async function load() {
      try {
        const response = await fetch("/api/profile", { cache: "no-store" });
        const data = await response.json().catch(() => null);
        if (!response.ok) throw new Error(typeof data?.message === "string" ? data.message : "Unable to load your profile.");
        if (!current) return;
        setProfile({
          customerId: data?.customerId ?? "",
          firstName: data?.firstName ?? firstName,
          lastName: data?.lastName ?? lastName,
          phone: data?.phone ?? "",
          dateOfBirth: data?.dateOfBirth ?? "",
          addressLine: data?.addressLine ?? "",
          city: data?.city ?? "",
          postalCode: data?.postalCode ?? "",
        });
        setLoadError("");
      } catch (cause) {
        if (current) setLoadError(cause instanceof Error ? cause.message : "Unable to load your profile.");
      } finally {
        if (current) setLoading(false);
      }
    }
    void load();
    return () => { current = false; };
  }, [firstName, lastName, retryKey]);

  function update<K extends keyof Profile>(key: K, value: Profile[K]) {
    setProfile((current) => ({ ...current, [key]: value }));
    setSaveError("");
    setSuccess("");
  }

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setSaveError("");
    setSuccess("");

    if (!/^(?:\+91|0)?[6-9]\d{9}$/.test(profile.phone.trim())) {
      setSaveError("Enter a valid 10-digit Indian mobile number.");
      setSaving(false);
      return;
    }
    if (!profile.dateOfBirth || !profile.addressLine.trim() || !profile.city.trim() || !profile.postalCode.trim()) {
      setSaveError("Complete all required profile fields.");
      setSaving(false);
      return;
    }

    try {
      const response = await fetch("/api/profile/complete", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          phone: profile.phone.trim(),
          dateOfBirth: profile.dateOfBirth,
          addressLine: profile.addressLine.trim(),
          city: profile.city.trim(),
          postalCode: profile.postalCode.trim(),
        }),
      });
      const data = await response.json().catch(() => null);
      if (!response.ok) throw new Error(typeof data?.message === "string" ? data.message : "Unable to save your profile.");
      setProfile((current) => ({
        ...current,
        firstName: data?.firstName ?? current.firstName,
        lastName: data?.lastName ?? current.lastName,
        phone: data?.phone ?? current.phone,
        dateOfBirth: data?.dateOfBirth ?? current.dateOfBirth,
        addressLine: data?.addressLine ?? current.addressLine,
        city: data?.city ?? current.city,
        postalCode: data?.postalCode ?? current.postalCode,
      }));
      setSuccess("Your personal details have been updated.");
    } catch (cause) {
      setSaveError(cause instanceof Error ? cause.message : "Unable to save your profile.");
    } finally {
      setSaving(false);
    }
  }

  const inputClass = "w-full rounded-xl border border-default bg-background px-3.5 py-3 text-sm outline-none transition focus:border-[#c6a15b] focus:ring-2 focus:ring-[#c6a15b]/15";
  const labelClass = "mb-2 block text-xs font-semibold text-muted";

  return (
    <div>
      <CustomerPageHeading eyebrow="PERSONAL DETAILS" title="Your profile" description="Keep your contact information and personal details accurate. These details are associated with your Aureus customer profile." />
      {loadError ? <CustomerError message={loadError} onRetry={() => { setLoading(true); setRetryKey((value) => value + 1); }} /> : loading ? <div className="rounded-2xl border border-default bg-surface"><div className="flex min-h-48 items-center justify-center gap-2 text-sm text-muted"><LoaderCircle size={17} className="animate-spin" />Loading your profile…</div></div> : (
        <div className="grid gap-5 xl:grid-cols-[0.8fr_1.2fr]">
          <CustomerPanel title="Profile identity" description="Identity details supplied during registration.">
            <div className="flex items-center gap-3 rounded-xl border border-default bg-surface-secondary p-4">
              <span className="grid h-12 w-12 place-items-center rounded-full bg-[#efe7d7] font-serif text-lg text-[#6d552d]">{`${(profile.firstName || firstName).charAt(0)}${(profile.lastName || lastName).charAt(0)}`.toUpperCase()}</span>
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold">{[profile.firstName || firstName, profile.lastName || lastName].filter(Boolean).join(" ")}</p>
                <p className="mt-1 text-[11px] text-muted">Aureus Bank customer</p>
              </div>
            </div>
            <div className="mt-4 space-y-3">
              <div className="flex items-start gap-3 rounded-xl border border-default p-3"><UserRound size={16} className="mt-0.5 text-muted" /><div className="min-w-0"><p className="text-[10px] text-muted">Full name</p><p className="mt-1 text-xs font-semibold">{[profile.firstName || firstName, profile.lastName || lastName].filter(Boolean).join(" ") || "—"}</p></div></div>
              <div className="flex items-start gap-3 rounded-xl border border-default p-3"><Mail size={16} className="mt-0.5 text-muted" /><div className="min-w-0"><p className="text-[10px] text-muted">Email address</p><p className="mt-1 break-all text-xs font-semibold">{email || "—"}</p></div></div>
            </div>
            <div className="mt-4 flex items-start gap-2 rounded-xl border border-[#d8c69f] bg-[#fbf7ed] p-3 text-[11px] leading-5 text-[#78633c] dark:border-[#5b4b2d] dark:bg-[#292315] dark:text-[#d9c79d]"><ShieldCheck size={15} className="mt-0.5 shrink-0" />Your name and email are managed through your secure sign-in identity. Update the contact and address details in the form.</div>
          </CustomerPanel>

          <CustomerPanel title="Contact and address" description="Changes are saved to your customer profile.">
            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="grid gap-4 sm:grid-cols-2">
                <div><label className={labelClass} htmlFor="customer-profile-phone">Mobile number</label><input id="customer-profile-phone" type="tel" autoComplete="tel" required pattern="(\+91|0)?[6-9][0-9]{9}" value={profile.phone} onChange={(event) => update("phone", event.target.value)} placeholder="10-digit mobile number" className={inputClass} /></div>
                <div><label className={labelClass} htmlFor="customer-profile-dob">Date of birth</label><input id="customer-profile-dob" type="date" autoComplete="bday" required value={profile.dateOfBirth} onChange={(event) => update("dateOfBirth", event.target.value)} className={inputClass} /></div>
              </div>
              <div><label className={labelClass} htmlFor="customer-profile-address">Address line</label><input id="customer-profile-address" type="text" autoComplete="street-address" required maxLength={250} value={profile.addressLine} onChange={(event) => update("addressLine", event.target.value)} placeholder="House number, street and area" className={inputClass} /></div>
              <div className="grid gap-4 sm:grid-cols-2">
                <div><label className={labelClass} htmlFor="customer-profile-city">City</label><input id="customer-profile-city" type="text" autoComplete="address-level2" required maxLength={100} value={profile.city} onChange={(event) => update("city", event.target.value)} placeholder="City" className={inputClass} /></div>
                <div><label className={labelClass} htmlFor="customer-profile-postal">Postal code</label><input id="customer-profile-postal" type="text" autoComplete="postal-code" inputMode="numeric" required maxLength={12} value={profile.postalCode} onChange={(event) => update("postalCode", event.target.value)} placeholder="Postal code" className={inputClass} /></div>
              </div>
              {saveError && <p role="alert" className="rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700 dark:border-rose-900 dark:bg-rose-950/30 dark:text-rose-300">{saveError}</p>}
              {success && <CustomerSuccessNotice>{success}</CustomerSuccessNotice>}
              <div className="flex justify-end border-t border-default pt-4"><button type="submit" disabled={saving} className="inline-flex items-center justify-center gap-2 rounded-xl bg-[#142b4a] px-5 py-3 text-xs font-semibold text-white transition hover:bg-[#1d3c60] disabled:cursor-not-allowed disabled:opacity-60 dark:bg-[#d4b878] dark:text-[#142b4a]">{saving ? <><LoaderCircle size={15} className="animate-spin" /> Saving…</> : <><Save size={15} /> Save profile</>}</button></div>
            </form>
          </CustomerPanel>
        </div>
      )}
    </div>
  );
}
