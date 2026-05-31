# UniRedeem Compilation Helper Script
$ErrorActionPreference = "Stop"

# Override JAVA_HOME to point to JDK instead of JRE if needed
if (Test-Path "C:\Program Files\Zulu\zulu-25") {
    $env:JAVA_HOME = "C:\Program Files\Zulu\zulu-25"
    Write-Host "Set JAVA_HOME to Zulu 25 JDK: $env:JAVA_HOME" -ForegroundColor Green
} elseif (Test-Path "C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot") {
    $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot"
    Write-Host "Set JAVA_HOME to Adoptium 21 JDK: $env:JAVA_HOME" -ForegroundColor Green
} else {
    Write-Host "No specific JDK path matched; using current environment JAVA_HOME: $env:JAVA_HOME" -ForegroundColor Yellow
}

$MavenVersion = "3.9.6"
$MavenDir = Join-Path $PSScriptRoot ".maven"
$MavenBin = Join-Path $MavenDir "apache-maven-$MavenVersion\bin\mvn.cmd"

# 1. Download Maven if not present
if (-not (Test-Path $MavenBin)) {
    Write-Host "Maven not found locally. Downloading Apache Maven $MavenVersion..." -ForegroundColor Cyan
    $Url = "https://archive.apache.org/dist/maven/maven-3/$MavenVersion/binaries/apache-maven-$MavenVersion-bin.zip"
    $ZipPath = Join-Path $PSScriptRoot "maven.zip"
    
    if (Test-Path $MavenDir) {
        Remove-Item $MavenDir -Recurse -Force
    }
    
    # Download
    Invoke-WebRequest -Uri $Url -OutFile $ZipPath
    
    # Extract
    Write-Host "Extracting Maven..." -ForegroundColor Cyan
    Expand-Archive -Path $ZipPath -DestinationPath $MavenDir
    Remove-Item $ZipPath
    Write-Host "Maven set up successfully at $MavenBin" -ForegroundColor Green
} else {
    Write-Host "Using existing local Maven installation at $MavenBin" -ForegroundColor Green
}

# 2. Verify JDK
try {
    $JavacVer = & javac -version 2>&1
    Write-Host "Found JDK compiler: $JavacVer" -ForegroundColor Green
} catch {
    Write-Error "JDK is not installed or 'javac' is not on the system path. Please install JDK 17+ before compiling."
}

# 3. Run Build
Write-Host "Starting build process..." -ForegroundColor Cyan
& $MavenBin clean package

Write-Host "=========================================" -ForegroundColor Green
Write-Host "Build Completed Successfully!" -ForegroundColor Green
Write-Host "The Universal Jar is located at:" -ForegroundColor Cyan
Write-Host "  uniredeem-universal\target\uniredeem-universal-1.0.1-SNAPSHOT.jar" -ForegroundColor Yellow
Write-Host "=========================================" -ForegroundColor Green
