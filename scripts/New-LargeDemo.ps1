# Reproduce the synthetic load fixture without changing the small startup demo.
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$source = [IO.File]::ReadAllText((Join-Path $projectRoot 'samples/demo-audit.log'))
$source = $source.Replace("`r`n", "`n")
$output = [Text.StringBuilder]::new()
for ($batch = 0; $batch -lt 256; $batch++) {
    # Keep related records together, but prevent events in different batches merging.
    # Deliberately malformed headers stay malformed for diagnostic testing.
    $block = [regex]::Replace($source, 'msg=audit\((\d{10})\.(\d+):(\d+)\)', {
        param($match)
        $seconds = [long]::Parse($match.Groups[1].Value) + $batch * 3600L
        $serial = [long]::Parse($match.Groups[3].Value) + $batch * 1000L
        'msg=audit({0}.{1}:{2})' -f $seconds, $match.Groups[2].Value, $serial
    })
    [void]$output.Append($block)
}
$destination = Join-Path $projectRoot 'samples/demo-audit-large.log'
[IO.File]::WriteAllText($destination, $output.ToString(), [Text.UTF8Encoding]::new($false))
Get-Item -LiteralPath $destination | Select-Object FullName, Length
