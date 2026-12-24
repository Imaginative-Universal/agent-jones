# Captures the PICO Emulator's desktop window (the real stereo render).
# `adb screencap` on display 0 shows a decoy environment, so grab the qemu window instead.
# -Occluded: PrintWindow (PW_RENDERFULLCONTENT) instead of a screen copy, so windows on top
# of the emulator (another app's always-on-top window) don't end up in the picture.
param([string]$Out = "emulator.png", [switch]$Occluded)

Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Runtime.InteropServices;
public class Win32Cap {
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int cmd);
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint flags);
    public delegate bool EnumProc(IntPtr h, IntPtr l);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc p, IntPtr l);
    [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, System.Text.StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    // The view window is titled "PICO Emulator - <version>"; its toolbars are separate windows.
    public static IntPtr FindView() {
        IntPtr found = IntPtr.Zero;
        EnumWindows((h, l) => { var s = new System.Text.StringBuilder(256); GetWindowText(h, s, 256);
            if (IsWindowVisible(h) && s.ToString().StartsWith("PICO Emulator - ")) { found = h; return false; } return true; }, IntPtr.Zero);
        return found;
    }
}
"@
[Win32Cap]::SetProcessDPIAware() | Out-Null
# MainWindowHandle can name a toolbar window after a restart, so find the view by title.
$h = [Win32Cap]::FindView()
if ($h -eq [IntPtr]::Zero) { throw "PICO Emulator window not found" }
[Win32Cap]::ShowWindow($h, 9) | Out-Null
[Win32Cap]::SetForegroundWindow($h) | Out-Null
Start-Sleep -Milliseconds 400
$r = New-Object Win32Cap+RECT
[Win32Cap]::GetWindowRect($h, [ref]$r) | Out-Null
$w = $r.R - $r.L; $hgt = $r.B - $r.T
$bmp = New-Object System.Drawing.Bitmap $w, $hgt
$g = [System.Drawing.Graphics]::FromImage($bmp)
if ($Occluded) {
    $hdc = $g.GetHdc()
    [Win32Cap]::PrintWindow($h, $hdc, 2) | Out-Null
    $g.ReleaseHdc($hdc)
} else {
    $g.CopyFromScreen($r.L, $r.T, 0, 0, $bmp.Size)
}
$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
Write-Output "$Out ${w}x${hgt} at $($r.L),$($r.T)"
