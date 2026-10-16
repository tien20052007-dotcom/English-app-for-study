# Text-to-speech worker: reads one command per line from stdin, answers one line on stdout.
#   SPEAK|<rate -10..10>|<Female|Male>|<base64 utf-8 text>
#   DONE  -> OK|1 when the last SPEAK finished, OK|0 while still speaking
#   STOP | PING
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Speech
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
$synth.SetOutputToDefaultAudioDevice()
$english = @($synth.GetInstalledVoices() |
    Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -like 'en-*' } |
    ForEach-Object { $_.VoiceInfo })

function Decode([string]$b64) { [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b64)) }
function Encode([string]$text) { [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($text)) }

function Select-EnglishVoice([string]$gender) {
    $match = $english | Where-Object { $_.Gender.ToString() -eq $gender } | Select-Object -First 1
    if (-not $match) { $match = $english | Select-Object -First 1 }
    if ($match -and $synth.Voice.Name -ne $match.Name) { $synth.SelectVoice($match.Name) }
}

$prompt = $null
[Console]::Out.WriteLine('READY')
[Console]::Out.Flush()
while ($true) {
    $line = [Console]::In.ReadLine()
    if ($null -eq $line) { break }
    $reply = 'OK|'
    try {
        $parts = $line.Split('|')
        $cmd = $parts[0]
        if ($cmd -eq 'SPEAK') {
            $synth.SpeakAsyncCancelAll()
            $wait = 0
            while ($synth.State -eq 'Speaking' -and $wait -lt 50) { Start-Sleep -Milliseconds 10; $wait++ }
            $synth.Rate = [int]$parts[1]
            Select-EnglishVoice $parts[2]
            $prompt = $synth.SpeakAsync((Decode $parts[3]))
        } elseif ($cmd -eq 'DONE') {
            if ($null -eq $prompt -or $prompt.IsCompleted) { $reply = 'OK|1' } else { $reply = 'OK|0' }
        } elseif ($cmd -eq 'STOP') {
            $synth.SpeakAsyncCancelAll()
        } elseif ($cmd -ne 'PING') {
            $reply = 'ERR|' + (Encode ('Unknown command: ' + $cmd))
        }
    } catch {
        $reply = 'ERR|' + (Encode $_.Exception.Message)
    }
    [Console]::Out.WriteLine($reply)
    [Console]::Out.Flush()
}
$synth.Dispose()
