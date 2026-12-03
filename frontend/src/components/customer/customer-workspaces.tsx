"use client";

import { useState } from "react";
import { ArrowLeftRight, CreditCard, Wallet } from "lucide-react";
import { AccountSetupCard } from "@/components/onboarding/account-setup-card";
import { KycOnboardingCard } from "@/components/onboarding/kyc-onboarding-card";
import { LoanApplicationCard } from "@/components/loans/loan-application-card";
import { LoanManagementCard } from "@/components/loans/loan-management-card";
import { NotificationCenter } from "@/components/notifications/notification-center";
import { TransferMoneyCard } from "@/components/transfers/transfer-money-card";
import { CustomerCashOperationCard } from "@/components/customer/customer-cash-operation-card";
import { CustomerPageHeading, CustomerPanel } from "@/components/customer/customer-ui";

export function CustomerAccountsWorkspace({ onApplicationSuccess }: { onApplicationSuccess: () => void }) {
  return (
    <div>
      <CustomerPageHeading eyebrow="YOUR BANKING RELATIONSHIP" title="My accounts" description="View your account applications and current account standing. Account opening is available after your KYC submission has been verified." />
      <AccountSetupCard onApplicationSuccess={onApplicationSuccess} />
    </div>
  );
}

export function CustomerKycWorkspace({ onSubmissionSuccess }: { onSubmissionSuccess: () => void }) {
  return (
    <div>
      <CustomerPageHeading eyebrow="IDENTITY & VERIFICATION" title="Identity verification" description="Submit an accepted identity document and track the review status of your KYC submission." />
      <KycOnboardingCard onSubmissionSuccess={onSubmissionSuccess} />
    </div>
  );
}

export function CustomerMoneyMovementWorkspace({
  onSuccess,
  initialOperation,
}: {
  onSuccess: () => void;
  initialOperation?: string;
}) {
  const allowedOperations = ["transfer", "deposit", "withdrawal"] as const;
  type MoneyOperation = (typeof allowedOperations)[number];
  const [operation, setOperation] = useState<MoneyOperation>(() =>
    allowedOperations.includes(initialOperation as MoneyOperation)
      ? (initialOperation as MoneyOperation)
      : "transfer",
  );

  function chooseOperation(next: MoneyOperation) {
    setOperation(next);
    window.history.replaceState(null, "", `/?section=transfers&operation=${next}`);
  }
  const tabs = [
    { id: "transfer" as const, label: "Transfer", icon: ArrowLeftRight, detail: "Move funds between Aureus accounts" },
    { id: "deposit" as const, label: "Deposit", icon: Wallet, detail: "Record a simulated deposit" },
    { id: "withdrawal" as const, label: "Withdraw", icon: CreditCard, detail: "Record a customer withdrawal" },
  ];

  return (
    <div>
      <CustomerPageHeading eyebrow="EVERYDAY BANKING" title="Move your money" description="Transfer funds between eligible Aureus accounts, or use the simulated deposit and withdrawal workflows available in this project." />
      <CustomerPanel className="mb-5" title="Choose an operation" description="PIN verification is required for transfers and withdrawals. Deposits do not require a T-PIN in the current backend workflow.">
        <div className="grid gap-2 md:grid-cols-3">
          {tabs.map((tab) => {
            const Icon = tab.icon;
            const active = operation === tab.id;
            return (
              <button key={tab.id} type="button" onClick={() => chooseOperation(tab.id)} aria-pressed={active} className={`flex min-h-[88px] items-start gap-3 rounded-xl border p-4 text-left transition ${active ? "border-[#c6a15b]/70 bg-[#fbf7ed] dark:bg-[#292315]" : "border-default hover:bg-surface-secondary"}`}>
                <span className={`grid h-9 w-9 shrink-0 place-items-center rounded-lg ${active ? "bg-[#142b4a] text-[#e5cf9d] dark:bg-[#d4b878] dark:text-[#142b4a]" : "bg-surface-secondary text-muted"}`}><Icon size={17} /></span>
                <span><span className="block text-xs font-semibold">{tab.label}</span><span className="mt-1 block text-[10px] leading-4 text-muted">{tab.detail}</span></span>
              </button>
            );
          })}
        </div>
      </CustomerPanel>

      {operation === "transfer" && <TransferMoneyCard onTransferSuccess={onSuccess} />}
      {operation === "deposit" && <CustomerCashOperationCard operation="deposit" onSuccess={onSuccess} />}
      {operation === "withdrawal" && <CustomerCashOperationCard operation="withdrawal" onSuccess={onSuccess} />}
    </div>
  );
}

export function CustomerLoansWorkspace({ onApplicationSuccess, onRepaymentSuccess, refreshToken, initialLoanId }: { onApplicationSuccess: () => void; onRepaymentSuccess: () => void; refreshToken: number; initialLoanId?: string }) {
  return (
    <div>
      <CustomerPageHeading eyebrow="BORROWING & REPAYMENT" title="Loans" description="Apply for a loan, follow the review outcome and manage repayment schedules, payments and late-payment charges." />
      <div className="space-y-5">
        <LoanApplicationCard onApplicationSuccess={onApplicationSuccess} />
        <LoanManagementCard refreshToken={refreshToken} onRepaymentSuccess={onRepaymentSuccess} initialLoanId={initialLoanId} />
      </div>
    </div>
  );
}

export function CustomerNotificationsWorkspace({ onNotificationsChanged }: { onNotificationsChanged: () => void }) {
  return (
    <div>
      <CustomerPageHeading eyebrow="BANKING UPDATES" title="Notifications" description="Review account, transaction, loan and security updates sent by Aureus Bank." />
      <NotificationCenter onNotificationsChanged={onNotificationsChanged} />
    </div>
  );
}
