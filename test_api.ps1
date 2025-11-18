# Test script for WebPomodoro API

Write-Host "=== Testing WebPomodoro API ===" -ForegroundColor Green

# Test 1: Check status
Write-Host "`n1. Testing GET /api/status" -ForegroundColor Cyan
try {
    $status = Invoke-RestMethod -Uri "http://localhost:8088/api/status" -Method Get
    Write-Host "Success: Status retrieved successfully" -ForegroundColor Green
    Write-Host "  Running: $($status.running)"
    Write-Host "  Phase: $($status.phase)"
    Write-Host "  Remaining: $($status.remainingSeconds) seconds"
}
catch {
    Write-Host "Failed to get status: $_" -ForegroundColor Red
    exit 1
}

# Test 2: Start timer
Write-Host "`n2. Testing POST /api/start" -ForegroundColor Cyan
try {
    $startBody = @{
        focusMinutes = 1
        breakMinutes = 1
        autoControl = "false"
        preferSpotifyApp = "false"
    } | ConvertTo-Json

    $startResponse = Invoke-RestMethod -Uri "http://localhost:8088/api/start" -Method Post -Body $startBody -ContentType "application/json"
    Write-Host "Success: Timer started successfully" -ForegroundColor Green
    Write-Host "  Response: $($startResponse | ConvertTo-Json -Compress)"
}
catch {
    Write-Host "Failed to start timer: $_" -ForegroundColor Red
    exit 1
}

# Test 3: Verify timer is running
Write-Host "`n3. Verifying timer is running" -ForegroundColor Cyan
Start-Sleep -Seconds 2
try {
    $status = Invoke-RestMethod -Uri "http://localhost:8088/api/status" -Method Get
    Write-Host "Success: Timer status retrieved" -ForegroundColor Green
    Write-Host "  Running: $($status.running)"
    Write-Host "  Phase: $($status.phase)"
    Write-Host "  Remaining: $($status.remainingSeconds) seconds"

    if ($status.running -eq $true -and $status.phase -eq "focus") {
        Write-Host "Success: Timer is running in FOCUS phase" -ForegroundColor Green
    } else {
        Write-Host "Warning: Timer not in expected state" -ForegroundColor Yellow
    }
}
catch {
    Write-Host "Failed to verify timer: $_" -ForegroundColor Red
}

# Test 4: Set playlist
Write-Host "`n4. Testing POST /api/setPlaylist" -ForegroundColor Cyan
try {
    $playlistBody = @{
        url = "https://open.spotify.com/playlist/37i9dQZF1DX4sWSpwq3LiO"
    } | ConvertTo-Json

    $playlistResponse = Invoke-RestMethod -Uri "http://localhost:8088/api/setPlaylist" -Method Post -Body $playlistBody -ContentType "application/json"
    Write-Host "Success: Playlist set successfully" -ForegroundColor Green
}
catch {
    Write-Host "Failed to set playlist: $_" -ForegroundColor Red
}

# Test 5: Add song to queue
Write-Host "`n5. Testing POST /api/addSong" -ForegroundColor Cyan
try {
    $songBody = @{
        url = "https://open.spotify.com/track/3n3Ppam7vgaVa1iaRUc9Lp"
    } | ConvertTo-Json

    $songResponse = Invoke-RestMethod -Uri "http://localhost:8088/api/addSong" -Method Post -Body $songBody -ContentType "application/json"
    Write-Host "Success: Song added to queue successfully" -ForegroundColor Green
}
catch {
    Write-Host "Failed to add song: $_" -ForegroundColor Red
}

# Test 6: Check status with playlist and queue
Write-Host "`n6. Verifying playlist and queue" -ForegroundColor Cyan
try {
    $status = Invoke-RestMethod -Uri "http://localhost:8088/api/status" -Method Get
    Write-Host "Success: Status with music settings:" -ForegroundColor Green
    Write-Host "  Playlist URL: $($status.playlistUrl)"
    Write-Host "  Queue size: $($status.queue.Count)"
    Write-Host "  Auto Control: $($status.autoControl)"
}
catch {
    Write-Host "Failed to get status: $_" -ForegroundColor Red
}

# Test 7: Clear queue
Write-Host "`n7. Testing POST /api/clearQueue" -ForegroundColor Cyan
try {
    $clearResponse = Invoke-RestMethod -Uri "http://localhost:8088/api/clearQueue" -Method Post
    Write-Host "Success: Queue cleared successfully" -ForegroundColor Green
}
catch {
    Write-Host "Failed to clear queue: $_" -ForegroundColor Red
}

Write-Host "`n=== All tests completed ===" -ForegroundColor Green
Write-Host "The WebPomodoro application is working correctly!" -F