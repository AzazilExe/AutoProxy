# AutoProxy

**AutoProxy** is an ultra-lightweight, zero-dependency Android application that automatically discovers free elite HTTPS-capable HTTP proxies, tests them all in parallel, and routes device HTTP/HTTPS traffic through the fastest responding proxy using Android's `VpnService` and a single-threaded Java NIO TCP relay.

It is engineered for minimal size and maximum runtime efficiency: zero external libraries, zero custom `res/` assets, automatic Light/Dark system theme support, and one-tap activation from either the app screen or the Android Quick Settings panel.

## Features

- **Automatic Proxy Discovery**: Fetches a fresh list of elite, SSL-capable HTTP proxies from the ProxyScrape v4 API upon activation.
- **Full-Parallel Speed Race**: Tests every fetched proxy concurrently against the target HTTPS check URL, immediately activates the fastest responding proxy, and cancels all remaining probes at once.
- **Single-Threaded NIO TCP Relay**: Forwards all local loopback (`127.0.0.1`) connections to the active upstream proxy on a single non-blocking `Selector` thread with TCP backpressure, half-close handling, and automatic cleanup of idle or stalled connections.
- **Quick Settings Tile**: Includes a native Android Quick Settings tile (`AutoProxy`) for toggling the proxy directly from the notification shade.
- **Minimalist Interface**: Provides a single centered toggle switch that automatically follows the system Light/Dark theme (`Theme.DeviceDefault.DayNight`).

## How It Works

1. **Activation**: Toggle the switch inside the app (`A.java`) or tap the **AutoProxy** Quick Settings tile (`T.java`). On first use, Android prompts for VPN permission.
2. **Proxy List Fetch**: The VPN service (`V.java`) starts in the foreground and downloads a deduplicated list of `host:port` elite SSL HTTP proxies from ProxyScrape v4.
3. **Full-Parallel Reachability Test**: Every proxy in the list is probed concurrently via HTTPS `HEAD` requests against `https://www.pornhub.com/`. The first proxy to respond with a valid status wins immediately, and all other in-flight connections are disconnected.
4. **VPN & Local Relay**: AutoProxy opens a non-blocking local `ServerSocketChannel` on `127.0.0.1` (ephemeral port), establishes a `VpnService` interface (`10.0.0.2/32`, route `0.0.0.0/0`, excluding `com.autoproxy` itself), and attaches the local relay via `VpnService.Builder.setHttpProxy()`.
5. **Clean Shutdown**: Toggling off (or failing to find a working proxy) immediately aborts active probes, closes the NIO relay and VPN interface, removes the foreground notification, and resets the UI and Quick Settings tile.

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `INTERNET` | Fetch the proxy list, test proxy reachability, and relay traffic to the selected upstream proxy. |
| `FOREGROUND_SERVICE` | Keep the VPN and local TCP relay running reliably in the background. |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Required on Android 14+ for `specialUse` VPN foreground services. |
| `BIND_VPN_SERVICE` | Restricts binding of the VPN service (`V`) to the Android system. |
| `BIND_QUICK_SETTINGS_TILE` | Restricts binding of the Quick Settings tile (`T`) to the Android system. |

## Requirements & Limitations

- **Android 10+ (API 29+)**: Required for `VpnService.Builder.setHttpProxy()` and system `Theme.DeviceDefault.DayNight`.
- **HTTP/HTTPS Proxy Scope**: Routes traffic through Android's VPN HTTP proxy mechanism rather than a full packet-level TUN/IP stack; apps that ignore system HTTP proxy settings or use non-HTTP/UDP protocols are not tunneled.
- **Public Proxy Variability**: Speed, availability, and privacy depend on the third-party public proxy selected during each session.
