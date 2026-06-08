/**
 * Root page — delegates routing to the middleware.
 * Authenticated users are sent to /dashboard; guests to /login.
 * The middleware handles both redirects; this fallback covers edge cases.
 */
import { redirect } from "next/navigation";

export default function HomePage() {
  redirect("/dashboard");
}
