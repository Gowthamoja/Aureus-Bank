
"use client";

import { useCallback, useEffect, useState } from "react";
import {
  Bell,
  Check,
  CheckCheck,
  CircleAlert,
  LoaderCircle,
  RefreshCw,
} from "lucide-react";

type Notification = {
  id: string;
  title: string;
  message: string;
  notificationType: string;
  createdAt: string;
  readAt: string | null;
};

function dateLabel(value: string) {
  const date = new Date(value);

  if (Number.isNaN(date.getTime())) {
    return "Date unavailable";
  }

  return date.toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function NotificationCenter({
  onNotificationsChanged,
}: {
  onNotificationsChanged?: () => void;
}) {
  const [notifications, setNotifications] = useState<Notification[]>([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [markingId, setMarkingId] = useState<string | null>(null);
  const [error, setError] = useState("");

  const unreadCount = notifications.filter(
    (notification) => !notification.readAt,
  ).length;

  const loadNotifications = useCallback(async (refresh = false) => {
    if (refresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }

    setError("");

    try {
      const response = await fetch("/api/customer/notifications", {
        cache: "no-store",
      });

      const data = await response.json().catch(() => null);

      if (!response.ok) {
        throw new Error(
          data?.message || "Unable to load your notifications.",
        );
      }

      if (!Array.isArray(data)) {
        throw new Error("The notification service returned an unexpected response.");
      }

      setNotifications(data as Notification[]);
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Unable to load your notifications.",
      );
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void loadNotifications();
    }, 0);

    return () => window.clearTimeout(timer);
  }, [loadNotifications]);

  async function markAsRead(notificationId: string) {
    setMarkingId(notificationId);
    setError("");

    try {
      const response = await fetch(
        `/api/customer/notifications/${encodeURIComponent(notificationId)}/read`,
        { method: "PATCH" },
      );

      const data = await response.json().catch(() => null);

      if (!response.ok) {
        throw new Error(
          data?.message || "Unable to update this notification.",
        );
      }

      setNotifications((current) =>
        current.map((notification) =>
          notification.id === notificationId
            ? {
                ...notification,
                readAt:
                  typeof data?.readAt === "string"
                    ? data.readAt
                    : new Date().toISOString(),
              }
            : notification,
        ),
      );
      onNotificationsChanged?.();
    } catch (cause) {
      setError(
        cause instanceof Error
          ? cause.message
          : "Unable to update this notification.",
      );
    } finally {
      setMarkingId(null);
    }
  }

  return (
    <section
      id="notifications"
      className="scroll-mt-24 overflow-hidden rounded-[24px] border border-default bg-surface"
    >
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-default px-5 py-5 sm:px-7">
        <div className="flex items-center gap-3">
          <div className="relative flex h-11 w-11 items-center justify-center rounded-2xl bg-accent-soft text-accent">
            <Bell size={21} />
            {unreadCount > 0 && (
              <span className="absolute -right-1 -top-1 flex h-5 min-w-5 items-center justify-center rounded-full bg-[#142b4a] px-1 text-[10px] font-bold text-white">
                {unreadCount > 99 ? "99+" : unreadCount}
              </span>
            )}
          </div>

          <div>
            <p className="text-[10px] font-bold tracking-[0.2em] text-accent">
              BANKING UPDATES
            </p>
            <h2 className="mt-1 font-serif text-2xl">Notifications</h2>
            <p className="mt-1 text-xs text-muted">
              {unreadCount === 0
                ? "You're all caught up."
                : `${unreadCount} unread notification${unreadCount === 1 ? "" : "s"}`}
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={() => void loadNotifications(true)}
          disabled={refreshing}
          className="inline-flex items-center gap-2 rounded-xl border border-default px-4 py-2.5 text-xs font-semibold text-muted transition hover:bg-surface-secondary disabled:opacity-50"
        >
          <RefreshCw
            size={14}
            className={refreshing ? "animate-spin" : ""}
          />
          Refresh
        </button>
      </div>

      <div className="p-5 sm:p-7">
        {error && (
          <div
            role="alert"
            className="mb-5 flex items-start gap-2 rounded-xl border border-red-500/20 bg-red-500/5 p-3 text-sm text-red-600"
          >
            <CircleAlert size={17} className="mt-0.5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <div className="flex items-center justify-center gap-2 py-12 text-sm text-muted">
            <LoaderCircle size={18} className="animate-spin" />
            Loading notifications...
          </div>
        ) : notifications.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-default bg-surface-secondary px-5 py-10 text-center">
            <Bell size={27} className="mx-auto text-accent" />
            <h3 className="mt-4 font-serif text-xl">No notifications yet</h3>
            <p className="mx-auto mt-2 max-w-sm text-sm leading-6 text-muted">
              Important updates about your accounts and banking activity will appear here.
            </p>
          </div>
        ) : (
          <div className="space-y-3">
            {notifications.map((notification) => {
              const unread = !notification.readAt;
              const isMarking = markingId === notification.id;

              return (
                <article
                  key={notification.id}
                  className={`rounded-2xl border p-4 transition ${
                    unread
                      ? "border-[#d2b477]/35 bg-accent-soft/40"
                      : "border-default bg-surface"
                  }`}
                >
                  <div className="flex items-start gap-3">
                    <span
                      className={`mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${
                        unread
                          ? "bg-[#142b4a] text-[#d2b477]"
                          : "bg-surface-secondary text-muted"
                      }`}
                    >
                      {unread ? (
                        <Bell size={16} />
                      ) : (
                        <CheckCheck size={16} />
                      )}
                    </span>

                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div>
                          <h3 className="text-sm font-semibold text-foreground">
                            {notification.title}
                          </h3>
                          <p className="mt-1 text-[10px] font-semibold tracking-wide text-accent">
                            {notification.notificationType.replaceAll("_", " ")}
                          </p>
                        </div>

                        {unread && (
                          <span className="rounded-full border border-[#d2b477]/40 px-2.5 py-1 text-[10px] font-bold text-accent">
                            UNREAD
                          </span>
                        )}
                      </div>

                      <p className="mt-3 whitespace-pre-wrap text-sm leading-6 text-muted">
                        {notification.message}
                      </p>

                      <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
                        <p className="text-[11px] text-muted">
                          {dateLabel(notification.createdAt)}
                        </p>

                        {unread ? (
                          <button
                            type="button"
                            onClick={() => void markAsRead(notification.id)}
                            disabled={isMarking}
                            className="inline-flex items-center gap-1.5 rounded-lg border border-default px-3 py-2 text-xs font-semibold text-foreground transition hover:bg-surface-secondary disabled:opacity-50"
                          >
                            {isMarking ? (
                              <LoaderCircle
                                size={13}
                                className="animate-spin"
                              />
                            ) : (
                              <Check size={13} />
                            )}
                            Mark as read
                          </button>
                        ) : (
                          <span className="inline-flex items-center gap-1.5 text-[11px] text-muted">
                            <CheckCheck size={13} />
                            Read
                          </span>
                        )}
                      </div>
                    </div>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </div>
    </section>
  );
}
