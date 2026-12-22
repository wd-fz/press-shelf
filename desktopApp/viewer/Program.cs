using System;
using System.IO;
using System.Windows.Forms;
using System.Security.Cryptography;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

// Deliberately separate processes. No managed object, messaging or injected script is exposed to pages.
static class Program {
    static readonly string Home = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PressShelf");

    [STAThread]
    static int Main(string[] args) {
        if (args.Length != 1) return 1;
        Directory.CreateDirectory(Home);
        if (args[0] == "--store" || args[0] == "--read") {
            try {
                var path = Path.Combine(Home, "brave.dpapi");
                if (args[0] == "--store") {
                    var data = Convert.FromBase64String(Console.ReadLine() ?? "");
                    if (data.Length == 0) File.Delete(path);
                    else File.WriteAllBytes(path, ProtectedData.Protect(data, null, DataProtectionScope.CurrentUser));
                } else if (File.Exists(path)) {
                    Console.Write(Convert.ToBase64String(ProtectedData.Unprotect(File.ReadAllBytes(path), null, DataProtectionScope.CurrentUser)));
                }
                return 0;
            } catch { return 1; }
        }
        if (!Uri.TryCreate(args[0], UriKind.Absolute, out var uri) || uri.Scheme != "https" || uri.UserInfo != "") return 1;
        Application.EnableVisualStyles();
        using (var window = new Form { Text = "PressShelf • " + uri.Host, Width = 950, Height = 800 })
        using (var view = new WebView2 { Dock = DockStyle.Fill }) {
            window.Controls.Add(view);
            int result = 0;
            window.Shown += async (_, e) => {
                try {
                    var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Home, "PublisherWeb"));
                    await view.EnsureCoreWebView2Async(env);
                    var web = view.CoreWebView2;
                    web.Settings.IsWebMessageEnabled = false;
                    web.Settings.AreHostObjectsAllowed = false;
                    web.Settings.IsScriptEnabled = false;
                    web.Settings.AreDevToolsEnabled = false;
                    web.Settings.AreDefaultContextMenusEnabled = false;
                    web.NavigationStarting += (sender, nav) => {
                        nav.Cancel = !Uri.TryCreate(nav.Uri, UriKind.Absolute, out var to)
                            || to.Scheme != "https" || to.Host != uri.Host || to.UserInfo != "";
                    };
                    web.FrameNavigationStarting += (sender, nav) => nav.Cancel = true;
                    web.NewWindowRequested += (sender, w) => w.Handled = true;
                    web.PermissionRequested += (sender, p) => p.State = CoreWebView2PermissionState.Deny;
                    web.DownloadStarting += (sender, d) => d.Cancel = true;
                    web.Navigate(uri.AbsoluteUri);
                } catch { result = 1; window.Close(); }
            };
            Application.Run(window);
            return result;
        }
    }
}
