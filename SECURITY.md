# Security policy

Please report vulnerabilities privately through GitHub:
**Security → Report a vulnerability** on this repository. Do not open a public issue.

Include what you found, how to reproduce it and the commit or release affected. You will get an
answer within 7 days.

## Scope

- The Android app (`app/` and future modules).
- The device scripts and Magisk module in `device/`. They run as root on a dedicated device; a bug that
  lets a non-root app or a network peer reach them is in scope.

Secrets (API keys, OAuth tokens) are never part of this repository or of the APK. If you find one,
report it the same way.
