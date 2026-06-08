"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { clearSession, getUsername } from "@/lib/auth";

// ── Nav items ──────────────────────────────────────────────────────────────
const NAV = [
  { href: "/dashboard",          label: "Inicio",    icon: "⊞" },
  { href: "/dashboard/entities", label: "Entidades", icon: "◫" },
];

export default function DashboardLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  const pathname = usePathname();
  const router   = useRouter();
  const [username, setUsername] = useState<string>("…");

  useEffect(() => {
    setUsername(getUsername() ?? "usuario");
  }, []);

  function handleLogout() {
    clearSession();
    router.push("/login");
  }

  return (
    <div className="dashboard-wrapper">
      {/* ── Sidebar ──────────────────────────────────────────────────────── */}
      <aside className="sidebar">
        {/* Logo */}
        <div className="sidebar-header">
          <div className="sidebar-logo">
            CMS <span>Headless</span>
          </div>
        </div>

        {/* Navigation */}
        <nav className="sidebar-nav">
          <div className="nav-section-label">Menú</div>

          {NAV.map(({ href, label, icon }) => {
            // Active: exact match for dashboard home, startsWith for sub-routes
            const active =
              href === "/dashboard"
                ? pathname === "/dashboard"
                : pathname.startsWith(href);

            return (
              <Link
                key={href}
                href={href}
                className={`nav-item${active ? " active" : ""}`}
              >
                <span style={{ fontSize: "1rem", lineHeight: 1 }}>{icon}</span>
                {label}
              </Link>
            );
          })}
        </nav>

        {/* User + logout */}
        <div className="sidebar-footer">
          <div className="sidebar-user">
            <div className="sidebar-avatar">
              {username.charAt(0).toUpperCase()}
            </div>
            <span className="sidebar-username">{username}</span>
          </div>
          <button
            className="nav-item"
            style={{ marginTop: "0.25rem" }}
            onClick={handleLogout}
          >
            <span style={{ fontSize: "1rem", lineHeight: 1 }}>→</span>
            Cerrar sesión
          </button>
        </div>
      </aside>

      {/* ── Main content ──────────────────────────────────────────────────── */}
      <main className="main-content">{children}</main>
    </div>
  );
}
