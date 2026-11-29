package dev.kitchen.probe;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Throwaway probe: loads a URL in a WebView with a configurable UA and Widevine enabled. */
public class ProbeActivity extends Activity {
    static final String DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WebView.setWebContentsDebuggingEnabled(true);
        WebView wv = new WebView(this);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        String ua = getIntent().getStringExtra("ua");
        s.setUserAgentString(ua == null ? DESKTOP_UA : ("default".equals(ua) ? null : ua));
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
        wv.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedSslError(WebView v, android.webkit.SslErrorHandler h, android.net.http.SslError e) {
                android.net.http.SslCertificate c = e.getCertificate();
                Log.w("Probe", "ssl error " + e.getPrimaryError() + " url=" + e.getUrl()
                    + " issuer=" + (c == null ? "?" : c.getIssuedBy().getDName()));
                h.cancel();
            }
            @Override public void onReceivedError(WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceError e) {
                Log.w("Probe", "load error " + e.getErrorCode() + " " + e.getDescription() + " url=" + r.getUrl());
            }
        });
        wv.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest r) {
                Log.i("Probe", "permission request: " + java.util.Arrays.toString(r.getResources()));
                r.grant(r.getResources());
            }
            @Override public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i("Probe", "console: " + m.message());
                return true;
            }
        });
        setContentView(wv);
        String url = getIntent().getDataString();
        wv.loadUrl(url == null ? "https://www.netflix.com/browse" : url);
    }
}
