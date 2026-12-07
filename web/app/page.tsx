import { cookies } from "next/headers";
import Link from "next/link";
import { ArrowRight, ArrowUpRight, Boxes, Server, Sparkles } from "lucide-react";

import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { REFRESH_TOKEN_COOKIE } from "@/lib/auth/cookies";

const services = [
  {
    name: "web",
    stack: "Next.js 14 · TypeScript · Tailwind · shadcn/ui",
    health: "http://localhost:3000/health",
    icon: Boxes,
  },
  {
    name: "api",
    stack: "Spring Boot 3 · Java 21 · Maven",
    health: "http://localhost:8080/health",
    icon: Server,
  },
  {
    name: "ai",
    stack: "FastAPI · Python 3.12",
    health: "http://localhost:8000/health",
    icon: Sparkles,
  },
];

export default function Home() {
  const hasSession = cookies().has(REFRESH_TOKEN_COOKIE);

  return (
    <main className="container flex flex-col gap-12 py-10">
      <nav className="flex items-center justify-between">
        <span className="flex items-center gap-2.5">
          <span className="flex h-8 w-8 items-center justify-center rounded-md bg-primary text-primary-foreground">
            <Boxes className="h-4 w-4" />
          </span>
          <span className="text-sm font-semibold tracking-tight">Monorepo</span>
        </span>
        <div className="flex items-center gap-2">
          {hasSession ? (
            <Button asChild size="sm">
              <Link href="/dashboard">
                Open dashboard
                <ArrowRight className="ml-1.5 h-4 w-4" />
              </Link>
            </Button>
          ) : (
            <>
              <Button asChild variant="ghost" size="sm">
                <Link href="/login">Sign in</Link>
              </Button>
              <Button asChild size="sm">
                <Link href="/register">Create workspace</Link>
              </Button>
            </>
          )}
        </div>
      </nav>

      <header className="flex flex-col gap-3">
        <p className="text-sm font-medium uppercase tracking-widest text-muted-foreground">
          Multi-tenant workspace
        </p>
        <h1 className="text-4xl font-bold tracking-tight sm:text-5xl">
          Web · API · AI
        </h1>
        <p className="max-w-2xl text-muted-foreground">
          A starting point with PostgreSQL 16, Redis 7, MinIO and Mailpit wired
          through Docker Compose. Every service exposes a{" "}
          <code className="rounded bg-muted px-1 py-0.5 text-sm">/health</code>{" "}
          endpoint.
        </p>
      </header>

      <section className="grid gap-6 md:grid-cols-3">
        {services.map((service) => (
          <Card key={service.name}>
            <CardHeader>
              <service.icon className="mb-2 h-6 w-6" />
              <CardTitle>{service.name}</CardTitle>
              <CardDescription>{service.stack}</CardDescription>
            </CardHeader>
            <CardContent>
              <Button asChild variant="outline" className="w-full">
                <a href={service.health} target="_blank" rel="noreferrer">
                  {service.health}
                  <ArrowUpRight className="ml-1 h-4 w-4" />
                </a>
              </Button>
            </CardContent>
          </Card>
        ))}
      </section>

      <footer className="text-sm text-muted-foreground">
        Run <code className="rounded bg-muted px-1 py-0.5">make up</code> to start
        everything, <code className="rounded bg-muted px-1 py-0.5">make logs</code>{" "}
        to follow output and <code className="rounded bg-muted px-1 py-0.5">make down</code>{" "}
        to stop.
      </footer>
    </main>
  );
}
