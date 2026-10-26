# Gabriel: a local-only fixture host with blank provider keys and an in-memory database.
# Windows Java sockets need a short path; the host's inherited TEMP can be too long.
$ErrorActionPreference = 'Stop'
$qaRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$qaTemp = Join-Path $qaRoot 'target/qa-tmp'
$qaDependencies = Join-Path $qaRoot 'target/visual-qa-dependencies.txt'
New-Item -ItemType Directory -Path $qaTemp -Force | Out-Null

Push-Location $qaRoot
try {
    & .\mvnw.cmd -q '-DskipTests' test-compile dependency:build-classpath "-Dmdep.outputFile=$qaDependencies" '-Dmdep.includeScope=test'
    if ($LASTEXITCODE -ne 0) { throw 'Could not compile the visual QA host.' }
    $qaClasspath = (Join-Path $qaRoot 'target/test-classes') + ';' +
        (Join-Path $qaRoot 'target/classes') + ';' + (Get-Content -LiteralPath $qaDependencies -Raw).Trim()
    & java "-Djdk.net.unixdomain.tmpdir=$qaTemp" "-Djava.io.tmpdir=$qaTemp" -cp $qaClasspath com.vibematch.qa.NonAiVisualQaApplication
    if ($LASTEXITCODE -ne 0) { throw 'The visual QA host stopped with an error.' }
} finally {
    Pop-Location
}
