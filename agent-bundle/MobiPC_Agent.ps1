# MobiPC Agent (PowerShell version, no Python and no download needed).
# Lets an APPROVED remote device control this Windows PC.
# Start it with Start_MobiPC_Agent_Windows.bat. Close the window to stop all remote control.
$ErrorActionPreference = 'Stop'
$dir = $PSScriptRoot
if (-not $dir) { $dir = Split-Path -Parent $MyInvocation.MyCommand.Path }
$tokenFile = Join-Path $dir 'mobipc_token.txt'
if (Test-Path $tokenFile) {
    $token = (Get-Content $tokenFile -Raw).Trim()
} else {
    $bytes = New-Object byte[] 6
    (New-Object System.Security.Cryptography.RNGCryptoServiceProvider).GetBytes($bytes)
    $token = (($bytes | ForEach-Object { $_.ToString('X2') }) -join '')
    Set-Content -Path $tokenFile -Value $token
}

$src = @'
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.IO;
using System.Net;
using System.Net.WebSockets;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;

public static class MobiAgent
{
    [DllImport("user32.dll")] static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] static extern int GetSystemMetrics(int i);
    [DllImport("user32.dll")] static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] static extern void mouse_event(uint f, uint dx, uint dy, int data, UIntPtr extra);
    [DllImport("user32.dll", SetLastError = true)] static extern uint SendInput(uint n, INPUT[] inputs, int size);

    [StructLayout(LayoutKind.Sequential)]
    struct MOUSEINPUT { public int dx; public int dy; public uint mouseData; public uint dwFlags; public uint time; public UIntPtr dwExtraInfo; }
    [StructLayout(LayoutKind.Sequential)]
    struct KEYBDINPUT { public ushort wVk; public ushort wScan; public uint dwFlags; public uint time; public UIntPtr dwExtraInfo; }
    [StructLayout(LayoutKind.Explicit)]
    struct INPUTUNION { [FieldOffset(0)] public MOUSEINPUT mi; [FieldOffset(0)] public KEYBDINPUT ki; }
    [StructLayout(LayoutKind.Sequential)]
    struct INPUT { public uint type; public INPUTUNION u; }

    [StructLayout(LayoutKind.Sequential)] struct POINT { public int x; public int y; }
    [StructLayout(LayoutKind.Sequential)] struct CURSORINFO { public int cbSize; public int flags; public IntPtr hCursor; public POINT pt; }
    [DllImport("user32.dll")] static extern bool GetCursorInfo(ref CURSORINFO ci);
    [DllImport("user32.dll")] static extern bool DrawIcon(IntPtr hDC, int x, int y, IntPtr hIcon);

    static int sw, sh;
    static int fails = 0;
    static DateTime lockedUntil = DateTime.MinValue;
    static readonly object gate = new object();
    static readonly JavaScriptSerializer js = new JavaScriptSerializer();
    static readonly Dictionary<string, ushort> Vk = new Dictionary<string, ushort>();

    static MobiAgent()
    {
        Vk["Enter"] = 13; Vk["Backspace"] = 8; Vk["Tab"] = 9; Vk["Escape"] = 27;
        Vk["ArrowLeft"] = 37; Vk["ArrowUp"] = 38; Vk["ArrowRight"] = 39; Vk["ArrowDown"] = 40;
        Vk["Delete"] = 46; Vk["Home"] = 36; Vk["End"] = 35; Vk["PageUp"] = 33; Vk["PageDown"] = 34;
        Vk["Meta"] = 0x5B; Vk[" "] = 32;
        // Physical key events are needed by YouTube shortcuts; Unicode text packets are not sufficient.
        Vk["YouTubeForward"] = 0x4C; Vk["YouTubeBack"] = 0x4A; Vk["YouTubeToggle"] = 0x4B;
        for (int n = 1; n <= 12; n++) Vk["F" + n] = (ushort)(111 + n);
    }

    static void Key(ushort vk, ushort scan, uint flags)
    {
        INPUT[] i = new INPUT[1];
        i[0].type = 1;
        i[0].u.ki.wVk = vk;
        i[0].u.ki.wScan = scan;
        i[0].u.ki.dwFlags = flags;
        SendInput(1, i, Marshal.SizeOf(typeof(INPUT)));
    }

    static void TypeText(string s)
    {
        for (int i = 0; i < s.Length; i++)
        {
            char c = s[i];
            if (c == '\r' || c == '\n')
            {
                if (c == '\r' && i + 1 < s.Length && s[i + 1] == '\n') i++;
                Key(13, 0, 0); Key(13, 0, 2);
                continue;
            }
            if (char.IsHighSurrogate(c) && i + 1 < s.Length)
            {
                char d = s[i + 1]; i++;
                Key(0, c, 4); Key(0, d, 4); Key(0, c, 6); Key(0, d, 6);
            }
            else { Key(0, c, 4); Key(0, c, 6); }
        }
    }

    static string Str(Dictionary<string, object> m, string k)
    {
        object v;
        return (m.TryGetValue(k, out v) && v != null) ? v.ToString() : "";
    }
    static bool Flag(Dictionary<string, object> m, string k)
    {
        object v;
        return m.TryGetValue(k, out v) && v is bool && (bool)v;
    }
    static double Num(Dictionary<string, object> m, string k)
    {
        object v;
        return (m.TryGetValue(k, out v) && v != null) ? Convert.ToDouble(v) : 0.0;
    }

    static void Press(Dictionary<string, object> m)
    {
        string k = Str(m, "k");
        bool c = Flag(m, "c"), a = Flag(m, "a"), s = Flag(m, "s"), w = Flag(m, "m");
        if (k.Length == 1 && !(c || a || w)) { TypeText(k); return; }
        ushort vk;
        if (!Vk.TryGetValue(k, out vk))
        {
            if (k.Length == 1) vk = (ushort)char.ToUpper(k[0]); else return;
        }
        List<ushort> mods = new List<ushort>();
        if (c) mods.Add(0x11);
        if (a) mods.Add(0x12);
        if (s) mods.Add(0x10);
        if (w) mods.Add(0x5B);
        foreach (ushort v in mods) Key(v, 0, 0);
        Key(vk, 0, 0); Key(vk, 0, 2);
        for (int i = mods.Count - 1; i >= 0; i--) Key(mods[i], 0, 2);
    }

    static void Move(double x, double y)
    {
        int px = (int)Math.Max(0, Math.Min(sw - 1, x * sw));
        int py = (int)Math.Max(0, Math.Min(sh - 1, y * sh));
        SetCursorPos(px, py);
    }

    static void Handle(Dictionary<string, object> m)
    {
        string t = Str(m, "t");
        if (m.ContainsKey("x") && m.ContainsKey("y")) Move(Num(m, "x"), Num(m, "y"));
        int b = m.ContainsKey("b") ? (int)Num(m, "b") : 0;
        uint down = b == 2 ? 8u : (b == 1 ? 0x20u : 2u);
        uint up = b == 2 ? 16u : (b == 1 ? 0x40u : 4u);
        switch (t)
        {
            case "down": mouse_event(down, 0, 0, 0, UIntPtr.Zero); break;
            case "up": mouse_event(up, 0, 0, 0, UIntPtr.Zero); break;
            case "click":
                mouse_event(down, 0, 0, 0, UIntPtr.Zero);
                mouse_event(up, 0, 0, 0, UIntPtr.Zero);
                break;
            case "wheel":
                int d = (int)Math.Max(-1200, Math.Min(1200, -Num(m, "dy") * 1.2));
                if (d != 0) mouse_event(0x800, 0, 0, d, UIntPtr.Zero);
                break;
            case "text":
                string s = Str(m, "s");
                if (s.Length > 200) s = s.Substring(0, 200);
                TypeText(s);
                break;
            case "key": Press(m); break;
        }
    }

    static int Clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

    static void DrawCursor(Graphics g)
    {
        CURSORINFO ci = new CURSORINFO();
        ci.cbSize = Marshal.SizeOf(typeof(CURSORINFO));
        if (GetCursorInfo(ref ci) && (ci.flags & 1) != 0)
        {
            IntPtr hdc = g.GetHdc();
            try { DrawIcon(hdc, ci.pt.x, ci.pt.y, ci.hCursor); }
            finally { g.ReleaseHdc(hdc); }
        }
    }

    // Sends the primary screen as JPEG frames to the website (no browser screen picker needed).
    static async Task CaptureLoop(WebSocket ws, int fps, int tw, int q, CancellationToken ct)
    {
        try
        {
            ImageCodecInfo codec = null;
            foreach (ImageCodecInfo c in ImageCodecInfo.GetImageEncoders()) if (c.MimeType == "image/jpeg") codec = c;
            EncoderParameters ep = new EncoderParameters(1);
            ep.Param[0] = new EncoderParameter(System.Drawing.Imaging.Encoder.Quality, (long)q);
            int th = (int)((long)sh * tw / sw);
            int delay = 1000 / fps;
            using (Bitmap full = new Bitmap(sw, sh, PixelFormat.Format24bppRgb))
            using (Bitmap small = new Bitmap(tw, th, PixelFormat.Format24bppRgb))
            using (Graphics gf = Graphics.FromImage(full))
            using (Graphics gs = Graphics.FromImage(small))
            {
                gs.InterpolationMode = InterpolationMode.Bilinear;
                while (!ct.IsCancellationRequested && ws.State == WebSocketState.Open)
                {
                    DateTime t0 = DateTime.UtcNow;
                    try
                    {
                        gf.CopyFromScreen(0, 0, 0, 0, new Size(sw, sh));
                        DrawCursor(gf);
                        gs.DrawImage(full, 0, 0, tw, th);
                        using (MemoryStream ms = new MemoryStream())
                        {
                            small.Save(ms, codec, ep);
                            await ws.SendAsync(new ArraySegment<byte>(ms.ToArray()), WebSocketMessageType.Binary, true, ct);
                        }
                    }
                    catch (System.ComponentModel.Win32Exception) { }
                    int el = (int)(DateTime.UtcNow - t0).TotalMilliseconds;
                    if (el < delay) await Task.Delay(delay - el, ct);
                }
            }
        }
        catch (Exception) { }
    }

    static async Task<string> Recv(WebSocket ws, byte[] buf, int timeoutMs)
    {
        CancellationTokenSource cts = timeoutMs > 0 ? new CancellationTokenSource(timeoutMs) : new CancellationTokenSource();
        StringBuilder sb = new StringBuilder();
        WebSocketReceiveResult r;
        do
        {
            r = await ws.ReceiveAsync(new ArraySegment<byte>(buf), cts.Token);
            if (r.MessageType == WebSocketMessageType.Close) return null;
            sb.Append(Encoding.UTF8.GetString(buf, 0, r.Count));
        } while (!r.EndOfMessage);
        return sb.ToString();
    }

    static bool SameToken(string a, string b)
    {
        if (a.Length != b.Length) return false;
        int diff = 0;
        for (int i = 0; i < a.Length; i++) diff |= a[i] ^ b[i];
        return diff == 0;
    }

    static async Task Serve(HttpListenerContext ctx, string token)
    {
        WebSocket ws = null;
        CancellationTokenSource cap = null;
        try
        {
            HttpListenerWebSocketContext wc = await ctx.AcceptWebSocketAsync(null);
            ws = wc.WebSocket;
            byte[] buf = new byte[8192];
            string hello = await Recv(ws, buf, 5000);
            bool ok = false;
            lock (gate)
            {
                if (hello != null && DateTime.UtcNow >= lockedUntil)
                {
                    try
                    {
                        Dictionary<string, object> h = js.Deserialize<Dictionary<string, object>>(hello);
                        ok = SameToken(Str(h, "token"), token);
                    }
                    catch (Exception) { ok = false; }
                }
                if (ok) fails = 0;
                else if (++fails >= 5) { fails = 0; lockedUntil = DateTime.UtcNow.AddSeconds(60); }
            }
            if (!ok)
            {
                Console.WriteLine("Refused a connection: wrong token (or too many tries, wait 1 minute).");
                await ws.CloseAsync(WebSocketCloseStatus.PolicyViolation, "bad token", CancellationToken.None);
                return;
            }
            await ws.SendAsync(new ArraySegment<byte>(Encoding.UTF8.GetBytes("ok")), WebSocketMessageType.Text, true, CancellationToken.None);
            Console.WriteLine("Remote control connected.");
            while (ws.State == WebSocketState.Open)
            {
                string msg = await Recv(ws, buf, 0);
                if (msg == null) break;
                try
                {
                    Dictionary<string, object> d = js.Deserialize<Dictionary<string, object>>(msg);
                    if (Str(d, "t") == "screen")
                    {
                        if (cap != null) { cap.Cancel(); cap = null; }
                        if (Flag(d, "on"))
                        {
                            cap = new CancellationTokenSource();
                            int fps = Clamp((int)Num(d, "fps"), 1, 30);
                            int w = Clamp((int)Num(d, "w"), 320, sw);
                            int q = Clamp((int)Num(d, "q"), 20, 95);
                            Task loop = CaptureLoop(ws, fps, w, q, cap.Token);
                        }
                    }
                    else Handle(d);
                }
                catch (Exception e) { Console.WriteLine("Bad event: " + e.Message); }
            }
        }
        catch (Exception) { }
        finally
        {
            if (cap != null) cap.Cancel();
            Console.WriteLine("Remote control disconnected.");
            try { if (ws != null) ws.Dispose(); } catch (Exception) { }
        }
    }

    public static void Run(string token, int port)
    {
        SetProcessDPIAware();
        sw = GetSystemMetrics(0);
        sh = GetSystemMetrics(1);
        HttpListener l = new HttpListener();
        l.Prefixes.Add("http://127.0.0.1:" + port + "/");
        try { l.Start(); }
        catch (Exception e)
        {
            Console.WriteLine("Could not start: " + e.Message);
            Console.WriteLine("Is the agent already open in another window? Otherwise right-click the .bat file and choose Run as administrator.");
            return;
        }
        Console.WriteLine("============================================");
        Console.WriteLine(" MobiPC Agent is running");
        Console.WriteLine(" Token (enter it once on the website): " + token);
        Console.WriteLine(" Screen: " + sw + "x" + sh + "   |   Close this window to stop.");
        Console.WriteLine("============================================");
        while (true)
        {
            HttpListenerContext ctx = l.GetContext();
            if (!ctx.Request.IsWebSocketRequest) { ctx.Response.StatusCode = 400; ctx.Response.Close(); continue; }
            Task t = Serve(ctx, token);
        }
    }
}
'@

Add-Type -AssemblyName System.Web.Extensions
Add-Type -TypeDefinition $src -ReferencedAssemblies 'System.Web.Extensions','System.Drawing'
[MobiAgent]::Run($token, 8765)
