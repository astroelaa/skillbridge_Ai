<#
  build-handoff.ps1 — packages the handoff for Alaa.

  WHAT IT DOES
    1. runs verify-manifest.ps1 and stops if the manifest does not hold;
    2. packages EXACTLY the delivered files (the rules of manifest-rules.csv),
       under a top folder named skillbridge-ai/;
    3. reads the archive back and proves that it contains what it must and
       nothing that it must not;
    4. prints the size and the count.

  THE ARCHIVE
    skillbridge-ai-handoff.zip — the package to hand over. It holds the
    deliverable, the contracts, the scenarios, the synthetic fixtures, the
    tests, the landing instructions and this handoff folder. It holds no
    build output, no installed dependency, no credential and no member data.

  USAGE
    pwsh ./build-handoff.ps1
#>
$ErrorActionPreference = 'Stop'

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent $here
$archive = Join-Path $here 'skillbridge-ai-handoff.zip'

Write-Host ''
Write-Host 'BUILDING THE HANDOFF PACKAGE' -ForegroundColor Cyan
Write-Host ''

# ---- 1. the manifest must hold before anything is packaged ------------------

Write-Host '· verifying the manifest first'
& (Join-Path $here 'verify-manifest.ps1')
if ($LASTEXITCODE -ne 0) {
    Write-Host ''
    Write-Host 'THE MANIFEST DOES NOT HOLD — nothing was packaged.' -ForegroundColor Red
    exit 1
}

# ---- 2. the delivered set ----------------------------------------------------

$rules = Import-Csv -LiteralPath (Join-Path $here 'manifest-rules.csv')
$excludes = $rules | Where-Object { $_.class.Trim().ToLower() -eq 'exclude' }
$delivers = $rules | Where-Object { $_.class.Trim().ToLower() -eq 'deliver' }

$files = Get-ChildItem -Path $root -Recurse -File -Force |
    Where-Object { $_.FullName -notlike '*node_modules*' -or $_.Name -eq '.gitignore' }
$files = $files | Where-Object { $_.Extension -ne '.zip' }

$delivered = @()
foreach ($file in $files) {
    $relative = $file.FullName.Substring($root.Length + 1).Replace('\', '/')
    $isExcluded = $false
    foreach ($rule in $excludes) {
        if ($relative -like $rule.pattern.Trim()) { $isExcluded = $true; break }
    }
    if ($isExcluded) { continue }
    foreach ($rule in $delivers) {
        if ($relative -like $rule.pattern.Trim()) { $delivered += $relative; break }
    }
}

Write-Host ''
Write-Host ('· packaging ' + $delivered.Count + ' files')

# ---- 3. the archive ----------------------------------------------------------

if (Test-Path $archive) { Remove-Item -LiteralPath $archive -Force }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$zip = [System.IO.Compression.ZipFile]::Open($archive, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($relative in ($delivered | Sort-Object)) {
        $source = Join-Path $root $relative
        $entryName = 'skillbridge-ai/' + $relative
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, $source, $entryName, [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally {
    $zip.Dispose()
}

# ---- 4. read the archive back and prove it -----------------------------------

$check = [System.IO.Compression.ZipFile]::OpenRead($archive)
try {
    $entries = @($check.Entries | ForEach-Object { $_.FullName })
} finally {
    $check.Dispose()
}

$problems = @()

$forbidden = $entries | Where-Object {
    $_ -like '*/target/*' -or $_ -like '*/dist/*' -or $_ -like '*/node_modules/*' -or $_ -like '*.env'
}
if ($forbidden.Count -gt 0) {
    Write-Host '  ✗ the archive holds something it must not:' -ForegroundColor Red
    foreach ($entry in $forbidden) { Write-Host ('    · ' + $entry) }
    $problems += 'a forbidden entry in the archive'
}

$expected = ($delivered | Sort-Object | ForEach-Object { 'skillbridge-ai/' + $_ })
$missing = $expected | Where-Object { $entries -notcontains $_ }
if ($missing.Count -gt 0) {
    Write-Host '  ✗ a delivered file is missing from the archive:' -ForegroundColor Red
    foreach ($entry in $missing) { Write-Host ('    · ' + $entry) }
    $problems += 'a delivered file missing from the archive'
}

$size = [math]::Round((Get-Item $archive).Length / 1KB, 1)

Write-Host ''
Write-Host 'THE ARCHIVE' -ForegroundColor Cyan
Write-Host ('  path   : ' + $archive)
Write-Host ('  entries: ' + $entries.Count)
Write-Host ('  size   : ' + $size + ' KB')
Write-Host ('  top    : skillbridge-ai/')

if ($problems.Count -gt 0) {
    Write-Host ''
    Write-Host 'THE PACKAGE DOES NOT HOLD:' -ForegroundColor Red
    foreach ($problem in $problems) { Write-Host ('  ✗ ' + $problem) }
    exit 1
}

Write-Host ''
Write-Host 'THE PACKAGE HOLDS: it holds exactly the delivered set and nothing else.' -ForegroundColor Green
exit 0
