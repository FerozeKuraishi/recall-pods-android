<#
.SYNOPSIS
  Build, install and launch Recall Pods on a local emulator or a connected phone.

.DESCRIPTION
  One command for the local developer loop on Windows:
    1. finds the JDK 17 and Android SDK (local.properties -> E:\android-sdk by default)
    2. optionally installs the emulator + an x86_64 system image and creates an AVD (-SetupEmulator)
    3. runs the unit tests and builds the debug APK
    4. uses a connected device, or boots the AVD and waits for it
    5. installs, grants notifications, optionally sideloads the on-device model, launches the app
    6. optionally tails the app's logcat (-Logcat)

.EXAMPLE
  ./scripts/run-local.ps1 -SetupEmulator            # first time: download emulator + image, create AVD
  ./scripts/run-local.ps1                           # build, boot AVD (or use phone), install, launch
  ./scripts/run-local.ps1 -ModelPath D:\models\gemma-4-E2B-it.litertlm -Logcat
  ./scripts/run-local.ps1 -SetupEmulator -PageSize16k   # 16 KB page-size image for the Play check
  ./scripts/run-local.ps1 -Serial R5CX123ABC        # pick one of several attached devices
#>
[CmdletBinding()]
param(
    [switch]$SetupEmulator,
    [switch]$PageSize16k,
    [string]$Avd,
    [int]$ApiLevel = 36,
    [int]$RamMb = 8192,
    [string]$Serial,
    [string]$ModelPath,
    [ValidateSet('', 'auto', 'cpu', 'gpu', 'npu')]
    [string]$Backend = '',
    [int]$ReversePort = 0,
    [switch]$Ollama,
    [switch]$SkipTests,
    [switch]$ColdBoot,
    [switch]$Logcat
)

$ErrorActionPreference = 'Stop'
if ($Ollama -and $ReversePort -eq 0) { $ReversePort = 11434 }
$Root = Split-Path -Parent $PSScriptRoot
$Package = 'app.recall.pods.debug'
$Activity = 'app.recall.pods.MainActivity'
$ModelName = if ($ModelPath) { Split-Path -Leaf $ModelPath } else { 'gemma-4-E2B-it.litertlm' }

function Step($msg) { Write-Host "`n==> $msg" -ForegroundColor Cyan }
function Fail($msg) { Write-Host "ERROR: $msg" -ForegroundColor Red; exit 1 }

# ---- toolchain --------------------------------------------------------------------------------

$sdk = $env:ANDROID_HOME
$localProps = Join-Path $Root 'local.properties'
if (-not $sdk -and (Test-Path $localProps)) {
    $line = Get-Content $localProps | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
    if ($line) { $sdk = ($line -replace '^sdk\.dir=', '') -replace '\\:', ':' -replace '\\\\', '\' }
}
if (-not $sdk) { $sdk = 'E:\android-sdk' }
if (-not (Test-Path $sdk)) { Fail "Android SDK not found at '$sdk'. Set ANDROID_HOME or sdk.dir in local.properties." }
$env:ANDROID_HOME = $sdk

if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
    $jdk = Get-ChildItem (Join-Path $sdk 'jdk') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like 'jdk-17*' } | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $jdk) { Fail "JDK 17 not found. Set JAVA_HOME or unpack a JDK 17 under $sdk\jdk." }
    $env:JAVA_HOME = $jdk.FullName
}

$adb         = Join-Path $sdk 'platform-tools\adb.exe'
$emulator    = Join-Path $sdk 'emulator\emulator.exe'
$sdkmanager  = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'
$avdmanager  = Join-Path $sdk 'cmdline-tools\latest\bin\avdmanager.bat'
if (-not (Test-Path $adb)) { Fail "adb not found at $adb (install 'platform-tools')." }

$variant = if ($PageSize16k) { 'google_apis_ps16k' } else { 'google_apis' }
$image = "system-images;android-$ApiLevel;$variant;x86_64"
if (-not $Avd) { $Avd = if ($PageSize16k) { "RecallPods_API${ApiLevel}_16k" } else { "RecallPods_API$ApiLevel" } }

