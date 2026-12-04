rem Starts the Warsmash desktop launcher on the 1.27 game data in ..\Warcraft 3, by way of warsmash.local.ini.
rem Arguments are passed on to the engine, for example: welaunch.bat -loadfile Maps\2024\DotA v6.83d.w3x
chdir /d %~dp0
set "WARSMASH_INI="
if exist core\assets\warsmash.local.ini set "WARSMASH_INI=-ini warsmash.local.ini"
.\gradlew.bat desktop:runGame -Pargs="%WARSMASH_INI% %*"
