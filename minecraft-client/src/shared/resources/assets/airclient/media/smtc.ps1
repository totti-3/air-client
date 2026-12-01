# Air Client media timeline reader.
# Reads the current Windows media session (Spotify, browsers, ...) through the system media transport
# controls and prints one JSON line per update: title, artist, playback state, position and length.
# Read-only: it never controls playback. Ends when the game closes its input.
param([int]$GamePid = 0)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1
function Await($op, [Type]$type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
    $task.Wait(3000) | Out-Null
    return $task.Result
}
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]
$propsType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]
$manager = Await ($managerType::RequestAsync()) $managerType
$stdin = [Console]::In
while ($true) {
    # the game is gone (also after a crash): stop
    if ($GamePid -gt 0 -and -not (Get-Process -Id $GamePid -ErrorAction SilentlyContinue)) { exit 0 }
    $line = @{ ok = $true; session = $false }
    try {
        # Spotify first when it is open, otherwise whatever Windows calls the current session
        $s = $null
        foreach ($candidate in $manager.GetSessions()) {
            if ($candidate.SourceAppUserModelId -match 'spotify') { $s = $candidate; break }
        }
        if ($null -eq $s) { $s = $manager.GetCurrentSession() }
        if ($null -ne $s) {
            $p = Await ($s.TryGetMediaPropertiesAsync()) $propsType
            $t = $s.GetTimelineProperties()
            $info = $s.GetPlaybackInfo()
            $line.session = $true
            $line.app = $s.SourceAppUserModelId
            $line.title = $p.Title
            $line.artist = $p.Artist
            $line.album = $p.AlbumTitle
            $line.status = $info.PlaybackStatus.ToString()
            $line.position = $t.Position.TotalMilliseconds
            $line.length = $t.EndTime.TotalMilliseconds
            # the position is only as fresh as this moment; the game moves it on from here
            $line.updated = [DateTimeOffset]::Now.ToUnixTimeMilliseconds() - ([DateTimeOffset]::Now - $t.LastUpdatedTime).TotalMilliseconds
            $line.now = [DateTimeOffset]::Now.ToUnixTimeMilliseconds()
        }
    } catch {
        $line.ok = $false
        $line.error = $_.Exception.Message
    }
    [Console]::Out.WriteLine(($line | ConvertTo-Json -Compress))
    [Console]::Out.Flush()
    Start-Sleep -Milliseconds 700
}
