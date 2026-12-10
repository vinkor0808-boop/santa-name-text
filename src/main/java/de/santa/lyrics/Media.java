package de.santa.lyrics;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Liest den laufenden Song ueber die Windows-Mediensteuerung (Spotify, Browser, jeder Player). */
public final class Media {
    private Media() {}

    public static volatile String title = "";
    public static volatile String artist = "";
    public static volatile double duration;
    public static volatile boolean playing;
    private static volatile double basePos;
    private static volatile long baseNanos;
    private static volatile boolean started;

    private static final String SCRIPT = String.join("\n",
        "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8",
        "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
        "$asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|?{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]",
        "function Await($t,$r){$m=$asTask.MakeGenericMethod($r);$n=$m.Invoke($null,@($t));$n.Wait(-1)|Out-Null;$n.Result}",
        "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]|Out-Null",
        "$mgr=Await([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])",
        "while($true){",
        " try{",
        "  $s=$mgr.GetCurrentSession()",
        "  if($s){",
        "   $p=Await($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])",
        "   $t=$s.GetTimelineProperties();$i=$s.GetPlaybackInfo()",
        "   $pl=($i.PlaybackStatus -eq 4)",
        "   $pos=$t.Position.TotalSeconds",
        "   if($pl){$pos+=([DateTimeOffset]::UtcNow-$t.LastUpdatedTime).TotalSeconds}",
        "   $ti=($p.Title -replace '\\|',' ');$ar=($p.Artist -replace '\\|',' ')",
        "   Write-Output ($ti+'|'+$ar+'|'+[string]$pos+'|'+[string]$t.EndTime.TotalSeconds+'|'+[string]$pl)",
        "  } else { Write-Output '|||0|False' }",
        " }catch{ Write-Output '|||0|False' }",
        " Start-Sleep -Milliseconds 400",
        "}");

    public static double position() {
        double p = basePos + (playing ? (System.nanoTime() - baseNanos) / 1e9 : 0);
        return Math.max(0, p);
    }

    public static synchronized void start() {
        if (started) return;
        started = true;
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        Thread t = new Thread(Media::run, "SkyLyrics-Media");
        t.setDaemon(true);
        t.start();
    }

    private static void run() {
        while (true) {
            try {
                String enc = java.util.Base64.getEncoder().encodeToString(SCRIPT.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
                Process pr = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", enc)
                        .redirectErrorStream(true).start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) parse(line.trim());
                }
                pr.destroy();
            } catch (Throwable e) {
                SkyLyrics.LOGGER.warn("Media-Abfrage fehlgeschlagen", e);
            }
            try { Thread.sleep(5000); } catch (InterruptedException ignored) { return; }
        }
    }

    private static void parse(String line) {
        String[] p = line.split("\\|", -1);
        if (p.length < 5) return;
        try {
            title = p[0];
            artist = p[1];
            double pos = Double.parseDouble(p[2].replace(',', '.'));
            duration = Double.parseDouble(p[3].replace(',', '.'));
            playing = "True".equalsIgnoreCase(p[4]);
            basePos = pos;
            baseNanos = System.nanoTime();
        } catch (NumberFormatException ignored) {
        }
    }
}
