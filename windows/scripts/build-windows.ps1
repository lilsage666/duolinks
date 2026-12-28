param([switch]$Test)
$ErrorActionPreference='Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
$checks=@{x64='c4674acf95f0800793a4a6d61132adf5dfa694c218e482d86093494c4e84100a';x86='758f4003d91b3b81951d95de28e0e03f96e23922a73d7fe0abf6f607e2a89f2b';arm64='255cad81b768fb29e68d7b1605ec64e4daeed8ad0f8e8a4547e1304e8aec505d'}
foreach($arch in $checks.Keys){$file="vendor/github.com/jchv/go-webview2/webviewloader/sdk/$arch/WebView2Loader.dll";if(!(Test-Path -LiteralPath $file) -or (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $checks[$arch]){throw "Incorrect SDK loader: $arch. Re-extract the complete source."}}
if($Test){go test -mod=vendor ./...;if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}}
$env:CGO_ENABLED='0';$env:GOOS='windows';$env:GOARCH='amd64'
New-Item -ItemType Directory -Force 'dist'|Out-Null
go build -mod=vendor -buildvcs=false -trimpath -ldflags="-s -w -H=windowsgui" -o 'dist/duolinks-Windows-v0.91.6.exe' .
if($LASTEXITCODE -ne 0){exit $LASTEXITCODE}
foreach($file in @('duolinks.ico','voice_worker.py','setup-local-voice.ps1','README.md','SKINS.md','SETTINGS.md','MULTIDEVICE.md','THIRD_PARTY_NOTICES.md','THREE-LICENSE.txt','licenses')){Copy-Item $file dist -Recurse -Force}

New-Item -ItemType Directory -Force 'dist/ui-sfx'|Out-Null
Copy-Item 'ui-sfx/CC0-NOTICES.md','ui-sfx/FOLEY-*.json' 'dist/ui-sfx' -Force
