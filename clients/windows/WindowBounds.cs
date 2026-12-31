using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;

internal static class WindowBounds {
    [StructLayout(LayoutKind.Sequential)]
    private struct Rect { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)]
    private struct MonitorInfo { public int Size; public Rect Bounds, WorkArea; public int Flags; }
    private delegate void ForegroundEvent(IntPtr hook, uint evt, IntPtr window, int obj, int child, uint thread, uint time);
    [DllImport("user32.dll")] private static extern IntPtr SetWinEventHook(uint min, uint max, IntPtr module, ForegroundEvent handler, uint proc, uint thread, uint flags);
    [DllImport("user32.dll")] private static extern bool UnhookWinEvent(IntPtr hook);
    [DllImport("user32.dll")] private static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] private static extern uint GetWindowThreadProcessId(IntPtr window, out int process);
    [DllImport("user32.dll")] private static extern IntPtr MonitorFromWindow(IntPtr window, uint flags);
    [DllImport("user32.dll")] private static extern bool GetMonitorInfo(IntPtr monitor, ref MonitorInfo info);
    [DllImport("user32.dll")] private static extern bool PostThreadMessage(uint thread, uint message, IntPtr w, IntPtr l);
    [DllImport("kernel32.dll")] private static extern uint GetCurrentThreadId();
    [DllImport("user32.dll")] private static extern bool SetProcessDPIAware();
    private delegate bool Visitor(IntPtr window, IntPtr arg);
    [DllImport("user32.dll")] private static extern bool EnumWindows(Visitor visit, IntPtr arg);
    [DllImport("user32.dll")] private static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll")] private static extern bool IsIconic(IntPtr window);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] private static extern int GetWindowText(IntPtr window, StringBuilder text, int count);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] private static extern int GetClassName(IntPtr window, StringBuilder text, int count);
    [DllImport("dwmapi.dll")] private static extern int DwmGetWindowAttribute(IntPtr window, int key, out Rect rect, int size);
    [DllImport("dwmapi.dll")] private static extern int DwmGetWindowAttribute(IntPtr window, int key, out int value, int size);

    private static void WatchFullscreen(int owner) {
        SetProcessDPIAware();
        IntPtr last = IntPtr.Zero;
        Action check = delegate {
            IntPtr w = GetForegroundWindow();
            if (w == IntPtr.Zero) return;
            int process; GetWindowThreadProcessId(w, out process);
            Rect r;
            var info = new MonitorInfo { Size = Marshal.SizeOf(typeof(MonitorInfo)) };
            IntPtr current = IntPtr.Zero;
            if (process != owner && !IsIconic(w) && DwmGetWindowAttribute(w, 9, out r, 16) == 0 &&
                GetMonitorInfo(MonitorFromWindow(w, 2), ref info)) {
                var m = info.Bounds;
                var cls = new StringBuilder(256);
                GetClassName(w, cls, cls.Capacity);
                if (cls.ToString() != "Progman" && cls.ToString() != "WorkerW" &&
                    r.Left <= m.Left + 1 && r.Top <= m.Top + 1 && r.Right >= m.Right - 1 && r.Bottom >= m.Bottom - 1)
                    current = w;
            }
            if (current == last) return;
            last = current;
            Console.WriteLine(current == IntPtr.Zero ? "returned" : "fullscreen");
        };
        ForegroundEvent notify = delegate(IntPtr hook, uint evt, IntPtr w, int obj, int child, uint thread, uint time) {
            check();
        };
        const uint foreground = 3;
        var handle = SetWinEventHook(foreground, foreground, IntPtr.Zero, notify, 0, 0, 0);
        uint mainThread = GetCurrentThreadId();
        var lifetime = new Thread(delegate() {
            // The parent owns the write end. EOF also covers abnormal termination.
            Console.In.ReadToEnd();
            PostThreadMessage(mainThread, 0x0012, IntPtr.Zero, IntPtr.Zero);
        });
        lifetime.IsBackground = true;
        lifetime.Start();
        // A game can leave fullscreen without changing its foreground HWND.
        using (var timer = new System.Windows.Forms.Timer { Interval = 1000 }) {
            timer.Tick += delegate { check(); };
            try { check(); timer.Start(); System.Windows.Forms.Application.Run(); }
            finally {
                if (handle != IntPtr.Zero) UnhookWinEvent(handle);
                GC.KeepAlive(notify);
            }
        }
    }

    private static void Main(string[] args) {
        int owner;
        if (args.Length == 2 && args[0] == "--watch-fullscreen" && int.TryParse(args[1], out owner)) {
            WatchFullscreen(owner);
            return;
        }
        var windows = new List<object>();
        EnumWindows(delegate(IntPtr window, IntPtr arg) {
            if (!IsWindowVisible(window) || IsIconic(window)) return true;
            int cloaked;
            if (DwmGetWindowAttribute(window, 14, out cloaked, 4) == 0 && cloaked != 0) return true;
            Rect r;
            if (DwmGetWindowAttribute(window, 9, out r, 16) != 0 || r.Right <= r.Left || r.Bottom <= r.Top) return true;
            var title = new StringBuilder(512);
            var cls = new StringBuilder(256);
            GetClassName(window, cls, cls.Capacity);
            if (GetWindowText(window, title, title.Capacity) == 0 || cls.ToString() == "Progman" || cls.ToString() == "WorkerW") return true;
            windows.Add(new {handle = window.ToInt64().ToString(), name = title.ToString(),
                x = r.Left, y = r.Top, width = r.Right-r.Left, height = r.Bottom-r.Top});
            return true;
        }, IntPtr.Zero);
        Console.OutputEncoding = new UTF8Encoding(false);
        Console.Write(new JavaScriptSerializer().Serialize(windows));
    }
}
