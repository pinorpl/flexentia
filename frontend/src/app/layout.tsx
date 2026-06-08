import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Flexentia",
  description: "Headless CMS — Admin Frontend",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="es">
      <body>{children}</body>
    </html>
  );
}
