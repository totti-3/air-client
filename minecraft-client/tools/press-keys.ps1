# Self-test helper: holds C and then Left Alt as real keyboard input, but only while the
# Minecraft window is in the foreground. Used to check hold-key modules (Zoom, Freelook)
# through the same path a player's key press takes.
param([int]$HoldMs = 1300)

Add-Type @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public static class AirKeys {
    [DllImport("user32.dll")] public static extern void keybd_event(byte vk, byte scan, uint flags, UIntPtr extra);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] public static extern int GetWindowText(IntPtr hWnd, StringBuilder text, int max);
    public static string Title() {
        StringBuilder sb = new StringBuilder(256);
        GetWindowText(GetForegroundWindow(), sb, 256);
        return sb.ToString();
    }
    public static void Key(byte scan, bool down) {
        keybd_event(0, scan, down ? 0x8u : 0xAu, UIntPtr.Zero);
    }
}
"@

Start-Sleep -Milliseconds 400
foreach ($scan in 0x2E, 0x38) {
    $title = [AirKeys]::Title()
    if ($title -notlike 'Minecraft*') {
        Write-Output "[keys] skipped: the foreground window is '$title'"
        exit 2
    }
    [AirKeys]::Key($scan, $true)
    Start-Sleep -Milliseconds $HoldMs
    [AirKeys]::Key($scan, $false)
    Start-Sleep -Milliseconds 600
}
Write-Output '[keys] sent C and Left Alt'
exit 0
