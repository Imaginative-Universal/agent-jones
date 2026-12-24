# Rotates the PICO Emulator camera with a right-mouse drag over its window.
# Usage: emulator_look.ps1 -Dx 0 -Dy 120   (positive Dy drags down)
param([int]$Dx = 0, [int]$Dy = 100, [int]$Steps = 20)

Add-Type @"
using System;
using System.Runtime.InteropServices;
public class EmuMouse {
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern void mouse_event(uint f, int dx, int dy, uint d, UIntPtr e);
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern IntPtr WindowFromPoint(POINT p);
    [DllImport("user32.dll")] public static extern IntPtr GetAncestor(IntPtr h, uint flags);
    [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X, Y; }
}
"@
[EmuMouse]::SetProcessDPIAware() | Out-Null
. "$PSScriptRoot\emu_view.ps1"
$h = Get-EmuView
[EmuMouse]::SetForegroundWindow($h) | Out-Null
$r = New-Object EmuMouse+RECT
[EmuMouse]::GetWindowRect($h, [ref]$r) | Out-Null
$x = [int](($r.L + $r.R) / 2); $y = [int](($r.T + $r.B) / 2)
[EmuMouse]::SetCursorPos($x, $y) | Out-Null
Start-Sleep -Milliseconds 200
# Never drag into another app: another window can come forward and take the input.
$pt = New-Object EmuMouse+POINT; $pt.X = $x; $pt.Y = $y
$under = [EmuMouse]::GetAncestor([EmuMouse]::WindowFromPoint($pt), 2)
if ([EmuMouse]::GetForegroundWindow() -ne $h -or $under -ne $h) { throw "PICO Emulator is not the foreground window under the cursor; no input sent" }
[EmuMouse]::mouse_event(0x0008, 0, 0, 0, [UIntPtr]::Zero)   # right down
for ($i = 1; $i -le $Steps; $i++) {
    [EmuMouse]::SetCursorPos($x + [int]($Dx * $i / $Steps), $y + [int]($Dy * $i / $Steps)) | Out-Null
    Start-Sleep -Milliseconds 15
}
[EmuMouse]::mouse_event(0x0010, 0, 0, 0, [UIntPtr]::Zero)   # right up
