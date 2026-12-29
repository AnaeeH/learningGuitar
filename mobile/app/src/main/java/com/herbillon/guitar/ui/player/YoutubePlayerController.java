package com.herbillon.guitar.ui.player;

import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;

public class YoutubePlayerController {
    private final WebView webView;

    public YoutubePlayerController(WebView webView) {
        this.webView = webView;

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        webView.setWebChromeClient(new WebChromeClient());
    }

    public void load(String videoId,  int startSeconds) {
        if (videoId == null) return;

        String html = "<html>"
                + "<head><meta name='referrer' content='strict-origin'></head>"
                + "<body><iframe id='yt' src='https://www.youtube.com/embed/" + videoId
                + "?autoplay=0&controls=1&playsinline=1&enablejsapi=1'"
                + "&start=" + startSeconds + "'>"
                + "</iframe></body></html>";

        webView.loadDataWithBaseURL("https://com.herbillon.guitar",
                html, "text/html", "utf-8", null);
    }

    public void play(double startSeconds) {
        sendCommand("seekTo", startSeconds + ", true");
        sendCommand("playVideo", "");
    }

    public void pause() {
        sendCommand("pauseVideo", "");
    }

    private void sendCommand(String function, String args) {
        String js = "var f = document.querySelector('iframe');"
                + "if (f) f.contentWindow.postMessage("
                + "'{\"event\":\"command\",\"func\":\"" + function + "\",\"args\":[" + args + "]}', '*');";
        webView.evaluateJavascript(js, null);
    }

    public void resume() {
        sendCommand("playVideo", "");
    }
}
