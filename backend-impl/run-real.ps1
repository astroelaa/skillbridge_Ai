<#
  run-real.ps1 — starts the sandbox against a real provider.

  WHAT IT DOES
    1. reads sandbox-ai/.env line by line into the environment of this
       process: a blank line and a line that starts with # are skipped,
       and everything else is NAME=VALUE;
    2. forces SKILLBRIDGE_AI_PROVIDER=real, whatever the .env says;
    3. refuses to start when SKILLBRIDGE_AI_API_KEY is empty. A
       misconfiguration NEVER falls back to the mock provider: a
       deployment that is missing its key must say so, loudly, instead of
       pretending to work;
    4. starts the application with the profile "sandbox".

  WHAT IT NEVER DOES
    It never prints the value of a key. The .env is read into the
    environment and nothing is echoed.

  USAGE
    pwsh ./run-real.ps1
#>
$ErrorActionPreference = 'Stop'

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$envFile = Join-Path (Split-Path -Parent $here) '.env'

if (Test-Path $envFile) {
    foreach ($raw in Get-Content -LiteralPath $envFile) {
        $line = $raw.Trim()
        if ($line -eq '' -or $line.StartsWith('#')) { continue }
        $index = $line.IndexOf('=')
        if ($index -lt 1) { continue }
        $name = $line.Substring(0, $index).Trim()
        $value = $line.Substring($index + 1).Trim()
        if ($name -eq '') { continue }
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
    }
}

# The real provider, whatever the .env says.
$env:SKILLBRIDGE_AI_PROVIDER = 'real'

# The assistant is on in the sandbox. Without this, every call would
# answer AI006 ("the assistant is not available in this deployment").
$env:SKILLBRIDGE_AI_ENABLED = 'true'

if ([string]::IsNullOrWhiteSpace($env:SKILLBRIDGE_AI_API_KEY)) {
    Write-Error @'
SKILLBRIDGE_AI_API_KEY is empty.

The real provider cannot be reached without a key, and this script does NOT
fall back to the mock provider: a broken deployment must not look like a
working one.

Put your key in sandbox-ai/.env (the file sandbox-ai/.env.example is the
template) and run this script again.
'@
    exit 1
}

Set-Location -LiteralPath $here
mvn -q spring-boot:run '-Dspring-boot.run.profiles=sandbox'