Write-Host "SDK:  $sdk"
Write-Host "JDK:  $env:JAVA_HOME"
Write-Host "AVD:  $Avd ($image)"

# ---- optional emulator setup ------------------------------------------------------------------

if ($SetupEmulator) {
    Step "Installing emulator and $image (one-time, ~2 GB)"
    $yes = @('y') * 30
    $yes | & $sdkmanager --sdk_root=$sdk --licenses | Out-Null
    & $sdkmanager --sdk_root=$sdk --install 'emulator' 'platform-tools' $image
    if ($LASTEXITCODE -ne 0) { Fail 'sdkmanager failed.' }

    $existing = & $emulator -list-avds 2>$null
    if ($existing -contains $Avd) {
        Write-Host "AVD $Avd already exists; leaving it as is."
    } else {
        Step "Creating AVD $Avd"
        'no' | & $avdmanager create avd --name $Avd --package $image --device 'pixel_8' --force
        if ($LASTEXITCODE -ne 0) { Fail 'avdmanager failed.' }
        $avdHome = if ($env:ANDROID_AVD_HOME) { $env:ANDROID_AVD_HOME } else { Join-Path $env:USERPROFILE '.android\avd' }
        $config = Join-Path $avdHome "$Avd.avd\config.ini"
        # Gemma 4 E2B on CPU needs several GB of guest RAM; model + podcasts need disk.
        $overrides = @{
            'hw.ramSize' = "$RamMb"; 'vm.heapSize' = '576'; 'disk.dataPartition.size' = '16G'
            'hw.keyboard' = 'yes'; 'hw.gpu.enabled' = 'yes'; 'hw.gpu.mode' = 'auto'; 'fastboot.forceColdBoot' = 'no'
        }
        $lines = Get-Content $config | Where-Object { $k = ($_ -split '=', 2)[0].Trim(); -not $overrides.ContainsKey($k) }
        $lines += $overrides.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" }
        Set-Content -Path $config -Value $lines -Encoding ascii
    }
    if (-not (& $emulator -accel-check 2>&1 | Select-String -Quiet 'is installed and usable')) {
        Write-Warning "Emulator acceleration check did not pass. Enable 'Windows Hypervisor Platform' in 'Turn Windows features on or off' and reboot. Output: $(& $emulator -accel-check 2>&1 | Out-String)"
    }
}

# ---- build ------------------------------------------------------------------------------------

Push-Location $Root
try {
    $tasks = @(':app:assembleDebug')
    if (-not $SkipTests) { $tasks = @(':app:testDebugUnitTest') + $tasks }
    Step "Gradle $($tasks -join ' ')"
    & (Join-Path $Root 'gradlew.bat') @tasks --console=plain
    if ($LASTEXITCODE -ne 0) { Fail 'Gradle build failed (see output above).' }
} finally { Pop-Location }
$apk = Join-Path $Root 'app\build\outputs\apk\debug\app-debug.apk'

# ---- device -----------------------------------------------------------------------------------

