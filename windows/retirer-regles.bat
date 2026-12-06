@echo off
chcp 65001 >nul
title Projet Focus - retirer les regles

REM Retire les regles installees par installer-regles.bat.
REM Comme dans l'appli : assouplir coute. 60 secondes d'attente avant de pouvoir confirmer.

net session >nul 2>&1
if not %errorlevel%==0 (
  powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
  exit /b
)

echo.
echo  Tu veux vraiment retirer les protections de tes navigateurs ?
echo  (navigation privee de nouveau possible, filtre DNS retire)
echo.
echo  Prends ces 60 secondes pour y reflechir...
timeout /t 60 /nobreak >nul
echo.
choice /c ON /m " Retirer les regles maintenant (O = oui, N = non)"
if errorlevel 2 exit /b

reg delete "HKLM\SOFTWARE\Policies\Mozilla\Firefox" /v DisablePrivateBrowsing /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Mozilla\Firefox\DNSOverHTTPS" /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Microsoft\Edge" /v InPrivateModeAvailability /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Microsoft\Edge" /v DnsOverHttpsMode /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Microsoft\Edge" /v DnsOverHttpsTemplates /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Google\Chrome" /v IncognitoModeAvailability /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Google\Chrome" /v DnsOverHttpsMode /f >nul 2>&1
reg delete "HKLM\SOFTWARE\Policies\Google\Chrome" /v DnsOverHttpsTemplates /f >nul 2>&1

echo.
echo  Regles retirees. Ferme puis rouvre tes navigateurs.
pause
