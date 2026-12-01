$internalKey = $env:AI_INTERNAL_KEY
if ([string]::IsNullOrWhiteSpace($internalKey)) {
    $envFile = Join-Path (Split-Path -Parent $PSScriptRoot) '.env'
    if (Test-Path -LiteralPath $envFile) {
        foreach ($raw in Get-Content -LiteralPath $envFile) {
            $line = $raw.Trim()
            if ($line -eq '' -or $line.StartsWith('#')) { continue }
            $index = $line.IndexOf('=')
            if ($index -lt 1) { continue }
            if ($line.Substring(0, $index).Trim() -eq 'AI_INTERNAL_KEY') {
                $internalKey = $line.Substring($index + 1).Trim()
                break
            }
        }
    }
}

if ([string]::IsNullOrWhiteSpace($internalKey)) {
    throw "AI_INTERNAL_KEY is not set in the PowerShell process or ai-service/.env."
}

$requestId = [guid]::NewGuid().ToString()
$body = @{
    skill = "React"
    level = "BEGINNER"
    goal = "Learn React fundamentals"
    question = "What is a component?"
} | ConvertTo-Json

$headers = @{
    "X-SkillBridge-AI-Key" = $internalKey
    "X-Request-Id" = $requestId
}
$response = Invoke-RestMethod -Uri "http://localhost:8000/api/ai/learning-support" -Method Post -ContentType "application/json" -Headers $headers -Body $body
$response | ConvertTo-Json -Depth 5
