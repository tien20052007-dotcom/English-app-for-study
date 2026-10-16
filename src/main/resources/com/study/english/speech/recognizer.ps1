# Speech recognition worker (Windows desktop recognizer, en-US).
#   RECOGNIZE|<base64 wav path>|<base64 expected phrase, may be empty>
# Answers OK|<base64 of segments>, one segment per line: grammar<TAB>text<TAB>word=conf word=conf ...
# With an expected phrase, the phrase grammar competes against free dictation: a clear
# pronunciation matches the phrase with high per-word confidence, a poor one scores low or
# falls back to dictation (which then shows what the recognizer actually heard).
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Speech
$inv = [Globalization.CultureInfo]::InvariantCulture
$culture = New-Object System.Globalization.CultureInfo('en-US')
$engine = New-Object System.Speech.Recognition.SpeechRecognitionEngine($culture)
# Keep low-confidence phrase matches instead of rejecting them, so we can score them.
$engine.UpdateRecognizerSetting('CFGConfidenceRejectionThreshold', 0)

function Decode([string]$b64) { [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b64)) }
function Encode([string]$text) { [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($text)) }

[Console]::Out.WriteLine('READY')
[Console]::Out.Flush()
while ($true) {
    $line = [Console]::In.ReadLine()
    if ($null -eq $line) { break }
    $reply = 'OK|'
    try {
        $parts = $line.Split('|')
        $cmd = $parts[0]
        if ($cmd -eq 'RECOGNIZE') {
            $path = Decode $parts[1]
            $phrase = Decode $parts[2]
            $engine.UnloadAllGrammars()
            $dictation = New-Object System.Speech.Recognition.DictationGrammar
            $dictation.Name = 'dictation'
            $engine.LoadGrammar($dictation)
            if ($phrase.Trim().Length -gt 0) {
                $builder = New-Object System.Speech.Recognition.GrammarBuilder($phrase)
                $builder.Culture = $culture
                $target = New-Object System.Speech.Recognition.Grammar($builder)
                $target.Name = 'target'
                $engine.LoadGrammar($target)
            }
            $engine.SetInputToWaveFile($path)
            $segments = New-Object System.Collections.Generic.List[string]
            try {
                for ($i = 0; $i -lt 30; $i++) {
                    $result = $null
                    # Recognize() throws once the wave file is exhausted.
                    try { $result = $engine.Recognize() } catch { break }
                    if ($null -eq $result) { break }
                    $words = @($result.Words | ForEach-Object { $_.Text + '=' + $_.Confidence.ToString('0.000', $inv) }) -join ' '
                    $segments.Add($result.Grammar.Name + "`t" + $result.Text + "`t" + $words)
                }
            } finally {
                $engine.SetInputToNull()
            }
            $reply = 'OK|' + (Encode ($segments -join "`n"))
        } elseif ($cmd -ne 'PING') {
            $reply = 'ERR|' + (Encode ('Unknown command: ' + $cmd))
        }
    } catch {
        $reply = 'ERR|' + (Encode $_.Exception.Message)
    }
    [Console]::Out.WriteLine($reply)
    [Console]::Out.Flush()
}
$engine.Dispose()
