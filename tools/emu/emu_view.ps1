# Shared by the emulator_*.ps1 scripts: the PICO Emulator's view window. Dot-source it.
# The qemu process's MainWindowHandle can name a toolbar window after a restart, so the
# view is found by its title, "PICO Emulator - <version>".
Add-Type @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public class EmuView {
    public delegate bool EnumProc(IntPtr h, IntPtr l);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc p, IntPtr l);
    [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    public static IntPtr Find() {
        IntPtr found = IntPtr.Zero;
        EnumWindows((h, l) => { var s = new StringBuilder(256); GetWindowText(h, s, 256);
            if (IsWindowVisible(h) && s.ToString().StartsWith("PICO Emulator - ")) { found = h; return false; } return true; }, IntPtr.Zero);
        return found;
    }
}
"@
function Get-EmuView {
    $h = [EmuView]::Find()
    if ($h -eq [IntPtr]::Zero) { throw "PICO Emulator view window not found" }
    return $h
}
