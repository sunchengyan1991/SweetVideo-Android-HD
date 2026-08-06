# Embedded OpenList build provenance

`app/libs/openlistlib.aar` is an ARM64-only Android binding built locally from the
official OpenList and OpenList Mobile sources. No downloaded third-party AAR is used.

Sources:

- OpenList `v4.2.4` / `84ecda35aae2bd0020474086e6ddfd3aa2340679`
- OpenList Mobile `v4.2.4.26072715` / `9752023adbe085c17a9500b6e4a6783e808a34d5`
- OpenList Frontend `v4.2.4`
- Go `1.26.5`
- Android NDK `25.2.9519653` (r25c)
- `golang.org/x/mobile` `v0.0.0-20260803200217-62cee1672c8e`
- Build metadata: `v4.2.4-sweetvideo`, built at `2026-08-06 10:30:00 +0800`

The `openlistlib` directory contains the Go mobile binding source from OpenList Mobile.
Its `settings.go` deliberately imports only `AliyundriveOpen` instead of the upstream
`cmd` package, preventing every unrelated cloud driver from being linked into the app.
The minimal `public/dist` is also intentional because SweetVideo never exposes or uses
OpenList's browser UI; all access is through the loopback-only API and WebDAV endpoints.
The `build/go.mod` and `build/go.sum` files are the exact module files used after the
official mobile build initialization scripts applied their dependency updates and the
Android compatibility replacement for `github.com/djherbis/times`.

Rebuild outline:

1. Check out the two commits above.
2. Run OpenList Mobile's `openlist-lib/scripts/init_openlist.sh` and `init_web.sh`.
3. Replace the generated module's `go.mod` and `go.sum` with the files in `build/`, and
   replace its `openlistlib/` and `public/dist/` directories with the ones provided here.
4. Install the pinned `golang.org/x/mobile` toolchain, set `ANDROID_NDK_HOME` to r25c,
   then run `openlist-lib/scripts/gobind.sh debug`.
5. Copy the generated `openlistlib.aar` into `app/libs/` and verify its SHA-256 against
   `THIRD_PARTY_NOTICES.md`.

The build is ARM64-only to keep the install package practical for current Android phones
and tablets. Other CPU architectures require rebuilding the binding without the `debug`
argument and adjusting SweetVideo's ABI filter.
