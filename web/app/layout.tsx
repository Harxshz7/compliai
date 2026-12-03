import type { Metadata } from "next";

import "./globals.css";

export const metadata: Metadata = {
  title: "Monorepo Web",
  description: "Next.js 14 + TypeScript + Tailwind + shadcn/ui",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-background font-sans antialiased">
        {children}
      </body>
    </html>
  );
}
