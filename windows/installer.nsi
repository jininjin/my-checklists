Unicode true
!include "MUI2.nsh"
Name "My checklists"
OutFile "dist/My-checklists-setup-1.2.exe"
InstallDir "$LOCALAPPDATA\Programs\My checklists"
RequestExecutionLevel user
SetCompressor /SOLID lzma
!define MUI_ICON "assets/icon.ico"
!define MUI_UNICON "assets/icon.ico"
!define MUI_FINISHPAGE_RUN "$INSTDIR\My checklists.exe"
!define UK "Software\Microsoft\Windows\CurrentVersion\Uninstall\ca.jon.checklists"
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
Section
  nsExec::Exec 'taskkill /IM "My checklists.exe" /F'
  Pop $0
  Sleep 800
  SetOutPath "$INSTDIR"
  File /r "dist/win-unpacked/*"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateShortcut "$SMPROGRAMS\My checklists.lnk" "$INSTDIR\My checklists.exe"
  CreateShortcut "$DESKTOP\My checklists.lnk" "$INSTDIR\My checklists.exe"
  WriteRegStr HKCU "${UK}" "DisplayName" "My checklists"
  WriteRegStr HKCU "${UK}" "DisplayVersion" "1.2.0"
  WriteRegStr HKCU "${UK}" "DisplayIcon" "$INSTDIR\My checklists.exe"
  WriteRegStr HKCU "${UK}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegDWORD HKCU "${UK}" "NoModify" 1
SectionEnd
Section "Uninstall"
  nsExec::Exec 'taskkill /IM "My checklists.exe" /F'
  Pop $0
  Sleep 800
  Delete "$SMPROGRAMS\My checklists.lnk"
  Delete "$DESKTOP\My checklists.lnk"
  RMDir /r "$LOCALAPPDATA\Programs\My checklists"
  DeleteRegKey HKCU "${UK}"
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "ca.jon.checklists"
SectionEnd
