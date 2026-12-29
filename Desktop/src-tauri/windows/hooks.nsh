; Close any running Lunaria build, then replace install-dir binaries cleanly.
; User data stays in %APPDATA%\com.lunaria.desktop and %LOCALAPPDATA%\com.lunaria.desktop.
; Desktop + Start Menu shortcuts are recreated after files are written.

!macro NSIS_HOOK_PREINSTALL
  DetailPrint "Closing Lunaria if it is running..."
  nsExec::ExecToLog 'taskkill /F /T /IM lunaria-desktop.exe'
  Pop $0
  nsExec::ExecToLog 'taskkill /F /T /IM Lunaria.exe'
  Pop $0
  Sleep 600

  ; Wait until the installed binary can be opened for writing (upgrade / tray shutdown).
  StrCpy $R9 0
  lunaria_wait_unlock:
    IfFileExists "$INSTDIR\lunaria-desktop.exe" 0 lunaria_cleanup_obsolete
    ClearErrors
    FileOpen $R8 "$INSTDIR\lunaria-desktop.exe" a
    IfErrors 0 lunaria_unlocked
    IntOp $R9 $R9 + 1
    IntCmp $R9 40 lunaria_cleanup_obsolete lunaria_wait_more lunaria_cleanup_obsolete
  lunaria_wait_more:
    Sleep 250
    Goto lunaria_wait_unlock
  lunaria_unlocked:
    FileClose $R8

  lunaria_cleanup_obsolete:
    DetailPrint "Removing previous Lunaria binaries and leftover files..."
    Delete "$INSTDIR\lunaria-desktop.exe"
    Delete "$INSTDIR\Lunaria.exe"
    Delete "$INSTDIR\uninstall.exe"
    Delete "$INSTDIR\*.dll"
    Delete "$INSTDIR\*.pdb"
    Delete "$INSTDIR\*.exe"
    RMDir /r "$INSTDIR\resources"
    ; User data is NOT in $INSTDIR — leave %APPDATA%\com.lunaria.desktop
    ; and %LOCALAPPDATA%\com.lunaria.desktop untouched.
!macroend

!macro NSIS_HOOK_POSTINSTALL
  CreateShortCut "$DESKTOP\${PRODUCTNAME}.lnk" "$INSTDIR\${MAINBINARYNAME}.exe"
  CreateDirectory "$SMPROGRAMS\${PRODUCTNAME}"
  CreateShortCut "$SMPROGRAMS\${PRODUCTNAME}\${PRODUCTNAME}.lnk" "$INSTDIR\${MAINBINARYNAME}.exe"
!macroend

!macro NSIS_HOOK_PREUNINSTALL
  nsExec::ExecToLog 'taskkill /F /T /IM lunaria-desktop.exe'
  Pop $0
  nsExec::ExecToLog 'taskkill /F /T /IM Lunaria.exe'
  Pop $0
!macroend

!macro NSIS_HOOK_POSTUNINSTALL
  Delete "$DESKTOP\${PRODUCTNAME}.lnk"
  Delete "$SMPROGRAMS\${PRODUCTNAME}\${PRODUCTNAME}.lnk"
  RMDir "$SMPROGRAMS\${PRODUCTNAME}"
!macroend
