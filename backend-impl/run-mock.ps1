<#
  run-mock.ps1 — starts the sandbox with the local double of the provider.

  WHAT IT DOES
    1. reads sandbox-ai/.env line by line into the environment of this
       process: a blank line and a line that starts with # are skipped,
       and everything else is NAME=VALUE;
    2. forces SKILLBRIDGE_AI_PROVIDER=mock, whatever the .env says;
    3. forces SKILLBRIDGE_AI_ENABLED=true, so that a clean start answers
       instead of refusing with AI006;
    4. starts the application with the profile "sandbox" — the profile
       that declares this deployment a sandbox, and the only place where
       the mock provider is allowed.

  WHAT IT NEVER DOES
    It never prints the value of a key. The .env is read into the
    environment and nothing is echoed.

  THE .env IS OPTIONAL HERE
    The mock needs no key and no .env: the two settings this script
    forces are enough. The .env is where the LIMITS live, and it is
    needed for the real provider (see run-real.ps1).

  USAGE
    pwsh ./run-mock.ps1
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

# The sandbox always uses the local double, whatever the .env says.
$env:SKILLBRIDGE_AI_PROVIDER = 'mock'

# The assistant is on in the sandbox. Without this, every call would
# answer AI006 ("the assistant is not available in this deployment").
$env:SKILLBRIDGE_AI_ENABLED = 'true'

Set-Location -LiteralPath $here
mvn -q spring-boot:run '-Dspring-boot.run.profiles=sandbox'
