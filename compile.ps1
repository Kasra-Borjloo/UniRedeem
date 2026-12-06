# Run from the repository root. Uses JAVA_HOME or the Java available on PATH.
$ErrorActionPreference = 'Stop'
$taskRoot = $PSScriptRoot
$taskMaven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
if ($taskMaven) { $taskMavenBin = $taskMaven.Source }
else {
    $taskVersion = '3.9.9'
    $taskDir = Join-Path $taskRoot '.maven'
    $taskMavenBin = Join-Path $taskDir "apache-maven-$taskVersion/bin/mvn.cmd"
    if (-not (Test-Path -LiteralPath $taskMavenBin)) {
        New-Item -ItemType Directory -Force -Path $taskDir | Out-Null
        $taskUrl = "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$taskVersion/apache-maven-$taskVersion-bin.zip"
        $taskZip = Join-Path $taskDir 'maven.zip'
        Invoke-WebRequest -Uri $taskUrl -OutFile $taskZip
        $taskChecksumFile = Join-Path $taskDir 'maven.sha512'
        Invoke-WebRequest -Uri ($taskUrl + '.sha512') -OutFile $taskChecksumFile
        $taskChecksum = (Get-Content -LiteralPath $taskChecksumFile -Raw).Trim().Split(' ')[0]
        if ((Get-FileHash -LiteralPath $taskZip -Algorithm SHA512).Hash -ine $taskChecksum) { throw 'Maven checksum mismatch' }
        Expand-Archive -LiteralPath $taskZip -DestinationPath $taskDir -Force
    }
}
Push-Location $taskRoot
try {
    & $taskMavenBin clean verify
    if ($LASTEXITCODE -ne 0) { throw 'Build or tests failed' }
    Write-Host 'Verified: uniredeem-universal/target/uniredeem-universal-2.0.0.jar'
} finally { Pop-Location }
