# Left-clicks a point of the PICO Emulator view with the host mouse (after a real move, so the emulator
# re-aims its ray). Coordinates are pixels inside the view window, as in a capture_emulator.ps1 image.
# Usage: emulator_click.ps1 -X 528 -Y 546 [-HoldMs 120]
param([int]$X, [int]$Y, [int]$HoldMs = 120)

Add-Type @"
using System;
using System.Runtime.InteropServices;
public class EmuClick {
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
    [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X, Y; }
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern void mouse_event(uint f, int dx, int dy, uint d, UIntPtr e);
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern IntPtr WindowFromPoint(POINT p);
    [DllImport("user32.dll")] public static extern IntPtr GetAncestor(IntPtr h, uint flags);
}
"@
[EmuClick]::SetProcessDPIAware() | Out-Null
. "$PSScriptRoot\emu_view.ps1"
$h = Get-EmuView
[EmuClick]::SetForegroundWindow($h) | Out-Null
Start-Sleep -Milliseconds 400
$r = New-Object EmuClick+RECT
[EmuClick]::GetWindowRect($h, [ref]$r) | Out-Null
$x = $r.L + $X; $y = $r.T + $Y
[EmuClick]::SetCursorPos($x - 40, $y - 30) | Out-Null
Start-Sleep -Milliseconds 300
[EmuClick]::SetCursorPos($x, $y) | Out-Null
Start-Sleep -Milliseconds 400
# Never click into another app: another window can come forward and take the input.
$pt = New-Object EmuClick+POINT; $pt.X = $x; $pt.Y = $y
$under = [EmuClick]::GetAncestor([EmuClick]::WindowFromPoint($pt), 2)
if ([EmuClick]::GetForegroundWindow() -ne $h -or $under -ne $h) { throw "PICO Emulator is not the foreground window under the cursor; no click sent" }
[EmuClick]::mouse_event(0x0002, 0, 0, 0, [UIntPtr]::Zero)   # left down
Start-Sleep -Milliseconds $HoldMs
[EmuClick]::mouse_event(0x0004, 0, 0, 0, [UIntPtr]::Zero)   # left up
"clicked ($X, $Y)"
