# Third-party notices
- Three.js r160.1, MIT. Bundled JS runtime contains original copyright and license. The model and animation are project-authored.
- github.com/jchv/go-webview2, exact version pinned in go.mod, MIT; vendored local navigation-hardening modifications preserved. Microsoft WebView2Loader binaries are bundled in the source archive for offline builds and covered by upstream BSD-3-Clause license in licenses/WebView2Loader-BSD.txt; WebView2 Runtime is a separate system dependency.
- github.com/jchv/go-winloader, pinned in go.mod, ISC.
- golang.org/x/sys, pinned in go.mod, BSD-3-Clause.
- Optional faster-whisper 1.2.1 and downloaded base model are not redistributed; review their upstream licenses and all transitive requirements at install time.
See licenses/ and vendor/ for original text. Project-authored artwork and SFX retain original ownership (no new license assigned).

QR Code for JavaScript (Kazuhiko Arase, MIT), bundled from qrcode-terminal; notices in licenses/qrcode-arase-MIT.txt and licenses/qrcode-terminal-Apache.txt.

## Microsoft.Web.WebView2 1.0.992.28

Only the three unmodified WebView2Loader.dll files are included from the [official SDK](https://api.nuget.org/v3-flatcontainer/microsoft.web.webview2/1.0.992.28/microsoft.web.webview2.1.0.992.28.nupkg). Copyright Microsoft Corporation. See the original BSD-3-Clause license in licenses/WebView2Loader-BSD.txt. The full SDK and runtime are not bundled.

- x64 SHA-256: c4674acf95f0800793a4a6d61132adf5dfa694c218e482d86093494c4e84100a
- x86 SHA-256: 758f4003d91b3b81951d95de28e0e03f96e23922a73d7fe0abf6f607e2a89f2b
- arm64 SHA-256: 255cad81b768fb29e68d7b1605ec64e4daeed8ad0f8e8a4547e1304e8aec505d

Real-world CC0 Foley and keyboard recordings: see ui-sfx/CC0-NOTICES.md and source manifest.