function Get-Devices { & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\tdevice$' } | ForEach-Object { ($_ -split '\t')[0] } }

& $adb start-server | Out-Null
$devices = @(Get-Devices)
if ($Serial) {
    if ($devices -notcontains $Serial) { Fail "Device $Serial is not attached. Attached: $($devices -join ', ')" }
} elseif ($devices.Count -ge 1) {
    $Serial = $devices[0]
    if ($devices.Count -gt 1) { Write-Warning "Several devices attached; using $Serial. Pass -Serial to choose." }
} else {
    if (-not (Test-Path $emulator)) { Fail 'No device attached and no emulator installed. Run with -SetupEmulator, or connect a phone (USB / Wireless debugging).' }
    if ((& $emulator -list-avds 2>$null) -notcontains $Avd) { Fail "AVD '$Avd' does not exist. Run with -SetupEmulator." }
    Step "Booting emulator $Avd"
    $emuArgs = @('-avd', $Avd, '-netdelay', 'none', '-netspeed', 'full')
    if ($ColdBoot) { $emuArgs += '-no-snapshot-load' }
    Start-Process -FilePath $emulator -ArgumentList $emuArgs -WindowStyle Minimized | Out-Null
    $deadline = (Get-Date).AddMinutes(5)
    do {
        Start-Sleep -Seconds 3
        $Serial = @(Get-Devices | Where-Object { $_ -like 'emulator-*' })[0]
        $booted = $Serial -and ((& $adb -s $Serial shell getprop sys.boot_completed 2>$null) -match '1')
    } until ($booted -or (Get-Date) -gt $deadline)
    if (-not $booted) { Fail 'Emulator did not finish booting within 5 minutes.' }
}
$abi = (& $adb -s $Serial shell getprop ro.product.cpu.abi).Trim()
$pageSize = (& $adb -s $Serial shell getconf PAGE_SIZE 2>$null)
Write-Host "Device: $Serial  abi=$abi  page=$pageSize"
if ($abi -notin @('arm64-v8a', 'x86_64')) { Write-Warning "LiteRT-LM ships only arm64-v8a and x86_64; AI features will not load on $abi." }

# ---- install & launch -------------------------------------------------------------------------

Step 'Installing debug APK'
& $adb -s $Serial install -r -t $apk
if ($LASTEXITCODE -ne 0) { Fail "adb install failed. If the signature changed, run: adb uninstall $Package" }
& $adb -s $Serial shell pm grant $Package android.permission.POST_NOTIFICATIONS 2>$null | Out-Null

if ($Backend) {
    Step "Setting debug.recall.backend=$Backend"
    & $adb -s $Serial shell setprop debug.recall.backend $Backend
}

if ($ReversePort -gt 0) {
    Step "Reversing tcp:$ReversePort -> host localhost:$ReversePort"
    & $adb -s $Serial reverse "tcp:$ReversePort" "tcp:$ReversePort"
    if ($LASTEXITCODE -ne 0) { Fail "adb reverse failed for port $ReversePort." }
    if ($Ollama -or $ReversePort -eq 11434) {
        try {
            $tags = Invoke-RestMethod -Uri 'http://127.0.0.1:11434/api/tags' -TimeoutSec 3
            $names = ($tags.models | ForEach-Object { $_.name }) -join ', '
            Write-Host "Ollama reachable on host (http://127.0.0.1:11434). Models: $names" -ForegroundColor Green
        } catch {
            Write-Warning 'Ollama is not responding on http://127.0.0.1:11434 yet. Start Ollama on your PC, then tap Fetch Ollama models in Ask -> Models & providers.'
        }
    }
}

if ($ModelPath) {
    if (-not (Test-Path $ModelPath)) { Fail "Model file not found: $ModelPath" }
    Step "Sideloading $ModelName ($([math]::Round((Get-Item $ModelPath).Length / 1GB, 2)) GB) - skips the in-app download"
    $tmp = "/data/local/tmp/$ModelName"
    & $adb -s $Serial push $ModelPath $tmp
    if ($LASTEXITCODE -ne 0) { Fail 'adb push failed.' }
    # Debug builds are debuggable, so run-as can write into the app's private files/models/.
    & $adb -s $Serial shell "cat $tmp | run-as $Package sh -c 'mkdir -p files/models && cat > files/models/$ModelName'"
    & $adb -s $Serial shell rm -f $tmp
    $size = & $adb -s $Serial shell run-as $Package stat -c %s "files/models/$ModelName"
    Write-Host "Model in app storage: $size bytes"
}

Step 'Launching'
& $adb -s $Serial shell am force-stop $Package
& $adb -s $Serial shell am start -W -n "$Package/$Activity" | Out-Null

if ($Logcat) {
    Start-Sleep -Seconds 2
    $appPid = (& $adb -s $Serial shell pidof -s $Package).Trim()
    Step "logcat for pid $appPid (Ctrl+C to stop)"
    & $adb -s $Serial logcat -v color --pid=$appPid
} else {
    Write-Host "`nRunning on $Serial. Logs: adb -s $Serial logcat --pid=`$(adb -s $Serial shell pidof -s $Package)"
}
