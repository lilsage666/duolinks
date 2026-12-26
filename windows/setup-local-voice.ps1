$ErrorActionPreference='Stop'
# Network used only to install model and Python dependencies; actual recognition stays offline.
$root=Join-Path $env:USERPROFILE 'Documents\DeskLink-V2-ASR'
New-Item -ItemType Directory -Force $root | Out-Null
$py=Join-Path $env:LOCALAPPDATA 'Programs\Python\Python312\python.exe'
if(!(Test-Path $py)){$py=(Get-Command python -ErrorAction Stop).Source}
& $py -c "import faster_whisper" 
if($LASTEXITCODE -ne 0){& $py -m pip install 'faster-whisper==1.2.1';if($LASTEXITCODE -ne 0){throw 'Python package installation failed'}}
& $py -c "from faster_whisper.utils import download_model; import sys; print(download_model('base',output_dir=sys.argv[1]))" (Join-Path $root 'model')
if($LASTEXITCODE -ne 0){throw 'Model installation failed'}
Write-Host "Local voice model configured: $root\model"
