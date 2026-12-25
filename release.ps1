$ErrorActionPreference = "Stop"
& .\gradlew.bat --no-daemon :app:assembleRelease
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}