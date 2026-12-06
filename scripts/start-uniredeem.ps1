param(
    [string]$ServerJar = 'server.jar',
    [string]$Java = 'java',
    [string[]]$JavaArgs = @('-Xms512M', '-Xmx2G')
)
$ErrorActionPreference = 'Stop'
$taskPlugins = Join-Path (Get-Location) 'plugins'
if (Test-Path -LiteralPath $taskPlugins) {
    foreach ($taskPending in Get-ChildItem -LiteralPath $taskPlugins -Filter '*.jar.pending' -File) {
        $taskHashFile = $taskPending.FullName + '.sha512'
        $taskExpected = (Get-Content -LiteralPath $taskHashFile -Raw).Trim()
        if ($taskExpected -notmatch '^[a-fA-F0-9]{128}$') { throw 'Invalid pending update hash' }
        if ((Get-FileHash -LiteralPath $taskPending.FullName -Algorithm SHA512).Hash -ine $taskExpected) { throw 'Pending update checksum mismatch' }
        $taskTarget = $taskPending.FullName.Substring(0, $taskPending.FullName.Length - '.pending'.Length)
        Move-Item -LiteralPath $taskPending.FullName -Destination $taskTarget -Force
        Remove-Item -LiteralPath $taskHashFile
        Write-Host ('Applied verified update: ' + [IO.Path]::GetFileName($taskTarget))
    }
}
& $Java @JavaArgs -jar $ServerJar
exit $LASTEXITCODE
