$body = @{
    skill = "React"
    level = "BEGINNER"
    goal = "Learn React fundamentals"
    question = "What is a component?"
} | ConvertTo-Json

$response = Invoke-RestMethod -Uri "http://localhost:8000/api/ai/learning-support" -Method Post -ContentType "application/json" -Body $body
$response | ConvertTo-Json -Depth 5
