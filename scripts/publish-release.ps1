<#
.SYNOPSIS
Puts the built release APK on GitHub as a Release, where the app's Settings > App updates finds it.

.DESCRIPTION
Run it after the release is built (gradlew assembleRelease), committed, tagged v<versionName> and pushed
(git push --follow-tags). It reads versionName from app/build.gradle.kts, checks that the APK in
app/build/outputs/apk/release is that version and is the real app (not a -PappIdSuffix test copy), creates the
Release for tag v<versionName>, and attaches the APK as connect-us-<versionName>.apk.

The notes are the version's section of CHANGELOG.md ("## [1.1.0] - ..."), and the app shows them under
"What's new", so write that section for the people using the app.

It signs in with the GitHub credential git already uses for pushing. Running it again for the same version
replaces the APK on the existing Release.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1
#>
param(
    # Release notes; defaults to the version's section of CHANGELOG.md.
    [string]$Notes
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
# Talk to git in UTF-8 without a byte-order mark: git credential rejects input that starts with a BOM
# ("refusing to work with credential missing protocol field").
$utf8 = New-Object System.Text.UTF8Encoding $false
[Console]::OutputEncoding = $utf8
[Console]::InputEncoding = $utf8
$OutputEncoding = $utf8

$repo = 'umang988/connect-us'
$appId = 'com.connectus.app'
$root = Split-Path -Parent $PSScriptRoot

$gradle = Get-Content (Join-Path $root 'app/build.gradle.kts') -Raw
$version = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$build = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
if (-not $version) { throw 'No versionName in app/build.gradle.kts.' }
$tag = "v$version"

$outputs = Join-Path $root 'app/build/outputs/apk/release'
$apk = Join-Path $outputs 'app-release.apk'
if (-not (Test-Path $apk)) { throw "No APK at $apk. Run gradlew assembleRelease first." }
$metadata = Get-Content (Join-Path $outputs 'output-metadata.json') -Raw | ConvertFrom-Json
$built = $metadata.elements[0]
if ($metadata.applicationId -ne $appId) {
    throw "The APK is the test copy $($metadata.applicationId), not $appId. Run gradlew assembleRelease without -PappIdSuffix."
}
if ($built.versionName -ne $version -or "$($built.versionCode)" -ne $build) {
    throw "The APK is $($built.versionName) (build $($built.versionCode)), not $version (build $build). Run gradlew assembleRelease again."
}

git -C $root ls-remote --exit-code --tags origin "refs/tags/$tag" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "Tag $tag is not on GitHub. Commit, tag it and run git push --follow-tags first." }

if (-not $Notes) {
    $changelog = @(Get-Content (Join-Path $root 'CHANGELOG.md') -Encoding UTF8)
    $heading = '^## \[' + [regex]::Escape($version) + '\]'
    $start = -1
    for ($i = 0; $i -lt $changelog.Count; $i++) {
        if ($changelog[$i] -match $heading) { $start = $i; break }
    }
    if ($start -lt 0) { throw "CHANGELOG.md has no '## [$version]' section. Move the Unreleased items into one first." }
    $section = @()
    for ($i = $start + 1; $i -lt $changelog.Count; $i++) {
        # The next version's heading, or the compare links at the bottom, end the section.
        if ($changelog[$i] -match '^## ' -or $changelog[$i] -match '^\[[^\]]+\]: ') { break }
        $section += $changelog[$i]
    }
    $Notes = ($section -join "`n").Trim()
}

$credential = "protocol=https`nhost=github.com`n`n" | git credential fill
$token = ($credential | Where-Object { $_ -like 'password=*' } | Select-Object -First 1) -replace '^password=', ''
if (-not $token) { throw 'git has no GitHub sign-in to use. Push once from this computer, then try again.' }
$headers = @{
    Authorization = "Bearer $token"
    Accept = 'application/vnd.github+json'
    'User-Agent' = 'connect-us-release'
}
$api = "https://api.github.com/repos/$repo"

try {
    $release = Invoke-RestMethod -Uri "$api/releases/tags/$tag" -Headers $headers
    Write-Output "Release $tag already exists; replacing its APK."
} catch {
    if ($_.Exception.Response.StatusCode.value__ -ne 404) { throw }
    $fields = @{ tag_name = $tag; name = "Connect Us $version"; body = $Notes }
    $json = [Text.Encoding]::UTF8.GetBytes(($fields | ConvertTo-Json))
    $release = Invoke-RestMethod -Method Post -Uri "$api/releases" -Headers $headers -Body $json -ContentType 'application/json; charset=utf-8'
}

$name = "connect-us-$version.apk"
foreach ($old in @($release.assets | Where-Object { $_.name -eq $name })) {
    Invoke-RestMethod -Method Delete -Uri "$api/releases/assets/$($old.id)" -Headers $headers | Out-Null
}
$asset = Invoke-RestMethod -Method Post -Headers $headers -InFile $apk -ContentType 'application/vnd.android.package-archive' `
    -Uri "https://uploads.github.com/repos/$repo/releases/$($release.id)/assets?name=$name"

Write-Output "Published $($release.html_url)"
Write-Output "APK: $($asset.browser_download_url) ($($asset.size) bytes)"
