# HTTP request logs and authentication failures

Use the server-generated `X-Request-ID` to correlate a response, its completion log, and any object audit record. Filter for `auth_failure=true` to count 401 responses. Paths identify only approved resource groups. Do not enable HTTP wire or authentication trace logging in production.

No IP throttle is enabled. Compose publishes the application port directly by default; Docker Desktop can present unrelated clients as one peer. A peer ban can lock out valid users, and clients can forge `Forwarded` and `X-Forwarded-For` on a direct connection.

Before enabling limits, restrict backend access to a trusted ingress, overwrite incoming forwarding headers there, and verify source attribution from two external networks and a spoofed-header test. Prefer short, bounded limits on repeated authentication failures at that ingress. Verify valid requests behind the same NAT still succeed, then monitor 401 and 429 counts separately.
