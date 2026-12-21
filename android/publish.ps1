# Publishes a new build of Phoenix Vinyl:
#   1. raises the build number (version.properties)
#   2. builds the release APK
#   3. copies the source (without local.properties or build output) into the
#      phoenix-vinyl-site repo's android/ folder, commits and pushes it
#   4. makes a GitHub release vN with the APK, which the phones pick up on their own
#
# Usage:  .\publish.ps1 "What changed"
param([string]$Notes = "")
$ErrorActionPreference = "Continue"  # git and gradle write notes to stderr; failures are checked by exit code

$root = $PSScriptRoot
$site = Join-Path (Split-Path $root) "phoenix-vinyl-site"
$git = "C:\Program Files\Git\cmd\git.exe"
$gh = "C:\Program Files\GitHub CLI\gh.exe"
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jbr-21.0.11"
$gradle = (Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.9-bin" -Recurse -Filter gradle.bat | Select-Object -First 1).FullName

& $gh auth status *> $null
if ($LASTEXITCODE -ne 0) { throw "Sign in to GitHub first: gh auth login" }

# 1. next build number
$vp = Join-Path $root "version.properties"
$old = [int]((Get-Content $vp | Where-Object { $_ -match '^versionCode=' }) -replace '^versionCode=', '')
$code = $old + 1
Set-Content $vp "versionCode=$code" -Encoding ascii
Write-Host "Build $code"

# 2. build
Push-Location $root
try {
    & $gradle assembleRelease -q --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Build failed" }
} catch {
    Set-Content $vp "versionCode=$old" -Encoding ascii
    throw
} finally { Pop-Location }
$apk = Join-Path $env:TEMP "phoenix-vinyl-$code.apk"
Copy-Item (Join-Path $root "app\build\outputs\apk\release\app-release.apk") $apk -Force

# 3. source into the public repo
$dest = Join-Path $site "android"
robocopy $root $dest /MIR /XD build .gradle .kotlin .idea /XF local.properties publish.log *.apk /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "Copying the source failed" }
Copy-Item (Join-Path $root "FEATURES.md") (Join-Path $site "FEATURES.md") -Force
& $git -C $site -c core.safecrlf=false add -A 2>$null
& $git -C $site -c user.name=MishaalKallun -c user.email=MishaalKallun@users.noreply.github.com commit -q -m "Build $code" -m ($(if ($Notes) { $Notes } else { "New build" })) -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
& $git -C $site push -q origin main
if ($LASTEXITCODE -ne 0) { throw "Push failed" }

# 4. the release the phones update from
$title = "Phoenix Vinyl build $code"
$body = if ($Notes) { $Notes } else { "Build $code" }
& $gh release create "v$code" $apk --repo MishaalKallun/Phoenix-vinyl --title $title --notes $body --target main
if ($LASTEXITCODE -ne 0) { throw "Release failed" }
Remove-Item $apk
Write-Host "Published build $code"
