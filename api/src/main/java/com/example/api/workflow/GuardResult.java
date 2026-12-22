package com.example.api.workflow;

/** Outcome of one workflow guard. A denied result carries the reason. */
public record GuardResult(boolean allowed, String reason) {

    public static GuardResult allow() {
        return new GuardResult(true, null);
    }

    public static GuardResult deny(String reason) {
        return new GuardResult(false, reason);
    }
}
