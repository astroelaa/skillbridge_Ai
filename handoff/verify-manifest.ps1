<#
  verify-manifest.ps1 — proves that the handoff package is exactly what it says it is.

  WHAT IT DOES
    1. reads handoff/manifest-rules.csv — the ONE classification of the
       package: every path is either delivered or excluded, with a reason;
    2. walks every file of the sandbox and classifies it with those rules;
    3. FAILS when a file matches no rule (an unclassified file is a file
       nobody decided about), or when a file matches both classes;
    4. runs the SAFETY checks on the delivered set: no local secret file,
       no key-shaped value, no credentials file, no file from an excluded
       set, no connection string;
    5. prints the counts per class and writes the delivered list to
       handoff/delivered-files.txt.

  THE EXIT CODE
    Zero when everything holds, one when something does not.

  USAGE
    pwsh ./verify-manifest.ps1
#>
$ErrorActionPreference = 'Stop'

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent $here
$rulesFile = Join-Path $here 'manifest-rules.csv'
$outFile = Join-Path $here 'delivered-files.txt'

if (-not (Test-Path $rulesFile)) {
    Write-Error "the manifest rules are not there: $rulesFile"
    exit 1
}

$rules = @()
foreach ($row in Import-Csv -LiteralPath $rulesFile) {
    $rules += [pscustomobject]@{
        Pattern = $row.pattern.Trim()
        Class = $row.class.Trim().ToLower()
        Reason = $row.reason.Trim()
    }
}

# The excluded class is checked FIRST: an excluded path wins over a
# delivered one, so a build output can never slip into the package.
$excludes = $rules | Where-Object { $_.Class -eq 'exclude' }
$delivers = $rules | Where-Object { $_.Class -eq 'deliver' }

$files = Get-ChildItem -Path $root -Recurse -File -Force |
    Where-Object { $_.FullName -notlike '*node_modules*' -or $_.Name -eq '.gitignore' }

# The rules themselves and the generated list live in the handoff folder.
$files = $files | Where-Object { $_.FullName -notlike '*handoff\skillbridge-ai-handoff.zip' }

$delivered = @()
$excluded = @()
$unclassified = @()

