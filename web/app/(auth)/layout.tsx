import Link from "next/link";
import { Boxes } from "lucide-react";

export default function AuthLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-8 bg-muted/30 px-4 py-12">
      <Link href="/" className="flex items-center gap-2.5">
        <span className="flex h-9 w-9 items-center justify-center rounded-md bg-primary text-primary-foreground">
          <Boxes className="h-5 w-5" />
        </span>
        <span className="text-base font-semibold tracking-tight">Monorepo</span>
      </Link>

      <div className="w-full max-w-md">{children}</div>

      <p className="text-xs text-muted-foreground">
        Multi-tenant workspace · JWT sessions
      </p>
    </div>
  );
}
