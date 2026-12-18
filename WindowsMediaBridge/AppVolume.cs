using NAudio.CoreAudioApi;
using System.Diagnostics;

internal static class AppVolume {
    internal static bool Matches(string source,string process) {
        if(source.Contains("spotify",StringComparison.OrdinalIgnoreCase))return process.Equals("Spotify",StringComparison.OrdinalIgnoreCase);
        if(source.Contains("applemusic",StringComparison.OrdinalIgnoreCase))return process.Equals("AppleMusic",StringComparison.OrdinalIgnoreCase);
        if(source.Contains("itunes",StringComparison.OrdinalIgnoreCase))return process.Equals("iTunes",StringComparison.OrdinalIgnoreCase);
        return false;
    }
    internal static int Read(string source)=>Visit(source,null);
    internal static int Check(string source)=>Visit(source,null,true);
    internal static bool Set(string source,int percent)=>Visit(source,Math.Clamp(percent,0,100))>=0;
    private static int Visit(string source,int? value,bool verify=false) {
        if(string.IsNullOrWhiteSpace(source))return -1;
        using var devices=new MMDeviceEnumerator();
        int result=-1;
        foreach(var endpoint in devices.EnumerateAudioEndPoints(DataFlow.Render,DeviceState.Active)) {
            using(endpoint) {
                try {
                    var sessions=endpoint.AudioSessionManager.Sessions;
                    for(int i=0;i<sessions.Count;i++) {
                        using var session=sessions[i];
                        try {
                            using var process=Process.GetProcessById((int)session.GetProcessID);
                            if(!Matches(source,process.ProcessName))continue;
                            if(verify)session.SimpleAudioVolume.Volume=session.SimpleAudioVolume.Volume;
                            if(value.HasValue)session.SimpleAudioVolume.Volume=value.Value/100f;
                            result=(int)Math.Round(session.SimpleAudioVolume.Volume*100);
                        } catch { /* A session may disappear between enumeration and lookup. */ }
                    }
                } catch { /* Some active endpoints do not expose session controls. */ }
            }
        }
        return result;
    }
}
