param([switch]$Package,[switch]$Test)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath $PSScriptRoot
New-Item -ItemType Directory -Path build\survival-2.1 -Force | Out-Null
$jdk=$env:JAVA_HOME
if (-not $jdk -and (Test-Path 'C:\Program Files\Java\latest\jdk-27\bin\javac.exe')) {
    $jdk='C:\Program Files\Java\latest\jdk-27'
}
if (-not $jdk) {
    $ErrorActionPreference='Continue'
    $info = & java -XshowSettings:properties -version 2>&1 | Out-String
    $ErrorActionPreference='Stop'
    if ($info -match 'java.home = ([^\r\n]+)') { $jdk=$Matches[1].Trim() }
}
function Invoke-JdkTool($Tool,$Params) {
    & (Join-Path $jdk "bin\$Tool.exe") @Params
    if ($LASTEXITCODE -ne 0) {throw "$Tool failed with exit code $LASTEXITCODE"}
}
$fx=@('--module-path','fx','--add-modules','javafx.graphics')
$native='--enable-native-access=javafx.graphics,ALL-UNNAMED'
New-Item -ItemType Directory -Path build\survival-2.1\classes,build\survival-2.1\tests,build\survival-2.1\input\fx -Force | Out-Null
$sources=(Get-ChildItem src -Recurse -Filter '*.java').FullName
Invoke-JdkTool 'javac' ($fx + @('-encoding','UTF-8','-d','build\survival-2.1\classes') + $sources)
Invoke-JdkTool 'jar' @('--create','--file','build\survival-2.1\afterimage.jar','--main-class','ui.Main','-C','build\survival-2.1\classes','.','-C','resources','.')
if ($Test) {
    Invoke-JdkTool 'javac' ($fx+@('-encoding','UTF-8','-cp','build\survival-2.1\afterimage.jar','-d','build\survival-2.1\tests','test\Checks.java','test\Preview.java','test\SoundChecks.java'))
    $options=$fx+@($native,'-cp','build\survival-2.1\tests;build\survival-2.1\afterimage.jar;lib\*')
    Invoke-JdkTool 'java' ($options+@('Checks'))
    Invoke-JdkTool 'java' ($options+@('ui.SoundChecks'))
    Invoke-JdkTool 'java' ($options+@('ui.Preview'))
}
if ($Package) {
    Copy-Item build\survival-2.1\afterimage.jar,lib\*.jar build\survival-2.1\input
    Copy-Item fx\*.jar build\survival-2.1\input\fx
    $out='Windows-Survival-2.1'
    if (Test-Path "$out\AFTERIMAGE") { $out='Windows-Survival-2.1-'+(Get-Date -Format yyyyMMdd-HHmmss) }
    Invoke-JdkTool 'jpackage' @('--type','app-image','--name','AFTERIMAGE','--app-version','2.1','--input','build\survival-2.1\input',
        '--main-class','ui.Main','--main-jar','afterimage.jar','--dest',$out,
        '--icon','resources\game.ico','--add-modules','java.desktop,java.sql,jdk.unsupported,java.xml,java.logging,java.management,jdk.charsets,jdk.crypto.ec',
        '--java-options','--module-path=$APPDIR/fx','--java-options','--add-modules=javafx.graphics',
        '--java-options',$native,'--java-options','-Dfile.encoding=UTF-8')
    Copy-Item -LiteralPath "$jdk\LICENSE" -Destination "$out\AFTERIMAGE\runtime\LICENSE" -ErrorAction SilentlyContinue
    Write-Host "Ready: $out\AFTERIMAGE\AFTERIMAGE.exe"
} elseif (-not $Test) {
    Invoke-JdkTool 'java' ($fx+@($native,'-cp','build\survival-2.1\afterimage.jar;lib\*','ui.Main'))
}