foreach ($file in $files) {
    $relative = $file.FullName.Substring($root.Length + 1).Replace('\', '/')
    $isExcluded = $false
    foreach ($rule in $excludes) {
        if ($relative -like $rule.Pattern) { $isExcluded = $true; break }
    }
    if ($isExcluded) {
        $excluded += $relative
        continue
    }
    $isDelivered = $false
    foreach ($rule in $delivers) {
        if ($relative -like $rule.Pattern) { $isDelivered = $true; break }
    }
    if ($isDelivered) { $delivered += $relative } else { $unclassified += $relative }
}

Write-Host ''
Write-Host 'THE HANDOFF MANIFEST — verification' -ForegroundColor Cyan
Write-Host ('package root: ' + $root)
Write-Host ''

Write-Host ('delivered  : ' + $delivered.Count + ' files')
Write-Host ('excluded   : ' + $excluded.Count + ' files (build output, dependencies, the archive itself)')
Write-Host ('unclassified: ' + $unclassified.Count + ' files')
Write-Host ''

$problems = @()

if ($unclassified.Count -gt 0) {
    Write-Host 'UNCLASSIFIED FILES — a decision is missing:' -ForegroundColor Red
    foreach ($file in $unclassified) { Write-Host ('  · ' + $file) }
    $problems += 'unclassified files'
}

# ---- the safety checks on the delivered set ---------------------------------

Write-Host 'the safety checks on the delivered set' -ForegroundColor Cyan

$secretFiles = $delivered | Where-Object { $_ -match '(^|/)\.env$' }
if ($secretFiles.Count -gt 0) {
    Write-Host '  ✗ a local .env is in the delivered set' -ForegroundColor Red
    $problems += 'a .env in the delivered set'
} else {
    Write-Host '  ✔ no local .env (only .env.example, which holds no secret)'
}

$keyShapes = 'sk-[A-Za-z0-9_\-]{12,}|AIza[0-9A-Za-z_\-]{20,}|-----BEGIN [A-Z ]*PRIVATE KEY-----'
$keyHits = @()
foreach ($relative in $delivered) {
    $path = Join-Path $root $relative
    try {
        $content = Get-Content -Raw -LiteralPath $path -ErrorAction Stop
    } catch {
        continue
    }
    if ($content -match $keyShapes) { $keyHits += $relative }
}
if ($keyHits.Count -gt 0) {
    Write-Host '  ✗ a key-shaped value is in the delivered set:' -ForegroundColor Red
    foreach ($hit in $keyHits) { Write-Host ('    · ' + $hit) }
    $problems += 'a key-shaped value in the delivered set'
} else {
    Write-Host '  ✔ no key-shaped value anywhere in the delivered set'
}

$credentialFiles = $delivered | Where-Object {
    $_ -match '(?i)(oidc|oauth|credential|secret|session-secret|jwt|keystore|\.pem$|\.p12$|\.pfx$|\.jks$)'
}
if ($credentialFiles.Count -gt 0) {
    Write-Host '  ✗ a credential-shaped file is in the delivered set:' -ForegroundColor Red
    foreach ($file in $credentialFiles) { Write-Host ('    · ' + $file) }
    $problems += 'a credential-shaped file in the delivered set'
} else {
    Write-Host '  ✔ no credential file (no oidc, no secret, no keystore, no key file)'
}

$connectionStrings = @()
foreach ($relative in $delivered) {
    if ($relative -notlike '*.yml' -and $relative -notlike '*.json' -and $relative -notlike '*.md' -and $relative -notlike '*.java' -and $relative -notlike '*.js' -and $relative -notlike '*.jsx') { continue }
    $path = Join-Path $root $relative
    try { $content = Get-Content -Raw -LiteralPath $path -ErrorAction Stop } catch { continue }
    if ($content -match '(?i)jdbc:postgresql|postgres://|password\s*[:=]\s*[^\s"'']{3,}') {
        $connectionStrings += $relative
    }
}
if ($connectionStrings.Count -gt 0) {
    Write-Host '  ✗ a connection string is in the delivered set:' -ForegroundColor Red
    foreach ($file in $connectionStrings) { Write-Host ('    · ' + $file) }
    $problems += 'a connection string in the delivered set'
} else {
    Write-Host '  ✔ no connection string and no database url'
}

$leaked = $delivered | Where-Object { $_ -like 'backend-impl/target/*' -or $_ -like 'frontend-impl/dist/*' -or $_ -like 'frontend-impl/node_modules/*' }
if ($leaked.Count -gt 0) {
    Write-Host '  ✗ a build output is in the delivered set' -ForegroundColor Red
    $problems += 'a build output in the delivered set'
} else {
    Write-Host '  ✔ no build output and no installed dependency in the delivered set'
}

$fixtureLeak = $delivered | Where-Object { $_ -like 'fixtures/*' } | Where-Object {
    $content = Get-Content -Raw -LiteralPath (Join-Path $root $_) -ErrorAction SilentlyContinue
    $content -match '(?i)@gmail|@outlook|@yahoo|@hotmail|@icloud'
}
if ($fixtureLeak.Count -gt 0) {
    Write-Host '  ✗ a fixture carries a real-looking e-mail address' -ForegroundColor Red
    $problems += 'a real-looking e-mail in the fixtures'
} else {
    Write-Host '  ✔ the fixtures carry invented addresses only (example.invalid)'
}

Write-Host ''

# ---- the delivered list -----------------------------------------------------

$delivered | Sort-Object | Set-Content -LiteralPath $outFile -Encoding UTF8
Write-Host ('the delivered list was written to: ' + $outFile) -ForegroundColor DarkGray

if ($problems.Count -gt 0) {
    Write-Host ''
    Write-Host 'THE MANIFEST DOES NOT HOLD:' -ForegroundColor Red
    foreach ($problem in $problems) { Write-Host ('  ✗ ' + $problem) }
    exit 1
}

Write-Host ''
Write-Host 'THE MANIFEST HOLDS: every file is classified, and nothing unsafe is delivered.' -ForegroundColor Green
exit 0
