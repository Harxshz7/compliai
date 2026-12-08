import Link from "next/link";
import { KeyRound } from "lucide-react";

import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";

export default function ForgotPasswordPage() {
  return (
    <Card>
      <CardHeader>
        <span className="mb-2 flex h-10 w-10 items-center justify-center rounded-md bg-accent text-accent-foreground">
          <KeyRound className="h-5 w-5" />
        </span>
        <CardTitle className="text-xl">Forgot your password?</CardTitle>
        <CardDescription>
          Password resets are handled by your workspace administrator.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-3 text-sm text-muted-foreground">
        <p>
          The API has no self-service reset flow yet, so reset emails cannot be
          sent. Ask an administrator of your workspace to set a new password for
          the account, then sign in with it.
        </p>
        <p>
          Not sure who that is? Use the email address you registered with and
          ask whoever administers the workspace to reset it.
        </p>
      </CardContent>

      <CardFooter>
        <Button asChild variant="outline" className="w-full">
          <Link href="/login">Back to sign in</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}
