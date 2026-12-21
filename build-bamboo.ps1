[CmdletBinding()]
param(
    [ValidateSet('Auto','Preview','Connected')]
    [string] $Mode = 'Auto',
    [ValidateSet('Both','Windows','Android')]
    [string] $Target = 'Both',
    [switch] $Test,
    [switch] $Release
)

$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath $PSScriptRoot
$previousJava = $env:JAVA_HOME
$previousSdk = $env:ANDROID_HOME
$previousCache = $env:GRADLE_USER_HOME
try {
    $tools = Join-Path $env:LOCALAPPDATA 'BambooDisk-Toolchain'
    $gradle = Join-Path $PSScriptRoot 'gradlew.bat'
    if (Test-Path -LiteralPath "$tools/gradle-9.7.0/bin/gradle.bat") {
        $gradle = "$tools/gradle-9.7.0/bin/gradle.bat"
        $env:GRADLE_USER_HOME = "$tools/gradlehome"
        if (Test-Path -LiteralPath "$tools/jdk21.0.13_1/bin/java.exe") {
            $env:JAVA_HOME = "$tools/jdk21.0.13_1"
        }
        if (Test-Path -LiteralPath "$tools/sdk/platforms") { $env:ANDROID_HOME = "$tools/sdk" }
    }
    $tasks = @()
    if ($Test) { $tasks += @(':shared:desktopTest', ':ui:desktopTest') }
    if ($Target -ne 'Windows') {
        if ($Test) { $tasks += ':android:testDebugUnitTest' }
        if ($Release) {
            foreach ($key in 'KEYSTORE_FILE','KEYSTORE_PASSWORD','KEY_ALIAS','KEY_PASSWORD') {
                if (![Environment]::GetEnvironmentVariable($key)) { throw "Missing $key for signed Android release." }
            }
            $tasks += ':android:assembleRelease'
        } else {
            $tasks += ':android:assembleDebug'
        }
    }
    if ($Target -ne 'Android') {
        if ($Test) { $tasks += ':desktop:test' }
        $tasks += ':desktop:packageMsi'
        if ($Release) { $tasks += ':desktop:packageExe' }
    }
    $options = @('--console=plain','--no-configuration-cache','--max-workers=5',
        '-Dorg.gradle.jvmargs=-Xmx4000m -Dfile.encoding=UTF-8',
        '-PsplitAbis=false', "-PbambooMode=$($Mode.ToLowerInvariant())")
    & $gradle @tasks @options
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
    $identity = Join-Path $PSScriptRoot 'build/generated/bambooIdentity/BambooIdentity.kt'
    $preview = Select-String -Quiet -LiteralPath $identity -Pattern 'isBambooPreview: Boolean = true'
    $flavor = if ($preview) { 'Preview' } else { 'Connected' }
    $out = Join-Path $PSScriptRoot "build/bambooedisk/$flavor"
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    $outputs = @()
    $catalog = Get-Content -LiteralPath 'gradle/libs.versions.toml' -Raw
    if ($catalog -notmatch '(?m)^appVersion = "([0-9.]+)"') { throw 'Missing appVersion' }
    $version = $Matches[1]
    if ($Target -ne 'Windows') {
        $type = if ($Release) { 'release' } else { 'debug' }
        $suffix = if ($Release) { '-release' } else { '' }
        $apk = Get-Item -LiteralPath "android/build/outputs/apk/$type/bambooedisk-$version-universal-$type.apk"
        $outputs += Copy-Item -LiteralPath $apk.FullName -Destination "$out/bambooedisk-$flavor-Android$suffix.apk" -PassThru
    }
    if ($Target -ne 'Android') {
        $msi = Get-Item -LiteralPath "desktop/build/compose/binaries/main/msi/bambooedisk-$version.msi"
        $outputs += Copy-Item -LiteralPath $msi.FullName -Destination "$out/bambooedisk-$flavor-Windows-x64.msi" -PassThru
        if ($Release) {
            $exe = Get-Item -LiteralPath "desktop/build/compose/binaries/main/exe/bambooedisk-$version.exe"
            # jpackage marks the EXE read-only. Replace the previous generated copy on rebuild.
            $outputs += Copy-Item -LiteralPath $exe.FullName -Destination "$out/bambooedisk-$flavor-Windows-x64.exe" -Force -PassThru
        }
    }
    foreach ($item in $outputs) {
        $sum = (Get-FileHash -LiteralPath $item.FullName -Algorithm SHA256).Hash
        Set-Content -LiteralPath "$($item.FullName).sha256" -Value "$sum  $($item.Name)" -Encoding ascii
        Write-Output $item.FullName
    }
}
finally {
    $env:JAVA_HOME = $previousJava
    $env:ANDROID_HOME = $previousSdk
    $env:GRADLE_USER_HOME = $previousCache
    Pop-Location
}
