param([Parameter(Mandatory)][string]$AndroidJar,[Parameter(Mandatory)][string]$JsonJar)
$ErrorActionPreference='Stop'
$AndroidJar=(Resolve-Path $AndroidJar).Path
$JsonJar=(Resolve-Path $JsonJar).Path
Set-Location "$PSScriptRoot/.."
$j='app/src/main/java/cn/moon/pet'
$dir="build/offline/$([guid]::NewGuid())"
New-Item -ItemType Directory -Path $dir|Out-Null
$cp="$dir/tests$([IO.Path]::PathSeparator)$JsonJar$([IO.Path]::PathSeparator)$AndroidJar"
function run($exe,[string[]]$params){ & $exe @params; if($LASTEXITCODE){throw "$exe failed: $LASTEXITCODE"} }
$prod=@('ImageFacts','FactStore','MemoryArchive','MemoryRules','Care','Plus','ChatTone','SearchSettings','NativeSearch','ApiFormat','Vision')
$tests=@('ImageFactsCheck','CareCheck','MemoryCheck','FactCheck','PromiseCheck','NativeCheck','ToneCheck','Check','VisionCheck')
if(Test-Path "$j/Intimacy.java"){$prod+='Intimacy';$tests+='IntimacyCheck'}
if(Test-Path "$j/Scene.java"){$prod+='Scene';$tests+='SceneCheck'}
'package cn.moon.pet; final class BuildConfig {static final String VERSION_NAME="offline";}' | Set-Content "$dir/BuildConfig.java"
$files=@("$dir/BuildConfig.java")+@($prod|ForEach-Object{"$j/$_.java"})+@($tests|ForEach-Object{"offline/$_.java"})+@('offline/Moon.java')
run javac (@('-encoding','UTF-8','-cp',$AndroidJar,'-d',"$dir/tests")+$files)
foreach($name in $tests){run java @('-Dfile.encoding=UTF-8','-cp',$cp,"cn.moon.pet.$name")|Select-Object -Last 1}
run javac @('-encoding','UTF-8','-cp',$cp,'-d',"$dir/mock",'offline/TransportCheck.java')
run java @('-cp',"$dir/mock$([IO.Path]::PathSeparator)$cp",'cn.moon.pet.TransportCheck')
run javac @('-encoding','UTF-8','-cp',$AndroidJar,'-d',"$dir/card","$j/Persona.java",'offline/CardCheck.java')
run java @('-cp',"$dir/card$([IO.Path]::PathSeparator)$AndroidJar",'cn.moon.pet.CardCheck')
run python @('offline/vision_db.py',$cp)

run python @('offline/drag_check.py')
