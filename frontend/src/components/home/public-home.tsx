import Link from "next/link";
import {
  ArrowRight,
  ArrowUpRight,
  ShieldCheck,
  Landmark,
  Wallet,
  CreditCard,
  ChartNoAxesCombined,
  Headset,
  CircleCheck,
} from "lucide-react";

import { ThemeToggle } from "@/components/layout/theme-toggle";

const services = [
  {
    icon: Wallet,
    title: "Account Management",
    description:
      "Manage your banking accounts, monitor balances and access your account information.",
  },
  {
    icon: ArrowUpRight,
    title: "Secure Transfers",
    description:
      "Make internal transfers with secure transaction processing and clear payment records.",
  },
  {
    icon: CreditCard,
    title: "Loans & Repayments",
    description:
      "Explore loan services, monitor repayment schedules and track outstanding balances.",
  },
  {
    icon: ChartNoAxesCombined,
    title: "Financial Insights",
    description:
      "Get a clearer view of your financial activity through organized account information.",
  },
];

const highlights = [
  "Secure account access",
  "Transparent transaction records",
  "Integrated banking services",
];

export function PublicHome() {
  return (
    <main className="min-h-screen overflow-hidden">
      {/* Navigation */}
      <header className="relative z-10 border-b border-default bg-background/90 backdrop-blur-xl">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-5 py-4 sm:px-8 lg:px-10">
          <Link
            href="/"
            className="group flex items-center gap-3"
            aria-label="Aureus Bank home"
          >
            <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-[#142b4a] text-[#d2b477] transition-transform duration-300 group-hover:scale-105">
              <Landmark size={23} />
            </div>

            <div>
              <p className="text-lg font-bold tracking-wide">
                AUREUS<span className="text-accent">.</span>
              </p>
              <p className="text-[10px] font-semibold tracking-[0.22em] text-muted">
                DIGITAL BANKING
              </p>
            </div>
          </Link>

          <nav className="hidden items-center gap-9 md:flex">
            <Link
              href="#home"
              className="nav-link text-sm font-medium text-muted"
            >
              Home
            </Link>
            <Link
              href="#services"
              className="nav-link text-sm font-medium text-muted"
            >
              Services
            </Link>
            <Link
              href="#about"
              className="nav-link text-sm font-medium text-muted"
            >
              About
            </Link>
          </nav>

          <div className="flex items-center gap-2 sm:gap-3">
            <ThemeToggle />

            <Link href="/login" className="nav-signin-button">
              Sign in
            </Link>

            <Link href="/register" className="primary-button group">
              <span className="hidden sm:inline">Open an account</span>
              <span className="sm:hidden">Register</span>
              <ArrowRight
                size={16}
                className="transition-transform duration-200 group-hover:translate-x-1"
              />
            </Link>
          </div>
        </div>
      </header>

      {/* Hero */}
      <section
        id="home"
        className="relative px-5 pb-20 pt-20 sm:px-8 sm:pb-28 sm:pt-28 lg:px-10"
      >
        <div className="pointer-events-none absolute -right-40 -top-36 h-[550px] w-[550px] rounded-full bg-accent/10 blur-[110px]" />
        <div className="pointer-events-none absolute -bottom-48 -left-40 h-[450px] w-[450px] rounded-full bg-blue-500/5 blur-[100px]" />

        <div className="relative mx-auto grid max-w-7xl items-center gap-16 lg:grid-cols-[1.15fr_0.85fr]">
          <div>
            <div className="mb-8 inline-flex items-center gap-2 rounded-full border border-default bg-surface px-4 py-2">
              <span className="h-2 w-2 rounded-full bg-accent" />
              <span className="text-xs font-semibold tracking-wide text-muted">
                A NEW STANDARD IN DIGITAL BANKING
              </span>
            </div>

            <h1 className="max-w-3xl text-5xl font-semibold leading-[1.12] tracking-tight sm:text-6xl lg:text-7xl">
              Banking made
              <span className="block text-accent">clearer.</span>
              Life made simpler.
            </h1>

            <p className="mt-7 max-w-xl text-base leading-8 text-muted sm:text-lg">
              A connected banking experience designed to bring your accounts,
              transactions and financial services together in one place.
            </p>

            <div className="mt-9 flex flex-wrap gap-3">
              <Link href="#services" className="primary-button group">
                Explore banking
                <ArrowRight
                  size={17}
                  className="transition-transform duration-200 group-hover:translate-x-1"
                />
              </Link>

              <Link href="#about" className="secondary-button">
                Discover more
              </Link>
            </div>

            <div className="mt-12 flex flex-wrap gap-x-7 gap-y-4">
              {highlights.map((highlight) => (
                <div key={highlight} className="flex items-center gap-2">
                  <CircleCheck size={16} className="text-accent" />
                  <span className="text-xs font-medium text-muted">
                    {highlight}
                  </span>
                </div>
              ))}
            </div>
          </div>

          {/* Decorative Banking Card */}
          <div className="relative mx-auto w-full max-w-md">
            <div className="pointer-events-none absolute -right-5 -top-5 h-32 w-32 rounded-full bg-accent/10 blur-2xl" />

            <div className="banking-card relative rounded-[28px] border p-7 shadow-2xl transition-all duration-300 hover:-translate-y-1 sm:p-9">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Landmark size={20} className="banking-card-accent" />
                  <span className="text-sm font-semibold tracking-[0.15em]">
                    AUREUS
                  </span>
                </div>

                <ShieldCheck size={23} className="banking-card-accent" />
              </div>

              <div className="mt-14">
                <p className="banking-card-muted text-xs tracking-wider">
                  YOUR FINANCIAL WORLD
                </p>

                <p className="mt-3 text-3xl font-semibold leading-snug sm:text-4xl">
                  One platform.
                  <br />
                  Every possibility.
                </p>
              </div>

              <div className="mt-12 flex items-end justify-between border-t banking-card-divider pt-6">
                <div>
                  <p className="banking-card-muted text-xs">
                    Designed around you
                  </p>
                  <p className="banking-card-accent mt-1 text-sm font-semibold">
                    Banking, reimagined.
                  </p>
                </div>

                <div className="banking-card-action flex h-11 w-11 items-center justify-center rounded-full border transition-all duration-300 hover:rotate-45">
                  <ArrowUpRight size={21} />
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Banking Services */}
      <section
        id="services"
        className="border-y border-default bg-surface-secondary px-5 py-20 sm:px-8 lg:px-10"
      >
        <div className="mx-auto max-w-7xl">
          <div className="max-w-2xl">
            <div className="gold-divider mb-5" />

            <p className="text-xs font-bold tracking-[0.2em] text-accent">
              BANKING SERVICES
            </p>

            <h2 className="mt-4 text-3xl font-semibold tracking-tight sm:text-4xl">
              Everything you need,
              <br />
              thoughtfully connected.
            </h2>

            <p className="mt-5 leading-7 text-muted">
              An integrated banking platform bringing essential financial
              services into a consistent and intuitive experience.
            </p>
          </div>

          <div className="mt-12 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {services.map((service, index) => {
              const Icon = service.icon;

              return (
                <article
                  key={service.title}
                  className="service-card surface group rounded-2xl p-6"
                >
                  <div className="flex items-center justify-between">
                    <div className="service-icon flex h-12 w-12 items-center justify-center rounded-xl bg-accent-soft text-accent">
                      <Icon size={22} />
                    </div>

                    <span className="text-xs font-semibold text-muted transition-colors duration-300 group-hover:text-accent">
                      0{index + 1}
                    </span>
                  </div>

                  <h3 className="mt-7 text-lg font-semibold transition-colors duration-300 group-hover:text-accent">
                    {service.title}
                  </h3>

                  <p className="mt-3 text-sm leading-7 text-muted">
                    {service.description}
                  </p>

                  <div className="mt-6 flex items-center gap-2 text-xs font-semibold text-accent">
                    Integrated service
                    <ArrowUpRight
                      size={15}
                      className="transition-transform duration-300 group-hover:-translate-y-0.5 group-hover:translate-x-0.5"
                    />
                  </div>
                </article>
              );
            })}
          </div>
        </div>
      </section>

      {/* About */}
      <section id="about" className="px-5 py-20 sm:px-8 lg:px-10">
        <div className="mx-auto grid max-w-7xl gap-12 lg:grid-cols-2 lg:items-center">
          <div>
            <div className="gold-divider mb-5" />

            <p className="text-xs font-bold tracking-[0.2em] text-accent">
              BUILT AROUND TRUST
            </p>

            <h2 className="mt-4 text-3xl font-semibold leading-tight tracking-tight sm:text-4xl">
              A more connected approach to managing your banking.
            </h2>

            <p className="mt-5 max-w-xl leading-8 text-muted">
              Aureus brings customer banking services and institutional
              operations together through a unified digital platform.
            </p>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="surface group rounded-2xl p-6 transition-all duration-300 hover:-translate-y-1 hover:border-accent hover:shadow-lg">
              <ShieldCheck
                size={25}
                className="text-accent transition-transform duration-300 group-hover:scale-110"
              />
              <h3 className="mt-5 font-semibold">Security focused</h3>
              <p className="mt-2 text-sm leading-6 text-muted">
                Role-based access and protected banking workflows.
              </p>
            </div>

            <div className="surface group rounded-2xl p-6 transition-all duration-300 hover:-translate-y-1 hover:border-accent hover:shadow-lg">
              <Headset
                size={25}
                className="text-accent transition-transform duration-300 group-hover:scale-110"
              />
              <h3 className="mt-5 font-semibold">Unified experience</h3>
              <p className="mt-2 text-sm leading-6 text-muted">
                Connected experiences for customers and bank teams.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Footer */}
      <footer className="border-t border-default bg-surface-secondary px-5 py-8 sm:px-8 lg:px-10">
        <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-4 sm:flex-row">
          <Link href="/" className="group flex items-center gap-2">
            <Landmark
              size={19}
              className="text-accent transition-transform duration-300 group-hover:scale-110"
            />
            <span className="text-sm font-bold tracking-wider">AUREUS</span>
          </Link>

          <p className="text-center text-xs text-muted">
            A digital banking project · Built with Next.js and Spring Boot
          </p>

          <p className="text-xs text-muted">© 2026 Aureus Bank</p>
        </div>
      </footer>
    </main>
  );
}
