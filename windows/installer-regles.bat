@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion
title Projet Focus - regles du navigateur

REM ---------------------------------------------------------------------------
REM Projet Focus : regles Windows pour Firefox, Edge et Chrome.
REM  - navigation privee desactivee (plus de porte de sortie) ;
REM  - filtre DNS impose et verrouille : Cloudflare for Families (anti-adulte)
REM    ou ton profil NextDNS.
REM Ces regles s'appliquent a tous les comptes de l'ordinateur.
REM Code source et explications : https://github.com/projet-focus/projet-focus
REM ---------------------------------------------------------------------------

REM Droits administrateur necessaires : on les demande si besoin.
net session >nul 2>&1
if not %errorlevel%==0 (
  echo Demande des droits administrateur...
  powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
  exit /b
)

echo.
echo ===============================================================
echo   PROJET FOCUS - Regles du navigateur
echo ===============================================================
echo.
echo  Ce programme va, pour Firefox, Edge et Chrome :
echo   1. desactiver la navigation privee ;
echo   2. imposer un filtre DNS (sites adultes bloques, ou ton NextDNS),
echo      impossible a changer depuis le navigateur.
echo.
echo  Pour revenir en arriere, il faudra lancer retirer-regles.bat
echo  (avec 60 secondes d'attente).
echo.
set "ID="
set /p "ID=Identifiant NextDNS (6 caracteres, ex. abc123) ou Entree pour Cloudflare : "

if "%ID%"=="" goto cloudflare
echo %ID%| findstr /r /i "^[a-z0-9][a-z0-9][a-z0-9][a-z0-9][a-z0-9][a-z0-9]$" >nul
if errorlevel 1 goto invalide
set "DOH=https://dns.nextdns.io/%ID%"
set "NOM=NextDNS %ID%"
goto choisi

:invalide
echo.
echo  Identifiant invalide : il doit faire 6 lettres ou chiffres.
pause
exit /b 1

:cloudflare
set "DOH=https://family.cloudflare-dns.com/dns-query"
set "NOM=Cloudflare for Families"

:choisi
echo.
echo  Filtre choisi : !NOM!
choice /c ON /m " Confirmer l'installation (O = oui, N = non)"
if errorlevel 2 exit /b

REM ---- Firefox ----
set "K=HKLM\SOFTWARE\Policies\Mozilla\Firefox"
reg add "%K%" /v DisablePrivateBrowsing /t REG_DWORD /d 1 /f >nul
reg add "%K%\DNSOverHTTPS" /v Enabled /t REG_DWORD /d 1 /f >nul
reg add "%K%\DNSOverHTTPS" /v ProviderURL /t REG_SZ /d "!DOH!" /f >nul
reg add "%K%\DNSOverHTTPS" /v Locked /t REG_DWORD /d 1 /f >nul
reg add "%K%\DNSOverHTTPS" /v Fallback /t REG_DWORD /d 0 /f >nul

REM ---- Edge ----
set "K=HKLM\SOFTWARE\Policies\Microsoft\Edge"
reg add "%K%" /v InPrivateModeAvailability /t REG_DWORD /d 1 /f >nul
reg add "%K%" /v DnsOverHttpsMode /t REG_SZ /d secure /f >nul
reg add "%K%" /v DnsOverHttpsTemplates /t REG_SZ /d "!DOH!" /f >nul

REM ---- Chrome ----
set "K=HKLM\SOFTWARE\Policies\Google\Chrome"
reg add "%K%" /v IncognitoModeAvailability /t REG_DWORD /d 1 /f >nul
reg add "%K%" /v DnsOverHttpsMode /t REG_SZ /d secure /f >nul
reg add "%K%" /v DnsOverHttpsTemplates /t REG_SZ /d "!DOH!" /f >nul

echo.
echo  C'est fait. Ferme puis rouvre tes navigateurs.
echo  Verification : tape about:policies dans Firefox, edge://policy dans Edge.
echo.
pause
