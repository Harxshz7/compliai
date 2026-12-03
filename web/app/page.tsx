import { ArrowUpRight, Boxes, Server, Sparkles } from "lucide-react";

import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";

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
  return (
    <main className="container flex flex-col gap-10 py-16">
      <header className="flex flex-col gap-3">
        <p className="text-sm font-medium uppercase tracking-widest text-muted-foreground">
          Monorepo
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
